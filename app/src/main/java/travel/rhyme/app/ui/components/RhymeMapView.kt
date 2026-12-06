package travel.rhyme.app.ui.components

import android.graphics.*
import android.view.GestureDetector
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import travel.rhyme.app.R
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.model.MapTileStyle
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.TripDay
import travel.rhyme.app.ui.theme.RhymeColors
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class MapDayRoute(
    val dayNumber: Int,
    val color: Color,
    val orderedSpots: List<Spot>
)

private object HdTileSources {
    val VOYAGER_RETINA = object : OnlineTileSourceBase(
        "CartoVoyagerRetina",
        0, 20, 512, "@2x.png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://c.basemaps.cartocdn.com/rastertiles/voyager/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                "${MapTileIndex.getZoom(pMapTileIndex)}/" +
                "${MapTileIndex.getX(pMapTileIndex)}/" +
                "${MapTileIndex.getY(pMapTileIndex)}$mImageFilenameEnding"
        }
    }

    val POSITRON_RETINA = object : OnlineTileSourceBase(
        "CartoPositronRetina",
        0, 20, 512, "@2x.png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/light_all/",
            "https://b.basemaps.cartocdn.com/light_all/",
            "https://c.basemaps.cartocdn.com/light_all/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                "${MapTileIndex.getZoom(pMapTileIndex)}/" +
                "${MapTileIndex.getX(pMapTileIndex)}/" +
                "${MapTileIndex.getY(pMapTileIndex)}$mImageFilenameEnding"
        }
    }

    val DARK_MATTER_RETINA = object : OnlineTileSourceBase(
        "CartoDarkMatterRetina",
        0, 20, 512, "@2x.png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/dark_all/",
            "https://b.basemaps.cartocdn.com/dark_all/",
            "https://c.basemaps.cartocdn.com/dark_all/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                "${MapTileIndex.getZoom(pMapTileIndex)}/" +
                "${MapTileIndex.getX(pMapTileIndex)}/" +
                "${MapTileIndex.getY(pMapTileIndex)}$mImageFilenameEnding"
        }
    }

    val TOPO_TERRAIN = object : OnlineTileSourceBase(
        "OpenTopoMap",
        0, 17, 256, ".png",
        arrayOf(
            "https://a.tile.opentopomap.org/",
            "https://b.tile.opentopomap.org/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                "${MapTileIndex.getZoom(pMapTileIndex)}/" +
                "${MapTileIndex.getX(pMapTileIndex)}/" +
                "${MapTileIndex.getY(pMapTileIndex)}$mImageFilenameEnding"
        }
    }

    fun forStyle(style: MapTileStyle): OnlineTileSourceBase = when (style) {
        MapTileStyle.VOYAGER_HD -> VOYAGER_RETINA
        MapTileStyle.POSITRON_LIGHT -> POSITRON_RETINA
        MapTileStyle.DARK_MATTER -> DARK_MATTER_RETINA
        MapTileStyle.TERRAIN_TOPO -> TOPO_TERRAIN
    }
}

