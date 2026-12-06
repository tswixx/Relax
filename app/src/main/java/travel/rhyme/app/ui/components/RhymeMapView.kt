package travel.rhyme.app.ui.components

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.FrameLayout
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import travel.rhyme.app.R
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.model.MapTileStyle
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.TripDay
import travel.rhyme.app.model.UnitFormatters
import travel.rhyme.app.ui.theme.RhymeColors
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class MapDayRoute(
    val dayNumber: Int,
    val color: Color,
    val orderedSpots: List<Spot>
)

private object VectorMapStyles {
    // OpenFreeMap 60fps GPU vector styles (100% keyless, unlimited, high-DPI native vector rendering)
    private const val OPENFREEMAP_LIBERTY = "https://tiles.openfreemap.org/styles/liberty"
    private const val OPENFREEMAP_POSITRON = "https://tiles.openfreemap.org/styles/positron"
    private const val OPENFREEMAP_DARK = "https://tiles.openfreemap.org/styles/dark"

    // Keyless high-resolution global Topographic & Satellite imagery basemaps
    private const val ESRI_WORLD_TOPO =
        "https://services.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}"
    private const val ESRI_WORLD_IMAGERY =
        "https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"

    private fun rasterStyleJson(name: String, tileUrl: String, maxZoom: Int = 19): String = """
        {
          "version": 8,
          "name": "$name",
          "sources": {
            "basemap": {
              "type": "raster",
              "tiles": ["$tileUrl"],
              "tileSize": 256,
              "maxzoom": $maxZoom
            }
          },
          "layers": [
            {
              "id": "basemap-layer",
              "type": "raster",
              "source": "basemap",
              "minzoom": 0,
              "maxzoom": 22
            }
          ]
        }
    """.trimIndent()

    fun builderFor(style: MapTileStyle): Style.Builder = when (style) {
        MapTileStyle.VOYAGER_HD -> Style.Builder().fromUri(OPENFREEMAP_LIBERTY)
        MapTileStyle.POSITRON_LIGHT -> Style.Builder().fromUri(OPENFREEMAP_POSITRON)
        MapTileStyle.DARK_MATTER -> Style.Builder().fromUri(OPENFREEMAP_DARK)
        MapTileStyle.TERRAIN_TOPO -> Style.Builder().fromJson(
            rasterStyleJson("RelaxTopoHD", ESRI_WORLD_TOPO, 19)
        )
        MapTileStyle.SATELLITE_HD -> Style.Builder().fromJson(
            rasterStyleJson("RelaxSatelliteHD", ESRI_WORLD_IMAGERY, 19)
        )
    }
}

private fun safeLatLng(lat: Double, lng: Double): LatLng =
    LatLng(lat.coerceIn(-85.0, 85.0), lng.coerceIn(-180.0, 180.0))

