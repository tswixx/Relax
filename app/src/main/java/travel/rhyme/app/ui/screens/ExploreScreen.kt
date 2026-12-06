package travel.rhyme.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    reels: List<ExploreReel>,
    allSpots: List<Spot>,
    lists: List<SpotList>,
    onToggleLike: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onSpotClick: (Spot) -> Unit,
    onSaveExtractedSpots: (List<Spot>, String?, String?, String) -> Unit
) {
    val spotMap = remember(allSpots) { allSpots.associateBy { it.id } }

    var countryFilter by remember { mutableStateOf("All") }
    var typeFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchOverlay by remember { mutableStateOf(false) }

    var showCountryMenu by remember { mutableStateOf(false) }
    var showTypeMenu by remember { mutableStateOf(false) }

    var activeExtractReel by remember { mutableStateOf<ExploreReel?>(null) }

    val visibleReels = remember(reels, countryFilter, typeFilter, searchQuery) {
        reels.filter { reel ->
            (countryFilter == "All" || reel.country.equals(countryFilter, true)) &&
                (typeFilter == "All" || reel.filterCategory.equals(typeFilter, true)) &&
                (searchQuery.isBlank() ||
                    reel.caption.contains(searchQuery, true) ||
                    reel.city.contains(searchQuery, true) ||
                    reel.country.contains(searchQuery, true) ||
                    reel.creatorHandle.contains(searchQuery, true))
        }.ifEmpty { reels }
    }

    val pagerState = rememberPagerState(pageCount = { visibleReels.size })

    val infinite = rememberInfiniteTransition(label = "reelKenBurns")
    val kenBurnsScale by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(7500, easing = LinearEasing), RepeatMode.Reverse),
        label = "scale"
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val reel = visibleReels[page]
            val reelSpots = reel.spotIds.mapNotNull { spotMap[it] }

            Box(modifier = Modifier.fillMaxSize()) {
                // Full-bleed motion travel photo backdrop
                SpotImageThumbnail(
                    imageUrl = reel.coverUrl,
                    cornerRadius = 0.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(kenBurnsScale)
                )

                // Top & bottom scrim gradients
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0x66000000),
                                0.35f to Color.Transparent,
                                0.65f to Color(0x44000000),
                                1.0f to Color(0xCC000000)
                            )
                        )
                )

                // Right-side Action Stack (Views, Like, Bookmark — matching ImportExplore.mp4 frame 00:00)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 185.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Views", tint = Color.White, modifier = Modifier.size(32.dp))
                        Text(reel.viewsText, style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onToggleLike(reel.id) }
                    ) {
                        Icon(
                            imageVector = if (reel.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (reel.isLiked) RhymeColors.CatAttractions else Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                        val likesDisplay = if (reel.likesCount >= 1000) {
                            String.format(java.util.Locale.US, "%.1fk", reel.likesCount / 1000.0)
                        } else "${reel.likesCount}"
                        Text(likesDisplay, style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }

                    IconButton(onClick = { onToggleBookmark(reel.id) }) {
                        Icon(
                            imageVector = if (reel.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Bookmark",
                            tint = if (reel.isBookmarked) RhymeColors.RhymeBlue else Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                // Creator Info + Caption + "📍 Show N Spots >" Frosted Pill (matching ImportExplore.mp4 frame 00:00)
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
                            Text(reel.creatorHandle, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text("${reel.creatorRole} · ${reel.flag} ${reel.city}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                        }
                    }

                    Text(
                        text = reel.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 48.dp)
                    )

                    // Signature Frosted Pill: "📍 Show N Spots >"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xD9F2F4F7))
                            .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                            .clickable { activeExtractReel = reel }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Place, contentDescription = null, tint = RhymeColors.InkPrimary, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Show ${reelSpots.size} Spots",
                                style = MaterialTheme.typography.titleSmall,
                                color = RhymeColors.InkPrimary
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkSecondary)
                    }
                }
            }
        }

        // Top Filter Bar: 🌐 Country | ☰ Filter type | 🔍 Search (matching ImportExplore.mp4 frame 00:00)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xD9FFFFFF))
                            .clickable { showCountryMenu = true }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = RhymeColors.InkPrimary, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (countryFilter == "All") "Country" else countryFilter,
                            style = MaterialTheme.typography.labelLarge,
                            color = RhymeColors.InkPrimary
                        )
                    }
                    DropdownMenu(expanded = showCountryMenu, onDismissRequest = { showCountryMenu = false }) {
                        listOf("All", "France", "Italy", "Japan", "Spain", "Indonesia").forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c) },
                                onClick = { countryFilter = c; showCountryMenu = false }
                            )
                        }
                    }
                }

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xD9FFFFFF))
                            .clickable { showTypeMenu = true }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.FilterList, contentDescription = null, tint = RhymeColors.InkPrimary, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (typeFilter == "All") "Filter type" else typeFilter,
                            style = MaterialTheme.typography.labelLarge,
                            color = RhymeColors.InkPrimary
                        )
                    }
                    DropdownMenu(expanded = showTypeMenu, onDismissRequest = { showTypeMenu = false }) {
                        listOf("All", "Attractions", "Cafe", "Restaurant").forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t) },
                                onClick = { typeFilter = t; showTypeMenu = false }
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = { showSearchOverlay = !showSearchOverlay },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xD9FFFFFF))
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search reels", tint = RhymeColors.InkPrimary, modifier = Modifier.size(20.dp))
            }
        }

        // Popular Searches Overlay (from ExploreKit strings!)
        if (showSearchOverlay) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 60.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search reels (e.g. cute cafes in paris)") },
                    trailingIcon = {
                        IconButton(onClick = { searchQuery = ""; showSearchOverlay = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Popular Searches", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkSecondary)
                val popQueries = listOf(
                    "paris", "rome", "tokyo", "barcelona", "bali"
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    popQueries.forEach { q ->
                        SuggestionChip(
                            onClick = {
                                searchQuery = q
                                showSearchOverlay = false
                            },
                            label = { Text("🔥 $q") }
                        )
                    }
                }
            }
        }
    }

    // Extract Spots Bottom Sheet (matching ImportExplore.mp4 frames 00:04–00:11!)
    activeExtractReel?.let { reel ->
        val reelSpots = reel.spotIds.mapNotNull { spotMap[it] }
        val selectedIds = remember(reel.id) {
            mutableStateListOf<String>().apply { addAll(reelSpots.map { it.id }) }
        }
        var showChooseListMenu by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { activeExtractReel = null },
            containerColor = Color.White,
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
                        Text("Extract spots", style = MaterialTheme.typography.headlineSmall)
                        Text("1 Place · ${reelSpots.size} Spots", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                    TextButton(
                        onClick = {
                            if (selectedIds.size == reelSpots.size) selectedIds.clear()
                            else {
                                selectedIds.clear()
                                selectedIds.addAll(reelSpots.map { it.id })
                            }
                        }
                    ) {
                        Text(
                            text = if (selectedIds.size == reelSpots.size) "Unselect" else "Select All",
                            color = RhymeColors.RhymeBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Reel Summary Card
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
                        Text(reel.caption, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Saved from Explore · ${reel.creatorHandle}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(reelSpots) { index, spot ->
                        val checked = spot.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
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
                                    Text("${index + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSpotClick(spot) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(spot.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    CategoryBadgePill(spot.category)
                                }
                                Text(spot.description, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 2)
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

                // Bottom Bar: "+= Add to List" | "↓ Save Spots (10)" (matching ImportExplore.mp4 frame 00:06!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        OutlinedButton(
                            onClick = { showChooseListMenu = true },
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add to List")
                        }
                        DropdownMenu(expanded = showChooseListMenu, onDismissRequest = { showChooseListMenu = false }) {
                            lists.forEach { l ->
                                DropdownMenuItem(
                                    text = { Text(l.name) },
                                    onClick = {
                                        val chosen = reelSpots.filter { it.id in selectedIds }
                                        onSaveExtractedSpots(chosen, l.id, null, reel.caption)
                                        showChooseListMenu = false
                                        activeExtractReel = null
                                    }
                                )
                            }
                        }
                    }

                    RhymePrimaryPillButton(
                        text = "Save Spots",
                        badgeCount = selectedIds.size,
                        enabled = selectedIds.isNotEmpty(),
                        backgroundColor = RhymeColors.RhymeBlueSoft,
                        leadingIcon = {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            val chosen = reelSpots.filter { it.id in selectedIds }
                            onSaveExtractedSpots(chosen, null, "${reel.city} Reel Spots", reel.caption)
                            activeExtractReel = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}
