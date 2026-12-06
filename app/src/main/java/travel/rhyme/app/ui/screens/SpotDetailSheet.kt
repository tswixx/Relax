package travel.rhyme.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.model.Spot
import travel.rhyme.app.model.SpotCategory
import travel.rhyme.app.model.SpotList
import travel.rhyme.app.model.Trip
import travel.rhyme.app.ui.components.*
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
    onSaveDetails: (name: String, category: SpotCategory, durationMins: Int, note: String) -> Unit,
    onDeleteSpot: () -> Unit
) {
    val context = LocalContext.current
    var editableName by remember(spot.id) { mutableStateOf(spot.name) }
    var selectedCategory by remember(spot.id) { mutableStateOf(spot.category) }
    var durationMins by remember(spot.id) { mutableIntStateOf(spot.defaultDurationMinutes) }
    var noteText by remember(spot.id) { mutableStateOf(spot.personalNote) }

    var showCategorySheet by remember { mutableStateOf(false) }
    var showDurationWheel by remember { mutableStateOf(false) }
    var showListSheet by remember { mutableStateOf(false) }
    var showTripSheet by remember { mutableStateOf(false) }

    val durationOptions = remember { listOf(15, 30, 45, 60, 75, 90, 120, 150, 180, 240, 300) }
    val hasEdits = editableName != spot.name ||
        selectedCategory != spot.category ||
        durationMins != spot.defaultDurationMinutes ||
        noteText != spot.personalNote

    ModalBottomSheet(
        onDismissRequest = {
            if (hasEdits) {
                onSaveDetails(editableName, selectedCategory, durationMins, noteText)
            }
            onDismiss()
        },
        containerColor = RhymeColors.SurfaceWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Hero Image
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(205.dp)
            ) {
                SpotImageThumbnail(
                    imageUrl = spot.imageUrl,
                    category = selectedCategory,
                    cornerRadius = 22.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(RhymeColors.SurfaceWhite.copy(alpha = 0.92f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CountryIsoBadge(spot.countryCode)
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
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_star_filled),
                        contentDescription = null,
                        tint = Color(0xFFFFB800),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${String.format(java.util.Locale.US, "%.1f", spot.rating)} · ${spot.reviewCountText}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tappable Category Pill + Duration Wheel Trigger + Source Link
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.bouncyClickable(haptic = true) { showCategorySheet = true }) {
                        CategoryBadgePill(category = selectedCategory)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(RhymeColors.SurfaceMuted)
                            .bouncyClickable(haptic = true) { showDurationWheel = !showDurationWheel }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_clock),
                            contentDescription = null,
                            tint = RhymeColors.RhymeBlue,
                            modifier = Modifier.size(12.dp)
                        )
                        val hrs = durationMins / 60
                        val mins = durationMins % 60
                        val durLabel = if (hrs > 0 && mins > 0) "${hrs}h ${mins}m" else if (hrs > 0) "${hrs}h" else "${mins}m"
                        Text(durLabel, style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkPrimary)
                    }
                }

                if (spot.sourceUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(spot.sourceUrl))) }
                        }
                    ) {
                        Text("Open ${spot.sourceType.displayName} →", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue)
                    }
                } else {
                    Text(
                        text = spot.sourceType.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.InkSecondary
                    )
                }
            }

            if (showDurationWheel) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Scroll to adjust visit duration", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    RelaxWheelPicker(
                        items = durationOptions,
                        selectedIndex = durationOptions.indexOf(durationMins).let { if (it >= 0) it else 3 },
                        onSelectedIndexChange = { idx -> durationMins = durationOptions[idx] },
                        itemLabel = { m ->
                            val h = m / 60
                            val rem = m % 60
                            if (h > 0 && rem > 0) "${h}h ${rem}m" else if (h > 0) "${h} hr" else "${m} min"
                        },
                        visibleCount = 3,
                        modifier = Modifier.fillMaxWidth(0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Editable Place Name so user can customize any pinned or imported spot
            OutlinedTextField(
                value = editableName,
                onValueChange = { editableName = it },
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = RhymeColors.InkPrimary),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RhymeColors.RhymeBlue,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = spot.description,
                style = MaterialTheme.typography.bodyLarge,
                color = RhymeColors.InkSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Action Buttons Bar: Directions · Add to List · Add to Trip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val uri = Uri.parse("geo:${spot.lat},${spot.lng}?q=${Uri.encode("${editableName}, ${spot.city}")}")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Directions", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = { showListSheet = true },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(painter = painterResource(R.drawable.ic_tab_spot), contentDescription = null, tint = RhymeColors.InkPrimary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("To List", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = { showTripSheet = true },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(painter = painterResource(R.drawable.ic_tab_trip), contentDescription = null, tint = RhymeColors.InkPrimary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("To Trip", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Address & Coordinates Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(RhymeColors.SurfaceMuted.copy(alpha = 0.65f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painter = painterResource(R.drawable.ic_map_pin), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(17.dp))
                    Text(spot.address, style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painter = painterResource(R.drawable.ic_clock), contentDescription = null, tint = RhymeColors.SuccessGreen, modifier = Modifier.size(16.dp))
                    Text(
                        text = String.format(java.util.Locale.US, "%s · %.4f, %.4f", spot.hoursText, spot.lat, spot.lng),
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painter = painterResource(R.drawable.ic_feather_note), contentDescription = null, tint = RhymeColors.WarmNoteAccent, modifier = Modifier.size(16.dp))
                        Text("My Notes", style = MaterialTheme.typography.titleSmall, color = RhymeColors.WarmNoteAccent)
                    }
                    if (hasEdits) {
                        Button(
                            onClick = { onSaveDetails(editableName, selectedCategory, durationMins, noteText) },
                            colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("Save Changes", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("Add your personal note, reservation time, or tip...") },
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

            Spacer(modifier = Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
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

    if (showCategorySheet) {
        RelaxSelectionSheet(
            title = "Place Category",
            options = SpotCategory.entries.map { cat ->
                SheetOptionItem(cat, cat.label, "Filterable on your map & lists", cat.iconRes)
            },
            selectedValue = selectedCategory,
            onSelect = {
                selectedCategory = it
                onSaveDetails(editableName, it, durationMins, noteText)
            },
            onDismiss = { showCategorySheet = false }
        )
    }

    if (showListSheet) {
        RelaxSelectionSheet(
            title = if (lists.isEmpty()) "Create a list in Spots tab first" else "Save or Toggle List",
            options = lists.map { l ->
                val inList = l.id in spot.listIds
                SheetOptionItem(
                    l.id,
                    if (inList) "✓ ${l.name}" else l.name,
                    if (inList) "Tap to remove from this list" else l.subtitle,
                    R.drawable.ic_tab_spot
                )
            },
            selectedValue = spot.listIds.firstOrNull(),
            onSelect = { onAssignToList(it) },
            onDismiss = { showListSheet = false }
        )
    }

    if (showTripSheet) {
        RelaxSelectionSheet(
            title = if (trips.isEmpty()) "Create a trip first" else "Add to Trip",
            options = trips.flatMap { trip ->
                if (trip.days.isEmpty()) {
                    listOf(SheetOptionItem(trip.id to null, trip.title, "Add to Unplanned", R.drawable.ic_tab_trip))
                } else {
                    trip.days.map { d ->
                        SheetOptionItem(
                            trip.id to d.dayNumber,
                            "${trip.title} · Day ${d.dayNumber}",
                            d.areaTitle,
                            R.drawable.ic_calendar
                        )
                    }
                }
            },
            selectedValue = null,
            onSelect = { (tripId, dayNum) -> onAddToTrip(tripId, dayNum) },
            onDismiss = { showTripSheet = false }
        )
    }
}
