package travel.rhyme.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import travel.rhyme.app.R
import travel.rhyme.app.data.DestinationIntel
import travel.rhyme.app.data.OfflineMapManager
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.data.WorldPlacesService
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    trip: Trip,
    allSpots: List<Spot>,
    mapStyle: MapTileStyle,
    useMetricUnits: Boolean = true,
    useCelsius: Boolean = true,
    onMapStyleChange: (MapTileStyle) -> Unit,
    onBack: () -> Unit,
    onSpotClick: (Spot) -> Unit,
    onAddSpotToTrip: (Spot, Int?) -> Unit,
    onAddNewDay: () -> Unit,
    onUpdateTripTitleAndDates: (String, LocalDate, LocalDate) -> Unit,
    onUpdateDayStartTime: (Int, Int, Int) -> Unit,
    onUpdateStopDuration: (Int, String, Int) -> Unit,
    onToggleChecklist: (String) -> Unit,
    onAddChecklist: (String) -> Unit,
    onUpdateBudget: (Double, String) -> Unit = { _, _ -> },
    onAddExpense: (String, Double, ExpenseCategory, String) -> Unit = { _, _, _, _ -> },
    onDeleteExpense: (String) -> Unit = {},
    onAttachDocument: (Uri, String, TripAttachmentKind) -> Unit = { _, _, _ -> },
    onDeleteAttachment: (String) -> Unit = {},
    onReorderStops: (Int, List<String>) -> Unit,
    onMoveStopsToDay: (Int, Int, Set<String>) -> Unit,
    onDeleteStopsFromDay: (Int, Set<String>) -> Unit,
    onUndoEdit: () -> Unit,
    onGenerateShareCode: () -> String,
    onRunAiAssistant: suspend (String) -> AssistantMessage,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spotMap = remember(allSpots) { allSpots.associateBy { it.id } }

    // Tabs: -1 = Overview, -2 = Checklist, 0 = Unplanned, 1..N = Day N
    var selectedTab by remember { mutableIntStateOf(-1) }
    var isReorderMode by remember { mutableStateOf(false) }
    val selectedReorderSpotIds = remember { mutableStateListOf<String>() }

    var showInviteSheet by remember { mutableStateOf(false) }
    var showAssistantSheet by remember { mutableStateOf(false) }
    var showAddSpotsSheet by remember { mutableStateOf(false) }
    var showEditDatesSheet by remember { mutableStateOf(false) }
    var showDayStartWheelForDay by remember { mutableStateOf<Int?>(null) }
    var editingDurationStop by remember { mutableStateOf<Triple<Int, String, Int>?>(null) }
    var showMoveDayPicker by remember { mutableStateOf(false) }

    var destinationIntel by remember(trip.id) { mutableStateOf<DestinationIntel?>(null) }
    var isOfflineMapSaved by remember(trip.id) { mutableStateOf(false) }
    var isOfflineDownloading by remember(trip.id) { mutableStateOf(false) }
    var offlineProgressPct by remember(trip.id) { mutableIntStateOf(0) }

    LaunchedEffect(trip.id) {
        OfflineMapManager.checkTripOfflineSaved(context, trip.id) { exists ->
            isOfflineMapSaved = exists
        }
    }

    LaunchedEffect(trip.days.size) {
        if (selectedTab >= 1 && trip.days.none { it.dayNumber == selectedTab }) {
            selectedTab = trip.days.lastOrNull()?.dayNumber ?: -1
            isReorderMode = false
            selectedReorderSpotIds.clear()
        }
    }

    LaunchedEffect(trip.id, trip.centerLat, trip.centerLng) {
        val lat = if (trip.centerLat != 0.0) trip.centerLat else allSpots.firstOrNull { it.city.equals(trip.destination, true) }?.lat ?: 0.0
        val lng = if (trip.centerLng != 0.0) trip.centerLng else allSpots.firstOrNull { it.city.equals(trip.destination, true) }?.lng ?: 0.0
        destinationIntel = WorldPlacesService.fetchWeatherAndLocalIntel(lat, lng, trip.countryCode)
    }

    val assistantMessages = remember(trip.id) {
        mutableStateListOf(
            AssistantMessage(
                id = "welcome",
                isUser = false,
                text = "Ask Relax anything about ${trip.title}: discover real cafés or dinner spots in ${trip.destination}, check live weather & packing essentials, shift morning start times, or run 2-opt route optimization."
            )
        )
    }

    val dayRoutes = remember(trip.days, spotMap) { buildMapDayRoutes(trip.days, spotMap) }
    val mapSpots = remember(trip, spotMap) {
        (trip.days.flatMap { d -> d.stops.mapNotNull { spotMap[it.spotId] } } +
            trip.unplannedSpotIds.mapNotNull { spotMap[it] }).distinctBy { it.id }
    }
    val cd = trip.computeCountdown()

    Box(modifier = Modifier.fillMaxSize()) {
        RhymeMapView(
            spots = mapSpots,
            dayRoutes = dayRoutes,
            highlightedDayNumber = if (selectedTab >= 1) selectedTab else null,
            mapStyle = mapStyle,
            onMapStyleChange = onMapStyleChange,
            onSpotClick = onSpotClick,
            useMetricUnits = useMetricUnits,
            showRecenterButton = true,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.38f)
        )

        // Top Floating Controls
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
                    .background(RhymeColors.SurfaceWhite)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isReorderMode) {
                    Row(
                        modifier = Modifier
                            .shadow(8.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .bouncyClickable(onClick = onUndoEdit)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = RhymeColors.InkPrimary, modifier = Modifier.size(16.dp))
                        Text("Undo", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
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
                    // Offline Map Quick-Cache Pill
                    Row(
                        modifier = Modifier
                            .shadow(8.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isOfflineMapSaved) RhymeColors.SuccessGreenBg else RhymeColors.SurfaceWhite)
                            .bouncyClickable(haptic = true) {
                                if (isOfflineDownloading) return@bouncyClickable
                                if (isOfflineMapSaved) {
                                    OfflineMapManager.deleteTripOfflineMap(context, trip.id) {
                                        isOfflineMapSaved = false
                                        onShowToast("Removed cached offline map")
                                    }
                                } else {
                                    isOfflineDownloading = true
                                    offlineProgressPct = 2
                                    OfflineMapManager.downloadTripOfflineMap(
                                        context = context,
                                        trip = trip,
                                        spots = mapSpots,
                                        mapStyle = mapStyle,
                                        isDarkTheme = RhymeColors.isDark,
                                        onProgress = { pct -> offlineProgressPct = pct },
                                        onComplete = {
                                            isOfflineDownloading = false
                                            isOfflineMapSaved = true
                                            onShowToast("Offline vector map saved for ${trip.destination}!")
                                        },
                                        onFailure = { err ->
                                            isOfflineDownloading = false
                                            onShowToast(err)
                                        }
                                    )
                                }
                            }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isOfflineDownloading -> Icons.Rounded.Downloading
                                isOfflineMapSaved -> Icons.Rounded.OfflinePin
                                else -> Icons.Rounded.CloudDownload
                            },
                            contentDescription = "Offline Map",
                            tint = if (isOfflineMapSaved) RhymeColors.SuccessGreen else RhymeColors.RhymeBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when {
                                isOfflineDownloading -> "${offlineProgressPct}%"
                                isOfflineMapSaved -> "Offline"
                                else -> "Save Map"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isOfflineMapSaved) RhymeColors.SuccessGreen else RhymeColors.InkPrimary
                        )
                    }

                    IconButton(
                        onClick = { showInviteSheet = true },
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(RhymeColors.SurfaceWhite)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_share), contentDescription = "Share Trip Code", tint = RhymeColors.InkPrimary, modifier = Modifier.size(18.dp))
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
                            .background(RhymeColors.SurfaceWhite)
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
                .fillMaxHeight(0.67f)
                .shadow(22.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(RhymeColors.SurfaceWhite)
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.BorderSubtle)
                    .align(Alignment.CenterHorizontally)
            )

            // Trip Header + Tappable Dates/Countdown Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpotImageThumbnail(trip.coverUrl, SpotCategory.ATTRACTIONS, 16.dp, Modifier.size(62.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trip.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = RhymeColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.bouncyClickable { showEditDatesSheet = true }
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(RhymeColors.RhymeBlueSoft)
                                .bouncyClickable(haptic = true) { showEditDatesSheet = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_calendar_clock), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(12.dp))
                            val cdSummary = when (cd.phase) {
                                TripPhase.UPCOMING -> "${cd.daysUntilDeparture}d to trip · ${cd.daysUntilGoingHome}d to home"
                                TripPhase.ON_TRIP -> "Day ${cd.currentTripDay} · ${cd.daysUntilGoingHome}d until home"
                                else -> trip.dateRangeText.ifBlank { "Set dates" }
                            }
                            Text(cdSummary, style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    CollaboratorAvatarRow(
                        collaborators = trip.collaborators,
                        onAddClick = { showInviteSheet = true }
                    )
                }
            }

            // Sub-tab Strip (all custom vector icons, zero emojis!)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    TripSubTabPill("Overview", R.drawable.ic_globe_outline, selectedTab == -1) {
                        selectedTab = -1; isReorderMode = false
                    }
                }
                item {
                    val budgetBadge = if (trip.expenses.isNotEmpty() || trip.attachments.isNotEmpty()) {
                        "Budget & Passes (${trip.expenses.size + trip.attachments.size})"
                    } else {
                        "Budget & Passes"
                    }
                    TripSubTabPill(budgetBadge, R.drawable.ic_flight_plane, selectedTab == -3) {
                        selectedTab = -3; isReorderMode = false
                    }
                }
                item {
                    TripSubTabPill("Checklist (${trip.checklist.count { it.isChecked }}/${trip.checklist.size})", R.drawable.ic_bullet_list, selectedTab == -2) {
                        selectedTab = -2; isReorderMode = false
                    }
                }
                item {
                    val unpLabel = if (trip.unplannedSpotIds.isNotEmpty()) "Unplanned (${trip.unplannedSpotIds.size})" else "Unplanned"
                    TripSubTabPill(unpLabel, R.drawable.ic_compass_pointer, selectedTab == 0) {
                        selectedTab = 0; isReorderMode = false
                    }
                }
                items(trip.days) { day ->
                    TripSubTabPill("Day ${day.dayNumber}", null, selectedTab == day.dayNumber) {
                        selectedTab = day.dayNumber
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(RhymeColors.RhymeBlueSoft)
                            .bouncyClickable(haptic = true, onClick = onAddNewDay)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("+ Day", style = MaterialTheme.typography.labelLarge, color = RhymeColors.RhymeBlueDark)
                    }
                }
            }

            HorizontalDivider(color = RhymeColors.BorderSubtle.copy(alpha = 0.7f))

            Box(modifier = Modifier.weight(1f)) {
                when {
                    selectedTab == -1 -> TripOverviewTabContent(
                        trip = trip,
                        intel = destinationIntel,
                        spotMap = spotMap,
                        useMetricUnits = useMetricUnits,
                        useCelsius = useCelsius,
                        isOfflineSaved = isOfflineMapSaved,
                        isOfflineDownloading = isOfflineDownloading,
                        offlineProgressPct = offlineProgressPct,
                        onOpenBudgetAndPasses = { selectedTab = -3 },
                        onSelectDay = { selectedTab = it },
                        onEditDatesClick = { showEditDatesSheet = true },
                        onAddSpotsClick = { showAddSpotsSheet = true }
                    )
                    selectedTab == -3 -> TripBudgetAndPassesTabContent(
                        trip = trip,
                        onUpdateBudget = onUpdateBudget,
                        onAddExpense = onAddExpense,
                        onDeleteExpense = onDeleteExpense,
                        onAttachDocument = onAttachDocument,
                        onDeleteAttachment = onDeleteAttachment,
                        onShowToast = onShowToast
                    )
                    selectedTab == -2 -> TripChecklistTabContent(
                        checklist = trip.checklist,
                        onToggle = onToggleChecklist,
                        onAdd = onAddChecklist
                    )
                    selectedTab == 0 -> TripUnplannedTabContent(
                        trip = trip,
                        spotMap = spotMap,
                        onSpotClick = onSpotClick,
                        onAssignToDay = { sp, dayNum -> onAddSpotToTrip(sp, dayNum) },
                        onAutoFitAll = {
                            scope.launch {
                                onRunAiAssistant("Fit all unplanned places evenly across my days")
                                onShowToast("Fitted unplanned places into your days!")
                            }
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
                                useMetricUnits = useMetricUnits,
                                isReorderMode = isReorderMode,
                                selectedReorderIds = selectedReorderSpotIds,
                                onToggleReorderBanner = {
                                    isReorderMode = !isReorderMode
                                    selectedReorderSpotIds.clear()
                                },
                                onEditStartTime = { showDayStartWheelForDay = activeDay.dayNumber },
                                onEditStopDuration = { spotId, curMins ->
                                    editingDurationStop = Triple(activeDay.dayNumber, spotId, curMins)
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

                if (isReorderMode && selectedTab >= 1) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (trip.days.size > 1) {
                            OutlinedButton(
                                onClick = { if (selectedReorderSpotIds.isNotEmpty()) showMoveDayPicker = true },
                                enabled = selectedReorderSpotIds.isNotEmpty(),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Move")
                            }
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
                            Text("Remove (${selectedReorderSpotIds.size})")
                        }
                    }
                } else {
                    ExtendedFloatingActionButton(
                        onClick = { showAssistantSheet = true },
                        containerColor = RhymeColors.DarkPill,
                        contentColor = RhymeColors.DarkPillContent,
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(18.dp)
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = RhymeColors.RhymeSky, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ask Relax", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    // Functional Cross-Device Share Code Sheet (RLXT-...)
    if (showInviteSheet) {
        val fullShareCode = remember(trip) { onGenerateShareCode() }
        ModalBottomSheet(
            onDismissRequest = { showInviteSheet = false },
            containerColor = RhymeColors.SurfaceWhite,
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
                    Text("Share Functional Trip Code", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                    IconButton(onClick = { showInviteSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RhymeColors.InkPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(12.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x18000000))
                        .clip(RoundedCornerShape(24.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CountryIsoBadge(trip.countryCode)
                            Text(trip.country, style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkSecondary)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(RhymeColors.RhymeBlueSoft)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("${trip.totalSpotCount} spots · ${trip.days.size} days", style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                        }
                    }

                    Text(trip.title, style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                    Text(
                        text = "Contains your complete itinerary, spots & GPS coordinates. Any friend can paste this code in Relax → Join Code to import it offline or online.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .bouncyClickable(haptic = true) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Relax Trip Code", fullShareCode))
                                onShowToast("Copied full RLXT- share code!")
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = fullShareCode.take(30) + "…",
                            style = MaterialTheme.typography.titleSmall,
                            color = RhymeColors.InkPrimary
                        )
                        Icon(painter = painterResource(R.drawable.ic_copy), contentDescription = "Copy", tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                RhymePrimaryPillButton(
                    text = "Share Trip Code & Link",
                    backgroundColor = RhymeColors.RhymeBlue,
                    leadingIcon = { Icon(painter = painterResource(R.drawable.ic_share), contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp)) },
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Import my \"${trip.title}\" (${trip.destination}) on Relax!\n\nLink: relax://join?code=$fullShareCode\n\nOr paste code directly:\n$fullShareCode"
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(send, "Share Relax Trip"))
                        }.onFailure {
                            onShowToast("Could not open share sheet")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Smart Ask Relax AI Assistant Sheet
    if (showAssistantSheet) {
        var inputPrompt by remember { mutableStateOf("") }
        var isThinking by remember { mutableStateOf(false) }

        fun submitPrompt(q: String) {
            if (q.isBlank() || isThinking) return
            assistantMessages.add(AssistantMessage("u_${System.currentTimeMillis()}", true, q))
            scope.launch {
                isThinking = true
                val reply = onRunAiAssistant(q)
                assistantMessages.add(reply)
                isThinking = false
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showAssistantSheet = false },
            containerColor = RhymeColors.SurfaceWhite,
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
                        Text("Ask Relax Assistant", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                    }
                    IconButton(onClick = { showAssistantSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RhymeColors.InkPrimary)
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    val suggestions = listOf(
                        "Add a specialty coffee shop to Day 1",
                        "Weather, currency, plugs & packing",
                        "Find local dinner restaurants",
                        "Slow mornings · start at 10:30 AM",
                        "Optimize all routes",
                        "Spread over one more day"
                    )
                    items(suggestions) { sug ->
                        SuggestionChip(
                            onClick = { submitPrompt(sug) },
                            label = { Text(sug, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 170.dp, max = 290.dp),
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
                                    Text(msg.actionBadge, style = MaterialTheme.typography.labelSmall, color = RhymeColors.SuccessGreen)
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
                    if (isThinking) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = RhymeColors.RhymeBlue)
                                Text("Searching live places & optimizing...", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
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
                        placeholder = { Text("Ask Relax to find places, adjust times, check weather...") },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val q = inputPrompt
                            inputPrompt = ""
                            submitPrompt(q)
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

    // Worldwide Search & Add Spot to Active Day Sheet
    if (showAddSpotsSheet) {
        val targetDay: Int? = when {
            selectedTab >= 1 -> selectedTab
            selectedTab == 0 -> null
            else -> trip.days.firstOrNull()?.dayNumber ?: 1
        }
        var liveSearch by remember { mutableStateOf("") }
        var liveHits by remember { mutableStateOf<List<Spot>>(emptyList()) }
        var searching by remember { mutableStateOf(false) }

        LaunchedEffect(liveSearch) {
            val q = liveSearch.trim()
            if (q.length < 2) {
                liveHits = emptyList()
                searching = false
                return@LaunchedEffect
            }
            searching = true
            delay(250)
            liveHits = WorldPlacesService.searchPlacesWorldwide(
                query = "$q ${trip.destination}",
                biasLat = trip.centerLat.takeIf { it != 0.0 },
                biasLng = trip.centerLng.takeIf { it != 0.0 },
                limit = 10
            )
            searching = false
        }

        ModalBottomSheet(onDismissRequest = { showAddSpotsSheet = false }, containerColor = RhymeColors.SurfaceWhite) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (targetDay != null) "Add Places to Day $targetDay" else "Add Unplanned Places",
                    style = MaterialTheme.typography.headlineSmall,
                    color = RhymeColors.InkPrimary
                )
                OutlinedTextField(
                    value = liveSearch,
                    onValueChange = { liveSearch = it },
                    placeholder = { Text("Search any place in ${trip.destination} or worldwide...") },
                    trailingIcon = {
                        if (searching) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                val displayList = if (liveHits.isNotEmpty()) liveHits else allSpots
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayList) { sp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .bouncyClickable {
                                    onAddSpotToTrip(sp, targetDay)
                                    showAddSpotsSheet = false
                                }
                                .padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SpotImageThumbnail(sp.imageUrl, sp.category, 12.dp, Modifier.size(48.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sp.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                Text("${sp.city}, ${sp.country} · ${sp.category.label}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            }
                            Icon(Icons.Rounded.AddCircle, contentDescription = "Add", tint = RhymeColors.RhymeBlue)
                        }
                    }
                }
            }
        }
    }

    // Edit Trip Title & Scrolling Date Wheels Sheet
    if (showEditDatesSheet) {
        var titleDraft by remember(trip.title) { mutableStateOf(trip.title) }
        var sDate by remember(trip.startDateIso) {
            mutableStateOf(runCatching { LocalDate.parse(trip.startDateIso) }.getOrDefault(LocalDate.now().plusDays(7)))
        }
        var eDate by remember(trip.endDateIso) {
            mutableStateOf(runCatching { LocalDate.parse(trip.endDateIso) }.getOrDefault(sDate.plusDays((trip.days.size - 1).coerceAtLeast(1).toLong())))
        }

        ModalBottomSheet(onDismissRequest = { showEditDatesSheet = false }, containerColor = RhymeColors.SurfaceWhite) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Edit Trip & Countdown Dates", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Trip Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                RelaxDateWheelSelector(
                    startDate = sDate,
                    endDate = eDate,
                    onDatesChanged = { s, e -> sDate = s; eDate = e }
                )
                RhymePrimaryPillButton(
                    text = "Save Dates & Countdown",
                    backgroundColor = RhymeColors.RhymeBlue,
                    onClick = {
                        onUpdateTripTitleAndDates(titleDraft, sDate, eDate)
                        showEditDatesSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // 3D Scrolling Time Wheel Picker for Day Start Time
    showDayStartWheelForDay?.let { dayNum ->
        val dayObj = trip.days.find { it.dayNumber == dayNum }
        val hours = remember { (6..18).toList() }
        val mins = remember { listOf(0, 15, 30, 45) }
        var chosenHour by remember(dayNum) { mutableIntStateOf(dayObj?.startHour ?: 9) }
        var chosenMin by remember(dayNum) { mutableIntStateOf(dayObj?.startMinute ?: 0) }

        ModalBottomSheet(onDismissRequest = { showDayStartWheelForDay = null }, containerColor = RhymeColors.SurfaceWhite) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Day $dayNum Start Time", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(0.75f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RelaxWheelPicker(
                        items = hours,
                        selectedIndex = hours.indexOf(chosenHour).coerceAtLeast(0),
                        onSelectedIndexChange = { chosenHour = hours[it] },
                        itemLabel = { h ->
                            val h12 = if (h > 12) h - 12 else h
                            val ap = if (h >= 12) "PM" else "AM"
                            "$h12 $ap"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RelaxWheelPicker(
                        items = mins,
                        selectedIndex = mins.indexOf(chosenMin).coerceAtLeast(0),
                        onSelectedIndexChange = { chosenMin = mins[it] },
                        itemLabel = { m -> String.format(Locale.US, ":%02d", m) },
                        modifier = Modifier.weight(1f)
                    )
                }
                RhymePrimaryPillButton(
                    text = "Apply Start Time",
                    backgroundColor = RhymeColors.RhymeBlue,
                    onClick = {
                        onUpdateDayStartTime(dayNum, chosenHour, chosenMin)
                        showDayStartWheelForDay = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // 3D Scrolling Duration Wheel Picker for Stop
    editingDurationStop?.let { (dayNum, spotId, initialMins) ->
        val options = remember { listOf(15, 30, 45, 60, 75, 90, 120, 150, 180, 240, 300) }
        var selectedMins by remember(dayNum, spotId, initialMins) { mutableIntStateOf(initialMins) }
        ModalBottomSheet(onDismissRequest = { editingDurationStop = null }, containerColor = RhymeColors.SurfaceWhite) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Stop Duration", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                RelaxWheelPicker(
                    items = options,
                    selectedIndex = options.indexOf(selectedMins).let { if (it >= 0) it else 3 },
                    onSelectedIndexChange = { selectedMins = options[it] },
                    itemLabel = { m ->
                        val h = m / 60
                        val r = m % 60
                        if (h > 0 && r > 0) "${h}h ${r}m" else if (h > 0) "${h} hr" else "${m} min"
                    },
                    modifier = Modifier.fillMaxWidth(0.65f)
                )
                RhymePrimaryPillButton(
                    text = "Update Schedule",
                    backgroundColor = RhymeColors.RhymeBlue,
                    onClick = {
                        onUpdateStopDuration(dayNum, spotId, selectedMins)
                        editingDurationStop = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showMoveDayPicker) {
        RelaxSelectionSheet(
            title = "Move Selected Stops To",
            options = trip.days.filter { it.dayNumber != selectedTab }.map { d ->
                SheetOptionItem(d.dayNumber, "Day ${d.dayNumber}", d.areaTitle, R.drawable.ic_calendar)
            },
            selectedValue = null,
            onSelect = { targetDay ->
                onMoveStopsToDay(selectedTab, targetDay, selectedReorderSpotIds.toSet())
                selectedReorderSpotIds.clear()
            },
            onDismiss = { showMoveDayPicker = false }
        )
    }
}

@Composable
private fun TripSubTabPill(
    label: String,
    iconRes: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
            .bouncyClickable(haptic = true, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (selected) RhymeColors.DarkPillContent else RhymeColors.InkSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) RhymeColors.DarkPillContent else RhymeColors.InkSecondary
        )
    }
}

@Composable
private fun TripOverviewTabContent(
    trip: Trip,
    intel: DestinationIntel?,
    spotMap: Map<String, Spot>,
    useMetricUnits: Boolean,
    useCelsius: Boolean,
    isOfflineSaved: Boolean = false,
    isOfflineDownloading: Boolean = false,
    offlineProgressPct: Int = 0,
    onOpenBudgetAndPasses: () -> Unit = {},
    onSelectDay: (Int) -> Unit,
    onEditDatesClick: () -> Unit,
    onAddSpotsClick: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Budget, Passes & Offline Map Status Row
        item {
            val totalSpent = trip.expenses.sumOf { it.amount }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                    .bouncyClickable(haptic = true, onClick = onOpenBudgetAndPasses)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(RhymeColors.RhymeBlueSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    val budgetLabel = if (trip.budgetLimit > 0.0) {
                        "${trip.budgetCurrency}${String.format(Locale.US, "%.0f", totalSpent)} / ${trip.budgetCurrency}${String.format(Locale.US, "%.0f", trip.budgetLimit)} budget"
                    } else if (totalSpent > 0.0) {
                        "${trip.budgetCurrency}${String.format(Locale.US, "%.0f", totalSpent)} spent"
                    } else {
                        "Budget & Boarding Passes"
                    }
                    Text(budgetLabel, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                    val passSummary = buildString {
                        append("${trip.attachments.size} pass/ticket(s)")
                        append("  •  ")
                        append(
                            when {
                                isOfflineDownloading -> "Map caching ${offlineProgressPct}%"
                                isOfflineSaved -> "Offline map ready"
                                else -> "Tap 'Save Map' above for offline"
                            }
                        )
                    }
                    Text(passSummary, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
            }
        }
        // Live Weather & Local Travel Essentials Card
        if (intel != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painter = painterResource(R.drawable.ic_morning_sun), contentDescription = null, tint = RhymeColors.WarmNoteAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "${trip.destination} Essentials",
                                style = MaterialTheme.typography.titleSmall,
                                color = RhymeColors.InkPrimary
                            )
                        }
                        val tempTxt = UnitFormatters.formatTemp(intel.temperatureC, useCelsius)
                        val weatherBadge = tempTxt?.let { "$it · ${intel.weatherSummary}" } ?: intel.weatherSummary
                        Text(weatherBadge, style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue)
                    }
                    Text(
                        text = "${intel.currencyText}  •  ${intel.plugText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                }
            }
        }

        // Stay / Dates Quick Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                    .bouncyClickable(onClick = onEditDatesClick)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(RhymeColors.RhymeBlueSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(painter = painterResource(R.drawable.ic_action_hotel), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (trip.lodgings.isNotEmpty()) "${trip.lodgings.first().name} · Edit Dates" else "Edit Dates & Countdown",
                        style = MaterialTheme.typography.titleSmall,
                        color = RhymeColors.InkPrimary
                    )
                    Text(
                        text = trip.dateRangeText.ifBlank { "Tap to set departure & going-home dates" },
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
            }
        }

        itemsIndexed(trip.days) { idx, day ->
            val dayColor = RhymeColors.DayColors[idx % RhymeColors.DayColors.size]
            val daySpots = day.stops.mapNotNull { spotMap[it.spotId] }
            val distKm = day.stops.sumOf { it.travelMetersToNext } / 1000.0

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(RhymeColors.SurfaceWhite)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                    .bouncyClickable { onSelectDay(day.dayNumber) }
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
                        Text(day.areaTitle, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    daySpots.take(4).forEach { sp ->
                        SpotImageThumbnail(sp.imageUrl, sp.category, 12.dp, Modifier.size(60.dp))
                    }
                    if (daySpots.size > 4) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+${daySpots.size - 4}", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
                        }
                    } else if (daySpots.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .height(56.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted)
                                .bouncyClickable(onClick = onAddSpotsClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+ Add places to Day ${day.dayNumber}", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue)
                        }
                    }
                }

                val totalMeters = day.stops.sumOf { it.travelMetersToNext }
                Text(
                    text = "${UnitFormatters.formatMeters(totalMeters, useMetricUnits)} route · ${daySpots.size} stops",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }
        }
    }
}

@Composable
private fun TripChecklistTabContent(
    checklist: List<TripChecklistItem>,
    onToggle: (String) -> Unit,
    onAdd: (String) -> Unit
) {
    var newItem by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newItem,
                    onValueChange = { newItem = it },
                    placeholder = { Text("Add packing or booking task...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (newItem.isNotBlank()) {
                            onAdd(newItem)
                            newItem = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Add")
                }
            }
        }

        items(checklist, key = { it.id }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                    .bouncyClickable(haptic = true) { onToggle(item.id) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (item.isChecked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (item.isChecked) RhymeColors.SuccessGreen else RhymeColors.InkTertiary
                )
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (item.isChecked) RhymeColors.InkTertiary else RhymeColors.InkPrimary,
                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None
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
    onAssignToDay: (Spot, Int) -> Unit,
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
                    Text("No unplanned places", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Every place in this trip is scheduled into a day.", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(onClick = onAddMoreClick, shape = RoundedCornerShape(20.dp)) {
                        Text("+ Search & Add Places")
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
                        .bouncyClickable(onClick = onAutoFitAll)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-fit unplanned places into days", style = MaterialTheme.typography.titleSmall, color = RhymeColors.RhymeBlueDark)
                        Text("Clusters ${unplannedSpots.size} spot(s) into the closest walkable day", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                    Icon(painter = painterResource(R.drawable.ic_optimize_trip), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(20.dp))
                }
            }

            items(unplannedSpots) { spot ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .bouncyClickable { onSpotClick(spot) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SpotImageThumbnail(spot.imageUrl, spot.category, 12.dp, Modifier.size(52.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(spot.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                        CategoryBadgePill(spot.category)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        trip.days.forEach { d ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(RhymeColors.RhymeBlueSoft)
                                    .bouncyClickable { onAssignToDay(spot, d.dayNumber) }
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
    useMetricUnits: Boolean,
    isReorderMode: Boolean,
    selectedReorderIds: List<String>,
    onToggleReorderBanner: () -> Unit,
    onEditStartTime: () -> Unit,
    onEditStopDuration: (String, Int) -> Unit,
    onToggleSelectReorder: (String) -> Unit,
    onMoveUpDown: (Int, Int) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onAddMoreSpots: () -> Unit
) {
    val context = LocalContext.current
    val totalDayMeters = day.stops.sumOf { it.travelMetersToNext }
    val validStopsCount = day.stops.count { spotMap.containsKey(it.spotId) }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(day.areaTitle, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkSecondary, modifier = Modifier.weight(1f))
                Text(
                    "${UnitFormatters.formatMeters(totalDayMeters, useMetricUnits)} · $validStopsCount stops",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }
        }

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
                    Text("Reordering · tap arrows or select items", style = MaterialTheme.typography.labelLarge, color = RhymeColors.RhymeBlueDark)
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Exit reorder",
                        tint = RhymeColors.RhymeBlueDark,
                        modifier = Modifier.size(18.dp).bouncyClickable(onClick = onToggleReorderBanner)
                    )
                }
            }
        }

        // Tappable Day Starts Row -> Opens 3D Scrolling Time Wheel!
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Day starts", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(RhymeColors.WarmNoteBg)
                        .bouncyClickable(haptic = true, onClick = onEditStartTime)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(painter = painterResource(R.drawable.ic_morning_sun), contentDescription = null, tint = RhymeColors.WarmNoteAccent, modifier = Modifier.size(14.dp))
                    Text(
                        text = SmartLocationParser.formatMinutesFromMidnight(day.startHour * 60 + day.startMinute),
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.WarmNoteAccent
                    )
                }
            }
        }

        itemsIndexed(day.stops, key = { index, st -> "${index}_${st.spotId}" }) { index, stop ->
            val spot = spotMap[stop.spotId] ?: return@itemsIndexed
            val isSelectedReorder = spot.id in selectedReorderIds

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isReorderMode) {
                        Box(
                            modifier = Modifier.size(26.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${index + 1}", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkPrimary)
                        }
                    } else {
                        Text(
                            text = stop.startTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = RhymeColors.RhymeBlue,
                            modifier = Modifier.width(64.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .border(
                                width = if (isSelectedReorder) 2.dp else 1.dp,
                                color = if (isSelectedReorder) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .bouncyClickable {
                                if (isReorderMode) onToggleSelectReorder(spot.id) else onSpotClick(spot)
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpotImageThumbnail(spot.imageUrl, spot.category, 12.dp, Modifier.size(54.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spot.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(RhymeColors.RhymeBlueSoft)
                                        .bouncyClickable(haptic = true) { onEditStopDuration(spot.id, stop.durationMinutes) }
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(painter = painterResource(R.drawable.ic_clock), contentDescription = null, tint = RhymeColors.RhymeBlueDark, modifier = Modifier.size(11.dp))
                                    val hrs = stop.durationMinutes / 60
                                    val mins = stop.durationMinutes % 60
                                    val durLabel = if (hrs > 0 && mins > 0) "${hrs}h ${mins}m" else if (hrs > 0) "${hrs}h" else "${mins}m"
                                    Text(durLabel, style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlueDark)
                                }
                                CategoryBadgePill(spot.category)
                            }
                        }

                        if (isReorderMode) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", tint = RhymeColors.InkPrimary, modifier = Modifier.size(22.dp).clickable { onMoveUpDown(index, -1) })
                                Icon(
                                    imageVector = if (isSelectedReorder) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Select",
                                    tint = if (isSelectedReorder) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                    modifier = Modifier.size(20.dp)
                                )
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", tint = RhymeColors.InkPrimary, modifier = Modifier.size(22.dp).clickable { onMoveUpDown(index, 1) })
                            }
                        } else {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
                        }
                    }
                }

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
                            val distDisplay = UnitFormatters.formatMeters(stop.travelMetersToNext, useMetricUnits)
                            Text("${stop.travelMinutesToNext}m · $distDisplay", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                        }

                        if (nextSpot != null) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(RhymeColors.RhymeBlue)
                                    .bouncyClickable {
                                        val modeParam = when (stop.transportToNext) {
                                            TransportMode.WALKING -> "walking"
                                            TransportMode.TRANSIT -> "transit"
                                            TransportMode.DRIVING -> "driving"
                                        }
                                        val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&origin=${spot.lat},${spot.lng}&destination=${nextSpot.lat},${nextSpot.lng}&travelmode=$modeParam")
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
                Text("+ Search & Add Places to Day ${day.dayNumber}")
            }
        }
    }
}

@Composable
private fun TripBudgetAndPassesTabContent(
    trip: Trip,
    onUpdateBudget: (Double, String) -> Unit,
    onAddExpense: (String, Double, ExpenseCategory, String) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onAttachDocument: (Uri, String, TripAttachmentKind) -> Unit,
    onDeleteAttachment: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var pendingAttachKind by remember { mutableStateOf(TripAttachmentKind.BOARDING_PASS) }
    var pendingAttachTitle by remember { mutableStateOf("") }
    var showAttachPrompt by remember { mutableStateOf(false) }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onAttachDocument(uri, pendingAttachTitle, pendingAttachKind)
            pendingAttachTitle = ""
        }
    }

    val totalSpent = remember(trip.expenses) { trip.expenses.sumOf { it.amount } }
    val categoryTotals = remember(trip.expenses) {
        trip.expenses.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Trip Budget Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Trip Budget & Spending", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                        val sub = if (trip.budgetLimit > 0.0) {
                            val remaining = trip.budgetLimit - totalSpent
                            if (remaining >= 0) "${trip.budgetCurrency}${String.format(Locale.US, "%.2f", remaining)} remaining"
                            else "${trip.budgetCurrency}${String.format(Locale.US, "%.2f", -remaining)} over budget"
                        } else {
                            "Tap 'Set Budget' to track against a target"
                        }
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                    OutlinedButton(
                        onClick = { showBudgetDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (trip.budgetLimit > 0.0) "Edit Budget" else "Set Budget")
                    }
                }

                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${trip.budgetCurrency}${String.format(Locale.US, "%.2f", totalSpent)}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = RhymeColors.InkPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    if (trip.budgetLimit > 0.0) {
                        Text(
                            text = "of ${trip.budgetCurrency}${String.format(Locale.US, "%.0f", trip.budgetLimit)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RhymeColors.InkSecondary,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }

                if (trip.budgetLimit > 0.0) {
                    val ratio = (totalSpent / trip.budgetLimit).toFloat().coerceIn(0f, 1f)
                    val barColor = when {
                        totalSpent > trip.budgetLimit -> RhymeColors.DangerRed
                        ratio > 0.85f -> RhymeColors.WarmNoteAccent
                        else -> RhymeColors.SuccessGreen
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = barColor,
                        trackColor = RhymeColors.BorderSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                }

                if (categoryTotals.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categoryTotals.entries.toList()) { (cat, amt) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(RhymeColors.SurfaceWhite)
                                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${cat.label}: ${trip.budgetCurrency}${String.format(Locale.US, "%.0f", amt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RhymeColors.InkPrimary
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { showAddExpenseDialog = true },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Expense", color = Color.White)
                }
            }
        }

        // Expense Items List
        if (trip.expenses.isNotEmpty()) {
            item {
                Text("Logged Expenses (${trip.expenses.size})", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
            }
            items(trip.expenses, key = { it.id }) { exp ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exp.title, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                        val detail = listOfNotNull(
                            exp.category.label,
                            exp.note.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                    Text(
                        text = "${trip.budgetCurrency}${String.format(Locale.US, "%.2f", exp.amount)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = RhymeColors.InkPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = { onDeleteExpense(exp.id) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Delete", tint = RhymeColors.InkTertiary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // 2. Boarding Passes, PDFs & Ticket Attachments Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Boarding Passes & Tickets", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                        Text(
                            "Attach flight boarding passes, hotel confirmation PDFs, or QR tickets for offline access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showAttachPrompt = true },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Attach PDF, Boarding Pass or QR Image")
                }

                if (trip.attachments.isEmpty()) {
                    Text(
                        "No tickets attached yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkTertiary
                    )
                } else {
                    trip.attachments.forEach { att ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(RhymeColors.SurfaceWhite)
                                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                                .bouncyClickable(haptic = true) {
                                    openPersistedTripAttachment(context, att, onShowToast)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(RhymeColors.RhymeBlueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (att.kind) {
                                        TripAttachmentKind.BOARDING_PASS -> Icons.Rounded.FlightTakeoff
                                        TripAttachmentKind.HOTEL_VOUCHER -> Icons.Rounded.Hotel
                                        TripAttachmentKind.IMAGE -> Icons.Rounded.QrCode2
                                        TripAttachmentKind.TICKET_PDF -> Icons.Rounded.PictureAsPdf
                                    },
                                    contentDescription = null,
                                    tint = RhymeColors.RhymeBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(att.title, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${att.kind.label} · Tap to open offline", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            }
                            IconButton(onClick = { onDeleteAttachment(att.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = RhymeColors.InkTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBudgetDialog) {
        var amountInput by remember { mutableStateOf(if (trip.budgetLimit > 0) String.format(Locale.US, "%.0f", trip.budgetLimit) else "") }
        var currencyInput by remember { mutableStateOf(trip.budgetCurrency) }
        val currencies = listOf("$", "€", "£", "¥", "A$", "C$")

        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Set Trip Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(currencies) { cur ->
                            FilterChip(
                                selected = currencyInput == cur,
                                onClick = { currencyInput = cur },
                                label = { Text(cur) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Total Budget ($currencyInput)") },
                        placeholder = { Text("e.g. 1500") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = amountInput.replace(",", "").toDoubleOrNull() ?: 0.0
                    onUpdateBudget(parsed, currencyInput)
                    showBudgetDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddExpenseDialog) {
        var titleInput by remember { mutableStateOf("") }
        var amountInput by remember { mutableStateOf("") }
        var noteInput by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(ExpenseCategory.FOOD) }

        AlertDialog(
            onDismissRequest = { showAddExpenseDialog = false },
            title = { Text("Log Trip Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("What did you pay for?") },
                        placeholder = { Text("e.g. Shinkansen ticket, Dinner...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Amount (${trip.budgetCurrency})") },
                        placeholder = { Text("e.g. 42.50") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ExpenseCategory.entries) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Optional Note") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = titleInput.isNotBlank() && (amountInput.replace(",", "").toDoubleOrNull() ?: 0.0) > 0.0,
                    onClick = {
                        val amt = amountInput.replace(",", "").toDoubleOrNull() ?: return@TextButton
                        onAddExpense(titleInput, amt, category, noteInput)
                        showAddExpenseDialog = false
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddExpenseDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAttachPrompt) {
        AlertDialog(
            onDismissRequest = { showAttachPrompt = false },
            title = { Text("Attach Pass or Ticket") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pendingAttachTitle,
                        onValueChange = { pendingAttachTitle = it },
                        label = { Text("Document Label (optional)") },
                        placeholder = { Text("e.g. JL44 Boarding Pass, Hotel Voucher") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TripAttachmentKind.entries) { k ->
                            FilterChip(
                                selected = pendingAttachKind == k,
                                onClick = { pendingAttachKind = k },
                                label = { Text(k.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAttachPrompt = false
                        documentLauncher.launch(arrayOf("application/pdf", "image/*"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Choose File", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAttachPrompt = false }) { Text("Cancel") }
            }
        )
    }
}

private fun openPersistedTripAttachment(
    context: Context,
    att: TripAttachment,
    onShowToast: (String) -> Unit
) {
    runCatching {
        val parsed = Uri.parse(att.localUriString)
        val contentUri = if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(parsed.path!!)
            )
        } else {
            parsed
        }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, att.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(viewIntent, att.title))
    }.onFailure {
        onShowToast("No PDF or image viewer installed to open ${att.title}")
    }
}