@Composable
fun RhymeMapView(
    spots: List<Spot>,
    dayRoutes: List<MapDayRoute> = emptyList(),
    highlightedDayNumber: Int? = null,
    mapStyle: MapTileStyle = if (RhymeColors.isDark) MapTileStyle.DARK_MATTER else MapTileStyle.VOYAGER_HD,
    onMapStyleChange: ((MapTileStyle) -> Unit)? = null,
    onSpotClick: (Spot) -> Unit = {},
    onLongPressMapLocation: ((Double, Double) -> Unit)? = null,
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
    var localStyle by remember(mapStyle) { mutableStateOf(mapStyle) }
    var showLayerSheet by remember { mutableStateOf(false) }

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
            mv.controller.setZoom(3.0)
            mv.controller.setCenter(GeoPoint(32.0, 15.0))
            return
        }
        if (focusPoints.size == 1) {
            mv.controller.setZoom(14.8)
            mv.controller.animateTo(focusPoints.first())
            return
        }
        val minLat = focusPoints.minOf { it.latitude }
        val maxLat = focusPoints.maxOf { it.latitude }
        val minLon = focusPoints.minOf { it.longitude }
        val maxLon = focusPoints.maxOf { it.longitude }
        val latPad = ((maxLat - minLat) * 0.36).coerceAtLeast(0.012)
        val lonPad = ((maxLon - minLon) * 0.36).coerceAtLeast(0.012)
        val box = BoundingBox(
            (maxLat + latPad).coerceAtMost(84.0),
            (maxLon + lonPad).coerceAtMost(179.0),
            (minLat - latPad).coerceAtLeast(-84.0),
            (minLon - lonPad).coerceAtLeast(-179.0)
        )
        mv.post {
            runCatching { mv.zoomToBoundingBox(box, true, (42 * density).toInt()) }
        }
    }

    LaunchedEffect(focusPoints) {
        mapViewRef?.let { fitCamera(it) }
    }

    val isDarkMap = localStyle == MapTileStyle.DARK_MATTER

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(HdTileSources.forStyle(localStyle))
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = false // 512px @2x tiles are already Retina native!
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    minZoomLevel = 2.2
                    maxZoomLevel = 20.0
                    controller.setZoom(if (focusPoints.isEmpty()) 3.0 else 13.5)
                    controller.setCenter(focusPoints.firstOrNull() ?: GeoPoint(32.0, 15.0))
                    mapViewRef = this
                    fitCamera(this)
                }
            },
            update = { mv ->
                val desiredSource = HdTileSources.forStyle(localStyle)
                if (mv.tileProvider.tileSource.name() != desiredSource.name()) {
                    mv.setTileSource(desiredSource)
                }
                mv.overlays.clear()
                mv.overlays.add(
                    RelaxCanvasMapOverlay(
                        density = density,
                        spots = spots,
                        dayRoutes = dayRoutes,
                        highlightedDayNumber = highlightedDayNumber,
                        darkCardStyle = isDarkMap,
                        onSpotClick = onSpotClick,
                        onLongPressLocation = onLongPressMapLocation
                    )
                )
                mv.invalidate()
            },
            modifier = Modifier.fillMaxSize()
        )

        if (showRecenterButton) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 56.dp, end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, CircleShape)
                        .bouncyClickable(haptic = true) { showLayerSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_map_layers),
                        contentDescription = "Map Layers",
                        tint = RhymeColors.InkPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, CircleShape)
                        .bouncyClickable(haptic = true) { mapViewRef?.let { fitCamera(it) } },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "Center map",
                        tint = RhymeColors.InkPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (onLongPressMapLocation != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RhymeColors.SurfaceWhite.copy(alpha = 0.9f))
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_map_pin),
                    contentDescription = null,
                    tint = RhymeColors.RhymeBlue,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Long-press anywhere to pin a place",
                    style = MaterialTheme.typography.labelSmall,
                    color = RhymeColors.InkSecondary
                )
            }
        }
    }

    if (showLayerSheet) {
        RelaxSelectionSheet(
            title = "World Map Style",
            options = MapTileStyle.entries.map { style ->
                SheetOptionItem(
                    value = style,
                    title = style.label,
                    subtitle = style.subtitle,
                    iconRes = R.drawable.ic_map_layers
                )
            },
            selectedValue = localStyle,
            onSelect = { chosen ->
                localStyle = chosen
                onMapStyleChange?.invoke(chosen)
            },
            onDismiss = { showLayerSheet = false }
        )
    }
}

