package travel.rhyme.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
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
import kotlinx.coroutines.delay
import travel.rhyme.app.R
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.data.WorldPlacesService
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotsScreen(
    spots: List<Spot>,
    lists: List<SpotList>,
    folders: List<SpotFolder>,
    importHistory: List<ImportHistoryEntry>,
    selectedListId: String?,
    mapStyle: MapTileStyle,
    useMetricUnits: Boolean = true,
    onMapStyleChange: (MapTileStyle) -> Unit,
    onLongPressMapLocation: (Double, Double, String?) -> Unit,
    onOpenList: (String?) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onCreateList: (String, String?) -> Unit,
    onDeleteList: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onToggleFolder: (String) -> Unit,
    onApplyAutoSort: (List<AutoSortProposal>) -> Unit,
    onGenerateListShareCode: (SpotList) -> String,
    onJoinShareCode: (String) -> Boolean,
    onSaveWorldwideSpot: (Spot, String?) -> Unit,
    onOpenAddImport: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val openList = lists.find { it.id == selectedListId }
    if (openList != null) {
        ListDetailView(
            list = openList,
            listSpots = spots.filter { openList.id in it.listIds },
            mapStyle = mapStyle,
            useMetricUnits = useMetricUnits,
            onMapStyleChange = onMapStyleChange,
            onLongPressMapLocation = { lat, lng -> onLongPressMapLocation(lat, lng, openList.id) },
            onBack = { onOpenList(null) },
            onSpotClick = onSpotClick,
            onAddClick = onOpenAddImport,
            onGenerateShareCode = { onGenerateListShareCode(openList) },
            onDeleteList = { onDeleteList(openList.id) },
            onSaveWorldwideSpot = { sp -> onSaveWorldwideSpot(sp, openList.id) },
            onShowToast = onShowToast
        )
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeSubTab by remember { mutableStateOf("Lists") } // Lists, All, Unsorted, Nearby, History
    var sortOrder by remember { mutableStateOf("Recent") } // Recent, A-Z, Rating
    var isSheetExpanded by remember { mutableStateOf(false) }

    var showCreateListDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showAutoSortSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showJoinListCodeDialog by remember { mutableStateOf(false) }

    // Live worldwide venue search when user types >= 2 chars in Spots search bar
    var worldwideSearchResults by remember { mutableStateOf<List<Spot>>(emptyList()) }
    var isSearchingWorldwide by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            worldwideSearchResults = emptyList()
            isSearchingWorldwide = false
            return@LaunchedEffect
        }
        isSearchingWorldwide = true
        delay(320)
        worldwideSearchResults = WorldPlacesService.searchPlacesWorldwide(
            query = q,
            sourceType = SourceType.MANUAL,
            sourceTitle = "Worldwide Search",
            limit = 8
        )
        isSearchingWorldwide = false
    }

    val validListIds = remember(lists) { lists.map { it.id }.toSet() }
    val unsortedSpots = remember(spots, validListIds) {
        spots.filter { it.isUnsorted || it.listIds.none { id -> id in validListIds } }
    }

    val filteredSpots = remember(spots, searchQuery, sortOrder) {
        val base = spots.filter {
            searchQuery.isBlank() ||
                it.name.contains(searchQuery, true) ||
                it.city.contains(searchQuery, true) ||
                it.country.contains(searchQuery, true) ||
                it.category.label.contains(searchQuery, true)
        }
        when (sortOrder) {
            "A-Z" -> base.sortedBy { it.name }
            "Rating" -> base.sortedByDescending { it.rating }
            else -> base.sortedByDescending { it.createdAt }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(RhymeColors.BackgroundLight)) {
        RhymeMapView(
            spots = filteredSpots,
            mapStyle = mapStyle,
            onMapStyleChange = onMapStyleChange,
            onSpotClick = onSpotClick,
            onLongPressMapLocation = { lat, lng -> onLongPressMapLocation(lat, lng, null) },
            useMetricUnits = useMetricUnits,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (isSheetExpanded) 0.25f else 0.46f)
        )

        val countriesCount = remember(spots) { spots.map { it.countryCode }.filter { it.isNotBlank() }.distinct().size }
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .shadow(10.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(RhymeColors.SurfaceWhite.copy(alpha = 0.95f))
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_relax_mark),
                contentDescription = null,
                tint = RhymeColors.RhymeBlue,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "${spots.size} spots · $countriesCount countries",
                style = MaterialTheme.typography.labelLarge,
                color = RhymeColors.InkPrimary
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(if (isSheetExpanded) 0.84f else 0.62f)
                .animateContentSize(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
                .shadow(24.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(RhymeColors.SurfaceWhite)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyClickable { isSheetExpanded = !isSheetExpanded }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.5.dp)
                        .clip(CircleShape)
                        .background(RhymeColors.BorderSubtle)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search saved or any place on Earth...", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search_glass),
                            contentDescription = null,
                            tint = RhymeColors.InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RhymeColors.RhymeBlue,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = RhymeColors.SurfaceMuted,
                        unfocusedContainerColor = RhymeColors.SurfaceMuted
                    ),
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(RhymeColors.RhymeBlueSoft)
                        .bouncyClickable(haptic = true) { showCreateListDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "New List", tint = RhymeColors.RhymeBlue)
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "Lists" to "Lists (${lists.size})",
                    "All" to "All (${spots.size})",
                    "Unsorted" to "Unsorted (${unsortedSpots.size})",
                    "Nearby" to "Clusters",
                    "History" to "Imports"
                )
                items(tabs) { (key, title) ->
                    val selected = activeSubTab == key
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
                            .bouncyClickable(haptic = true) { activeSubTab = key }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) RhymeColors.DarkPillContent else RhymeColors.InkSecondary
                        )
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Live Worldwide Search Results whenever user types a place query!
                if (searchQuery.trim().length >= 2) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_globe_outline),
                                    contentDescription = null,
                                    tint = RhymeColors.RhymeBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isSearchingWorldwide) "Searching worldwide..." else "Worldwide Places (Tap + to save)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RhymeColors.RhymeBlue
                                )
                            }
                        }
                    }
                    items(worldwideSearchResults, key = { "global_${it.id}" }) { globalSpot ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(RhymeColors.SurfaceElevated)
                                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                                .bouncyClickable(haptic = true) {
                                    onSaveWorldwideSpot(globalSpot, null)
                                    searchQuery = ""
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SpotImageThumbnail(globalSpot.imageUrl, globalSpot.category, 12.dp, Modifier.size(52.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(globalSpot.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    CountryIsoBadge(globalSpot.countryCode)
                                }
                                Text(
                                    text = "${globalSpot.city}, ${globalSpot.country} · ${globalSpot.category.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RhymeColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(RhymeColors.RhymeBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Save Spot", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                when (activeSubTab) {
                    "Lists" -> {
                        if (unsortedSpots.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(RhymeColors.RhymeBlueSoft)
                                        .border(1.dp, RhymeColors.RhymeBlue.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                                        .bouncyClickable(haptic = true) { showAutoSortSheet = true }
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(RhymeColors.SurfaceWhite),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_auto_sort),
                                                contentDescription = null,
                                                tint = RhymeColors.RhymeBlue,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Column {
                                            Text("Auto-sort ${unsortedSpots.size} unsorted spots", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                            Text("Smart city & vibe grouping · Review first", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                                        }
                                    }
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.RhymeBlue)
                                }
                            }
                        }

                        if (lists.isEmpty() && spots.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(RhymeColors.SurfaceElevated)
                                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_map_pin),
                                        contentDescription = null,
                                        tint = RhymeColors.RhymeBlue,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text("Your personal world map awaits", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                                    Text(
                                        "Search any café, town, or landmark above, long-press anywhere on the map to drop a pin, or import from links & screenshots.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RhymeColors.InkSecondary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    RhymePrimaryPillButton(
                                        text = "Import or Add Places",
                                        backgroundColor = RhymeColors.RhymeBlue,
                                        onClick = onOpenAddImport
                                    )
                                }
                            }
                        }

                        items(folders, key = { "folder_${it.id}" }) { folder ->
                            val folderLists = lists.filter { it.folderId == folder.id }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(RhymeColors.SurfaceElevated)
                                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClickable { onToggleFolder(folder.id) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(painter = painterResource(R.drawable.ic_folder_closed), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(20.dp))
                                        Text(folder.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                        Text("(${folderLists.size})", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkTertiary)
                                    }
                                    Icon(
                                        imageVector = if (folder.isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = RhymeColors.InkSecondary
                                    )
                                }
                                if (folder.isExpanded) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        folderLists.forEach { spotList ->
                                            val count = spots.count { spotList.id in it.listIds }
                                            SpotListCardRow(
                                                list = spotList,
                                                spotCount = count,
                                                onClick = { onOpenList(spotList.id) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val validFolderIds = folders.map { it.id }.toSet()
                        val standaloneLists = lists.filter { it.folderId == null || it.folderId !in validFolderIds }
                        items(standaloneLists, key = { "list_${it.id}" }) { spotList ->
                            val count = spots.count { spotList.id in it.listIds }
                            SpotListCardRow(
                                list = spotList,
                                spotCount = count,
                                onClick = { onOpenList(spotList.id) }
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showCreateListDialog = true },
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("+ New List")
                                }
                                OutlinedButton(
                                    onClick = { showCreateFolderDialog = true },
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("+ Folder")
                                }
                                OutlinedButton(
                                    onClick = { showJoinListCodeDialog = true },
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Join Code")
                                }
                            }
                        }
                    }

                    "Unsorted" -> {
                        if (unsortedSpots.isNotEmpty()) {
                            item {
                                RhymePrimaryPillButton(
                                    text = "Auto-sort your spots",
                                    backgroundColor = RhymeColors.RhymeBlue,
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_sparkle_ai),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = { showAutoSortSheet = true },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            item {
                                Text(
                                    "Everything is organized! New places saved without choosing a list will wait here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RhymeColors.InkSecondary,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        }
                        items(unsortedSpots, key = { "unsorted_${it.id}" }) { spot ->
                            SpotRowItem(spot = spot, onClick = { onSpotClick(spot) })
                        }
                    }

                    "History" -> {
                        if (importHistory.isEmpty()) {
                            item {
                                Text(
                                    "Links, screenshots, and notes you import will appear here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RhymeColors.InkSecondary,
                                    modifier = Modifier.padding(vertical = 20.dp)
                                )
                            }
                        }
                        items(importHistory, key = { "hist_${it.id}" }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(RhymeColors.SurfaceElevated)
                                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                    Text(
                                        "Saved from ${item.sourceType.displayName} · ${item.spotIds.size} spots · ${item.timestampText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RhymeColors.InkSecondary
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_history_clock),
                                    contentDescription = null,
                                    tint = RhymeColors.RhymeBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    "Nearby" -> {
                        val anchorSpot = filteredSpots.firstOrNull()
                        if (anchorSpot == null) {
                            item {
                                Text(
                                    "Save at least 2 places to view proximity distances between your pins.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RhymeColors.InkSecondary,
                                    modifier = Modifier.padding(vertical = 20.dp)
                                )
                            }
                        } else {
                            item {
                                Text(
                                    "Saved spots ordered by distance from ${anchorSpot.name} (${anchorSpot.city})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RhymeColors.InkSecondary
                                )
                            }
                            val sortedByProximity = filteredSpots.sortedBy {
                                SmartLocationParser.haversineMeters(anchorSpot.lat, anchorSpot.lng, it.lat, it.lng)
                            }
                            items(sortedByProximity, key = { "near_${it.id}" }) { spot ->
                                val meters = if (spot.id == anchorSpot.id) 0 else SmartLocationParser.haversineMeters(anchorSpot.lat, anchorSpot.lng, spot.lat, spot.lng)
                                val distTxt = if (meters == 0) "Anchor" else UnitFormatters.formatMeters(meters, useMetricUnits)
                                SpotRowItem(spot = spot, trailingBadge = distTxt, onClick = { onSpotClick(spot) })
                            }
                        }
                    }

                    else -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${filteredSpots.size} places saved", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(RhymeColors.SurfaceMuted)
                                        .bouncyClickable(haptic = true) { showSortSheet = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Sort: $sortOrder", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue)
                                }
                            }
                        }
                        items(filteredSpots, key = { "saved_${it.id}" }) { spot ->
                            SpotRowItem(spot = spot, onClick = { onSpotClick(spot) })
                        }
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        RelaxSelectionSheet(
            title = "Sort Saved Spots",
            options = listOf(
                SheetOptionItem("Recent", "Most Recently Saved", "Newest discoveries first", R.drawable.ic_history_clock),
                SheetOptionItem("A-Z", "Alphabetical (A – Z)", "Order places by name", R.drawable.ic_bullet_list),
                SheetOptionItem("Rating", "Highest Rated", "Top rated spots first", R.drawable.ic_star_filled)
            ),
            selectedValue = sortOrder,
            onSelect = { sortOrder = it },
            onDismiss = { showSortSheet = false }
        )
    }

    if (showCreateListDialog) {
        var listName by remember { mutableStateOf("") }
        var selectedFolderId by remember { mutableStateOf<String?>(folders.firstOrNull()?.id) }
        AlertDialog(
            onDismissRequest = { showCreateListDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("Create New List", color = RhymeColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = listName,
                        onValueChange = { listName = it },
                        placeholder = { Text("e.g. Lisbon Specialty Coffee") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (folders.isNotEmpty()) {
                        Text("Optional Folder", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedFolderId == null,
                                    onClick = { selectedFolderId = null },
                                    label = { Text("None") }
                                )
                            }
                            items(folders) { f ->
                                FilterChip(
                                    selected = selectedFolderId == f.id,
                                    onClick = { selectedFolderId = f.id },
                                    label = { Text(f.name) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (listName.isNotBlank()) {
                            onCreateList(listName, selectedFolderId)
                            showCreateListDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Create List")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateListDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("New Folder", color = RhymeColors.InkPrimary) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    placeholder = { Text("e.g. Europe Summer") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            onCreateFolder(folderName)
                            showCreateFolderDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showJoinListCodeDialog) {
        val ctx = LocalContext.current
        var codeText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinListCodeDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("Import Shared Code", color = RhymeColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste a Relax List (RLXL-...) or Trip (RLXT-...) share code or link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                    OutlinedTextField(
                        value = codeText,
                        onValueChange = { codeText = it },
                        placeholder = { Text("RLXL-... or relax://join?code=...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
                            if (!clip.isNullOrBlank()) codeText = clip
                        }
                    ) {
                        Text("Paste from Clipboard", color = RhymeColors.RhymeBlue)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onJoinShareCode(codeText)) {
                            showJoinListCodeDialog = false
                        } else {
                            onShowToast("Invalid Relax share code")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinListCodeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAutoSortSheet) {
        val proposals = remember(unsortedSpots, lists) {
            mutableStateListOf<AutoSortProposal>().apply {
                addAll(SmartLocationParser.proposeAutoSort(unsortedSpots, lists, spots))
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showAutoSortSheet = false },
            containerColor = RhymeColors.SurfaceWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text("Auto-sort your spots", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Nothing changes until you confirm. Tap any row to include or skip.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(proposals.indices.toList()) { idx ->
                        val prop = proposals[idx]
                        val sp = spots.find { it.id == prop.spotId } ?: return@items
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(RhymeColors.SurfaceElevated)
                                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                                .bouncyClickable(haptic = true) {
                                    proposals[idx] = prop.copy(isAccepted = !prop.isAccepted)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SpotImageThumbnail(sp.imageUrl, sp.category, 12.dp, Modifier.size(48.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sp.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                Text(
                                    "→ ${prop.targetListName}" + if (prop.isNewList) " (New)" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RhymeColors.RhymeBlue
                                )
                                Text(prop.reason, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            }
                            Icon(
                                imageVector = if (prop.isAccepted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (prop.isAccepted) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                RhymePrimaryPillButton(
                    text = "Apply (${proposals.count { it.isAccepted }})",
                    backgroundColor = RhymeColors.RhymeBlue,
                    onClick = {
                        onApplyAutoSort(proposals.toList())
                        showAutoSortSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListDetailView(
    list: SpotList,
    listSpots: List<Spot>,
    mapStyle: MapTileStyle,
    useMetricUnits: Boolean = true,
    onMapStyleChange: (MapTileStyle) -> Unit,
    onLongPressMapLocation: (Double, Double) -> Unit,
    onBack: () -> Unit,
    onSpotClick: (Spot) -> Unit,
    onAddClick: () -> Unit,
    onGenerateShareCode: () -> String,
    onDeleteList: () -> Unit,
    onSaveWorldwideSpot: (Spot) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedCity by remember { mutableStateOf("All") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showShareSheet by remember { mutableStateOf(false) }
    var quickAddQuery by remember { mutableStateOf("") }
    var quickResults by remember { mutableStateOf<List<Spot>>(emptyList()) }

    LaunchedEffect(quickAddQuery) {
        val q = quickAddQuery.trim()
        if (q.length < 2) {
            quickResults = emptyList()
            return@LaunchedEffect
        }
        delay(320)
        quickResults = WorldPlacesService.searchPlacesWorldwide(q, limit = 5)
    }

    val cityGroups = remember(listSpots) { listSpots.groupBy { it.city } }
    val visibleSpots = remember(listSpots, selectedCity, selectedCategory) {
        listSpots.filter {
            (selectedCity == "All" || it.city == selectedCity) &&
                (selectedCategory == "All" || it.category.pluralLabel == selectedCategory)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(RhymeColors.BackgroundLight)) {
        RhymeMapView(
            spots = visibleSpots,
            mapStyle = mapStyle,
            onMapStyleChange = onMapStyleChange,
            onSpotClick = onSpotClick,
            onLongPressMapLocation = onLongPressMapLocation,
            useMetricUnits = useMetricUnits,
            showRecenterButton = true,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.36f)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(RhymeColors.SurfaceWhite)
                    .bouncyClickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(RhymeColors.SurfaceWhite)
                        .bouncyClickable(haptic = true) { showShareSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = "Share List Code",
                        tint = RhymeColors.InkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(RhymeColors.SurfaceWhite)
                        .bouncyClickable(haptic = true, onClick = onDeleteList),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trash_fill),
                        contentDescription = "Delete List",
                        tint = RhymeColors.DangerRed,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.68f)
                .shadow(22.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(RhymeColors.SurfaceWhite)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpotImageThumbnail(list.coverUrl, SpotCategory.RESTAURANT, 16.dp, Modifier.size(64.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(list.name, style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    CollaboratorAvatarRow(collaborators = list.collaborators, onAddClick = { showShareSheet = true })
                }
                Text("${listSpots.size} Spots", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkSecondary)
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = quickAddQuery,
                onValueChange = { quickAddQuery = it },
                placeholder = { Text("Add any place in the world to ${list.name}...", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (quickResults.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickResults, key = { it.id }) { res ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(RhymeColors.RhymeBlueSoft)
                                .bouncyClickable(haptic = true) {
                                    onSaveWorldwideSpot(res)
                                    quickAddQuery = ""
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = RhymeColors.RhymeBlueDark, modifier = Modifier.size(16.dp))
                            Text("${res.name} · ${res.city}", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlueDark)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    CityCountPill("All", null, selectedCity == "All") { selectedCity = "All" }
                }
                items(cityGroups.entries.toList()) { (city, cSpots) ->
                    CityCountPill(city, cSpots.size, selectedCity == city) { selectedCity = city }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cats = listOf("All") + listSpots.map { it.category.pluralLabel }.distinct()
                items(cats) { c ->
                    val active = selectedCategory == c
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
                            .bouncyClickable(haptic = true) { selectedCategory = c }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(c, style = MaterialTheme.typography.labelMedium, color = if (active) RhymeColors.DarkPillContent else RhymeColors.InkSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleSpots, key = { it.id }) { sp ->
                    SpotRowItem(spot = sp, onClick = { onSpotClick(sp) })
                }
            }
        }

        FloatingActionButton(
            onClick = onAddClick,
            containerColor = RhymeColors.DarkPill,
            contentColor = RhymeColors.DarkPillContent,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 22.dp, bottom = 92.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add Spot")
        }
    }

    if (showShareSheet) {
        val shareCode = remember(list, listSpots) { onGenerateShareCode() }
        val deepLink = "relax://join?code=$shareCode"
        ModalBottomSheet(
            onDismissRequest = { showShareSheet = false },
            containerColor = RhymeColors.SurfaceWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Share \"${list.name}\"", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                Text(
                    "Anyone with Relax can paste this self-contained code to import all ${listSpots.size} places and coordinates instantly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceMuted)
                        .padding(14.dp)
                ) {
                    Text(
                        text = shareCode,
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Relax List Share Code", shareCode))
                            onShowToast("Copied list share code!")
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy Code")
                    }
                    Button(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Import my \"${list.name}\" list (${listSpots.size} spots) in Relax!\n\nLink: $deepLink\n\nCode:\n$shareCode"
                                )
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(send, "Share Relax List"))
                            }.onFailure {
                                onShowToast("Could not open share sheet")
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Share List")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun CityCountPill(city: String, count: Int?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
            .bouncyClickable(haptic = true, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(city, style = MaterialTheme.typography.labelLarge, color = if (selected) RhymeColors.DarkPillContent else RhymeColors.InkPrimary)
        if (count != null) {
            Text(
                "$count",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) RhymeColors.DarkPillContent.copy(alpha = 0.75f) else RhymeColors.InkSecondary
            )
        }
    }
}

@Composable
private fun SpotListCardRow(
    list: SpotList,
    spotCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(RhymeColors.SurfaceWhite)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
            .bouncyClickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SpotImageThumbnail(list.coverUrl, SpotCategory.ATTRACTIONS, 12.dp, Modifier.size(54.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(list.name, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
            Text(
                text = "$spotCount spots · ${list.subtitle}",
                style = MaterialTheme.typography.bodySmall,
                color = RhymeColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
    }
}

@Composable
fun SpotRowItem(
    spot: Spot,
    trailingBadge: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(RhymeColors.SurfaceWhite)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
            .bouncyClickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SpotImageThumbnail(spot.imageUrl, spot.category, 12.dp, Modifier.size(58.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = spot.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = RhymeColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                CategoryBadgePill(category = spot.category)
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${spot.city}, ${spot.country} · ${spot.description}",
                style = MaterialTheme.typography.bodySmall,
                color = RhymeColors.InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingBadge != null) {
            Text(trailingBadge, style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlue)
        } else if (spot.countryCode.isNotBlank()) {
            CountryIsoBadge(spot.countryCode)
        }
    }
}