@Composable
fun RhymeMapView(
    spots: List<Spot>,
    dayRoutes: List<MapDayRoute> = emptyList(),
    highlightedDayNumber: Int? = null,
    mapStyle: MapTileStyle = if (RhymeColors.isDark) MapTileStyle.DARK_MATTER else MapTileStyle.VOYAGER_HD,
    onMapStyleChange: ((MapTileStyle) -> Unit)? = null,
    onSpotClick: (Spot) -> Unit = {},
    onLongPressMapLocation: ((Double, Double) -> Unit)? = null,
    useMetricUnits: Boolean = true,
    modifier: Modifier = Modifier,
    showRecenterButton: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current.density

    remember {
        MapLibre.getInstance(context.applicationContext)
        true
    }

    val currentOnSpotClick by rememberUpdatedState(onSpotClick)
    val currentOnLongPress by rememberUpdatedState(onLongPressMapLocation)

    var mapLibreMapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var appliedStyle by remember { mutableStateOf<MapTileStyle?>(null) }
    var localStyle by remember(mapStyle) { mutableStateOf(mapStyle) }
    var showLayerSheet by remember { mutableStateOf(false) }

    val focusPoints = remember(spots, dayRoutes, highlightedDayNumber) {
        val routeSpots = if (highlightedDayNumber != null) {
            dayRoutes.find { it.dayNumber == highlightedDayNumber }?.orderedSpots.orEmpty()
        } else {
            dayRoutes.flatMap { it.orderedSpots }
        }
        val active = routeSpots.ifEmpty { spots }
        active.map { safeLatLng(it.lat, it.lng) }
    }

    val mapHolder = remember(context) {
        val options = MapLibreMapOptions.createFromAttributes(context, null).apply {
            textureMode(true)
            compassEnabled(true)
            logoEnabled(false)
            attributionEnabled(false)
            minZoomPreference(1.4)
            maxZoomPreference(20.0)
            camera(
                CameraPosition.Builder()
                    .target(LatLng(30.0, 14.0))
                    .zoom(1.9)
                    .build()
            )
        }
        val mv = MapView(context, options).apply {
            onCreate(null)
        }
        val overlay = RelaxVectorMapOverlayView(context, density)
        val container = FrameLayout(context).apply {
            addView(
                mv,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                overlay,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        Triple(container, mv, overlay)
    }

    val (containerView, mapView, overlayView) = mapHolder

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                mapView.onPause()
                mapView.onStop()
                mapView.onDestroy()
            }
        }
    }

    fun fitCamera(map: MapLibreMap, animate: Boolean = true) {
        mapView.post {
            runCatching {
                when {
                    focusPoints.isEmpty() -> {
                        val update = CameraUpdateFactory.newLatLngZoom(LatLng(30.0, 14.0), 1.9)
                        if (animate) map.easeCamera(update, 650) else map.moveCamera(update)
                    }
                    focusPoints.size == 1 -> {
                        val update = CameraUpdateFactory.newLatLngZoom(focusPoints.first(), 13.8)
                        if (animate) map.easeCamera(update, 650) else map.moveCamera(update)
                    }
                    else -> {
                        val minLat = focusPoints.minOf { it.latitude }
                        val maxLat = focusPoints.maxOf { it.latitude }
                        val minLon = focusPoints.minOf { it.longitude }
                        val maxLon = focusPoints.maxOf { it.longitude }
                        if (maxLat - minLat < 0.0005 && maxLon - minLon < 0.0005) {
                            val update = CameraUpdateFactory.newLatLngZoom(focusPoints.first(), 14.2)
                            if (animate) map.easeCamera(update, 650) else map.moveCamera(update)
                        } else {
                            val bounds = LatLngBounds.Builder()
                                .includes(focusPoints)
                                .build()
                            val minDim = minOf(mapView.width, mapView.height)
                            val maxSafePad = if (minDim > 0) (minDim * 0.22f).toInt().coerceAtLeast(16) else (48 * density).toInt()
                            val padPx = minOf((56 * density).toInt(), maxSafePad)
                            val update = CameraUpdateFactory.newLatLngBounds(bounds, padPx)
                            if (animate) map.easeCamera(update, 700) else map.moveCamera(update)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            mapLibreMapRef = map
            overlayView.attachMap(map)

            map.uiSettings.apply {
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = true
                isZoomGesturesEnabled = true
                isScrollGesturesEnabled = true
                isDoubleTapGesturesEnabled = true
            }

            map.addOnCameraMoveListener { overlayView.invalidate() }
            map.addOnCameraIdleListener { overlayView.invalidate() }

            map.addOnMapClickListener { latLng ->
                val pt = map.projection.toScreenLocation(latLng)
                val hitSpot = overlayView.findHitSpot(pt.x, pt.y)
                if (hitSpot != null) {
                    currentOnSpotClick(hitSpot)
                    true
                } else {
                    false
                }
            }

            map.addOnMapLongClickListener { latLng ->
                val cb = currentOnLongPress
                if (cb != null) {
                    cb(latLng.latitude, latLng.longitude)
                    true
                } else {
                    false
                }
            }

            val initialStyle = localStyle
            appliedStyle = initialStyle
            map.setStyle(VectorMapStyles.builderFor(initialStyle)) {
                overlayView.invalidate()
            }
            fitCamera(map, animate = false)
        }
    }

    LaunchedEffect(focusPoints, mapLibreMapRef) {
        val map = mapLibreMapRef ?: return@LaunchedEffect
        fitCamera(map, animate = true)
    }

    LaunchedEffect(localStyle, mapLibreMapRef) {
        val map = mapLibreMapRef ?: return@LaunchedEffect
        if (appliedStyle != localStyle) {
            appliedStyle = localStyle
            map.setStyle(VectorMapStyles.builderFor(localStyle)) {
                overlayView.invalidate()
            }
        }
    }

    val isDarkMap = localStyle == MapTileStyle.DARK_MATTER || localStyle == MapTileStyle.SATELLITE_HD

    Box(modifier = modifier) {
        AndroidView(
            factory = { containerView },
            update = {
                overlayView.updateOverlayData(
                    spots = spots,
                    dayRoutes = dayRoutes,
                    highlightedDayNumber = highlightedDayNumber,
                    darkCardStyle = isDarkMap,
                    useMetricUnits = useMetricUnits
                )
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
                        .bouncyClickable(haptic = true) { mapLibreMapRef?.let { fitCamera(it, animate = true) } },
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

private class RelaxVectorMapOverlayView(
    context: Context,
    private val density: Float
) : View(context) {

    private sealed interface HitRegion {
        val spot: Spot
        fun contains(px: Float, py: Float): Boolean
        fun distanceSq(px: Float, py: Float): Float

        data class CircleHit(
            override val spot: Spot,
            val cx: Float,
            val cy: Float,
            val radiusPx: Float
        ) : HitRegion {
            override fun contains(px: Float, py: Float): Boolean =
                hypot(px - cx, py - cy) <= radiusPx

            override fun distanceSq(px: Float, py: Float): Float =
                (px - cx) * (px - cx) + (py - cy) * (py - cy)
        }

        data class CardHit(
            override val spot: Spot,
            val bounds: RectF,
            val pinX: Float,
            val pinY: Float,
            val pinRadius: Float
        ) : HitRegion {
            override fun contains(px: Float, py: Float): Boolean =
                bounds.contains(px, py) || hypot(px - pinX, py - pinY) <= pinRadius

            override fun distanceSq(px: Float, py: Float): Float {
                val dx = px - bounds.centerX()
                val dy = py - bounds.centerY()
                return dx * dx + dy * dy
            }
        }
    }

    private var mapLibreMap: MapLibreMap? = null
    private var spots: List<Spot> = emptyList()
    private var dayRoutes: List<MapDayRoute> = emptyList()
    private var highlightedDayNumber: Int? = null
    private var darkCardStyle: Boolean = false
    private var useMetricUnits: Boolean = true

    private val hitRegions = mutableListOf<HitRegion>()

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

    init {
        isClickable = false
        isFocusable = false
        setWillNotDraw(false)
    }

    fun attachMap(map: MapLibreMap) {
        mapLibreMap = map
        invalidate()
    }

    fun updateOverlayData(
        spots: List<Spot>,
        dayRoutes: List<MapDayRoute>,
        highlightedDayNumber: Int?,
        darkCardStyle: Boolean,
        useMetricUnits: Boolean
    ) {
        this.spots = spots
        this.dayRoutes = dayRoutes
        this.highlightedDayNumber = highlightedDayNumber
        this.darkCardStyle = darkCardStyle
        this.useMetricUnits = useMetricUnits
        invalidate()
    }

    fun findHitSpot(px: Float, py: Float): Spot? {
        return hitRegions
            .filter { it.contains(px, py) }
            .minByOrNull { it.distanceSq(px, py) }
            ?.spot
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        hitRegions.clear()
        val map = mapLibreMap ?: return
        val proj = map.projection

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
                    proj.toScreenLocation(safeLatLng(sp.lat, sp.lng))
                }

                if (screenPts.size >= 2) {
                    val path = Path()
                    path.moveTo(screenPts[0].x, screenPts[0].y)
                    for (i in 1 until screenPts.size) {
                        path.lineTo(screenPts[i].x, screenPts[i].y)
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
                        val kmText = "Day ${route.dayNumber} · ${UnitFormatters.formatMeters(totalMeters, useMetricUnits)}"
                        val midIdx = screenPts.size / 2
                        val mx = (screenPts[midIdx - 1].x + screenPts[midIdx].x) / 2f
                        val my = (screenPts[midIdx - 1].y + screenPts[midIdx].y) / 2f - 14f * density

                        textPaint.textSize = 11.5f * density
                        textPaint.color = android.graphics.Color.WHITE
                        val tw = textPaint.measureText(kmText)
                        val padH = 9f * density
                        val padV = 5.5f * density
                        val rect = RectF(
                            mx - tw / 2 - padH,
                            my - 12f * density - padV,
                            mx + tw / 2 + padH,
                            my + padV
                        )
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
                    canvas.drawCircle(pt.x, pt.y, r + 2.5f * density, fillPaint)
                    fillPaint.color = routeColor
                    canvas.drawCircle(pt.x, pt.y, r, fillPaint)

                    val numStr = "${idx + 1}"
                    textPaint.color = android.graphics.Color.WHITE
                    textPaint.textSize = 11.5f * density
                    val nw = textPaint.measureText(numStr)
                    canvas.drawText(numStr, pt.x - nw / 2f, pt.y + 4f * density, textPaint)

                    hitRegions.add(HitRegion.CircleHit(spot, pt.x, pt.y, r + 10f * density))
                }
            }
        } else {
            spots.take(60).forEach { spot ->
                val pt = proj.toScreenLocation(safeLatLng(spot.lat, spot.lng))
                val x = pt.x
                val y = pt.y
                if (x < -300f || y < -300f || x > width + 300f || y > height + 300f) return@forEach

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
                    12f * density,
                    12f * density,
                    fillPaint
                )

                fillPaint.color = if (darkCardStyle) android.graphics.Color.rgb(24, 32, 46) else android.graphics.Color.WHITE
                canvas.drawRoundRect(rect, 12f * density, 12f * density, fillPaint)
                strokePaint.color = if (darkCardStyle) {
                    android.graphics.Color.argb(70, 255, 255, 255)
                } else {
                    android.graphics.Color.argb(30, 0, 0, 0)
                }
                strokePaint.strokeWidth = 1f * density
                canvas.drawRoundRect(rect, 12f * density, 12f * density, strokePaint)

                val catColor = spot.category.accentColor().toArgb()
                fillPaint.color = catColor
                canvas.drawCircle(left + 13f * density, top + cardH / 2f, 6.2f * density, fillPaint)

                textPaint.color = if (darkCardStyle) android.graphics.Color.WHITE else android.graphics.Color.rgb(28, 28, 30)
                textPaint.textSize = 11.5f * density
                canvas.drawText(label, left + 24f * density, top + 16f * density, textPaint)

                drawMiniStar(
                    canvas = canvas,
                    cx = left + 28f * density,
                    cy = top + 27f * density,
                    outerR = 4.2f * density,
                    color = android.graphics.Color.rgb(245, 165, 10)
                )

                textPaint.color = if (darkCardStyle) {
                    android.graphics.Color.rgb(160, 174, 192)
                } else {
                    android.graphics.Color.rgb(110, 110, 115)
                }
                textPaint.textSize = 9.8f * density
                canvas.drawText(sub, left + 35f * density, top + 30f * density, textPaint)

                fillPaint.color = android.graphics.Color.WHITE
                canvas.drawCircle(x, y, 6f * density, fillPaint)
                fillPaint.color = catColor
                canvas.drawCircle(x, y, 4f * density, fillPaint)

                val slop = 6f * density
                val hitRect = RectF(rect.left - slop, rect.top - slop, rect.right + slop, rect.bottom + slop)
                hitRegions.add(HitRegion.CardHit(spot, hitRect, x, y, 12f * density))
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
