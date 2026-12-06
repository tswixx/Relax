package travel.rhyme.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import travel.rhyme.app.data.CountryGeoPolygon
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.TrackedFlight
import travel.rhyme.app.ui.theme.RhymeColors
import kotlin.math.*

@Composable
fun InteractiveGlobeCanvas(
    countries: List<CountryGeoPolygon>,
    visitedIso2Codes: Set<String>,
    flights: List<TrackedFlight>,
    spots: List<Spot>,
    ultravioletMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    var centerLonDeg by remember { mutableFloatStateOf(14f) }
    var centerLatDeg by remember { mutableFloatStateOf(26f) }
    var zoomFactor by remember { mutableFloatStateOf(1.0f) }

    val isDarkSurface = ultravioletMode || RhymeColors.isDark
    val accentColor = RhymeColors.RhymeBlue

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
                zoomFactor = (zoomFactor * zoom).coerceIn(0.95f, 4.2f)
                val sensitivity = 0.28f / zoomFactor.pow(0.75f)
                centerLonDeg = (centerLonDeg - pan.x * sensitivity) % 360f
                centerLatDeg = (centerLatDeg + pan.y * (sensitivity * 0.85f)).coerceIn(-75f, 75f)
            }
        }
    ) {
        val baseRadius = min(size.width, size.height) * 0.44f
        val radius = baseRadius * zoomFactor
        if (size.width <= 1f || size.height <= 1f || radius <= 1f) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val centerOrigin = Offset(cx, cy)

        val lat0 = Math.toRadians(centerLatDeg.toDouble())
        val lon0 = Math.toRadians(centerLonDeg.toDouble())
        val sinLat0 = sin(lat0)
        val cosLat0 = cos(lat0)

        fun project(lonDeg: Double, latDeg: Double): Triple<Float, Float, Double> {
            val lat = Math.toRadians(latDeg)
            val lon = Math.toRadians(lonDeg)
            val dLon = lon - lon0
            val cosLat = cos(lat)
            val sinLat = sin(lat)
            val cosC = sinLat0 * sinLat + cosLat0 * cosLat * cos(dLon)
            val x = cx + (radius * cosLat * sin(dLon)).toFloat()
            val y = cy - (radius * (cosLat0 * sinLat - sinLat0 * cosLat * cos(dLon))).toFloat()
            return Triple(x, y, cosC)
        }

        // Atmosphere glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = when {
                    ultravioletMode -> listOf(Color(0x557B61FF), Color.Transparent)
                    isDarkSurface -> listOf(accentColor.copy(alpha = 0.28f), Color.Transparent)
                    else -> listOf(accentColor.copy(alpha = 0.22f), Color.Transparent)
                },
                center = centerOrigin,
                radius = radius * 1.12f
            ),
            radius = radius * 1.12f,
            center = centerOrigin
        )

        // Ocean sphere with specular depth
        drawCircle(
            brush = Brush.radialGradient(
                colors = when {
                    ultravioletMode -> listOf(Color(0xFF1A1438), Color(0xFF0C0920))
                    isDarkSurface -> listOf(Color(0xFF15263B), Color(0xFF09111C))
                    else -> listOf(Color(0xFFEDF7FF), Color(0xFFC4E4FF))
                },
                center = Offset(cx - radius * 0.28f, cy - radius * 0.28f),
                radius = radius * 1.35f
            ),
            radius = radius,
            center = centerOrigin
        )

        // Graticule lines
        val gridColor = when {
            ultravioletMode -> Color(0x22A78BFA)
            isDarkSurface -> Color(0x2264748B)
            else -> Color(0x1E0077CC)
        }
        for (lonLine in -150..180 step 30) {
            val gPath = Path()
            var started = false
            for (latStep in -80..80 step 6) {
                val (px, py, z) = project(lonLine.toDouble(), latStep.toDouble())
                if (z > 0.0) {
                    if (!started) {
                        gPath.moveTo(px, py)
                        started = true
                    } else {
                        gPath.lineTo(px, py)
                    }
                } else {
                    started = false
                }
            }
            drawPath(gPath, gridColor, style = Stroke(1f))
        }

        val unvisitedFill = when {
            ultravioletMode -> Color(0xFF28224F)
            isDarkSurface -> Color(0xFF223146)
            else -> Color(0xFFFFFFFF)
        }
        val unvisitedBorder = when {
            ultravioletMode -> Color(0xFF453C7A)
            isDarkSurface -> Color(0xFF334966)
            else -> Color(0xFFB5D2EC)
        }
        val visitedFill = if (ultravioletMode) Color(0xFF00E5FF) else accentColor
        val visitedBorder = if (ultravioletMode) Color(0xFFB8F8FF) else Color.White

        val reusablePath = Path()
        for (country in countries) {
            val (_, _, centerZ) = project(country.centerLng, country.centerLat)
            if (centerZ < -0.45) continue

            val isVisited = country.iso2 in visitedIso2Codes
            for (ring in country.rings) {
                reusablePath.reset()
                var visibleVertices = 0
                val pts = ring.pointsLonLat
                var i = 0
                var started = false
                while (i < pts.size) {
                    val (px, py, z) = project(pts[i].toDouble(), pts[i + 1].toDouble())
                    if (z > 0.0) {
                        visibleVertices++
                        if (!started) {
                            reusablePath.moveTo(px, py)
                            started = true
                        } else {
                            reusablePath.lineTo(px, py)
                        }
                    } else if (started) {
                        // Clamp horizon-crossing vertices smoothly onto the sphere limb so rings never tear across interiors
                        val dx = px - cx
                        val dy = py - cy
                        val len = hypot(dx, dy).coerceAtLeast(0.001f)
                        val limbX = cx + (dx / len) * radius
                        val limbY = cy + (dy / len) * radius
                        reusablePath.lineTo(limbX, limbY)
                    }
                    i += 2
                }
                if (visibleVertices >= 3) {
                    reusablePath.close()
                    drawPath(
                        path = reusablePath,
                        color = if (isVisited) visitedFill else unvisitedFill
                    )
                    drawPath(
                        path = reusablePath,
                        color = if (isVisited) visitedBorder else unvisitedBorder,
                        style = Stroke(width = if (isVisited) 1.5f else 0.9f)
                    )
                }
            }
        }

        // Great-circle / shortest-longitude Flight Arcs (handles Pacific antimeridian cleanly)
        for (flight in flights) {
            val arcPath = Path()
            var started = false
            val segments = 40
            val dLon = ((flight.toLng - flight.fromLng + 540.0) % 360.0) - 180.0
            for (s in 0..segments) {
                val frac = s / segments.toDouble()
                val iLat = (flight.fromLat + (flight.toLat - flight.fromLat) * frac + sin(frac * PI) * 7.0)
                    .coerceIn(-89.0, 89.0)
                val iLon = flight.fromLng + dLon * frac
                val (px, py, z) = project(iLon, iLat)
                if (z > 0.02) {
                    if (!started) {
                        arcPath.moveTo(px, py)
                        started = true
                    } else {
                        arcPath.lineTo(px, py)
                    }
                } else {
                    started = false
                }
            }
            drawPath(
                path = arcPath,
                color = Color(0xFFFF4569),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )
            listOf(flight.fromLng to flight.fromLat, flight.toLng to flight.toLat).forEach { (lon, lat) ->
                val (px, py, z) = project(lon, lat)
                if (z > 0.02) {
                    drawCircle(Color.White, 6f, Offset(px, py))
                    drawCircle(Color(0xFFFF4569), 3.8f, Offset(px, py))
                }
            }
        }

        // Saved Spot Pins on Globe
        spots.distinctBy { "${it.city}_${it.countryCode}" }.forEach { spot ->
            val (px, py, z) = project(spot.lng, spot.lat)
            if (z > 0.04) {
                drawCircle(Color.White, 5.8f, Offset(px, py))
                drawCircle(Color(0xFFFF9D00), 3.8f, Offset(px, py))
            }
        }

        // Outer rim
        drawCircle(
            color = if (ultravioletMode) Color(0x668B5CF6) else accentColor.copy(alpha = 0.45f),
            radius = radius,
            center = centerOrigin,
            style = Stroke(width = 2f)
        )
    }
}
