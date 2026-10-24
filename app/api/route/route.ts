import { NextRequest, NextResponse } from 'next/server'
import { detourTimes, metresBetween, parseLatLon, routeCar, simplifyPolyline } from '@automatelinux/geo'
import { ApiError, errorResponse, motisUrl } from '@/lib/api'
import { loadSites } from '@/lib/sites'

export const dynamic = 'force-dynamic'

/**
 * The phone measures every site against every segment of the road, so the road is
 * thinned first. 15 m cannot move a distance the list rounds to tens of metres, and
 * it takes Tel Aviv–Eilat from thousands of vertices to hundreds.
 */
const SIMPLIFY_TOLERANCE_M = 15

/** Sites farther than this from the road, in a straight line, get no detour time. */
const DETOUR_RADIUS_M = 20_000
/** Farther than this each way from the road by car, a site is not a detour on this trip. */
const DETOUR_MAX_ONE_WAY_SEC = 3600

/**
 * The road by car from one point to another — `?from=lat,lon&to=lat,lon` — for
 * ordering the list by how close each site lies to it. The phone asks once per
 * destination and keeps the answer, so the order holds after the signal goes.
 *
 * With it come `detours`: for every site within 20 km of the road that a car can
 * reach, the seconds visiting it adds to the trip, measured on real roads. Sites
 * with no entry are farther, or have no road a car can take.
 */
export async function GET(req: NextRequest) {
  try {
    const from = parseLatLon(req.nextUrl.searchParams.get('from'))
    const to = parseLatLon(req.nextUrl.searchParams.get('to'))
    if (!from || !to) throw new ApiError('from and to must both be "lat,lon"', 400)

    const route = await routeCar(motisUrl(), from, to)
    const path = simplifyPolyline(route.points, SIMPLIFY_TOLERANCE_M)
    if (path.length < 2) throw new ApiError('the destination is where the trip starts', 422)

    const { sites } = await loadSites()
    const near = sites.filter((s) => path.some(([lat, lon]) => metresBetween({ lat, lon }, s) <= DETOUR_RADIUS_M))
    const times = await detourTimes(motisUrl(), path, near, { maxOneWaySec: DETOUR_MAX_ONE_WAY_SEC })
    const detours: Record<string, number> = {}
    near.forEach((s, k) => {
      const t = times[k]
      if (t !== null) detours[s.id] = t
    })

    return NextResponse.json(
      {
        distanceM: Math.round(route.distanceM),
        durationSec: Math.round(route.durationSec),
        // lat, lon, lat, lon, … — flat, so a long route stays a small payload.
        path: path.flatMap(([lat, lon]) => [round5(lat), round5(lon)]),
        detours,
      },
      { headers: { 'Cache-Control': 'no-store' } },
    )
  } catch (e) {
    return errorResponse(e)
  }
}

function round5(v: number): number {
  return Math.round(v * 1e5) / 1e5
}
