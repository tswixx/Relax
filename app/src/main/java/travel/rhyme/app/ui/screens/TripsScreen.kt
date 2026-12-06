package travel.rhyme.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors
import java.time.LocalDate

@Composable
fun TripsScreen(
    trips: List<Trip>,
    flights: List<TrackedFlight>,
    visitedCountriesCount: Int,
    countdownWidgetStyle: CountdownWidgetStyle,
    onCycleWidgetStyle: () -> Unit,
    onOpenTrip: (String) -> Unit,
    onCreateTripClick: () -> Unit,
    onImportClick: () -> Unit,
    onJoinShareCode: (String) -> Unit,
    onShareTripCode: (Trip) -> String,
    onDuplicateTrip: (String) -> Unit,
    onDeleteTrip: (String) -> Unit,
    onLoadStarterPack: () -> Unit,
    onOpenPassportTab: () -> Unit,
    onShowToast: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var showJoinDialog by remember { mutableStateOf(false) }
    var shareCodeInput by remember { mutableStateOf("") }
    var actionSheetTrip by remember { mutableStateOf<Trip?>(null) }

    val featuredCountdownTrip = remember(trips) {
        val today = LocalDate.now()
        trips.filter { it.startDateIso.isNotBlank() && it.endDateIso.isNotBlank() }
            .sortedBy { it.startDateIso }
            .firstOrNull {
                val ph = it.computeCountdown(today).phase
                ph == TripPhase.ON_TRIP || ph == TripPhase.UPCOMING
            } ?: trips.firstOrNull()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RhymeColors.BackgroundLight)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header: Relax Wordmark + Join Share Code + Passport Countries Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RelaxWordmark(fontSize = 28.sp)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                            .bouncyClickable(haptic = true) { showJoinDialog = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_scan_qr), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(15.dp))
                        Text("Join Code", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(RhymeColors.RhymeBlueSoft)
                            .bouncyClickable(haptic = true, onClick = onOpenPassportTab)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_passport_globe), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(15.dp))
                        Text("$visitedCountriesCount Countries", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlueDark, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Custom Countdown Widget (Days Until Trip + Days Until Going Home)
        if (featuredCountdownTrip != null) {
            item {
                TripCountdownWidgetCard(
                    trip = featuredCountdownTrip,
                    style = countdownWidgetStyle,
                    onCycleStyle = onCycleWidgetStyle,
                    onOpenTrip = { onOpenTrip(featuredCountdownTrip.id) }
                )
            }
        }

        // Hero Create Trip + Import Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x2200A3FF))
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(RhymeColors.RhymeBlue, RhymeColors.RhymeBlueDark)
                            )
                        )
                        .bouncyClickable(haptic = true, onClick = onCreateTripClick)
                        .padding(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Plan a Trip", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("Any city or town on Earth", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.88f))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .shadow(6.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x14000000))
                        .clip(RoundedCornerShape(24.dp))
                        .background(RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                        .bouncyClickable(haptic = true, onClick = onImportClick)
                        .padding(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(RhymeColors.SurfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_location_scan), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Import Spots", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("Links, OCR Screenshots & Notes", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                }
            }
        }

        // Tracked Flight Pocket Banner
        if (flights.isNotEmpty()) {
            val topFlight = flights.first()
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF111827))
                        .bouncyClickable(onClick = onOpenPassportTab)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_flight_plane), contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${topFlight.fromIata} → ${topFlight.toIata}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(RhymeColors.SuccessGreen.copy(alpha = 0.22f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(topFlight.status.label, style = MaterialTheme.typography.labelSmall, color = RhymeColors.SuccessGreen)
                                }
                            }
                            Text(
                                text = "${topFlight.airlineName} ${topFlight.flightNumber} · ${topFlight.departureDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
                }
            }
        }

        // Section Title: Your Trips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Your Trips", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                if (trips.isNotEmpty()) {
                    Text("${trips.size} active", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                }
            }
        }

        if (trips.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(26.dp))
                        .padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(RhymeColors.RhymeBlueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tab_trip_selected),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = "Your workspace is clean & ready",
                        style = MaterialTheme.typography.titleLarge,
                        color = RhymeColors.InkPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Search any city or town on Earth to build your first itinerary, import a social video link, paste a friend's RLXT- share code, or add home screen countdown widgets.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RhymeColors.InkSecondary,
                        textAlign = TextAlign.Center
                    )
                    RhymePrimaryPillButton(
                        text = "Plan Your First Trip",
                        backgroundColor = RhymeColors.RhymeBlue,
                        onClick = onCreateTripClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = onLoadStarterPack) {
                        Text(
                            text = "Or load a sample Kyoto trip to try it out",
                            style = MaterialTheme.typography.labelMedium,
                            color = RhymeColors.InkSecondary
                        )
                    }
                }
            }
        } else {
            items(trips, key = { it.id }) { trip ->
                TripSummaryCard(
                    trip = trip,
                    onClick = { onOpenTrip(trip.id) },
                    onMoreClick = { actionSheetTrip = trip }
                )
            }
        }
    }

    // Functional Cross-Device Share Code Import Dialog
    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("Import Shared Trip or List Code", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste a Relax share code (RLXT-... for trips or RLXL-... for spot lists) or a relax://join link from any device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RhymeColors.InkSecondary
                    )
                    OutlinedTextField(
                        value = shareCodeInput,
                        onValueChange = { shareCodeInput = it },
                        placeholder = { Text("RLXT-... or RLXL-...") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clip.isNullOrBlank()) shareCodeInput = clip
                        }
                    ) {
                        Text("Paste from Clipboard", color = RhymeColors.RhymeBlue, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (shareCodeInput.isNotBlank()) {
                            onJoinShareCode(shareCodeInput)
                            shareCodeInput = ""
                            showJoinDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Import Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Trip Actions Scrolling Selection Sheet
    actionSheetTrip?.let { trip ->
        RelaxSelectionSheet(
            title = trip.title,
            options = listOf(
                SheetOptionItem("open", "Open Itinerary", "${trip.days.size} days · ${trip.totalSpotCount} spots", R.drawable.ic_tab_trip),
                SheetOptionItem("share", "Share Functional Trip Code", "Sends self-contained RLXT- code to any friend", R.drawable.ic_share),
                SheetOptionItem("duplicate", "Duplicate Trip", "Make an editable copy of this itinerary", R.drawable.ic_copy),
                SheetOptionItem("delete", "Delete Trip", "Remove this trip from your workspace", R.drawable.ic_trash_fill)
            ),
            selectedValue = null,
            onSelect = { action ->
                when (action) {
                    "open" -> onOpenTrip(trip.id)
                    "share" -> {
                        val fullCode = onShareTripCode(trip)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Join my \"${trip.title}\" (${trip.destination}) on Relax!\n\nPaste this code in Relax → Join Code:\n$fullCode"
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(send, "Share Trip Code"))
                        }.onFailure {
                            onShowToast("Could not open share sheet")
                        }
                    }
                    "duplicate" -> onDuplicateTrip(trip.id)
                    "delete" -> onDeleteTrip(trip.id)
                }
            },
            onDismiss = { actionSheetTrip = null }
        )
    }
}

