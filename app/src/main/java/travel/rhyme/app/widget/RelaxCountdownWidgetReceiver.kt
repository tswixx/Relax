package travel.rhyme.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import travel.rhyme.app.MainActivity
import travel.rhyme.app.R
import travel.rhyme.app.model.CountdownWidgetStyle
import travel.rhyme.app.model.RelaxThemePreset
import travel.rhyme.app.model.Trip
import travel.rhyme.app.model.TripDay
import travel.rhyme.app.model.TripPhase
import java.time.LocalDate

@Serializable
private data class WidgetTripEntry(
    val id: String,
    val title: String,
    val destination: String,
    val countryCode: String = "",
    val startDateIso: String,
    val endDateIso: String,
    val isFlexibleDates: Boolean,
    val daysCount: Int,
    val dateRangeText: String
)

class RelaxCountdownWidgetReceiver : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        when (intent.action) {
            ACTION_NEXT_TRIP -> {
                val nextIdx = prefs.getInt("selectedIndex", 0) + 1
                prefs.edit().putInt("selectedIndex", nextIdx).commit()
                refreshAllWidgets(context)
            }
            ACTION_CYCLE_STYLE -> {
                val currentName = prefs.getString("widgetStyle", CountdownWidgetStyle.DUAL_HORIZON.name).orEmpty()
                val current = runCatching { CountdownWidgetStyle.valueOf(currentName) }
                    .getOrDefault(CountdownWidgetStyle.DUAL_HORIZON)
                val all = CountdownWidgetStyle.entries
                val next = all[(all.indexOf(current) + 1) % all.size]
                prefs.edit().putString("widgetStyle", next.name).commit()
                refreshAllWidgets(context)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            renderWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        private const val PREFS_NAME = "relax_widget_snapshot"
        const val ACTION_NEXT_TRIP = "travel.rhyme.app.widget.NEXT_TRIP"
        const val ACTION_CYCLE_STYLE = "travel.rhyme.app.widget.CYCLE_STYLE"
        private val widgetJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun getStoredWidgetStyle(context: Context): CountdownWidgetStyle? {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString("widgetStyle", null) ?: return null
            return runCatching { CountdownWidgetStyle.valueOf(raw) }.getOrNull()
        }

        fun requestPinHomeScreenWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val mgr = AppWidgetManager.getInstance(context)
            if (!mgr.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, RelaxCountdownWidgetReceiver::class.java)
            return mgr.requestPinAppWidget(provider, null, null)
        }

        fun syncTripsToWidget(
            context: Context,
            trips: List<Trip>,
            themePreset: RelaxThemePreset? = null,
            widgetStyle: CountdownWidgetStyle? = null
        ) {
            val today = LocalDate.now()
            val prioritized = trips
                .sortedWith(
                    compareBy<Trip> { trip ->
                        when (trip.computeCountdown(today).phase) {
                            TripPhase.ON_TRIP -> 0
                            TripPhase.UPCOMING -> 1
                            TripPhase.FLEXIBLE -> 2
                            TripPhase.COMPLETED -> 3
                        }
                    }.thenBy { it.startDateIso.ifBlank { "9999-99-99" } }
                )
                .map { t ->
                    WidgetTripEntry(
                        id = t.id,
                        title = t.title,
                        destination = t.destination,
                        countryCode = t.countryCode,
                        startDateIso = t.startDateIso,
                        endDateIso = t.endDateIso,
                        isFlexibleDates = t.isFlexibleDates,
                        daysCount = t.days.size.coerceAtLeast(1),
                        dateRangeText = t.dateRangeText
                    )
                }

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            if (themePreset != null) {
                editor.putString("themePreset", themePreset.name)
            }
            if (widgetStyle != null) {
                editor.putString("widgetStyle", widgetStyle.name)
            }
            if (prioritized.isEmpty()) {
                editor.putBoolean("hasTrip", false)
                    .remove("tripsJson")
                    .putInt("selectedIndex", 0)
            } else {
                editor.putBoolean("hasTrip", true)
                    .putString("tripsJson", widgetJson.encodeToString(prioritized))
            }
            // Commit synchronously so newly pinned or immediately added Home Screen widgets always read the latest style!
            editor.commit()
            refreshAllWidgets(context)
        }

