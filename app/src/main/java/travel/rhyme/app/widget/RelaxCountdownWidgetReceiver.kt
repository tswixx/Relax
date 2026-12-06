package travel.rhyme.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import travel.rhyme.app.MainActivity
import travel.rhyme.app.R
import travel.rhyme.app.model.Trip
import travel.rhyme.app.model.TripDay
import travel.rhyme.app.model.TripPhase
import java.time.LocalDate

class RelaxCountdownWidgetReceiver : AppWidgetProvider() {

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

        fun syncTripsToWidget(context: Context, trips: List<Trip>) {
            val today = LocalDate.now()
            val chosen = trips
                .filter { it.startDateIso.isNotBlank() && it.endDateIso.isNotBlank() && !it.isFlexibleDates }
                .sortedBy { it.startDateIso }
                .firstOrNull {
                    val status = it.computeCountdown(today)
                    status.phase == TripPhase.ON_TRIP || status.phase == TripPhase.UPCOMING
                } ?: trips.firstOrNull()

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (chosen == null) {
                prefs.edit().clear().apply()
            } else {
                prefs.edit()
                    .putBoolean("hasTrip", true)
                    .putString("tripId", chosen.id)
                    .putString("title", chosen.title)
                    .putString("destination", chosen.destination)
                    .putString("startDateIso", chosen.startDateIso)
                    .putString("endDateIso", chosen.endDateIso)
                    .putBoolean("isFlexibleDates", chosen.isFlexibleDates)
                    .putInt("daysCount", chosen.days.size.coerceAtLeast(1))
                    .putString("dateRangeText", chosen.dateRangeText)
                    .apply()
            }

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
            val hasTrip = prefs.getBoolean("hasTrip", false)

            val title: String
            val dates: String
            val departVal: String
            val departLbl: String
            val homeVal: String
            val homeLbl: String

            if (!hasTrip) {
                title = "Tap to plan your next trip"
                dates = "Relax Planner"
                departVal = "--"
                departLbl = "UNTIL TRIP"
                homeVal = "--"
                homeLbl = "UNTIL HOME"
            } else {
                val tripTitle = prefs.getString("title", "Trip").orEmpty()
                val dest = prefs.getString("destination", "").orEmpty()
                val startIso = prefs.getString("startDateIso", "").orEmpty()
                val endIso = prefs.getString("endDateIso", "").orEmpty()
                val flex = prefs.getBoolean("isFlexibleDates", false)
                val daysCount = prefs.getInt("daysCount", 1).coerceAtLeast(1)
                val rangeTxt = prefs.getString("dateRangeText", "").orEmpty()

                val snapshotTrip = Trip(
                    id = prefs.getString("tripId", "w").orEmpty(),
                    title = tripTitle,
                    destination = dest,
                    country = "",
                    countryCode = "",
                    startDateIso = startIso,
                    endDateIso = endIso,
                    isFlexibleDates = flex,
                    dateRangeText = rangeTxt,
                    days = (1..daysCount).map { TripDay(dayNumber = it, areaTitle = "") }
                )
                val cd = snapshotTrip.computeCountdown(LocalDate.now())
                title = if (dest.isNotBlank() && !tripTitle.contains(dest, true)) "$dest · $tripTitle" else tripTitle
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
            views.setTextViewText(R.id.widget_trip_title, title)
            views.setTextViewText(R.id.widget_dates, dates)
            views.setTextViewText(R.id.widget_depart_value, departVal)
            views.setTextViewText(R.id.widget_depart_label, departLbl)
            views.setTextViewText(R.id.widget_home_value, homeVal)
            views.setTextViewText(R.id.widget_home_label, homeLbl)

            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
