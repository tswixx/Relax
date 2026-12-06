package travel.rhyme.app.ui.components

import android.graphics.*
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.TripDay
import travel.rhyme.app.ui.theme.RhymeColors
import kotlin.math.hypot

data class MapDayRoute(
    val dayNumber: Int,
    val color: Color,
    val orderedSpots: List<Spot>
)

@Composable
fun RhymeMapView(
    spots: List<Spot>,
    dayRoutes: List<MapDayRoute> = emptyList(),
    highlightedDayNumber: Int? = null,
    onSpotClick: (Spot) -> Unit = {},
    modifier: Modifier = Modifier,
    showRecenterButton: Boolean = true
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density

    remember {
        Configuration.getInstance().userAgentValue = context.packageName
        true
    }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    val focusPoints = remember(spots, dayRoutes, highlightedDayNumber) {
        val routeSpots = if (highlightedDayNumber != null) {
            dayRoutes.find { it.dayNumber == highlightedDayNumber }?.orderedSpots.orEmpty()
        } else {
            dayRoutes.flatMap { it.orderedSpots }
        }
        val active = routeSpots.ifEmpty { spots }
        active.map { GeoPoint(it.lat, it.lng) }
    }

    fun fitCamera(mv: MapView) {
        if (focusPoints.isEmpty()) {
            mv.controller.setZoom(3.5)
            mv.controller.setCenter(GeoPoint(41.895, 12.482))
            return
        }
        if (focusPoints.size == 1) {
            mv.controller.setZoom(15.0)
            mv.controller.animateTo(focusPoints.first())
            return
        }
        val minLat = focusPoints.minOf { it.latitude }
        val maxLat = focusPoints.maxOf { it.latitude }
        val minLon = focusPoints.minOf { it.longitude }
        val maxLon = focusPoints.maxOf { it.longitude }
        val latPad = ((maxLat - minLat) * 0.35).coerceAtLeast(0.012)
        val lonPad = ((maxLon - minLon) * 0.35).coerceAtLeast(0.012)
        val box = BoundingBox(
            (maxLat + latPad).coerceAtMost(84.0),
            (maxLon + lonPad).coerceAtMost(179.0),
            (minLat - latPad).coerceAtLeast(-84.0),
            (minLon - lonPad).coerceAtLeast(-179.0)
        )
        mv.post {
            runCatching { mv.zoomToBoundingBox(box, true, (38 * density).toInt()) }
        }
    }

    LaunchedEffect(focusPoints) {
        mapViewRef?.let { fitCamera(it) }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = true
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    minZoomLevel = 2.5
                    maxZoomLevel = 19.5
                    controller.setZoom(13.5)
                    controller.setCenter(focusPoints.firstOrNull() ?: GeoPoint(41.895, 12.482))
                    mapViewRef = this
                    fitCamera(this)
                }
            },
            update = { mv ->
                mv.overlays.clear()
                mv.overlays.add(
                    RhymeCanvasMapOverlay(
                        density = density,
                        spots = spots,
                        dayRoutes = dayRoutes,
                        highlightedDayNumber = highlightedDayNumber,
                        onSpotClick = onSpotClick
                    )
                )
                mv.invalidate()
            },
            modifier = Modifier.fillMaxSize()
        )

        if (showRecenterButton) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 56.dp, end = 14.dp)
                    .size(40.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable { mapViewRef?.let { fitCamera(it) } },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "Center map",
                    tint = RhymeColors.InkPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private class RhymeCanvasMapOverlay(
    private val density: Float,
    private val spots: List<Spot>,
    private val dayRoutes: List<MapDayRoute>,
    private val highlightedDayNumber: Int?,
    private val onSpotClick: (Spot) -> Unit
) : Overlay() {

    private data class HitTarget(val spot: Spot, val x: Float, val y: Float, val radiusPx: Float)
    private val hitTargets = mutableListOf<HitTarget>()

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        hitTargets.clear()
        val proj = mapView.projection

        if (dayRoutes.isNotEmpty()) {
            // Draw Day routes, numbered circles, and "Day N · X.X km" floating badges
            dayRoutes.forEach { route ->
                if (route.orderedSpots.isEmpty()) return@forEach
                val isDimmed = highlightedDayNumber != null && highlightedDayNumber != route.dayNumber
                val alphaFactor = if (isDimmed) 85 else 255
                val baseColor = route.color.toArgb()
                val routeColor = android.graphics.Color.argb(
                    alphaFactor,
                    android.graphics.Color.red(baseColor),
                    android.graphics.Color.green(baseColor),
                    android.graphics.Color.blue(baseColor)
                )

                val screenPts = route.orderedSpots.map { sp ->
                    val pt = Point()
                    proj.toPixels(GeoPoint(sp.lat, sp.lng), pt)
                    pt
                }

                if (screenPts.size >= 2) {
                    val path = Path()
                    path.moveTo(screenPts[0].x.toFloat(), screenPts[0].y.toFloat())
                    for (i in 1 until screenPts.size) {
                        path.lineTo(screenPts[i].x.toFloat(), screenPts[i].y.toFloat())
                    }
                    // White casing under colored route line
                    linePaint.color = android.graphics.Color.argb(alphaFactor, 255, 255, 255)
                    linePaint.strokeWidth = 7.5f * density
                    canvas.drawPath(path, linePaint)

                    linePaint.color = routeColor
                    linePaint.strokeWidth = 4.5f * density
                    canvas.drawPath(path, linePaint)

                    // Draw "Day N · X.X km" pill near midpoint
                    if (!isDimmed) {
                        var totalMeters = 0
                        for (i in 0 until route.orderedSpots.lastIndex) {
                            val a = route.orderedSpots[i]
                            val b = route.orderedSpots[i + 1]
                            totalMeters += SmartLocationParser.haversineMeters(a.lat, a.lng, b.lat, b.lng)
                        }
                        val kmText = String.format(java.util.Locale.US, "Day %d • %.1f km", route.dayNumber, totalMeters / 1000.0)
                        val midIdx = screenPts.size / 2
                        val mx = (screenPts[midIdx - 1].x + screenPts[midIdx].x) / 2f
                        val my = (screenPts[midIdx - 1].y + screenPts[midIdx].y) / 2f - 14f * density

                        textPaint.textSize = 11.5f * density
                        textPaint.color = android.graphics.Color.WHITE
                        val tw = textPaint.measureText(kmText)
                        val padH = 9f * density
                        val padV = 5.5f * density
                        val rect = RectF(mx - tw / 2 - padH, my - 12f * density - padV, mx + tw / 2 + padH, my + padV)
                        fillPaint.color = routeColor
                        canvas.drawRoundRect(rect, 14f * density, 14f * density, fillPaint)
                        strokePaint.color = android.graphics.Color.WHITE
                        strokePaint.strokeWidth = 1.5f * density
                        canvas.drawRoundRect(rect, 14f * density, 14f * density, strokePaint)
                        canvas.drawText(kmText, mx - tw / 2f, my - 2f * density, textPaint)
                    }
                }

                // Draw numbered pins
                screenPts.forEachIndexed { idx, pt ->
                    val spot = route.orderedSpots[idx]
                    val r = 13f * density
                    fillPaint.color = android.graphics.Color.WHITE
                    canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r + 2.5f * density, fillPaint)
                    fillPaint.color = routeColor
                    canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r, fillPaint)

                    val numStr = "${idx + 1}"
                    textPaint.color = android.graphics.Color.WHITE
                    textPaint.textSize = 11.5f * density
                    val nw = textPaint.measureText(numStr)
                    canvas.drawText(numStr, pt.x - nw / 2f, pt.y + 4f * density, textPaint)

                    hitTargets.add(HitTarget(spot, pt.x.toFloat(), pt.y.toFloat(), r + 8f * density))
                }
            }
        } else {
            // Spots Map Mode: Floating white spot cards (matching ImportMapsList.mp4 00:22)
            spots.take(40).forEach { spot ->
                val pt = Point()
                proj.toPixels(GeoPoint(spot.lat, spot.lng), pt)
                val x = pt.x.toFloat()
                val y = pt.y.toFloat()

                val label = if (spot.name.length > 16) spot.name.take(15) + "…" else spot.name
                val sub = "★ ${spot.rating}"
                textPaint.textSize = 12f * density
                val w1 = textPaint.measureText(label)
                textPaint.textSize = 10.5f * density
                val w2 = textPaint.measureText(sub)
                val cardW = maxOf(w1, w2) + 34f * density
                val cardH = 38f * density

                val left = x - cardW / 2f
                val top = y - cardH - 8f * density
                val rect = RectF(left, top, left + cardW, top + cardH)

                // Soft shadow
                fillPaint.color = android.graphics.Color.argb(38, 0, 0, 0)
                canvas.drawRoundRect(
                    RectF(rect.left, rect.top + 3f * density, rect.right, rect.bottom + 3f * density),
                    12f * density, 12f * density, fillPaint
                )

                // White card body
                fillPaint.color = android.graphics.Color.WHITE
                canvas.drawRoundRect(rect, 12f * density, 12f * density, fillPaint)
                strokePaint.color = android.graphics.Color.argb(30, 0, 0, 0)
                strokePaint.strokeWidth = 1f * density
                canvas.drawRoundRect(rect, 12f * density, 12f * density, strokePaint)

                // Category accent circle on left
                val catColor = spot.category.accentColor().toArgb()
                fillPaint.color = catColor
                canvas.drawCircle(left + 13f * density, top + cardH / 2f, 6.5f * density, fillPaint)

                // Spot title + Star rating
                textPaint.color = android.graphics.Color.rgb(28, 28, 30)
                textPaint.textSize = 11.5f * density
                canvas.drawText(label, left + 25f * density, top + 16f * density, textPaint)

                textPaint.color = android.graphics.Color.rgb(245, 158, 11)
                textPaint.textSize = 10f * density
                canvas.drawText(sub, left + 25f * density, top + 30f * density, textPaint)

                // Pin dot at exact coordinate
                fillPaint.color = android.graphics.Color.WHITE
                canvas.drawCircle(x, y, 6f * density, fillPaint)
                fillPaint.color = catColor
                canvas.drawCircle(x, y, 4f * density, fillPaint)

                hitTargets.add(HitTarget(spot, rect.centerX(), rect.centerY(), cardW / 2f))
            }
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val hit = hitTargets.minByOrNull { hypot(e.x - it.x, e.y - it.y) }
        if (hit != null && hypot(e.x - hit.x, e.y - hit.y) <= hit.radiusPx) {
            onSpotClick(hit.spot)
            return true
        }
        return false
    }
}

fun buildMapDayRoutes(days: List<TripDay>, spotMap: Map<String, Spot>): List<MapDayRoute> {
    return days.mapIndexed { idx, day ->
        MapDayRoute(
            dayNumber = day.dayNumber,
            color = RhymeColors.DayColors[idx % RhymeColors.DayColors.size],
            orderedSpots = day.stops.mapNotNull { spotMap[it.spotId] }
        )
    }
}