@Composable
private fun TripSummaryCard(
    trip: Trip,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val cd = trip.computeCountdown()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x14000000))
            .clip(RoundedCornerShape(24.dp))
            .background(RhymeColors.SurfaceWhite)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
            .bouncyClickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
        ) {
            SpotImageThumbnail(
                imageUrl = trip.coverUrl,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xAA000000))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RhymeColors.SurfaceWhite.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CountryIsoBadge(trip.countryCode)
                Text(trip.destination, style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(RhymeColors.RhymeBlueSoft)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(painter = painterResource(R.drawable.ic_calendar), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(12.dp))
                    val badgeLabel = when (cd.phase) {
                        TripPhase.UPCOMING -> "In ${cd.daysUntilDeparture}d"
                        TripPhase.ON_TRIP -> "${cd.daysUntilGoingHome}d until home"
                        else -> trip.dateRangeText.ifBlank { "${trip.days.size} Days" }
                    }
                    Text(badgeLabel, style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0x88000000))
                        .bouncyClickable(onClick = onMoreClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "Options", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Text(trip.title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                Text(
                    text = "${trip.days.size} Days · ${trip.totalSpotCount} spots · ${trip.dateRangeText.ifBlank { "Flexible" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CollaboratorAvatarRow(collaborators = trip.collaborators)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Open itinerary", style = MaterialTheme.typography.labelLarge, color = RhymeColors.RhymeBlue)
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(16.dp))
            }
        }
    }
}
