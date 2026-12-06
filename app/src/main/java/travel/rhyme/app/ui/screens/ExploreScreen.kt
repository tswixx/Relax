package travel.rhyme.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import travel.rhyme.app.R
import travel.rhyme.app.data.BundledGeoData
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    reels: List<ExploreReel>,
    isLoadingReels: Boolean,
    allSpots: List<Spot>,
    lists: List<SpotList>,
    geoData: BundledGeoData,
    onRefreshReels: (searchQuery: String, country: String, category: String) -> Unit,
    onAddCustomVideoUrl: (String) -> Unit,
    onToggleLike: (ExploreReel) -> Unit,
    onToggleBookmark: (ExploreReel) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onSaveExtractedSpots: (List<Spot>, String?, String?, String) -> Unit
) {
    val context = LocalContext.current

    var countryFilter by remember { mutableStateOf("All") }
    var typeFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var isMuted by remember { mutableStateOf(true) }

    var showSearchOverlay by remember { mutableStateOf(false) }
    var showCountrySheet by remember { mutableStateOf(false) }
    var showTypeSheet by remember { mutableStateOf(false) }
    var showAddUrlDialog by remember { mutableStateOf(false) }

    var activeExtractReel by remember { mutableStateOf<ExploreReel?>(null) }

    val pagerState = rememberPagerState(pageCount = { reels.size.coerceAtLeast(1) })

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF070A10))) {
        if (isLoadingReels && reels.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(color = RhymeColors.RhymeBlue)
                Text(
                    text = "Pulling live travel videos from social feeds...",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        } else if (reels.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tab_reels_selected),
                    contentDescription = null,
                    tint = RhymeColors.RhymeBlue,
                    modifier = Modifier.size(42.dp)
                )
                Text("No live videos matched that filter", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    "Try another country or topic, or paste any social video URL to add it directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            countryFilter = "All"
                            typeFilter = "All"
                            searchQuery = ""
                            onRefreshReels("", "All", "All")
                        },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Reset Feed", color = Color.White)
                    }
                    Button(
                        onClick = { showAddUrlDialog = true },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                    ) {
                        Text("+ Add Video URL")
                    }
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val reel = reels[page]
                val isCurrentPage = pagerState.currentPage == page

                SocialReelVideoPage(
                    reel = reel,
                    isActivePage = isCurrentPage && activeExtractReel == null,
                    isMuted = isMuted,
                    onToggleMute = { isMuted = !isMuted },
                    onToggleLike = { onToggleLike(reel) },
                    onToggleBookmark = { onToggleBookmark(reel) },
                    onOpenOriginalPost = {
                        if (reel.originalPostUrl.isNotBlank()) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(reel.originalPostUrl)))
                            }
                        }
                    },
                    onExtractPlaces = { activeExtractReel = reel }
                )
            }
        }

        // Top Floating Controls: Country Sheet | Category Sheet | + URL | Search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xD9151C28))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                        .bouncyClickable(haptic = true) { showCountrySheet = true }
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_globe_outline),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (countryFilter == "All") "World" else countryFilter,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xD9151C28))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                        .bouncyClickable(haptic = true) { showTypeSheet = true }
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_filter_circle),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (typeFilter == "All") "Topic" else typeFilter,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xD9151C28))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .bouncyClickable(haptic = true) { showAddUrlDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AddLink, contentDescription = "Add Video URL", tint = Color.White, modifier = Modifier.size(19.dp))
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xD9151C28))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .bouncyClickable(haptic = true) { showSearchOverlay = !showSearchOverlay },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search_glass),
                        contentDescription = "Search Videos",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (isLoadingReels && reels.isNotEmpty()) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                color = RhymeColors.RhymeBlue,
                trackColor = Color.Transparent
            )
        }

        if (showSearchOverlay) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 62.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(RhymeColors.SurfaceWhite)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search social travel videos (e.g. kyoto, alps, cafe)") },
                    trailingIcon = {
                        Row {
                            IconButton(
                                onClick = {
                                    onRefreshReels(searchQuery, countryFilter, typeFilter)
                                    showSearchOverlay = false
                                }
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Run Search", tint = RhymeColors.RhymeBlue)
                            }
                            IconButton(onClick = { showSearchOverlay = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Trending Tags", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkSecondary)
                val popQueries = listOf("japan", "italy", "paris", "iceland", "architecture", "mountains", "streetfood")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    popQueries.forEach { q ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(RhymeColors.RhymeBlueSoft)
                                .bouncyClickable(haptic = true) {
                                    searchQuery = q
                                    onRefreshReels(q, countryFilter, typeFilter)
                                    showSearchOverlay = false
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_flame_orange),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(13.dp)
                            )
                            Text("#$q", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlueDark)
                        }
                    }
                }
            }
        }
    }

    if (showCountrySheet) {
        val countries = listOf("All", "Japan", "Italy", "France", "Spain", "United Kingdom", "Iceland", "Switzerland", "Portugal", "Greece", "Thailand")
        RelaxSelectionSheet(
            title = "Filter Videos by Destination",
            options = countries.map { c ->
                SheetOptionItem(
                    value = c,
                    title = if (c == "All") "Worldwide Feed" else c,
                    subtitle = if (c == "All") "Live social travel videos across all countries" else "Pull social videos tagged #$c",
                    iconRes = R.drawable.ic_globe_outline
                )
            },
            selectedValue = countryFilter,
            onSelect = { chosen ->
                countryFilter = chosen
                onRefreshReels(searchQuery, chosen, typeFilter)
            },
            onDismiss = { showCountrySheet = false }
        )
    }

    if (showTypeSheet) {
        val categories = listOf("All", "Travel", "Food", "Nature", "Attractions")
        RelaxSelectionSheet(
            title = "Video Topic",
            options = categories.map { cat ->
                SheetOptionItem(
                    value = cat,
                    title = if (cat == "All") "All Travel Topics" else cat,
                    subtitle = "Live creator videos",
                    iconRes = R.drawable.ic_tab_reels_selected
                )
            },
            selectedValue = typeFilter,
            onSelect = { chosen ->
                typeFilter = chosen
                onRefreshReels(searchQuery, countryFilter, chosen)
            },
            onDismiss = { showTypeSheet = false }
        )
    }

    if (showAddUrlDialog) {
        var customUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddUrlDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("Add Social Video URL", color = RhymeColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste a TikTok, YouTube Shorts, Mastodon, Reddit, or direct .mp4 travel link to add it to your Videos feed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (customUrl.isNotBlank()) {
                            onAddCustomVideoUrl(customUrl.trim())
                            showAddUrlDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Add Video")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddUrlDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Live Place Extraction Sheet for the active video!
    activeExtractReel?.let { reel ->
        var isExtracting by remember(reel.id) { mutableStateOf(true) }
        val matchedSpots = remember(reel.id) { mutableStateListOf<Spot>() }
        val selectedIds = remember(reel.id) { mutableStateListOf<String>() }
        var showChooseListSheet by remember { mutableStateOf(false) }

        LaunchedEffect(reel.id) {
            isExtracting = true
            val inputForGeocode = buildString {
                append(reel.caption)
                if (reel.city.isNotBlank() && reel.city != "Worldwide") append("\n${reel.city}, ${reel.country}")
            }
            val (_, spots) = SmartLocationParser.extractSpotsFromAnyInput(
                rawInput = inputForGeocode,
                sourceType = SourceType.EXPLORE,
                geoData = geoData,
                existingCatalog = allSpots
            )
            matchedSpots.clear()
            matchedSpots.addAll(spots)
            selectedIds.clear()
            selectedIds.addAll(spots.map { it.id })
            isExtracting = false
        }

        ModalBottomSheet(
            onDismissRequest = { activeExtractReel = null },
            containerColor = RhymeColors.SurfaceWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Places in this video", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                        Text(
                            text = if (isExtracting) "Matching locations from video caption..." else "${matchedSpots.size} real location(s) matched",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )
                    }
                    if (!isExtracting && matchedSpots.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                if (selectedIds.size == matchedSpots.size) selectedIds.clear()
                                else {
                                    selectedIds.clear()
                                    selectedIds.addAll(matchedSpots.map { it.id })
                                }
                            }
                        ) {
                            Text(
                                text = if (selectedIds.size == matchedSpots.size) "Unselect" else "Select All",
                                color = RhymeColors.RhymeBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SpotImageThumbnail(reel.coverUrl, SpotCategory.ATTRACTIONS, 12.dp, Modifier.size(52.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(reel.caption, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${reel.sourcePlatform} · ${reel.creatorHandle}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isExtracting) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = RhymeColors.RhymeBlue)
                    }
                } else if (matchedSpots.isEmpty()) {
                    Text(
                        "This clip didn't mention a specific city or venue name in its caption. Try searching the place in the Spots tab!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RhymeColors.InkSecondary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 290.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(matchedSpots) { index, spot ->
                            val checked = spot.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bouncyClickable(haptic = true) {
                                        if (checked) selectedIds.remove(spot.id) else selectedIds.add(spot.id)
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(modifier = Modifier.size(54.dp)) {
                                    SpotImageThumbnail(spot.imageUrl, spot.category, 12.dp, Modifier.fillMaxSize())
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(RhymeColors.DarkPill),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("${index + 1}", color = RhymeColors.DarkPillContent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSpotClick(spot) }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(spot.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        CategoryBadgePill(spot.category)
                                    }
                                    Text("${spot.city}, ${spot.country} · ${spot.description}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 2)
                                }

                                Icon(
                                    imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (checked) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (lists.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showChooseListSheet = true },
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add to List")
                            }
                        }

                        RhymePrimaryPillButton(
                            text = "Save Spots",
                            badgeCount = selectedIds.size,
                            enabled = selectedIds.isNotEmpty(),
                            backgroundColor = RhymeColors.RhymeBlue,
                            onClick = {
                                val chosen = matchedSpots.filter { it.id in selectedIds }
                                val listTitle = if (reel.city != "Worldwide") "${reel.city} Video Spots" else "Saved Video Spots"
                                onSaveExtractedSpots(chosen, null, listTitle, reel.caption.take(50))
                                activeExtractReel = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (showChooseListSheet) {
                RelaxSelectionSheet(
                    title = "Add Video Spots to List",
                    options = lists.map { l ->
                        SheetOptionItem(l.id, l.name, l.subtitle, R.drawable.ic_bookmark_filled)
                    },
                    selectedValue = null,
                    onSelect = { chosenListId ->
                        val chosen = matchedSpots.filter { it.id in selectedIds }
                        onSaveExtractedSpots(chosen, chosenListId, null, reel.caption.take(50))
                        activeExtractReel = null
                    },
                    onDismiss = { showChooseListSheet = false }
                )
            }
        }
    }
}

@Composable
private fun SocialReelVideoPage(
    reel: ExploreReel,
    isActivePage: Boolean,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenOriginalPost: () -> Unit,
    onExtractPlaces: () -> Unit
) {
    val context = LocalContext.current
    var isPausedManually by remember(reel.id) { mutableStateOf(false) }
    var isFastForward2x by remember { mutableStateOf(false) }
    var playbackProgress by remember { mutableFloatStateOf(0f) }

    val hasPlayableStream = reel.videoStreamUrl.isNotBlank()

    val exoPlayer = remember(reel.id, reel.videoStreamUrl) {
        if (!hasPlayableStream) null
        else ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(reel.videoStreamUrl))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = if (isMuted) 0f else 1f
            prepare()
        }
    }

    LaunchedEffect(exoPlayer, isActivePage, isPausedManually) {
        exoPlayer?.playWhenReady = isActivePage && !isPausedManually
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(exoPlayer, isFastForward2x) {
        exoPlayer?.playbackParameters = PlaybackParameters(if (isFastForward2x) 2.0f else 1.0f)
    }

    LaunchedEffect(exoPlayer, isActivePage) {
        if (exoPlayer != null && isActivePage) {
            while (true) {
                val dur = exoPlayer.duration.coerceAtLeast(1L)
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                playbackProgress = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                delay(200)
            }
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer?.release() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(reel.id) {
                detectTapGestures(
                    onTap = { isPausedManually = !isPausedManually },
                    onPress = {
                        val releasedQuickly = withTimeoutOrNull(260) { tryAwaitRelease() }
                        if (releasedQuickly == null) {
                            isFastForward2x = true
                            tryAwaitRelease()
                            isFastForward2x = false
                        }
                    }
                )
            }
    ) {
        // Poster / thumbnail backdrop while stream buffers or for non-mp4 social links
        SpotImageThumbnail(
            imageUrl = reel.coverUrl,
            cornerRadius = 0.dp,
            modifier = Modifier.fillMaxSize()
        )

        if (exoPlayer != null) {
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
        }

        // Cinema scrim gradient
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x77000000),
                        0.32f to Color.Transparent,
                        0.64f to Color(0x55000000),
                        1.0f to Color(0xDD000000)
                    )
                )
        )

        // Center Pause / 2x Speed Pill Indicator
        AnimatedVisibility(
            visible = isPausedManually || isFastForward2x,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isFastForward2x) Icons.Rounded.FastForward else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White
                )
                Text(
                    text = if (isFastForward2x) "2x Speed" else "Paused",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
        }

        // Right-side Action Stack (Mute, Like, Bookmark, Source Link)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 188.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (hasPlayableStream) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.bouncyClickable(haptic = true, onClick = onToggleMute)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = "Audio",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(if (isMuted) "Muted" else "Sound", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.bouncyClickable(haptic = true, onClick = onToggleLike)
            ) {
                Icon(
                    imageVector = if (reel.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (reel.isLiked) RhymeColors.CatAttractions else Color.White,
                    modifier = Modifier.size(30.dp)
                )
                Text("${reel.likesCount}", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.bouncyClickable(haptic = true, onClick = onToggleBookmark)
            ) {
                Icon(
                    imageVector = if (reel.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Bookmark",
                    tint = if (reel.isBookmarked) RhymeColors.RhymeBlue else Color.White,
                    modifier = Modifier.size(30.dp)
                )
                Text("Save", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }

            if (reel.originalPostUrl.isNotBlank()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.bouncyClickable(haptic = true, onClick = onOpenOriginalPost)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = "Open Source Post",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(reel.sourcePlatform, style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }

        // Creator Info + Caption + "Match Places in Video >" Frosted Pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(reel.accentHex))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        reel.creatorHandle.removePrefix("@").take(2).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(reel.creatorHandle, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        if (reel.countryCode.isNotBlank()) {
                            CountryIsoBadge(reel.countryCode)
                        }
                    }
                    Text(
                        text = "${reel.sourcePlatform} · ${reel.city} · ${reel.viewsText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
            }

            Text(
                text = reel.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 54.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xE8F8FAFC))
                    .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .bouncyClickable(haptic = true, onClick = onExtractPlaces)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_location_scan),
                        contentDescription = null,
                        tint = Color(0xFF0F172A),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (reel.city != "Worldwide") "Match Places in ${reel.city}" else "Extract Places from Video",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFF0F172A)
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color(0xFF475569))
            }

            if (hasPlayableStream) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(playbackProgress)
                            .clip(CircleShape)
                            .background(RhymeColors.RhymeBlue)
                    )
                }
            }
        }
    }
}
