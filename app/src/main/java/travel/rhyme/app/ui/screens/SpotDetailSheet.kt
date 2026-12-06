package travel.rhyme.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.SpotList
import travel.rhyme.app.model.Trip
import travel.rhyme.app.ui.components.CategoryBadgePill
import travel.rhyme.app.ui.components.SpotImageThumbnail
import travel.rhyme.app.ui.theme.CaveatFamily
import travel.rhyme.app.ui.theme.RhymeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotDetailSheet(
    spot: Spot,
    lists: List<SpotList>,
    trips: List<Trip>,
    onDismiss: () -> Unit,
    onAssignToList: (String) -> Unit,
    onAddToTrip: (String, Int?) -> Unit,
    onSaveNote: (String) -> Unit,
    onDeleteSpot: () -> Unit
) {
    val context = LocalContext.current
    var noteText by remember(spot.id) { mutableStateOf(spot.personalNote) }
    var showListPicker by remember { mutableStateOf(false) }
    var showTripPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Hero Image
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                SpotImageThumbnail(
                    imageUrl = spot.imageUrl,
                    category = spot.category,
                    cornerRadius = 22.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.92f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(text = spot.flag, fontSize = 14.sp)
                    Text(
                        text = "${spot.city}, ${spot.country}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.InkPrimary
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xDD1C1C1E))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("★", color = Color(0xFFFFD60A), fontSize = 13.sp)
                    Text(
                        text = "${spot.rating} (${spot.reviewCountText})",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryBadgePill(category = spot.category)
                Text(
                    text = "Saved from ${spot.sourceType.displayName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = RhymeColors.InkSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = spot.name,
                style = MaterialTheme.typography.headlineMedium,
                color = RhymeColors.InkPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = spot.description,
                style = MaterialTheme.typography.bodyLarge,
                color = RhymeColors.InkSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Action Buttons Bar: Directions · Add to List · Add to Trip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val uri = Uri.parse("geo:${spot.lat},${spot.lng}?q=${Uri.encode("${spot.name}, ${spot.city}")}")
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Directions", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = { showListPicker = !showListPicker; showTripPicker = false },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add to List", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = { showTripPicker = !showTripPicker; showListPicker = false },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CardTravel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("To Trip", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (showListPicker) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceMuted)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Choose a list", style = MaterialTheme.typography.titleSmall)
                    lists.forEach { list ->
                        val inList = list.id in spot.listIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .clickable {
                                    onAssignToList(list.id)
                                    showListPicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(list.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (inList) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, tint = RhymeColors.InkTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (showTripPicker) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceMuted)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Add to Trip", style = MaterialTheme.typography.titleSmall)
                    trips.forEach { trip ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .clickable {
                                    onAddToTrip(trip.id, 1)
                                    showTripPicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${trip.flag} ${trip.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Day 1 +", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Address & Operating Hours Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(RhymeColors.SurfaceMuted.copy(alpha = 0.65f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Place, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                    Text(spot.address, style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = RhymeColors.SuccessGreen, modifier = Modifier.size(18.dp))
                    Text(spot.hoursText, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Warm Handwritten Personal Notes Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(RhymeColors.WarmNoteBg)
                    .border(1.dp, RhymeColors.WarmNoteBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "My Notes",
                        style = MaterialTheme.typography.titleSmall,
                        color = RhymeColors.WarmNoteAccent
                    )
                    if (noteText != spot.personalNote) {
                        TextButton(onClick = { onSaveNote(noteText) }) {
                            Text("Save notes", color = RhymeColors.WarmNoteAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("What do you want to note? (e.g. must-order dish, best photo angle)") },
                    textStyle = TextStyle(fontFamily = CaveatFamily, fontSize = 21.sp, color = RhymeColors.InkPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDeleteSpot,
                    colors = ButtonDefaults.textButtonColors(contentColor = RhymeColors.DangerRed)
                ) {
                    Icon(painter = painterResource(R.drawable.ic_trash_fill), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remove from saved spots")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