private class RelaxCanvasMapOverlay(
    private val density: Float,
    private val spots: List<Spot>,
    private val dayRoutes: List<MapDayRoute>,
    private val highlightedDayNumber: Int?,
    private val darkCardStyle: Boolean,
    private val onSpotClick: (Spot) -> Unit,
    private val onLongPressLocation: ((Double, Double) -> Unit)?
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
            dayRoutes.forEach { route ->
                if (route.orderedSpots.isEmpty()) return@forEach
                val isDimmed = highlightedDayNumber != null && highlightedDayNumber != route.dayNumber
                val alphaFactor = if (isDimmed) 80 else 255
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
                    linePaint.color = android.graphics.Color.argb(alphaFactor, 255, 255, 255)
                    linePaint.strokeWidth = 7.5f * density
                    canvas.drawPath(path, linePaint)

                    linePaint.color = routeColor
                    linePaint.strokeWidth = 4.5f * density
                    canvas.drawPath(path, linePaint)

                    if (!isDimmed) {
                        var totalMeters = 0
                        for (i in 0 until route.orderedSpots.lastIndex) {
                            val a = route.orderedSpots[i]
                            val b = route.orderedSpots[i + 1]
                            totalMeters += SmartLocationParser.haversineMeters(a.lat, a.lng, b.lat, b.lng)
                        }
                        val kmText = String.format(java.util.Locale.US, "Day %d · %.1f km", route.dayNumber, totalMeters / 1000.0)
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
            spots.take(60).forEach { spot ->
                val pt = Point()
                proj.toPixels(GeoPoint(spot.lat, spot.lng), pt)
                val x = pt.x.toFloat()
                val y = pt.y.toFloat()

                val label = if (spot.name.length > 17) spot.name.take(16) + "…" else spot.name
                val sub = String.format(java.util.Locale.US, "%.1f · %s", spot.rating, spot.city.take(11))
                textPaint.textSize = 11.5f * density
                val w1 = textPaint.measureText(label)
                textPaint.textSize = 9.8f * density
                val w2 = textPaint.measureText(sub) + 12f * density
                val cardW = maxOf(w1, w2) + 32f * density
                val cardH = 38f * density

                val left = x - cardW / 2f
                val top = y - cardH - 8f * density
                val rect = RectF(left, top, left + cardW, top + cardH)

                fillPaint.color = android.graphics.Color.argb(45, 0, 0, 0)
                canvas.drawRoundRect(
                    RectF(rect.left, rect.top + 3f * density, rect.right, rect.bottom + 3f * density),
                    12f * density, 12f * density, fillPaint
                )

                fillPaint.color = if (darkCardStyle) android.graphics.Color.rgb(24, 32, 46) else android.graphics.Color.WHITE
                canvas.drawRoundRect(rect, 12f * density, 12f * density, fillPaint)
                strokePaint.color = if (darkCardStyle) android.graphics.Color.argb(70, 255, 255, 255) else android.graphics.Color.argb(30, 0, 0, 0)
                strokePaint.strokeWidth = 1f * density
                canvas.drawRoundRect(rect, 12f * density, 12f * density, strokePaint)

                val catColor = spot.category.accentColor().toArgb()
                fillPaint.color = catColor
                canvas.drawCircle(left + 13f * density, top + cardH / 2f, 6.2f * density, fillPaint)

                textPaint.color = if (darkCardStyle) android.graphics.Color.WHITE else android.graphics.Color.rgb(28, 28, 30)
                textPaint.textSize = 11.5f * density
                canvas.drawText(label, left + 24f * density, top + 16f * density, textPaint)

                // Vector-drawn 5-point star icon (no emoji)
                drawMiniStar(canvas, left + 28f * density, top + 27f * density, 4.2f * density, android.graphics.Color.rgb(245, 165, 10))

                textPaint.color = if (darkCardStyle) android.graphics.Color.rgb(160, 174, 192) else android.graphics.Color.rgb(110, 110, 115)
                textPaint.textSize = 9.8f * density
                canvas.drawText(sub, left + 35f * density, top + 30f * density, textPaint)

                fillPaint.color = android.graphics.Color.WHITE
                canvas.drawCircle(x, y, 6f * density, fillPaint)
                fillPaint.color = catColor
                canvas.drawCircle(x, y, 4f * density, fillPaint)

                hitTargets.add(HitTarget(spot, rect.centerX(), rect.centerY(), cardW / 2f))
            }
        }
    }

    private fun drawMiniStar(canvas: Canvas, cx: Float, cy: Float, outerR: Float, color: Int) {
        val starPath = Path()
        val innerR = outerR * 0.45f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((i * 36.0) - 90.0)
            val px = cx + (r * cos(angle)).toFloat()
            val py = cy + (r * sin(angle)).toFloat()
            if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
        fillPaint.color = color
        canvas.drawPath(starPath, fillPaint)
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val hit = hitTargets.minByOrNull { hypot(e.x - it.x, e.y - it.y) }
        if (hit != null && hypot(e.x - hit.x, e.y - hit.y) <= hit.radiusPx) {
            onSpotClick(hit.spot)
            return true
        }
        return false
    }

    override fun onLongPress(e: MotionEvent, mapView: MapView): Boolean {
        val cb = onLongPressLocation ?: return false
        val gp = mapView.projection.fromPixels(e.x.toInt(), e.y.toInt())
        cb(gp.latitude, gp.longitude)
        return true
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
