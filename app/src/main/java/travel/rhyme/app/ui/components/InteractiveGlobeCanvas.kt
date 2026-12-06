package travel.rhyme.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
    // Center initially over Europe/Mediterranean (lat ~28, lon ~14)
    var centerLonDeg by remember { mutableFloatStateOf(14f) }
    var centerLatDeg by remember { mutableFloatStateOf(26f) }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                centerLonDeg = (centerLonDeg - dragAmount.x * 0.28f) % 360f
                centerLatDeg = (centerLatDeg + dragAmount.y * 0.22f).coerceIn(-70f, 70f)
            }
        }
    ) {
        val radius = min(size.width, size.height) * 0.44f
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

        // Atmosphere outer halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = if (ultravioletMode) {
                    listOf(Color(0x557B61FF), Color.Transparent)
                } else {
                    listOf(Color(0x3800A3FF), Color.Transparent)
                },
                center = centerOrigin,
                radius = radius * 1.16f
            ),
            radius = radius * 1.16f,
            center = centerOrigin
        )

        // Ocean sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = if (ultravioletMode) {
                    listOf(Color(0xFF1A1438), Color(0xFF0C0920))
                } else {
                    listOf(Color(0xFFEAF6FF), Color(0xFFC7E6FF))
                },
                center = Offset(cx - radius * 0.28f, cy - radius * 0.28f),
                radius = radius * 1.35f
            ),
            radius = radius,
            center = centerOrigin
        )

        // Subtle graticule lines
        val gridColor = if (ultravioletMode) Color(0x22A78BFA) else Color(0x220077CC)
        for (lonLine in -150..180 step 30) {
            val gPath = Path()
            var started = false
            for (latStep in -80..80 step 8) {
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

        // Country polygons from world_countries.geojson
        val unvisitedFill = if (ultravioletMode) Color(0xFF28224F) else Color(0xFFFFFFFF)
        val unvisitedBorder = if (ultravioletMode) Color(0xFF453C7A) else Color(0xFFBFD8EE)
        val visitedFill = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.RhymeBlue
        val visitedBorder = if (ultravioletMode) Color(0xFFB8F8FF) else Color(0xFF006BB3)

        val ReusablePath = Path()
        for (country in countries) {
            // Quick backface cull check via country center
            val (_, _, centerZ) = project(country.centerLng, country.centerLat)
            if (centerZ < -0.45) continue

            val isVisited = country.iso2 in visitedIso2Codes
            for (ring in country.rings) {
                ReusablePath.reset()
                var visibleVertices = 0
                val pts = ring.pointsLonLat
                var i = 0
                var started = false
                while (i < pts.size) {
                    val (px, py, z) = project(pts[i].toDouble(), pts[i + 1].toDouble())
                    if (z > 0.0) {
                        visibleVertices++
                        if (!started) {
                            ReusablePath.moveTo(px, py)
                            started = true
                        } else {
                            ReusablePath.lineTo(px, py)
                        }
                    } else {
                        started = false
                    }
                    i += 2
                }
                if (visibleVertices >= 3) {
                    ReusablePath.close()
                    drawPath(
                        path = ReusablePath,
                        color = if (isVisited) visitedFill else unvisitedFill
                    )
                    drawPath(
                        path = ReusablePath,
                        color = if (isVisited) visitedBorder else unvisitedBorder,
                        style = Stroke(width = if (isVisited) 1.5f else 0.9f)
                    )
                }
            }
        }

        // Great-circle Flight Arcs
        for (flight in flights) {
            val arcPath = Path()
            var started = false
            val segments = 32
            for (s in 0..segments) {
                val frac = s / segments.toDouble()
                val iLat = flight.fromLat + (flight.toLat - flight.fromLat) * frac + sin(frac * PI) * 8.0
                val iLon = flight.fromLng + (flight.toLng - flight.fromLng) * frac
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
            // Origin & Destination dots
            listOf(flight.fromLng to flight.fromLat, flight.toLng to flight.toLat).forEach { (lon, lat) ->
                val (px, py, z) = project(lon, lat)
                if (z > 0.02) {
                    drawCircle(Color.White, 6f, Offset(px, py))
                    drawCircle(Color(0xFFFF4569), 3.8f, Offset(px, py))
                }
            }
        }

        // Saved Spot Pins on Globe
        spots.distinctBy { it.city }.forEach { spot ->
            val (px, py, z) = project(spot.lng, spot.lat)
            if (z > 0.05) {
                drawCircle(Color.White, 5.5f, Offset(px, py))
                drawCircle(Color(0xFFFF9D00), 3.5f, Offset(px, py))
            }
        }

        // Sphere rim highlight
        drawCircle(
            color = if (ultravioletMode) Color(0x668B5CF6) else Color(0x5500A3FF),
            radius = radius,
            center = centerOrigin,
            style = Stroke(width = 2f)
        )
    }
}
