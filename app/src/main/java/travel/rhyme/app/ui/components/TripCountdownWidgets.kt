package travel.rhyme.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.theme.RhymeColors

/**
 * Customizable Trip Countdown & Going-Home Countdown Widget Card
 * Supports 3 sleek visual styles (Dual Horizon, Boarding Pass, Minimal Ring Dial).
 */
@Composable
fun TripCountdownWidgetCard(
    trip: Trip,
    style: CountdownWidgetStyle,
    onCycleStyle: () -> Unit,
    onOpenTrip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val countdown = trip.computeCountdown()
    val animatedProgress by animateFloatAsState(
        targetValue = countdown.progressFraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "countdownProgress"
    )

    AnimatedContent(
        targetState = style,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "widgetStyleSwitch",
        modifier = modifier
    ) { activeStyle ->
        when (activeStyle) {
            CountdownWidgetStyle.DUAL_HORIZON -> DualHorizonCountdown(
                trip = trip,
                cd = countdown,
                progress = animatedProgress,
                onCycleStyle = onCycleStyle,
                onOpenTrip = onOpenTrip
            )
            CountdownWidgetStyle.BOARDING_PASS -> BoardingPassCountdown(
                trip = trip,
                cd = countdown,
                onCycleStyle = onCycleStyle,
                onOpenTrip = onOpenTrip
            )
            CountdownWidgetStyle.MINIMAL_DIAL -> MinimalDialCountdown(
                trip = trip,
                cd = countdown,
                progress = animatedProgress,
                onCycleStyle = onCycleStyle,
                onOpenTrip = onOpenTrip
            )
        }
    }
}

@Composable
private fun DualHorizonCountdown(
    trip: Trip,
    cd: TripCountdownStatus,
    progress: Float,
    onCycleStyle: () -> Unit,
    onOpenTrip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x28000000))
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0F172A),
                        RhymeColors.RhymeBlueDark.copy(alpha = 0.92f)
                    )
                )
            )
            .bouncyClickable(onClick = onOpenTrip)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_calendar_clock),
                    contentDescription = null,
                    tint = Color(0xFF7DD3FC),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${trip.destination} · ${cd.startFormatted} – ${cd.endFormatted}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .bouncyClickable(haptic = true, onClick = onCycleStyle)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Widget: Horizon",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // Left: Countdown Until Trip (or Current Trip Day)
            Column {
                val leftNum = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture}"
                    TripPhase.ON_TRIP -> "Day ${cd.currentTripDay}"
                    TripPhase.COMPLETED -> "Done"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}"
                }
                val leftSub = when (cd.phase) {
                    TripPhase.UPCOMING -> if (cd.daysUntilDeparture == 1L) "DAY UNTIL TRIP" else "DAYS UNTIL TRIP"
                    TripPhase.ON_TRIP -> "OF ${cd.totalTripDays} IN ${trip.destination.uppercase()}"
                    TripPhase.COMPLETED -> "TRIP COMPLETED"
                    TripPhase.FLEXIBLE -> "PLANNED DAYS"
                }
                Text(
                    text = leftNum,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = leftSub,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // Divider
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(40.dp)
                    .background(Color.White.copy(alpha = 0.2f))
            )

            // Right: Countdown Until Going Home
            Column(horizontalAlignment = Alignment.End) {
                val rightNum = when (cd.phase) {
                    TripPhase.UPCOMING, TripPhase.ON_TRIP -> "${cd.daysUntilGoingHome}"
                    TripPhase.COMPLETED -> "0"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}"
                }
                val rightSub = when (cd.phase) {
                    TripPhase.UPCOMING, TripPhase.ON_TRIP -> if (cd.daysUntilGoingHome == 1L) "DAY UNTIL HOME" else "DAYS UNTIL HOME"
                    TripPhase.COMPLETED -> "BACK HOME"
                    TripPhase.FLEXIBLE -> "FLEXIBLE DATES"
                }
                Text(
                    text = rightNum,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF7DD3FC)
                )
                Text(
                    text = rightSub,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }

        // Progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0.08f, 1f))
                    .clip(CircleShape)
                    .background(Color(0xFF38BDF8))
            )
        }
    }
}

