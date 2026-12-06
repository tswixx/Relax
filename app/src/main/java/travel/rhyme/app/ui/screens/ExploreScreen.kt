package travel.rhyme.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import travel.rhyme.app.R
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.CaveatFamily
import travel.rhyme.app.ui.theme.RhymeColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class VaultFilterTab(val label: String) {
    ALL("All Saved"),
    VIDEOS("Videos"),
    LINKS("Posts & Links"),
    SCREENSHOTS("Screenshots"),
    NOTES("Notes")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    savedInputs: List<SavedInputItem>,
    trips: List<Trip>,
    allSpots: List<Spot>,
    onOpenTrip: (String) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onOpenImportSheet: () -> Unit,
    onSaveDirectLinkOrNote: (rawInput: String, title: String, tripId: String?) -> Unit,
    onSavePickedMedia: (uris: List<Uri>, caption: String, tripId: String?, isVideo: Boolean) -> Unit,
    onAssignToTrip: (inputId: String, tripId: String?) -> Unit,
    onDeleteInput: (inputId: String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val spotMap = remember(allSpots) { allSpots.associateBy { it.id } }
    val tripMap = remember(trips) { trips.associateBy { it.id } }

    var selectedTripFilterId by remember { mutableStateOf<String?>(null) }
    var activeFilter by remember { mutableStateOf(VaultFilterTab.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }

    var showTripFilterSheet by remember { mutableStateOf(false) }
    var showQuickAddSheet by remember { mutableStateOf(false) }
    var activeViewingItemId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(trips) {
        if (selectedTripFilterId != null && trips.none { it.id == selectedTripFilterId }) {
            selectedTripFilterId = null
        }
    }

    val tripFiltered = remember(savedInputs, selectedTripFilterId) {
        if (selectedTripFilterId == null) savedInputs
        else savedInputs.filter { it.tripId == selectedTripFilterId }
    }

    val filteredItems = remember(tripFiltered, activeFilter, searchQuery) {
        tripFiltered.filter { item ->
            val matchesKind = when (activeFilter) {
                VaultFilterTab.ALL -> true
                VaultFilterTab.VIDEOS -> item.kind == SavedInputKind.VIDEO
                VaultFilterTab.LINKS -> item.kind == SavedInputKind.SOCIAL_POST || item.kind == SavedInputKind.WEB_LINK
                VaultFilterTab.SCREENSHOTS -> item.kind == SavedInputKind.SCREENSHOT
                VaultFilterTab.NOTES -> item.kind == SavedInputKind.NOTE
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isBlank() ||
                item.title.contains(q, true) ||
                item.captionOrBody.contains(q, true) ||
                item.city.contains(q, true) ||
                item.country.contains(q, true) ||
                item.authorOrDomain.contains(q, true) ||
                item.originalUrl.contains(q, true)
            matchesKind && matchesQuery
        }
    }

    val viewingItem = remember(savedInputs, activeViewingItemId) {
        savedInputs.find { it.id == activeViewingItemId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RhymeColors.BackgroundLight)
            .statusBarsPadding()
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Your Trip Vault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = RhymeColors.InkPrimary
                )
                Text(
                    text = if (savedInputs.isEmpty()) {
                        "Videos, posts, links, notes & screenshots you've saved"
                    } else {
                        "${savedInputs.size} saved item${if (savedInputs.size == 1) "" else "s"} across your trips"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, CircleShape)
                        .bouncyClickable(haptic = true) {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search_glass),
                        contentDescription = "Search Vault",
                        tint = RhymeColors.InkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(RhymeColors.RhymeBlue)
                        .bouncyClickable(haptic = true) { showQuickAddSheet = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                    Text("Add", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        AnimatedVisibility(visible = showSearchBar) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search your saved videos, links, notes or cities...") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search_glass),
                        contentDescription = null,
                        tint = RhymeColors.InkSecondary,
                        modifier = Modifier.size(17.dp)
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
                    unfocusedBorderColor = RhymeColors.BorderSubtle,
                    focusedContainerColor = RhymeColors.SurfaceWhite,
                    unfocusedContainerColor = RhymeColors.SurfaceWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        // Trip Scope Selector + Media Type Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trips.isNotEmpty()) {
                item {
                    val selectedTripName = tripMap[selectedTripFilterId]?.title ?: "All Trips"
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selectedTripFilterId != null) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceWhite)
                            .border(
                                1.dp,
                                if (selectedTripFilterId != null) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                RoundedCornerShape(20.dp)
                            )
                            .bouncyClickable(haptic = true) { showTripFilterSheet = true }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tab_trip),
                            contentDescription = null,
                            tint = RhymeColors.RhymeBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = selectedTripName,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selectedTripFilterId != null) RhymeColors.RhymeBlueDark else RhymeColors.InkPrimary,
                            maxLines = 1
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = RhymeColors.InkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            items(VaultFilterTab.entries) { tab ->
                val selected = activeFilter == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
                        .bouncyClickable(haptic = true) { activeFilter = tab }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) RhymeColors.DarkPillContent else RhymeColors.InkSecondary
                    )
                }
            }
        }

        if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(28.dp))
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(RhymeColors.RhymeBlueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tab_reels_selected),
                            contentDescription = null,
                            tint = RhymeColors.RhymeBlue,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = if (savedInputs.isEmpty()) "Nothing in your Vault yet" else "No saved items match this filter",
                        style = MaterialTheme.typography.titleLarge,
                        color = RhymeColors.InkPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (savedInputs.isEmpty()) {
                            "Every TikTok, Instagram reel, YouTube guide, Google Maps link, screenshot, clip, or note you add for your trips lives right here for easy viewing anytime."
                        } else {
                            "Try switching the trip or category filter above, or add a new video, post, link, or note."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = RhymeColors.InkSecondary,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (savedInputs.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    activeFilter = VaultFilterTab.ALL
                                    selectedTripFilterId = null
                                    searchQuery = ""
                                },
                                shape = RoundedCornerShape(22.dp)
                            ) {
                                Text("Show All")
                            }
                        }
                        RhymePrimaryPillButton(
                            text = "Add Video, Link or Note",
                            backgroundColor = RhymeColors.RhymeBlue,
                            onClick = { showQuickAddSheet = true }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredItems, key = { it.id }) { item ->
                    val linkedTrip = item.tripId?.let { tripMap[it] }
                    val matchedSpots = item.spotIds.mapNotNull { spotMap[it] }

                    SavedVaultItemCard(
                        item = item,
                        linkedTrip = linkedTrip,
                        matchedSpots = matchedSpots,
                        onOpenViewer = { activeViewingItemId = item.id },
                        onOpenExternalUrl = {
                            if (item.originalUrl.isNotBlank()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.originalUrl)))
                                }.onFailure {
                                    onShowToast("Could not open link")
                                }
                            }
                        },
                        onOpenTrip = { linkedTrip?.let { onOpenTrip(it.id) } },
                        onSpotClick = onSpotClick
                    )
                }
            }
        }
    }

    if (showTripFilterSheet) {
        val options = buildList {
            add(SheetOptionItem<String?>(null, "All Trips & Saved Items", "${savedInputs.size} total items in your Vault", R.drawable.ic_globe_outline))
            trips.forEach { t ->
                val count = savedInputs.count { it.tripId == t.id }
                add(SheetOptionItem<String?>(t.id, t.title, "${t.destination} · $count saved item(s)", R.drawable.ic_tab_trip))
            }
        }
        RelaxSelectionSheet(
            title = "Filter Vault by Trip",
            options = options,
            selectedValue = selectedTripFilterId,
            onSelect = { selectedTripFilterId = it },
            onDismiss = { showTripFilterSheet = false }
        )
    }

    if (showQuickAddSheet) {
        VaultQuickAddModalSheet(
            trips = trips,
            defaultTripId = selectedTripFilterId,
            onDismiss = { showQuickAddSheet = false },
            onSaveLinkOrNote = { raw, title, tripId ->
                onSaveDirectLinkOrNote(raw, title, tripId)
                showQuickAddSheet = false
            },
            onSavePickedMedia = { uris, caption, tripId, isVideo ->
                onSavePickedMedia(uris, caption, tripId, isVideo)
                showQuickAddSheet = false
            },
            onOpenFullSpotExtractor = {
                showQuickAddSheet = false
                onOpenImportSheet()
            }
        )
    }

    viewingItem?.let { item ->
        SavedVaultDetailViewerSheet(
            item = item,
            trips = trips,
            linkedTrip = item.tripId?.let { tripMap[it] },
            matchedSpots = item.spotIds.mapNotNull { spotMap[it] },
            onDismiss = { activeViewingItemId = null },
            onOpenExternalUrl = {
                if (item.originalUrl.isNotBlank()) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.originalUrl)))
                    }.onFailure {
                        onShowToast("Could not open link")
                    }
                }
            },
            onAssignToTrip = { newTripId -> onAssignToTrip(item.id, newTripId) },
            onOpenTrip = { tripId ->
                activeViewingItemId = null
                onOpenTrip(tripId)
            },
            onSpotClick = { sp ->
                activeViewingItemId = null
                onSpotClick(sp)
            },
            onCopyContent = { textToCopy ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Saved Vault Item", textToCopy))
                onShowToast("Copied to clipboard")
            },
            onDelete = {
                activeViewingItemId = null
                onDeleteInput(item.id)
            }
        )
    }
}

