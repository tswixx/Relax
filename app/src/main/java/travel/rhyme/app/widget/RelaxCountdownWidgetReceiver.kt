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
                .filter { it.startDateIso.isNotBlank() && it.endDateIso.isNotBlank() }
                .sortedBy { it.startDateIso }
                .firstOrNull {
                    val status = it.computeCountdown(today)
                    status.phase == TripPhase.ON_TRIP || status.phase == TripPhase.UPCOMING
                } ?: trips.firstOrNull()

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (chosen == null) {
                prefs.edit().clear().apply()
            } else {
                val cd = chosen.computeCountdown(today)
                val departVal = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture}d"
                    TripPhase.ON_TRIP -> "Day ${cd.currentTripDay}"
                    TripPhase.COMPLETED -> "Done"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}d"
                }
                val departLbl = when (cd.phase) {
                    TripPhase.UPCOMING -> "UNTIL TRIP"
                    TripPhase.ON_TRIP -> "OF ${cd.totalTripDays} DAYS"
                    TripPhase.COMPLETED -> "COMPLETED"
                    TripPhase.FLEXIBLE -> "PLANNED"
                }
                val homeVal = when (cd.phase) {
                    TripPhase.UPCOMING, TripPhase.ON_TRIP -> "${cd.daysUntilGoingHome}d"
                    TripPhase.COMPLETED -> "0d"
                    TripPhase.FLEXIBLE -> "Flex"
                }
                prefs.edit()
                    .putString("title", "${chosen.destination} · ${chosen.title}")
                    .putString("dates", "${cd.startFormatted} – ${cd.endFormatted}")
                    .putString("departVal", departVal)
                    .putString("departLbl", departLbl)
                    .putString("homeVal", homeVal)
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
            val title = prefs.getString("title", "Tap to plan your next trip") ?: "Tap to plan your next trip"
            val dates = prefs.getString("dates", "Relax Planner") ?: "Relax Planner"
            val departVal = prefs.getString("departVal", "--") ?: "--"
            val departLbl = prefs.getString("departLbl", "UNTIL TRIP") ?: "UNTIL TRIP"
            val homeVal = prefs.getString("homeVal", "--") ?: "--"

            val views = RemoteViews(context.packageName, R.layout.widget_trip_countdown)
            views.setTextViewText(R.id.widget_trip_title, title)
            views.setTextViewText(R.id.widget_dates, dates)
            views.setTextViewText(R.id.widget_depart_value, departVal)
            views.setTextViewText(R.id.widget_depart_label, departLbl)
            views.setTextViewText(R.id.widget_home_value, homeVal)
            views.setTextViewText(R.id.widget_home_label, "UNTIL GOING HOME")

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
