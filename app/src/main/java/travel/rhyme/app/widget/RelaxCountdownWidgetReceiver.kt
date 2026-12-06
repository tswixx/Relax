package travel.rhyme.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import travel.rhyme.app.MainActivity
import travel.rhyme.app.R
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
    val startDateIso: String,
    val endDateIso: String,
    val isFlexibleDates: Boolean,
    val daysCount: Int,
    val dateRangeText: String
)

class RelaxCountdownWidgetReceiver : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEXT_TRIP) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val nextIdx = prefs.getInt("selectedIndex", 0) + 1
            prefs.edit().putInt("selectedIndex", nextIdx).apply()
            refreshAllWidgets(context)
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
        private val widgetJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun syncTripsToWidget(
            context: Context,
            trips: List<Trip>,
            themePreset: RelaxThemePreset? = null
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
            if (prioritized.isEmpty()) {
                editor.putBoolean("hasTrip", false)
                    .remove("tripsJson")
                    .putInt("selectedIndex", 0)
            } else {
                editor.putBoolean("hasTrip", true)
                    .putString("tripsJson", widgetJson.encodeToString(prioritized))
            }
            editor.apply()
            refreshAllWidgets(context)
        }

        private fun refreshAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, RelaxCountdownWidgetReceiver::class.java))
            for (id in ids) {
                renderWidget(context, mgr, id)
            }
        }

        private fun renderWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val presetName = prefs.getString("themePreset", RelaxThemePreset.RELAX_SKY.name).orEmpty()
            val preset = runCatching { RelaxThemePreset.valueOf(presetName) }.getOrDefault(RelaxThemePreset.RELAX_SKY)

            val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val isDarkCard = preset.isDark || systemDark
            val accentColor = preset.previewPrimaryHex.toInt()

            val entries = prefs.getString("tripsJson", null)?.let { raw ->
                runCatching { widgetJson.decodeFromString<List<WidgetTripEntry>>(raw) }.getOrNull()
            }.orEmpty()

            val chosen = if (entries.isNotEmpty()) {
                val idx = (prefs.getInt("selectedIndex", 0).coerceAtLeast(0)) % entries.size
                entries[idx]
            } else null

            val title: String
            val dates: String
            val departVal: String
            val departLbl: String
            val homeVal: String
            val homeLbl: String

            if (chosen == null) {
                title = "Tap to plan your next trip"
                dates = "Relax Planner"
                departVal = "--"
                departLbl = "UNTIL TRIP"
                homeVal = "--"
                homeLbl = "UNTIL HOME"
            } else {
                val snapshotTrip = Trip(
                    id = chosen.id,
                    title = chosen.title,
                    destination = chosen.destination,
                    country = "",
                    countryCode = "",
                    startDateIso = chosen.startDateIso,
                    endDateIso = chosen.endDateIso,
                    isFlexibleDates = chosen.isFlexibleDates,
                    dateRangeText = chosen.dateRangeText,
                    days = (1..chosen.daysCount.coerceAtLeast(1)).map { TripDay(dayNumber = it, areaTitle = "") }
                )
                val cd = snapshotTrip.computeCountdown(LocalDate.now())
                title = if (chosen.destination.isNotBlank() && !chosen.title.contains(chosen.destination, true)) {
                    "${chosen.destination} · ${chosen.title}"
                } else chosen.title
                dates = "${cd.startFormatted} – ${cd.endFormatted}"
                departVal = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture}d"
                    TripPhase.ON_TRIP -> "Day ${cd.currentTripDay}"
                    TripPhase.COMPLETED -> "Done"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}d"
                }
                departLbl = when (cd.phase) {
                    TripPhase.UPCOMING -> "UNTIL TRIP"
                    TripPhase.ON_TRIP -> "OF ${cd.totalTripDays} DAYS"
                    TripPhase.COMPLETED -> "COMPLETED"
                    TripPhase.FLEXIBLE -> "PLANNED"
                }
                homeVal = when (cd.phase) {
                    TripPhase.UPCOMING, TripPhase.ON_TRIP -> "${cd.daysUntilGoingHome}d"
                    TripPhase.COMPLETED -> "0d"
                    TripPhase.FLEXIBLE -> "Flex"
                }
                homeLbl = when (cd.phase) {
                    TripPhase.UPCOMING, TripPhase.ON_TRIP -> "UNTIL GOING HOME"
                    TripPhase.COMPLETED -> "BACK HOME"
                    TripPhase.FLEXIBLE -> "FLEXIBLE DATES"
                }
            }

            val views = RemoteViews(context.packageName, R.layout.widget_trip_countdown)
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (isDarkCard) R.drawable.bg_widget_card else R.drawable.bg_widget_card_light
            )

            val primaryText = if (isDarkCard) 0xFFFFFFFF.toInt() else 0xFF1C1C1E.toInt()
            val secondaryText = if (isDarkCard) 0xFFB8C4D4.toInt() else 0xFF64748B.toInt()
            val labelText = if (isDarkCard) 0xFF94A3B8.toInt() else 0xFF6E6E73.toInt()
            val effectiveAccent = if (isDarkCard && preset == RelaxThemePreset.NORDIC_SLATE) {
                0xFF38BDF8.toInt()
            } else {
                accentColor
            }

            views.setTextColor(R.id.widget_brand, effectiveAccent)
            views.setTextColor(R.id.widget_next_trip_btn, effectiveAccent)
            views.setTextColor(R.id.widget_home_value, effectiveAccent)
            views.setTextColor(R.id.widget_trip_title, primaryText)
            views.setTextColor(R.id.widget_depart_value, primaryText)
            views.setTextColor(R.id.widget_dates, secondaryText)
            views.setTextColor(R.id.widget_depart_label, labelText)
            views.setTextColor(R.id.widget_home_label, labelText)

            views.setTextViewText(R.id.widget_trip_title, title)
            views.setTextViewText(R.id.widget_dates, dates)
            views.setTextViewText(R.id.widget_depart_value, departVal)
            views.setTextViewText(R.id.widget_depart_label, departLbl)
            views.setTextViewText(R.id.widget_home_value, homeVal)
            views.setTextViewText(R.id.widget_home_label, homeLbl)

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

            // Tap-to-open the EXACT displayed trip inside Relax!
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

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