@Composable
private fun SavedVaultItemCard(
    item: SavedInputItem,
    linkedTrip: Trip?,
    matchedSpots: List<Spot>,
    onOpenViewer: () -> Unit,
    onOpenExternalUrl: () -> Unit,
    onOpenTrip: () -> Unit,
    onSpotClick: (Spot) -> Unit
) {
    val dateText = remember(item.createdAt) {
        runCatching {
            Instant.ofEpochMilli(item.createdAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        }.getOrDefault("")
    }

    val hasPlayableStream = item.videoStreamUrl.isNotBlank()
    val hasVisualCover = item.thumbnailOrImageUri.isNotBlank() || hasPlayableStream

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x14000000))
            .clip(RoundedCornerShape(24.dp))
            .background(if (item.kind == SavedInputKind.NOTE && !hasVisualCover) RhymeColors.WarmNoteBg else RhymeColors.SurfaceWhite)
            .border(
                1.dp,
                if (item.kind == SavedInputKind.NOTE && !hasVisualCover) RhymeColors.WarmNoteBorder else RhymeColors.BorderSubtle,
                RoundedCornerShape(24.dp)
            )
            .bouncyClickable(onClick = onOpenViewer)
    ) {
        if (hasPlayableStream) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp)
                    .background(Color(0xFF0B0F17))
            ) {
                InlineVaultVideoPlayer(
                    streamUri = item.videoStreamUrl,
                    posterUri = item.thumbnailOrImageUri,
                    autoPlay = false,
                    modifier = Modifier.fillMaxSize()
                )
                KindBadgePill(
                    kind = item.kind,
                    sourceLabel = item.sourceType.displayName,
                    brandLogoRes = item.sourceType.brandLogoRes(),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                )
            }
        } else if (hasVisualCover) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (item.kind == SavedInputKind.SCREENSHOT) 210.dp else 182.dp)
                    .background(RhymeColors.SurfaceMuted)
            ) {
                AsyncImage(
                    model = item.thumbnailOrImageUri,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0x44000000),
                                0.55f to Color.Transparent,
                                1f to Color(0x88000000)
                            )
                        )
                )
                KindBadgePill(
                    kind = item.kind,
                    sourceLabel = item.sourceType.displayName,
                    brandLogoRes = item.sourceType.brandLogoRes(),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                )

                if (item.kind == SavedInputKind.VIDEO && item.originalUrl.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0xBB0F172A))
                            .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                            .bouncyClickable(haptic = true, onClick = onOpenExternalUrl),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Watch Video", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }

                if (item.extraImageUris.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC0F172A))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "+${item.extraImageUris.size} more",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!hasVisualCover) {
                        KindBadgePill(kind = item.kind, sourceLabel = item.sourceType.displayName)
                    }
                    if (item.city.isNotBlank()) {
                        if (item.countryCode.isNotBlank()) {
                            CountryIsoBadge(item.countryCode)
                        }
                        Text(
                            text = item.city,
                            style = MaterialTheme.typography.labelMedium,
                            color = RhymeColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (item.authorOrDomain.isNotBlank()) {
                        Text(
                            text = item.authorOrDomain,
                            style = MaterialTheme.typography.labelMedium,
                            color = RhymeColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (dateText.isNotBlank()) {
                    Text(dateText, style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary)
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = RhymeColors.InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.captionOrBody.isNotBlank() && !item.captionOrBody.equals(item.title, true)) {
                Text(
                    text = item.captionOrBody,
                    style = if (item.kind == SavedInputKind.NOTE) {
                        MaterialTheme.typography.bodyLarge.copy(fontFamily = CaveatFamily, fontSize = 20.sp)
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    color = RhymeColors.InkSecondary,
                    maxLines = if (item.kind == SavedInputKind.NOTE) 5 else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Linked Trip + Matched Spots + Quick External Open Row
            if (linkedTrip != null || matchedSpots.isNotEmpty() || item.originalUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (linkedTrip != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.RhymeBlueSoft)
                                .bouncyClickable(haptic = true, onClick = onOpenTrip)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tab_trip),
                                contentDescription = null,
                                tint = RhymeColors.RhymeBlue,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = linkedTrip.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = RhymeColors.RhymeBlueDark,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (item.originalUrl.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted)
                                .bouncyClickable(haptic = true, onClick = onOpenExternalUrl)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val bLogo = item.sourceType.brandLogoRes()
                            if (bLogo != null) {
                                Icon(
                                    painter = painterResource(bLogo),
                                    contentDescription = null,
                                    tint = Color.Unspecified,
                                    modifier = Modifier.size(13.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = RhymeColors.InkPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = "Open ${item.sourceType.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RhymeColors.InkPrimary
                            )
                        }
                    }

                    matchedSpots.take(3).forEach { sp ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceElevated)
                                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .bouncyClickable(haptic = true) { onSpotClick(sp) }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_map_pin),
                                contentDescription = null,
                                tint = sp.category.accentColor(),
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = sp.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = RhymeColors.InkPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KindBadgePill(
    kind: SavedInputKind,
    sourceLabel: String,
    brandLogoRes: Int? = null,
    modifier: Modifier = Modifier
) {
    val icon = when (kind) {
        SavedInputKind.VIDEO -> Icons.Rounded.PlayCircle
        SavedInputKind.SOCIAL_POST -> Icons.Rounded.Tag
        SavedInputKind.WEB_LINK -> Icons.Rounded.Link
        SavedInputKind.SCREENSHOT -> Icons.Rounded.Image
        SavedInputKind.NOTE -> Icons.Rounded.Description
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC0F172A))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (brandLogoRes != null) {
            Icon(
                painter = painterResource(brandLogoRes),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(13.dp)
            )
        } else {
            Icon(imageVector = icon, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(13.dp))
        }
        Text(
            text = sourceLabel,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun InlineVaultVideoPlayer(
    streamUri: String,
    posterUri: String,
    autoPlay: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isPlaying by remember(streamUri) { mutableStateOf(autoPlay) }
    var isMuted by remember { mutableStateOf(!autoPlay) }

    val exoPlayer = remember(streamUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(streamUri))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = if (isMuted) 0f else 1f
            prepare()
            playWhenReady = autoPlay
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        exoPlayer.playWhenReady = isPlaying
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> if (isPlaying) exoPlayer.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier.clickable { isPlaying = !isPlaying }
    ) {
        if (posterUri.isNotBlank()) {
            AsyncImage(
                model = posterUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player != exoPlayer) view.player = exoPlayer
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA0F172A))
                    .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(0xAA0F172A))
                .bouncyClickable(haptic = true) { isMuted = !isMuted },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Mute toggle",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedVaultDetailViewerSheet(
    item: SavedInputItem,
    trips: List<Trip>,
    linkedTrip: Trip?,
    matchedSpots: List<Spot>,
    onDismiss: () -> Unit,
    onOpenExternalUrl: () -> Unit,
    onAssignToTrip: (String?) -> Unit,
    onOpenTrip: (String) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onCopyContent: (String) -> Unit,
    onDelete: () -> Unit
) {
    var showAssignTripSheet by remember { mutableStateOf(false) }
    val allImages = remember(item) {
        listOfNotNull(item.thumbnailOrImageUri.takeIf { it.isNotBlank() }) + item.extraImageUris
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RhymeColors.SurfaceWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KindBadgePill(kind = item.kind, sourceLabel = item.sourceType.displayName)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RhymeColors.InkPrimary)
                }
            }

            if (item.videoStreamUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF0B0F17))
                ) {
                    InlineVaultVideoPlayer(
                        streamUri = item.videoStreamUrl,
                        posterUri = item.thumbnailOrImageUri,
                        autoPlay = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (allImages.isNotEmpty()) {
                if (allImages.size == 1) {
                    AsyncImage(
                        model = allImages.first(),
                        contentDescription = item.title,
                        contentScale = if (item.kind == SavedInputKind.SCREENSHOT) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 190.dp, max = 380.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(RhymeColors.SurfaceMuted)
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(allImages) { uriStr ->
                            AsyncImage(
                                model = uriStr,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(240.dp)
                                    .height(310.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(RhymeColors.SurfaceMuted)
                            )
                        }
                    }
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineSmall,
                color = RhymeColors.InkPrimary
            )

            if (item.captionOrBody.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (item.kind == SavedInputKind.NOTE) RhymeColors.WarmNoteBg else RhymeColors.SurfaceElevated)
                        .border(
                            1.dp,
                            if (item.kind == SavedInputKind.NOTE) RhymeColors.WarmNoteBorder else RhymeColors.BorderSubtle,
                            RoundedCornerShape(18.dp)
                        )
                        .padding(14.dp)
                ) {
                    Text(
                        text = item.captionOrBody,
                        style = if (item.kind == SavedInputKind.NOTE) {
                            MaterialTheme.typography.bodyLarge.copy(fontFamily = CaveatFamily, fontSize = 21.sp)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = RhymeColors.InkPrimary
                    )
                }
            }

            // Action Buttons: Open Original Link / Assign Trip / Copy
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (item.originalUrl.isNotBlank()) {
                    Button(
                        onClick = onOpenExternalUrl,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open ${item.sourceType.displayName}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = { showAssignTripSheet = true },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(painter = painterResource(R.drawable.ic_tab_trip), contentDescription = null, tint = RhymeColors.InkPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = linkedTrip?.title ?: "Link to Trip",
                        color = RhymeColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        val payload = item.originalUrl.ifBlank { item.captionOrBody.ifBlank { item.title } }
                        onCopyContent(payload)
                    },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                }
            }

            if (linkedTrip != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(RhymeColors.RhymeBlueSoft)
                        .bouncyClickable(haptic = true) { onOpenTrip(linkedTrip.id) }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Saved for ${linkedTrip.title}", style = MaterialTheme.typography.titleSmall, color = RhymeColors.RhymeBlueDark)
                        Text("${linkedTrip.destination} · Tap to open trip itinerary", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.RhymeBlueDark)
                }
            }

            if (matchedSpots.isNotEmpty()) {
                Text(
                    text = "Places from this ${item.kind.label.lowercase(Locale.US)} (${matchedSpots.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = RhymeColors.InkPrimary
                )
                matchedSpots.forEach { sp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(RhymeColors.SurfaceElevated)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                            .bouncyClickable { onSpotClick(sp) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpotImageThumbnail(sp.imageUrl, sp.category, 10.dp, Modifier.size(46.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sp.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${sp.city}, ${sp.country} · ${sp.category.label}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = RhymeColors.DangerRed)
                ) {
                    Icon(painter = painterResource(R.drawable.ic_trash_fill), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remove from Vault")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showAssignTripSheet) {
        val opts = buildList {
            add(SheetOptionItem<String?>(null, "General Vault (No specific trip)", "Keep in your main Saved Vault", R.drawable.ic_globe_outline))
            trips.forEach { t ->
                add(SheetOptionItem<String?>(t.id, t.title, "${t.destination}, ${t.country}", R.drawable.ic_tab_trip))
            }
        }
        RelaxSelectionSheet(
            title = "Link Item to Trip",
            options = opts,
            selectedValue = item.tripId,
            onSelect = { onAssignToTrip(it) },
            onDismiss = { showAssignTripSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultQuickAddModalSheet(
    trips: List<Trip>,
    defaultTripId: String?,
    onDismiss: () -> Unit,
    onSaveLinkOrNote: (rawInput: String, title: String, tripId: String?) -> Unit,
    onSavePickedMedia: (uris: List<Uri>, caption: String, tripId: String?, isVideo: Boolean) -> Unit,
    onOpenFullSpotExtractor: () -> Unit
) {
    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    var chosenTripId by remember { mutableStateOf(defaultTripId) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSavePickedMedia(listOf(uri), customTitle.ifBlank { textInput }, chosenTripId, true)
        }
    }

    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onSavePickedMedia(uris, customTitle.ifBlank { textInput }, chosenTripId, false)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RhymeColors.SurfaceWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Save to Your Vault", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                    Text("Keep any video, post, link, screenshot or note for your trips", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RhymeColors.InkPrimary)
                }
            }

            if (trips.isNotEmpty()) {
                Text("Link to Trip (optional)", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = chosenTripId == null,
                            onClick = { chosenTripId = null },
                            label = { Text("All / Unassigned") }
                        )
                    }
                    items(trips, key = { it.id }) { t ->
                        FilterChip(
                            selected = chosenTripId == t.id,
                            onClick = { chosenTripId = t.id },
                            label = { Text(t.title) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = customTitle,
                onValueChange = { customTitle = it },
                label = { Text("Title (optional)") },
                placeholder = { Text("e.g. Kyoto Ramen Reel, Flight Confirmation, Packing Note...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Paste a TikTok, Instagram, YouTube, Maps or blog link — or write a trip note...") },
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clip.isNullOrBlank()) textInput = clip
                        }
                    ) {
                        Text("Paste", color = RhymeColors.RhymeBlue, fontWeight = FontWeight.SemiBold)
                    }
                },
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 104.dp)
            )

            RhymePrimaryPillButton(
                text = "Save Link / Note to Vault",
                enabled = textInput.isNotBlank(),
                backgroundColor = RhymeColors.RhymeBlue,
                onClick = { onSaveLinkOrNote(textInput, customTitle, chosenTripId) },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Video")
                }

                OutlinedButton(
                    onClick = {
                        screenshotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Screenshots")
                }
            }

            HorizontalDivider(color = RhymeColors.BorderSubtle)

            TextButton(
                onClick = onOpenFullSpotExtractor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(painter = painterResource(R.drawable.ic_location_scan), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Also extract & pin places onto your map →", color = RhymeColors.RhymeBlue)
            }
        }
    }
}