@Composable
private fun BoardingPassCountdown(
    trip: Trip,
    cd: TripCountdownStatus,
    onCycleStyle: () -> Unit,
    onOpenTrip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x16000000))
            .clip(RoundedCornerShape(26.dp))
            .background(RhymeColors.SurfaceWhite)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(26.dp))
            .bouncyClickable(onClick = onOpenTrip)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CountryIsoBadge(trip.countryCode)
                Text(
                    trip.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = RhymeColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(RhymeColors.SurfaceMuted)
                    .bouncyClickable(haptic = true, onClick = onCycleStyle)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Widget: Ticket", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkSecondary)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RhymeColors.SurfaceElevated)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("DEPARTURE", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary)
                Text(
                    text = if (cd.phase == TripPhase.UPCOMING) "In ${cd.daysUntilDeparture} days" else cd.startFormatted,
                    style = MaterialTheme.typography.titleMedium,
                    color = RhymeColors.InkPrimary
                )
                Text(cd.startFormatted, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }

            Icon(
                painter = painterResource(R.drawable.ic_flight_plane),
                contentDescription = null,
                tint = RhymeColors.RhymeBlue,
                modifier = Modifier.size(22.dp)
            )

            Column(horizontalAlignment = Alignment.End) {
                Text("GOING HOME", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary)
                Text(
                    text = when (cd.phase) {
                        TripPhase.FLEXIBLE -> "${cd.totalTripDays}d trip"
                        TripPhase.COMPLETED -> "Completed"
                        else -> "In ${cd.daysUntilGoingHome} days"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = RhymeColors.RhymeBlue
                )
                Text(cd.endFormatted, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
        }
    }
}

@Composable
private fun MinimalDialCountdown(
    trip: Trip,
    cd: TripCountdownStatus,
    progress: Float,
    onCycleStyle: () -> Unit,
    onOpenTrip: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x16000000))
            .clip(RoundedCornerShape(26.dp))
            .background(RhymeColors.SurfaceWhite)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(26.dp))
            .bouncyClickable(onClick = onOpenTrip)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val accent = RhymeColors.RhymeBlue
        val track = RhymeColors.SurfaceMuted
        Box(modifier = Modifier.size(74.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 7.dp.toPx()
                drawArc(track, 0f, 360f, false, style = Stroke(stroke))
                drawArc(accent, -90f, 360f * progress.coerceIn(0.08f, 1f), false, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(
                text = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture}d"
                    TripPhase.ON_TRIP -> "D${cd.currentTripDay}"
                    TripPhase.COMPLETED -> "Done"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays}d"
                },
                style = MaterialTheme.typography.titleLarge,
                color = RhymeColors.InkPrimary,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    trip.destination,
                    style = MaterialTheme.typography.titleMedium,
                    color = RhymeColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(RhymeColors.SurfaceMuted)
                        .bouncyClickable(haptic = true, onClick = onCycleStyle)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("Widget: Dial", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkSecondary)
                }
            }
            Text(
                text = when (cd.phase) {
                    TripPhase.UPCOMING -> "${cd.daysUntilDeparture} days until trip · ${cd.daysUntilGoingHome} days until home"
                    TripPhase.ON_TRIP -> "Day ${cd.currentTripDay} of ${cd.totalTripDays} · ${cd.daysUntilGoingHome} days until going home"
                    TripPhase.COMPLETED -> "${cd.totalTripDays}-day trip completed"
                    TripPhase.FLEXIBLE -> "${cd.totalTripDays} planned days · Flexible dates"
                },
                style = MaterialTheme.typography.bodySmall,
                color = RhymeColors.InkSecondary
            )
            Text(
                text = "${cd.startFormatted} – ${cd.endFormatted}",
                style = MaterialTheme.typography.labelSmall,
                color = RhymeColors.RhymeBlue
            )
        }
    }
}
