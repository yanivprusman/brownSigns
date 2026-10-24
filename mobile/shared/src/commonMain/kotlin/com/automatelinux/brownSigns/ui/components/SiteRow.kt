package com.automatelinux.brownSigns.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.automatelinux.brownSigns.data.RankedSite
import com.automatelinux.brownSigns.data.ALONGSIDE_M
import com.automatelinux.brownSigns.data.BESIDE_ROAD_M
import com.automatelinux.brownSigns.data.RouteSpot
import com.automatelinux.brownSigns.geo.compassPoint
import com.automatelinux.brownSigns.geo.formatDistance
import com.automatelinux.brownSigns.geo.formatDistanceParts
import com.automatelinux.brownSigns.ui.theme.LocalSignColors
import com.automatelinux.brownSigns.ui.theme.MeasureTextStyle
import kotlin.math.roundToInt

/**
 * One destination. Reads the way a sign does: pictogram, where it is, how far —
 * and, when the phone has a compass, an arrow that keeps pointing at it.
 *
 * The big figure is always the one the list is sorted by. [aheadFirst] says the
 * list follows the road, so the road still to drive is big and the distance off
 * the road is the small line; otherwise it is the other way round.
 */
@Composable
fun SiteRow(
    ranked: RankedSite,
    heading: Float?,
    onClick: () -> Unit,
    aheadFirst: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSignColors.current
    val site = ranked.site

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 76.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SignPlate(site.cat, size = 46.dp)

        Spacer(Modifier.width(14.dp))

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = site.he,
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(site.cat.he)
                    site.en?.let { append(" · ").append(it) }
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(10.dp))

        // The measurement column. Fixed width so the figures line up down the
        // list the way they would on a gantry.
        Column(
            modifier = Modifier.width(84.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val spot = ranked.onRoute
            val ahead = spot?.aheadMetres
            if (spot != null && aheadFirst) {
                // Following the road: how much of it is left to drive is the figure.
                if (ahead != null && ahead > ALONGSIDE_M) {
                    MeasureFigure(ahead)
                } else {
                    Text(
                        text = routeProgress(spot),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (ahead != null && ahead < -ALONGSIDE_M) colors.inkDim else colors.measure,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                DetourLine(spot)
                Text(
                    text = "${formatDistance(spot.offMetres)} מהדרך",
                    fontSize = 11.sp,
                    color = colors.inkDim,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            } else {
                // Ordered by a route, the figure is how far the site is from the road;
                // otherwise, how far it is from the phone.
                val metres = spot?.offMetres ?: ranked.metres
                if (metres == null) {
                    Text(
                        text = "—",
                        style = MeasureTextStyle,
                        color = colors.inkDim,
                    )
                } else {
                    MeasureFigure(metres)
                    if (spot != null) {
                        DetourLine(spot)
                        Text(
                            text = routeProgress(spot),
                            fontSize = 11.sp,
                            color = colors.inkDim,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        val bearing = ranked.bearing
                        if (bearing != null) {
                            if (heading != null) {
                                DirectionArrow(
                                    degrees = (bearing.toFloat() - heading),
                                    color = colors.signField.let { if (colors.isNight) colors.measure else it },
                                    size = 24.dp,
                                )
                            } else {
                                // No compass: name the direction instead of drawing an
                                // arrow that would be pointing at nothing.
                                Text(
                                    text = compassPoint(bearing),
                                    fontSize = 11.sp,
                                    color = colors.inkDim,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * What visiting the site adds to the trip, in driving minutes on real roads —
 * nothing when no car road reaches it near the route, rather than a guess.
 */
@Composable
private fun DetourLine(spot: RouteSpot) {
    val sec = spot.detourSec ?: return
    Text(
        text = if (sec < 60) "על הדרך" else "+${formatDetour(sec)} סטייה",
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = LocalSignColors.current.measure,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center,
    )
}

/** "4 דק׳", "1:10 שע׳". */
fun formatDetour(seconds: Int): String {
    val minutes = (seconds + 30) / 60
    if (minutes < 60) return "$minutes דק׳"
    return "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')} שע׳"
}

/** A distance as the big figure of a row: the number, with its unit set small beside it. */
@Composable
private fun MeasureFigure(metres: Double) {
    val colors = LocalSignColors.current
    val (figure, unit) = formatDistanceParts(metres)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = figure,
            style = MeasureTextStyle,
            color = colors.measure,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = unit,
            fontSize = 11.sp,
            color = colors.measure,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(bottom = 2.dp),
        )
    }
}

/**
 * Where along the road a site comes up: "בעוד 12 ק״מ", "לידך", "מאחוריך" — or,
 * when the phone is not on the route, the kilometre of the route it is at.
 */
fun routeProgress(spot: RouteSpot): String {
    val ahead = spot.aheadMetres ?: return "בק״מ ${(spot.alongMetres / 1_000).roundToInt()}"
    return when {
        ahead < -ALONGSIDE_M -> "מאחוריך"
        // Level with the phone but kilometres off the road is not beside it.
        ahead <= ALONGSIDE_M -> if (spot.offMetres <= BESIDE_ROAD_M) "לידך" else "בגובה שלך בדרך"
        else -> "בעוד ${formatDistance(ahead)}"
    }
}

/** The hairline between rows — structure, not decoration: it starts where the text does. */
@Composable
fun RowHairline(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(start = 76.dp),
        thickness = 1.dp,
        color = LocalSignColors.current.hairline,
    )
}
