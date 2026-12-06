package travel.rhyme.app.ui.screens

import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import travel.rhyme.app.data.SmartLocationParser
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
    onOpenList: (String?) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onCreateList: (String, String?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onToggleFolder: (String) -> Unit,
    onApplyAutoSort: (List<AutoSortProposal>) -> Unit,
    onOpenAddImport: () -> Unit
) {
    // If a specific SpotList is open, render the ListDetailScreen (matching ImportMapsList.mp4 00:25 "Tokyo Eats")
    val openList = lists.find { it.id == selectedListId }
    if (openList != null) {
        ListDetailView(
            list = openList,
            listSpots = spots.filter { openList.id in it.listIds },
            onBack = { onOpenList(null) },
            onSpotClick = onSpotClick,
            onAddClick = onOpenAddImport
        )
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeSubTab by remember { mutableStateOf("Lists") } // Lists, All, Unsorted, History, Nearby
    var sortOrder by remember { mutableStateOf("Recent") } // Recent, A-Z, Most Spots
    var isSheetExpanded by remember { mutableStateOf(false) }

    var showCreateListDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showAutoSortSheet by remember { mutableStateOf(false) }

    val unsortedSpots = remember(spots) { spots.filter { it.isUnsorted || it.listIds.isEmpty() } }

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
            else -> base.sortedByDescending { it.createdAt }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-Screen Interactive Spot Map (matching ImportMapsList.mp4 frame 00:22)
        RhymeMapView(
            spots = filteredSpots,
            onSpotClick = onSpotClick,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (isSheetExpanded) 0.25f else 0.46f)
        )

        // Top stats badge over map
        val countriesCount = remember(spots) { spots.map { it.countryCode }.distinct().size }
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .shadow(10.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.95f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(painter = painterResource(R.drawable.ic_rhyme_mark), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(16.dp))
            Text(
                text = "${spots.size} spots · $countriesCount countries",
                style = MaterialTheme.typography.labelLarge,
                color = RhymeColors.InkPrimary
            )
        }

        // Bottom Draggable/Expandable Spots Home Sheet
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(if (isSheetExpanded) 0.84f else 0.62f)
                .animateContentSize()
                .shadow(24.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color.White)
        ) {
            // Grabber handle (tap to expand/collapse sheet)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isSheetExpanded = !isSheetExpanded }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDADCE0))
                )
            }

            // Search Bar + New List / Folder buttons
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
                    placeholder = { Text("Search lists, spots or cities", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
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

                IconButton(
                    onClick = { showCreateListDialog = true },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(RhymeColors.RhymeBlueSoft)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "New List", tint = RhymeColors.RhymeBlue)
                }
            }

            // Sub-tab Pills: Lists | All | Unsorted | Nearby | History
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "Lists" to "Lists (${lists.size})",
                    "All" to "All (${spots.size})",
                    "Unsorted" to "Unsorted (${unsortedSpots.size})",
                    "Nearby" to "Nearby",
                    "History" to "Saved Links"
                )
                items(tabs) { (key, title) ->
                    val selected = activeSubTab == key
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
                            .clickable { activeSubTab = key }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color.White else RhymeColors.InkSecondary
                        )
                    }
                }
            }

            // Sub-tab Content
            LazyColumn(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                when (activeSubTab) {
                    "Lists" -> {
                        // Unsorted AI Auto-Sort Banner if unsorted spots exist
                        if (unsortedSpots.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(RhymeColors.RhymeBlueSoft)
                                        .border(1.dp, RhymeColors.RhymeBlue.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                                        .clickable { showAutoSortSheet = true }
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color.White),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(painter = painterResource(R.drawable.ic_auto_sort), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
                                        }
                                        Column {
                                            Text("Auto-sort ${unsortedSpots.size} unsorted spots", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                            Text("AI suggests a list for each spot · Review first", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                                        }
                                    }
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.RhymeBlue)
                                }
                            }
                        }

                        // Folders + Lists
                        items(folders) { folder ->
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
                                        .clickable { onToggleFolder(folder.id) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(painter = painterResource(R.drawable.ic_folder_closed), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
                                        Text(folder.name, style = MaterialTheme.typography.titleSmall)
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

                        // Unfoldered Lists
                        val standaloneLists = lists.filter { it.folderId == null }
                        items(standaloneLists) { spotList ->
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                    Text("+ New Folder")
                                }
                            }
                        }
                    }

                    "Unsorted" -> {
                        if (unsortedSpots.isNotEmpty()) {
                            item {
                                RhymePrimaryPillButton(
                                    text = "✨ Auto-sort your spots",
                                    backgroundColor = RhymeColors.RhymeBlue,
                                    onClick = { showAutoSortSheet = true },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            item {
                                Text(
                                    "Everything is sorted! New spots saved without a list will wait here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RhymeColors.InkSecondary,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        }
                        items(unsortedSpots) { spot ->
                            SpotRowItem(spot = spot, onClick = { onSpotClick(spot) })
                        }
                    }

                    "History" -> {
                        items(importHistory) { item ->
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
                                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Saved from ${item.sourceType.displayName} · ${item.spotIds.size} spots · ${item.timestampText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RhymeColors.InkSecondary
                                    )
                                }
                                Icon(Icons.Rounded.History, contentDescription = null, tint = RhymeColors.RhymeBlue)
                            }
                        }
                    }

                    "Nearby" -> {
                        item {
                            Text(
                                "Saved spots closest to Rome Historic Center",
                                style = MaterialTheme.typography.labelLarge,
                                color = RhymeColors.InkSecondary
                            )
                        }
                        val sortedByProximity = filteredSpots.sortedBy {
                            SmartLocationParser.haversineMeters(41.895, 12.482, it.lat, it.lng)
                        }
                        items(sortedByProximity) { spot ->
                            val meters = SmartLocationParser.haversineMeters(41.895, 12.482, spot.lat, spot.lng)
                            val distTxt = if (meters >= 1000) "${meters / 1000} km away" else "${meters}m away"
                            SpotRowItem(spot = spot, trailingBadge = distTxt, onClick = { onSpotClick(spot) })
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
                                TextButton(onClick = { sortOrder = if (sortOrder == "Recent") "A-Z" else "Recent" }) {
                                    Text("Sort: $sortOrder")
                                }
                            }
                        }
                        items(filteredSpots) { spot ->
                            SpotRowItem(spot = spot, onClick = { onSpotClick(spot) })
                        }
                    }
                }
            }
        }
    }

    // Create List Dialog
    if (showCreateListDialog) {
        var listName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateListDialog = false },
            containerColor = Color.White,
            title = { Text("Create New List") },
            text = {
                OutlinedTextField(
                    value = listName,
                    onValueChange = { listName = it },
                    placeholder = { Text("e.g. Kyoto Matcha Spots") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (listName.isNotBlank()) {
                            onCreateList(listName, folders.firstOrNull()?.id)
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

    // Create Folder Dialog
    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = Color.White,
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    placeholder = { Text("e.g. Summer Trips 2026") },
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

    // AI Auto-Sort Review Modal Sheet
    if (showAutoSortSheet) {
        val proposals = remember(unsortedSpots, lists) {
            mutableStateListOf<AutoSortProposal>().apply {
                addAll(SmartLocationParser.proposeAutoSort(unsortedSpots, lists, spots))
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showAutoSortSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text("Auto-sort your spots", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Nothing saves until you approve it. Tap the checkmark to include or skip.",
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
                                .clickable {
                                    proposals[idx] = prop.copy(isAccepted = !prop.isAccepted)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SpotImageThumbnail(sp.imageUrl, sp.category, 12.dp, Modifier.size(48.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sp.name, style = MaterialTheme.typography.titleSmall)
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

@Composable
private fun ListDetailView(
    list: SpotList,
    listSpots: List<Spot>,
    onBack: () -> Unit,
    onSpotClick: (Spot) -> Unit,
    onAddClick: () -> Unit
) {
    val context = LocalContext.current
    var selectedCity by remember { mutableStateOf("All") }
    var selectedCategory by remember { mutableStateOf("All") }

    val cityGroups = remember(listSpots) {
        listSpots.groupBy { it.city }
    }
    val visibleSpots = remember(listSpots, selectedCity, selectedCategory) {
        listSpots.filter {
            (selectedCity == "All" || it.city == selectedCity) &&
                (selectedCategory == "All" || it.category.pluralLabel == selectedCategory)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Top Map (matching ImportMapsList.mp4 frame 00:25 "Tokyo Eats")
        RhymeMapView(
            spots = visibleSpots,
            onSpotClick = onSpotClick,
            showRecenterButton = false,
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
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }

            IconButton(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Check out my \"${list.name}\" list (${listSpots.size} spots) on Rhyme!")
                    }
                    context.startActivity(Intent.createChooser(send, "Share List"))
                },
                modifier = Modifier
                    .size(40.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
            ) {
                Icon(Icons.Rounded.IosShare, contentDescription = "Share", modifier = Modifier.size(18.dp))
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.68f)
                .shadow(22.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color.White)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpotImageThumbnail(list.coverUrl, SpotCategory.RESTAURANT, 16.dp, Modifier.size(64.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(list.name, style = MaterialTheme.typography.headlineSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    CollaboratorAvatarRow(collaborators = list.collaborators, onAddClick = {})
                }
                Text("${listSpots.size} Spots", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkSecondary)
            }

            Spacer(modifier = Modifier.height(14.dp))

            // City Filter Pills (matching ImportMapsList.mp4 00:25: All | Tokyo 3 | Osaka 1 | Kyoto 1)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    CityCountPill("All", null, selectedCity == "All") { selectedCity = "All" }
                }
                items(cityGroups.entries.toList()) { (city, cSpots) ->
                    CityCountPill(city, cSpots.size, selectedCity == city) { selectedCity = city }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Category Pills
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cats = listOf("All") + listSpots.map { it.category.pluralLabel }.distinct()
                items(cats) { c ->
                    val active = selectedCategory == c
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
                            .clickable { selectedCategory = c }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(c, style = MaterialTheme.typography.labelMedium, color = if (active) Color.White else RhymeColors.InkSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleSpots) { sp ->
                    SpotRowItem(spot = sp, onClick = { onSpotClick(sp) })
                }
            }
        }

        FloatingActionButton(
            onClick = onAddClick,
            containerColor = RhymeColors.DarkPill,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 22.dp, bottom = 92.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add Spot")
        }
    }
}

@Composable
private fun CityCountPill(city: String, count: Int?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(city, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else RhymeColors.InkPrimary)
        if (count != null) {
            Text(
                "$count",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White.copy(alpha = 0.75f) else RhymeColors.InkSecondary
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
            .background(Color.White)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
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
            .background(Color.White)
            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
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
                text = spot.description,
                style = MaterialTheme.typography.bodySmall,
                color = RhymeColors.InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingBadge != null) {
            Text(trailingBadge, style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlue)
        }
    }
}