        fun refreshAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, RelaxCountdownWidgetReceiver::class.java))
            for (id in ids) {
                renderWidget(context, mgr, id)
            }
            // Also refresh launcher widget-picker previews on Android 15+ where supported
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                runCatching {
                    val provider = ComponentName(context, RelaxCountdownWidgetReceiver::class.java)
                    val previewViews = buildStyledRemoteViews(context, 0, forPickerPreview = true)
                    mgr.setWidgetPreview(
                        provider,
                        android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                        previewViews
                    )
                }
            }
        }

        private fun renderWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = buildStyledRemoteViews(context, appWidgetId, forPickerPreview = false)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildStyledRemoteViews(
            context: Context,
            appWidgetId: Int,
            forPickerPreview: Boolean
        ): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val presetName = prefs.getString("themePreset", RelaxThemePreset.RELAX_SKY.name).orEmpty()
            val preset = runCatching { RelaxThemePreset.valueOf(presetName) }.getOrDefault(RelaxThemePreset.RELAX_SKY)

            val styleName = prefs.getString("widgetStyle", CountdownWidgetStyle.DUAL_HORIZON.name).orEmpty()
            val style = runCatching { CountdownWidgetStyle.valueOf(styleName) }
                .getOrDefault(CountdownWidgetStyle.DUAL_HORIZON)

            val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val isDarkCard = preset.isDark || systemDark
            val accentColor = preset.previewPrimaryHex.toInt()
            val effectiveAccent = if (isDarkCard && preset == RelaxThemePreset.NORDIC_SLATE) {
                0xFF38BDF8.toInt()
            } else {
                accentColor
            }

            val entries = prefs.getString("tripsJson", null)?.let { raw ->
                runCatching { widgetJson.decodeFromString<List<WidgetTripEntry>>(raw) }.getOrNull()
            }.orEmpty()

            val chosen = if (entries.isNotEmpty()) {
                val idx = (prefs.getInt("selectedIndex", 0).coerceAtLeast(0)) % entries.size
                entries[idx]
            } else null

            val snapshotTrip = chosen?.let {
                Trip(
                    id = it.id,
                    title = it.title,
                    destination = it.destination,
                    country = "",
                    countryCode = it.countryCode,
                    startDateIso = it.startDateIso,
                    endDateIso = it.endDateIso,
                    isFlexibleDates = it.isFlexibleDates,
                    dateRangeText = it.dateRangeText,
                    days = (1..it.daysCount.coerceAtLeast(1)).map { d -> TripDay(dayNumber = d, areaTitle = "") }
                )
            }
            val cd = snapshotTrip?.computeCountdown(LocalDate.now())

            val views = when (style) {
                CountdownWidgetStyle.DUAL_HORIZON -> buildHorizonViews(
                    context = context,
                    chosen = chosen,
                    cd = cd,
                    effectiveAccent = effectiveAccent
                )
                CountdownWidgetStyle.BOARDING_PASS -> buildBoardingPassViews(
                    context = context,
                    chosen = chosen,
                    cd = cd,
                    isDarkCard = isDarkCard,
                    effectiveAccent = effectiveAccent
                )
                CountdownWidgetStyle.MINIMAL_DIAL -> buildMinimalDialViews(
                    context = context,
                    chosen = chosen,
                    cd = cd,
                    isDarkCard = isDarkCard,
                    effectiveAccent = effectiveAccent
                )
            }

            if (!forPickerPreview) {
                val styleIntent = Intent(context, RelaxCountdownWidgetReceiver::class.java).apply {
                    action = ACTION_CYCLE_STYLE
                }
                val stylePending = PendingIntent.getBroadcast(
                    context,
                    appWidgetId + 9000,
                    styleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_style_btn, stylePending)

                if (entries.size > 1) {
                    views.setViewVisibility(R.id.widget_next_trip_btn, View.VISIBLE)
                    val cycleIntent = Intent(context, RelaxCountdownWidgetReceiver::class.java).apply {
                        action = ACTION_NEXT_TRIP
                    }
                    val cyclePending = PendingIntent.getBroadcast(
                        context,
                        appWidgetId + 5000,
                        cycleIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_next_trip_btn, cyclePending)
                } else {
                    views.setViewVisibility(R.id.widget_next_trip_btn, View.GONE)
                }

                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    if (chosen != null) {
                        action = Intent.ACTION_VIEW
                        data = Uri.parse("relax://trip?id=${Uri.encode(chosen.id)}")
                    }
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    appWidgetId,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }

            return views
        }

        private fun buildHorizonViews(
            context: Context,
            chosen: WidgetTripEntry?,
            cd: travel.rhyme.app.model.TripCountdownStatus?,
            effectiveAccent: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_trip_countdown)
            val brightAccent = if (effectiveAccent == 0xFF334155.toInt()) 0xFF7DD3FC.toInt() else effectiveAccent

            val title: String
            val dates: String
            val departVal: String
            val departLbl: String
            val homeVal: String
            val homeLbl: String
            val progress: Float

            if (chosen == null || cd == null) {
                title = "Tap to plan your next trip"
                dates = "Relax Planner"
                departVal = "--"
                departLbl = "DAYS UNTIL TRIP"
                homeVal = "--"
                homeLbl = "DAYS UNTIL HOME"
                progress = 0.25f
            } else {
                title = if (chosen.destination.isNotBlank() && !chosen.title.contains(chosen.destination, true)) {
                    "${chosen.destination} · ${chosen.title}"
                } else chosen.title
                dates = "${cd.startFormatted} – ${cd.endFormatted}"
                departVal = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture}"
                    TripPhase.ON_TRIP -> "Day ${cd.currentTripDay}"
                    TripPhase.COMPLETED -> "Done"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}"
                }
                departLbl = when (cd.phase) {
                    TripPhase.UPCOMING -> if (cd.daysUntilDeparture == 1L) "DAY UNTIL TRIP" else "DAYS UNTIL TRIP"
                    TripPhase.ON_TRIP -> "OF ${cd.totalTripDays} IN ${chosen.destination.uppercase()}"
                    TripPhase.COMPLETED -> "TRIP COMPLETED"
                    TripPhase.FLEXIBLE -> "PLANNED DAYS"
                }
                homeVal = when (cd.phase) {
                    TripPhase.UPCOMING, TripPhase.ON_TRIP -> "${cd.daysUntilGoingHome}"
                    TripPhase.COMPLETED -> "0"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}"
                }
                homeLbl = when (cd.phase) {
                    TripPhase.UPCOMING, TripPhase.ON_TRIP -> if (cd.daysUntilGoingHome == 1L) "DAY UNTIL HOME" else "DAYS UNTIL HOME"
                    TripPhase.COMPLETED -> "BACK HOME"
                    TripPhase.FLEXIBLE -> "FLEXIBLE DATES"
                }
                progress = cd.progressFraction
            }

            views.setTextColor(R.id.widget_brand, brightAccent)
            views.setTextColor(R.id.widget_next_trip_btn, brightAccent)
            views.setTextColor(R.id.widget_home_value, brightAccent)
            views.setTextViewText(R.id.widget_trip_title, title)
            views.setTextViewText(R.id.widget_dates, dates)
            views.setTextViewText(R.id.widget_depart_value, departVal)
            views.setTextViewText(R.id.widget_depart_label, departLbl)
            views.setTextViewText(R.id.widget_home_value, homeVal)
            views.setTextViewText(R.id.widget_home_label, homeLbl)
            views.setImageViewBitmap(R.id.widget_progress_bar, renderHorizontalBarBitmap(progress, brightAccent))
            return views
        }

        private fun buildBoardingPassViews(
            context: Context,
            chosen: WidgetTripEntry?,
            cd: travel.rhyme.app.model.TripCountdownStatus?,
            isDarkCard: Boolean,
            effectiveAccent: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_trip_boarding_pass)
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (isDarkCard) R.drawable.bg_widget_card else R.drawable.bg_widget_card_light
            )
            views.setInt(
                R.id.widget_ticket_stub,
                "setBackgroundResource",
                if (isDarkCard) R.drawable.bg_widget_ticket_inner_dark else R.drawable.bg_widget_ticket_inner_light
            )
            val innerBadgeRes = if (isDarkCard) R.drawable.bg_widget_ticket_inner_dark else R.drawable.bg_widget_ticket_inner_light
            views.setInt(R.id.widget_country_badge, "setBackgroundResource", innerBadgeRes)
            views.setInt(R.id.widget_style_btn, "setBackgroundResource", innerBadgeRes)

            val primaryText = if (isDarkCard) 0xFFFFFFFF.toInt() else 0xFF1C1C1E.toInt()
            val secondaryText = if (isDarkCard) 0xFFB8C4D4.toInt() else 0xFF64748B.toInt()
            val labelText = if (isDarkCard) 0xFF94A3B8.toInt() else 0xFF6E6E73.toInt()

            views.setTextColor(R.id.widget_country_badge, effectiveAccent)
            views.setTextColor(R.id.widget_trip_title, primaryText)
            views.setTextColor(R.id.widget_style_btn, secondaryText)
            views.setTextColor(R.id.widget_next_trip_btn, effectiveAccent)
            views.setTextColor(R.id.widget_depart_label, labelText)
            views.setTextColor(R.id.widget_depart_value, primaryText)
            views.setTextColor(R.id.widget_start_date, secondaryText)
            views.setTextColor(R.id.widget_home_label, labelText)
            views.setTextColor(R.id.widget_home_value, effectiveAccent)
            views.setTextColor(R.id.widget_end_date, secondaryText)
            views.setInt(R.id.widget_plane_icon, "setColorFilter", effectiveAccent)

            if (chosen == null || cd == null) {
                views.setTextViewText(R.id.widget_country_badge, "RLX")
                views.setTextViewText(R.id.widget_trip_title, "Tap to plan next trip")
                views.setTextViewText(R.id.widget_depart_value, "--")
                views.setTextViewText(R.id.widget_start_date, "Departure")
                views.setTextViewText(R.id.widget_home_value, "--")
                views.setTextViewText(R.id.widget_end_date, "Return")
            } else {
                views.setTextViewText(
                    R.id.widget_country_badge,
                    chosen.countryCode.uppercase().ifBlank { "RLX" }
                )
                views.setTextViewText(R.id.widget_trip_title, chosen.title)
                val depText = when (cd.phase) {
                    TripPhase.UPCOMING -> "In ${cd.daysUntilDeparture} days"
                    TripPhase.ON_TRIP -> "Day ${cd.currentTripDay}"
                    else -> cd.startFormatted
                }
                val homeText = when (cd.phase) {
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}d trip"
                    TripPhase.COMPLETED -> "Completed"
                    else -> "In ${cd.daysUntilGoingHome} days"
                }
                views.setTextViewText(R.id.widget_depart_value, depText)
                views.setTextViewText(R.id.widget_start_date, cd.startFormatted)
                views.setTextViewText(R.id.widget_home_value, homeText)
                views.setTextViewText(R.id.widget_end_date, cd.endFormatted)
            }
            return views
        }

        private fun buildMinimalDialViews(
            context: Context,
            chosen: WidgetTripEntry?,
            cd: travel.rhyme.app.model.TripCountdownStatus?,
            isDarkCard: Boolean,
            effectiveAccent: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_trip_minimal_dial)
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (isDarkCard) R.drawable.bg_widget_card else R.drawable.bg_widget_card_light
            )
            views.setInt(
                R.id.widget_style_btn,
                "setBackgroundResource",
                if (isDarkCard) R.drawable.bg_widget_ticket_inner_dark else R.drawable.bg_widget_ticket_inner_light
            )

            val primaryText = if (isDarkCard) 0xFFFFFFFF.toInt() else 0xFF1C1C1E.toInt()
            val secondaryText = if (isDarkCard) 0xFFB8C4D4.toInt() else 0xFF64748B.toInt()
            val trackColor = if (isDarkCard) 0xFF243046.toInt() else 0xFFE2E8F0.toInt()

            views.setTextColor(R.id.widget_depart_value, primaryText)
            views.setTextColor(R.id.widget_trip_title, primaryText)
            views.setTextColor(R.id.widget_style_btn, secondaryText)
            views.setTextColor(R.id.widget_next_trip_btn, effectiveAccent)
            views.setTextColor(R.id.widget_dial_subtitle, secondaryText)
            views.setTextColor(R.id.widget_dates, effectiveAccent)

            if (chosen == null || cd == null) {
                views.setTextViewText(R.id.widget_depart_value, "--")
                views.setTextViewText(R.id.widget_trip_title, "Plan your next trip")
                views.setTextViewText(R.id.widget_dial_subtitle, "Tap to build an itinerary in Relax")
                views.setTextViewText(R.id.widget_dates, "Relax Planner")
                views.setImageViewBitmap(
                    R.id.widget_ring_dial_img,
                    renderRingDialBitmap(0.22f, effectiveAccent, trackColor)
                )
            } else {
                val centerVal = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture}d"
                    TripPhase.ON_TRIP -> "D${cd.currentTripDay}"
                    TripPhase.COMPLETED -> "Done"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}d"
                }
                val sub = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture} days until trip · ${cd.daysUntilGoingHome} days until home"
                    TripPhase.ON_TRIP -> "Day ${cd.currentTripDay} of ${cd.totalTripDays} · ${cd.daysUntilGoingHome}d until home"
                    TripPhase.COMPLETED -> "${cd.totalTripDays}-day trip completed"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays} planned days · Flexible dates"
                }
                views.setTextViewText(R.id.widget_depart_value, centerVal)
                views.setTextViewText(R.id.widget_trip_title, chosen.destination.ifBlank { chosen.title })
                views.setTextViewText(R.id.widget_dial_subtitle, sub)
                views.setTextViewText(R.id.widget_dates, "${cd.startFormatted} – ${cd.endFormatted}")
                views.setImageViewBitmap(
                    R.id.widget_ring_dial_img,
                    renderRingDialBitmap(cd.progressFraction, effectiveAccent, trackColor)
                )
            }
            return views
        }

        private fun renderRingDialBitmap(progress: Float, accentColor: Int, trackColor: Int): Bitmap {
            val sizePx = 180
            val strokePx = 16f
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val pad = strokePx / 2f + 4f
            val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = trackColor
            }
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                color = accentColor
            }
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)
            canvas.drawArc(rect, -90f, 360f * progress.coerceIn(0.08f, 1f), false, arcPaint)
            return bmp
        }

        private fun renderHorizontalBarBitmap(progress: Float, accentColor: Int): Bitmap {
            val w = 480
            val h = 16
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val r = h / 2f
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = 0x33FFFFFF
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = accentColor
            }
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, trackPaint)
            val fillW = (w * progress.coerceIn(0.08f, 1f)).coerceAtLeast(h.toFloat())
            canvas.drawRoundRect(RectF(0f, 0f, fillW, h.toFloat()), r, r, fillPaint)
            return bmp
        }
    }
}
