package travel.rhyme.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.data.SeedCatalog
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    trip: Trip,
    allSpots: List<Spot>,
    onBack: () -> Unit,
    onSpotClick: (Spot) -> Unit,
    onAddSpotToTrip: (String, Int?) -> Unit,
    onReorderStops: (Int, List<String>) -> Unit,
    onMoveStopsToDay: (Int, Int, Set<String>) -> Unit,
    onDeleteStopsFromDay: (Int, Set<String>) -> Unit,
    onUndoEdit: () -> Unit,
    onAddLodging: (TripLodging) -> Unit,
    onRunAiAssistant: (String) -> AssistantMessage,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val spotMap = remember(allSpots) { allSpots.associateBy { it.id } }

    // Tabs: -1 = Overview, 0 = Unplanned, 1..N = Day N
    var selectedTab by remember { mutableIntStateOf(-1) }
    var isReorderMode by remember { mutableStateOf(false) }
    val selectedReorderSpotIds = remember { mutableStateListOf<String>() }

    var showInviteSheet by remember { mutableStateOf(false) }
    var showAssistantSheet by remember { mutableStateOf(false) }
    var showAddSpotsSheet by remember { mutableStateOf(false) }
    var showAddHotelDialog by remember { mutableStateOf(false) }
    var showMoveDayPicker by remember { mutableStateOf(false) }

    val assistantMessages = remember(trip.id) {
        mutableStateListOf(
            AssistantMessage(
                id = "welcome",
                isUser = false,
                text = "Hi! How can I make ${trip.title} better for you? Try optimizing routes, adding a morning coffee stop, or balancing your days."
            )
        )
    }

    val dayRoutes = remember(trip.days, spotMap) {
        buildMapDayRoutes(trip.days, spotMap)
    }

    val mapSpots = remember(trip, spotMap) {
        (trip.days.flatMap { d -> d.stops.mapNotNull { spotMap[it.spotId] } } +
            trip.unplannedSpotIds.mapNotNull { spotMap[it] }).distinctBy { it.id }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Top Map (matching CreateTrip.mp4 frame 00:35)
        RhymeMapView(
            spots = mapSpots,
            dayRoutes = dayRoutes,
            highlightedDayNumber = if (selectedTab >= 1) selectedTab else null,
            onSpotClick = onSpotClick,
            showRecenterButton = false,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.39f)
        )

        // Top Floating Controls over Map
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isReorderMode) {
                    Row(
                        modifier = Modifier
                            .shadow(8.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White)
                            .clickable(onClick = onUndoEdit)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(16.dp))
                        Text("Undo", style = MaterialTheme.typography.labelMedium)
                    }

                    IconButton(
                        onClick = {
                            isReorderMode = false
                            selectedReorderSpotIds.clear()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(RhymeColors.RhymeBlue)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Done", tint = Color.White)
                    }
                } else {
                    IconButton(
                        onClick = { showInviteSheet = true },
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_share), contentDescription = "Share Trip", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            if (selectedTab < 1 && trip.days.isNotEmpty()) selectedTab = 1
                            isReorderMode = !isReorderMode
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White)
                    ) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = "Reorder", tint = RhymeColors.InkPrimary)
                    }
                }
            }
        }

        // Bottom Sheet Container
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .shadow(22.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color.White)
                .navigationBarsPadding()
        ) {
            // Grabber handle
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDADCE0))
                    .align(Alignment.CenterHorizontally)
            )

            // Trip Header (Cover + Title + Dates Pill + Collaborators)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpotImageThumbnail(
                    imageUrl = trip.coverUrl,
                    cornerRadius = 16.dp,
                    modifier = Modifier.size(64.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trip.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = RhymeColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${trip.days.size} Days · ${trip.totalSpotCount} spots",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(RhymeColors.RhymeBlueSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(11.dp))
                            Text(trip.dateRangeText, style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    CollaboratorAvatarRow(
                        collaborators = trip.collaborators,
                        onAddClick = { showInviteSheet = true }
                    )
                }
            }

            // Tab Strip: Overview | Unplanned | Day 1 | Day 2 ...
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    TripSubTabPill(
                        label = "Overview",
                        leadingEmoji = "🗺️",
                        selected = selectedTab == -1,
                        onClick = { selectedTab = -1; isReorderMode = false }
                    )
                }
                item {
                    TripSubTabPill(
                        label = if (trip.unplannedSpotIds.isNotEmpty()) "Unplanned (${trip.unplannedSpotIds.size})" else "Unplanned",
                        leadingEmoji = "🧭",
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0; isReorderMode = false }
                    )
                }
                items(trip.days) { day ->
                    TripSubTabPill(
                        label = "Day ${day.dayNumber}",
                        leadingEmoji = null,
                        selected = selectedTab == day.dayNumber,
                        onClick = { selectedTab = day.dayNumber }
                    )
                }
            }

            HorizontalDivider(color = RhymeColors.BorderSubtle.copy(alpha = 0.7f))

            // Tab Body
            Box(modifier = Modifier.weight(1f)) {
                when {
                    selectedTab == -1 -> TripOverviewTabContent(
                        trip = trip,
                        spotMap = spotMap,
                        onSelectDay = { selectedTab = it },
                        onAddHotelClick = { showAddHotelDialog = true },
                        onAddSpotsClick = { showAddSpotsSheet = true }
                    )
                    selectedTab == 0 -> TripUnplannedTabContent(
                        trip = trip,
                        spotMap = spotMap,
                        onSpotClick = onSpotClick,
                        onAssignToDay = { spotId, dayNum -> onAddSpotToTrip(spotId, dayNum) },
                        onAutoFitAll = {
                            onRunAiAssistant("Fit all unplanned places evenly across my days")
                            onShowToast("Placed all unplanned spots into your days!")
                        },
                        onAddMoreClick = { showAddSpotsSheet = true }
                    )
                    else -> {
                        val activeDay = trip.days.find { it.dayNumber == selectedTab } ?: trip.days.firstOrNull()
                        if (activeDay != null) {
                            TripDayTimelineContent(
                                trip = trip,
                                day = activeDay,
                                spotMap = spotMap,
                                isReorderMode = isReorderMode,
                                selectedReorderIds = selectedReorderSpotIds,
                                onToggleReorderBanner = {
                                    isReorderMode = !isReorderMode
                                    selectedReorderSpotIds.clear()
                                },
                                onToggleSelectReorder = { id ->
                                    if (id in selectedReorderSpotIds) selectedReorderSpotIds.remove(id)
                                    else selectedReorderSpotIds.add(id)
                                },
                                onMoveUpDown = { idx, delta ->
                                    val ids = activeDay.stops.map { it.spotId }.toMutableList()
                                    val target = idx + delta
                                    if (target in ids.indices) {
                                        val item = ids.removeAt(idx)
                                        ids.add(target, item)
                                        onReorderStops(activeDay.dayNumber, ids)
                                    }
                                },
                                onSpotClick = onSpotClick,
                                onAddMoreSpots = { showAddSpotsSheet = true }
                            )
                        }
                    }
                }

                // Floating Ask Rhyme Assistant Pill (bottom-right) or Reorder Action Bar
                if (isReorderMode && selectedTab >= 1) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.White)
                            .border(1.dp, RhymeColors.BorderSubtle)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (selectedReorderSpotIds.isNotEmpty()) showMoveDayPicker = true },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Move")
                        }
                        Button(
                            onClick = {
                                if (selectedReorderSpotIds.isNotEmpty()) {
                                    onDeleteStopsFromDay(selectedTab, selectedReorderSpotIds.toSet())
                                    selectedReorderSpotIds.clear()
                                }
                            },
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RhymeColors.CatAttractionsBg,
                                contentColor = RhymeColors.CatAttractions
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete (${selectedReorderSpotIds.size})")
                        }
                    }
                } else {
                    ExtendedFloatingActionButton(
                        onClick = { showAssistantSheet = true },
                        containerColor = RhymeColors.DarkPill,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(18.dp)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = RhymeColors.RhymeSky, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ask Rhyme", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    // Invite Friends Boarding-Pass Ticket Sheet (matching TripInvite.mp4 frame 00:02)
    if (showInviteSheet) {
        ModalBottomSheet(
            onDismissRequest = { showInviteSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Invite Friends", style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = { showInviteSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Boarding-pass Ticket Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(12.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x18000000))
                        .clip(RoundedCornerShape(24.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${trip.flag} ${trip.country}", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkSecondary)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(RhymeColors.RhymeBlueSoft)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("${trip.totalSpotCount} spots", style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("${trip.title} 🍕🍝", style = MaterialTheme.typography.headlineSmall)

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "TRIP TIMELINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = RhymeColors.InkTertiary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Start\n${trip.dateRangeText.substringBefore("-").trim()}", style = MaterialTheme.typography.titleSmall)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("${trip.days.size} Days", style = MaterialTheme.typography.labelLarge, color = RhymeColors.RhymeBlue)
                        }
                        Text("End\n${trip.dateRangeText.substringAfter("-", "Jun 3").trim()}", style = MaterialTheme.typography.titleSmall)
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = RhymeColors.BorderSubtle)
                    Spacer(modifier = Modifier.height(14.dp))

                    val shareLink = "rhyme.travel/invite/${trip.inviteCode}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Trip Invite", shareLink))
                                onShowToast("Copied invite link & code (${trip.inviteCode})")
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(shareLink, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                RhymePrimaryPillButton(
                    text = "Share Invite",
                    leadingIcon = { Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Join my \"${trip.title}\" on Rhyme! Code: ${trip.inviteCode} · https://rhyme.travel/invite/${trip.inviteCode}")
                        }
                        context.startActivity(Intent.createChooser(send, "Share Trip Invite"))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // AI Trip Assistant Sheet
    if (showAssistantSheet) {
        var inputPrompt by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showAssistantSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                        Text("Rhyme Trip Assistant", style = MaterialTheme.typography.headlineSmall)
                    }
                    IconButton(onClick = { showAssistantSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                // Quick AI Suggestion Chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    val suggestions = listOf(
                        "Optimize all routes",
                        "Add a cozy coffee spot to Day 1",
                        "Even out the days",
                        "Spread over one more day",
                        "Use public transit"
                    )
                    items(suggestions) { sug ->
                        SuggestionChip(
                            onClick = {
                                assistantMessages.add(AssistantMessage("u_${System.currentTimeMillis()}", true, sug))
                                val reply = onRunAiAssistant(sug)
                                assistantMessages.add(reply)
                            },
                            label = { Text(sug, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(assistantMessages) { msg ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
                        ) {
                            if (msg.actionBadge != null) {
                                Box(
                                    modifier = Modifier
                                        .padding(bottom = 4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RhymeColors.SuccessGreenBg)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text("✓ ${msg.actionBadge}", style = MaterialTheme.typography.labelSmall, color = RhymeColors.SuccessGreen)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (msg.isUser) RhymeColors.RhymeBlue else RhymeColors.SurfaceMuted)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (msg.isUser) Color.White else RhymeColors.InkPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputPrompt,
                        onValueChange = { inputPrompt = it },
                        placeholder = { Text("Ask about this trip…") },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (inputPrompt.isNotBlank()) {
                                val q = inputPrompt
                                inputPrompt = ""
                                assistantMessages.add(AssistantMessage("u_${System.currentTimeMillis()}", true, q))
                                assistantMessages.add(onRunAiAssistant(q))
                            }
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(RhymeColors.RhymeBlue)
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Send", tint = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // Add Spots to Trip Sheet
    if (showAddSpotsSheet) {
        val targetDay = if (selectedTab >= 1) selectedTab else 1
        ModalBottomSheet(
            onDismissRequest = { showAddSpotsSheet = false },
            containerColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Add Spots to Day $targetDay", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(allSpots) { sp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onAddSpotToTrip(sp.id, targetDay)
                                    showAddSpotsSheet = false
                                }
                                .padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SpotImageThumbnail(sp.imageUrl, sp.category, 12.dp, Modifier.size(50.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sp.name, style = MaterialTheme.typography.titleSmall)
                                Text("${sp.flag} ${sp.city} · ${sp.category.label}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            }
                            Icon(Icons.Rounded.AddCircle, contentDescription = "Add", tint = RhymeColors.RhymeBlue)
                        }
                    }
                }
            }
        }
    }

    // Add Hotel Dialog
    if (showAddHotelDialog) {
        val hotels = SeedCatalog.sampleHotelsByCity[trip.destination]
            ?: SeedCatalog.sampleHotelsByCity["Rome"].orEmpty()
        AlertDialog(
            onDismissRequest = { showAddHotelDialog = false },
            containerColor = Color.White,
            title = { Text("Add hotel or lodging") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hotels.forEach { hotel ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted)
                                .clickable {
                                    onAddLodging(hotel)
                                    showAddHotelDialog = false
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("🛏️", fontSize = 18.sp)
                            Column {
                                Text(hotel.name, style = MaterialTheme.typography.titleSmall)
                                Text("★ ${hotel.rating} · ${hotel.city}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddHotelDialog = false }) { Text("Close") }
            }
        )
    }

    // Move stops to another day dialog
    if (showMoveDayPicker) {
        AlertDialog(
            onDismissRequest = { showMoveDayPicker = false },
            containerColor = Color.White,
            title = { Text("Move to Day") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    trip.days.filter { it.dayNumber != selectedTab }.forEach { targetDay ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted)
                                .clickable {
                                    onMoveStopsToDay(selectedTab, targetDay.dayNumber, selectedReorderSpotIds.toSet())
                                    selectedReorderSpotIds.clear()
                                    showMoveDayPicker = false
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Day ${targetDay.dayNumber} · ${targetDay.areaTitle}", style = MaterialTheme.typography.titleSmall)
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveDayPicker = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TripSubTabPill(
    label: String,
    leadingEmoji: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (leadingEmoji != null) {
            Text(leadingEmoji, fontSize = 13.sp)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.White else RhymeColors.InkSecondary
        )
    }
}

@Composable
private fun TripOverviewTabContent(
    trip: Trip,
    spotMap: Map<String, Spot>,
    onSelectDay: (Int) -> Unit,
    onAddHotelClick: () -> Unit,
    onAddSpotsClick: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Add hotel or transport card (matching CreateTrip.mp4 frame 00:35)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                    .clickable(onClick = onAddHotelClick)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(RhymeColors.SurfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = RhymeColors.InkSecondary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (trip.lodgings.isNotEmpty()) trip.lodgings.first().name else "Add hotel or transport",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (trip.lodgings.isNotEmpty()) "🛏️ ${trip.lodgings.first().city} · Tap to update" else "Hotel, train, flight, ferry...",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                }
            }
        }

        // Day Summary Photo-Strip Cards (matching CreateTrip.mp4 frame 00:35)
        itemsIndexed(trip.days) { idx, day ->
            val dayColor = RhymeColors.DayColors[idx % RhymeColors.DayColors.size]
            val daySpots = day.stops.mapNotNull { spotMap[it.spotId] }
            val distKm = day.stops.sumOf { it.travelMetersToNext } / 1000.0

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                    .clickable { onSelectDay(day.dayNumber) }
                    .padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(dayColor)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text("Day ${day.dayNumber}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                        Text(day.areaTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    Icon(Icons.Rounded.Bed, contentDescription = null, tint = RhymeColors.InkTertiary, modifier = Modifier.size(18.dp))
                }

                // Photo Strip
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    daySpots.take(4).forEach { sp ->
                        SpotImageThumbnail(
                            imageUrl = sp.imageUrl,
                            category = sp.category,
                            cornerRadius = 12.dp,
                            modifier = Modifier.size(62.dp)
                        )
                    }
                    if (daySpots.size > 4) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+${daySpots.size - 4}", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
                        }
                    } else if (daySpots.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .height(62.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted)
                                .clickable(onClick = onAddSpotsClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+ Add spots to Day ${day.dayNumber}", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue)
                        }
                    }
                }

                Text(
                    text = String.format(java.util.Locale.US, "%.1fkm • %d spots", distKm, daySpots.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }
        }
    }
}

@Composable
private fun TripUnplannedTabContent(
    trip: Trip,
    spotMap: Map<String, Spot>,
    onSpotClick: (Spot) -> Unit,
    onAssignToDay: (String, Int) -> Unit,
    onAutoFitAll: () -> Unit,
    onAddMoreClick: () -> Unit
) {
    val unplannedSpots = trip.unplannedSpotIds.mapNotNull { spotMap[it] }

    LazyColumn(
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (unplannedSpots.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No unplanned spots yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Every spot in this trip is already scheduled into a day!", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(onClick = onAddMoreClick, shape = RoundedCornerShape(20.dp)) {
                        Text("+ Add more spots")
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(RhymeColors.RhymeBlueSoft)
                        .clickable(onClick = onAutoFitAll)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("✨ Fit unplanned places into days", style = MaterialTheme.typography.titleSmall, color = RhymeColors.RhymeBlueDark)
                        Text("AI places ${unplannedSpots.size} spot(s) into the closest walkable day", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = RhymeColors.RhymeBlue)
                }
            }

            items(unplannedSpots) { spot ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .clickable { onSpotClick(spot) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SpotImageThumbnail(spot.imageUrl, spot.category, 12.dp, Modifier.size(54.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(spot.name, style = MaterialTheme.typography.titleSmall)
                        CategoryBadgePill(spot.category)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        trip.days.take(3).forEach { d ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(RhymeColors.RhymeBlueSoft)
                                    .clickable { onAssignToDay(spot.id, d.dayNumber) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text("D${d.dayNumber}", style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TripDayTimelineContent(
    trip: Trip,
    day: TripDay,
    spotMap: Map<String, Spot>,
    isReorderMode: Boolean,
    selectedReorderIds: List<String>,
    onToggleReorderBanner: () -> Unit,
    onToggleSelectReorder: (String) -> Unit,
    onMoveUpDown: (Int, Int) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onAddMoreSpots: () -> Unit
) {
    val context = LocalContext.current
    val distKm = day.stops.sumOf { it.travelMetersToNext } / 1000.0

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Area Subtitle + Distance
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(day.areaTitle, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkSecondary)
                Text(
                    String.format(java.util.Locale.US, "%.1fkm • %d spots", distKm, day.stops.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }
        }

        // Reordering banner (matching TripInvite.mp4 frame 00:12)
        if (isReorderMode) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(RhymeColors.RhymeBlueSoft)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "⇅ Reordering • tap arrows or select items",
                        style = MaterialTheme.typography.labelLarge,
                        color = RhymeColors.RhymeBlueDark
                    )
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Exit reorder",
                        tint = RhymeColors.RhymeBlueDark,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onToggleReorderBanner)
                    )
                }
            }
        }

        // Lodging Row (matching CreateTrip.mp4 frame 00:36)
        if (trip.lodgings.isNotEmpty()) {
            val stay = trip.lodgings.first()
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Bed, contentDescription = null, tint = RhymeColors.CatLodgingPurple)
                        Text(stay.name, style = MaterialTheme.typography.titleSmall)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(RhymeColors.CatLodgingPurpleBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("🌙 ${stay.checkOutDay - stay.checkInDay} nights", style = MaterialTheme.typography.labelSmall, color = RhymeColors.CatLodgingPurple)
                    }
                }
            }
        }

        // Day starts row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Day starts", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(RhymeColors.WarmNoteBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "🌅 ${SmartLocationParser.formatMinutesFromMidnight(day.startHour * 60 + day.startMinute)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.WarmNoteAccent
                    )
                }
            }
        }

        // Timeline Stops (matching CreateTrip.mp4 frame 00:36-00:38)
        itemsIndexed(day.stops, key = { _, st -> st.spotId }) { index, stop ->
            val spot = spotMap[stop.spotId] ?: return@itemsIndexed
            val isSelectedReorder = spot.id in selectedReorderIds

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Left Time or Step Number
                    if (isReorderMode) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(RhymeColors.SurfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${index + 1}", style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Text(
                            text = stop.startTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = RhymeColors.RhymeBlue,
                            modifier = Modifier.width(64.dp)
                        )
                    }

                    // Spot Card
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .border(
                                width = if (isSelectedReorder) 2.dp else 1.dp,
                                color = if (isSelectedReorder) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                if (isReorderMode) onToggleSelectReorder(spot.id) else onSpotClick(spot)
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpotImageThumbnail(
                            imageUrl = spot.imageUrl,
                            category = spot.category,
                            cornerRadius = 12.dp,
                            modifier = Modifier.size(56.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spot.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(RhymeColors.RhymeBlueSoft)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    val hrs = stop.durationMinutes / 60
                                    val mins = stop.durationMinutes % 60
                                    val durLabel = if (hrs > 0 && mins > 0) "${hrs}h ${mins}m" else if (hrs > 0) "${hrs}h" else "${mins}m"
                                    Text("🕒 $durLabel", style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                                }
                                CategoryBadgePill(spot.category)
                            }
                        }

                        if (isReorderMode) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Move Up",
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clickable { onMoveUpDown(index, -1) }
                                )
                                Icon(
                                    imageVector = if (isSelectedReorder) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Select",
                                    tint = if (isSelectedReorder) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                    modifier = Modifier.size(20.dp)
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Move Down",
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clickable { onMoveUpDown(index, 1) }
                                )
                            }
                        } else {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
                        }
                    }
                }

                // Travel Leg Connector to Next Stop (matching CreateTrip.mp4 frame 00:36: "🚶 10m · 800m" + blue arrow circle)
                if (!isReorderMode && index < day.stops.lastIndex && stop.travelMetersToNext > 0) {
                    val nextSpot = spotMap[day.stops[index + 1].spotId]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 74.dp, top = 8.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceElevated)
                                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val iconRes = when (stop.transportToNext) {
                                TransportMode.WALKING -> R.drawable.ic_walk
                                TransportMode.TRANSIT -> R.drawable.ic_transit
                                TransportMode.DRIVING -> R.drawable.ic_drive
                            }
                            Icon(painter = painterResource(iconRes), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(14.dp))
                            val distDisplay = if (stop.travelMetersToNext >= 1000) {
                                String.format(java.util.Locale.US, "%.1fkm", stop.travelMetersToNext / 1000.0)
                            } else {
                                "${stop.travelMetersToNext}m"
                            }
                            Text(
                                text = "${stop.travelMinutesToNext}m · $distDisplay",
                                style = MaterialTheme.typography.labelMedium,
                                color = RhymeColors.InkSecondary
                            )
                        }

                        if (nextSpot != null) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(RhymeColors.RhymeBlue)
                                    .clickable {
                                        val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&origin=${spot.lat},${spot.lng}&destination=${nextSpot.lat},${nextSpot.lng}&travelmode=walking")
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Navigation, contentDescription = "Directions", tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onAddMoreSpots,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Text("+ Add More Spots")
            }
        }
    }
}
