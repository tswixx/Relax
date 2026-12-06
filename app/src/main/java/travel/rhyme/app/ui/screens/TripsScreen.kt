package travel.rhyme.app.ui.screens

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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.CollaboratorAvatarRow
import travel.rhyme.app.ui.components.SpotImageThumbnail
import travel.rhyme.app.ui.theme.RhymeColors

@Composable
fun TripsScreen(
    trips: List<Trip>,
    flights: List<TrackedFlight>,
    visitedCountriesCount: Int,
    onOpenTrip: (String) -> Unit,
    onCreateTripClick: () -> Unit,
    onImportClick: () -> Unit,
    onJoinTripCode: (String) -> Unit,
    onOpenPassportTab: () -> Unit
) {
    var showJoinDialog by remember { mutableStateOf(false) }
    var tripCodeInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RhymeColors.BackgroundLight)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header: rhyme wordmark + Join Code + Passport Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_rhyme_wordmark),
                    contentDescription = "rhyme",
                    tint = RhymeColors.InkPrimary,
                    modifier = Modifier.height(27.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                            .clickable { showJoinDialog = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(16.dp))
                        Text("Join Code", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(RhymeColors.RhymeBlueSoft)
                            .clickable(onClick = onOpenPassportTab)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_passport_globe), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(16.dp))
                        Text("$visitedCountriesCount Countries", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlueDark, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Hero Create Trip + Import Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Primary Create Trip Card
                Column(
                    modifier = Modifier
                        .weight(1.2f)
                        .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x2200A3FF))
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF00A3FF), Color(0xFF0077E6))
                            )
                        )
                        .clickable(onClick = onCreateTripClick)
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
                    Text(
                        text = "Plan a New Trip",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "AI day-by-day routes from your spots",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }

                // Import Spots / Notes / Screenshots Card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .shadow(6.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x14000000))
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                        .clickable(onClick = onImportClick)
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
                    Text(
                        text = "Import Spots",
                        style = MaterialTheme.typography.titleLarge,
                        color = RhymeColors.InkPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Links, Notes, Maps & Screenshots",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                }
            }
        }

        // Live Flight & Bookings Pocket Banner (from BeenKit)
        if (flights.isNotEmpty()) {
            val topFlight = flights.first()
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(RhymeColors.InkPrimary)
                        .clickable(onClick = onOpenPassportTab)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_flight_plane), contentDescription = null, tint = RhymeColors.RhymeSky, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "${topFlight.fromIata} → ${topFlight.toIata}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(RhymeColors.SuccessGreen.copy(alpha = 0.22f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = topFlight.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RhymeColors.SuccessGreen
                                    )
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

        // Section Title: My Trips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "My Trips",
                    style = MaterialTheme.typography.headlineSmall,
                    color = RhymeColors.InkPrimary
                )
                Text(
                    text = "${trips.size} planned",
                    style = MaterialTheme.typography.labelMedium,
                    color = RhymeColors.InkSecondary
                )
            }
        }

        items(trips, key = { it.id }) { trip ->
            TripSummaryCard(trip = trip, onClick = { onOpenTrip(trip.id) })
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = Color.White,
            title = { Text("Enter trip code", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste a friend's invite code (e.g. 23fs45 or bcn26) to collaborate on their trip.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RhymeColors.InkSecondary
                    )
                    OutlinedTextField(
                        value = tripCodeInput,
                        onValueChange = { tripCodeInput = it },
                        placeholder = { Text("e.g. 23fs45") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (tripCodeInput.isNotBlank()) {
                            onJoinTripCode(tripCodeInput)
                            tripCodeInput = ""
                            showJoinDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Join Trip")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TripSummaryCard(
    trip: Trip,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x14000000))
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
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
                            listOf(Color.Transparent, Color(0x99000000))
                        )
                    )
            )
            // Country badge top-left
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(trip.flag, fontSize = 14.sp)
                Text(trip.destination, style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
            }

            // Date pill top-right
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RhymeColors.RhymeBlueSoft)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(12.dp))
                Text(trip.dateRangeText, style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Text(
                    text = trip.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    text = "${trip.days.size} Days · ${trip.totalSpotCount} spots",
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
                Text(
                    text = "Open itinerary",
                    style = MaterialTheme.typography.labelLarge,
                    color = RhymeColors.RhymeBlue
                )
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(16.dp))
            }
        }
    }
}
