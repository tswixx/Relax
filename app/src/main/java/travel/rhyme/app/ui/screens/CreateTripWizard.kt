package travel.rhyme.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import travel.rhyme.app.R
import travel.rhyme.app.data.DestinationOption
import travel.rhyme.app.data.SeedCatalog
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.RhymeMapView
import travel.rhyme.app.ui.components.RhymePrimaryPillButton
import travel.rhyme.app.ui.components.SpotImageThumbnail
import travel.rhyme.app.ui.theme.RhymeColors

@Composable
fun CreateTripWizardScreen(
    allSpots: List<Spot>,
    aiMemories: List<String>,
    onClose: () -> Unit,
    onCreateComplete: (
        destination: DestinationOption,
        dayCount: Int,
        dateRangeText: String,
        isFlexibleDates: Boolean,
        interests: List<String>,
        lodging: TripLodging?,
        selectedSpots: List<Spot>,
        notes: String,
        autoPlanWithAi: Boolean
    ) -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0:Where, 1:When, 2:Interests, 3:Lodging, 4:Spots, 5:Notes, 6:AI_Planning
    var destination by remember { mutableStateOf(SeedCatalog.popularDestinations.first()) }
    var searchQuery by remember { mutableStateOf("") }

    var isFlexibleDates by remember { mutableStateOf(false) }
    var dayCount by remember { mutableIntStateOf(3) }
    var selectedStartDay by remember { mutableIntStateOf(1) }
    var dateFlexChip by remember { mutableStateOf("Exact Date") }

    val selectedInterests = remember { mutableStateListOf("Popular", "Nature") }
    var selectedLodgingType by remember { mutableStateOf(LodgingType.HOTEL) }
    var hotelQuery by remember { mutableStateOf("") }
    var chosenLodging by remember { mutableStateOf<TripLodging?>(null) }

    val selectedSpotIds = remember { mutableStateListOf<String>() }
    var spotCategoryFilter by remember { mutableStateOf<String>("All") }
    var showPreviewTipBanner by remember { mutableStateOf(true) }

    var customNotes by remember {
        mutableStateOf("Slow mornings\nOne great dinner each night\nNo far distances, close by")
    }

    // Pre-select spots matching destination when entering step 4
    LaunchedEffect(destination.city) {
        selectedSpotIds.clear()
        allSpots.filter { it.city.equals(destination.city, true) }
            .take(5)
            .forEach { selectedSpotIds.add(it.id) }
    }

    val dateRangeText = if (isFlexibleDates) {
        "$dayCount Days · Flexible"
    } else {
        val endDay = (selectedStartDay + dayCount - 1).coerceAtMost(30)
        "Jun $selectedStartDay - Jun $endDay"
    }

    if (step == 6) {
        val chosenSpots = allSpots.filter { it.id in selectedSpotIds }
            .ifEmpty { allSpots.filter { it.city.equals(destination.city, true) } }
        AiTripPlanningLiveScreen(
            destination = destination,
            dayCount = dayCount,
            spots = chosenSpots,
            aiMemories = aiMemories,
            onStopOrCancel = onClose,
            onFinished = {
                onCreateComplete(
                    destination,
                    dayCount,
                    dateRangeText,
                    isFlexibleDates,
                    selectedInterests.toList(),
                    chosenLodging,
                    chosenSpots,
                    customNotes,
                    true
                )
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RhymeColors.BackgroundLight)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header (matching CreateTrip.mp4: < | Create Trip | X)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (step > 0) step-- else onClose() },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.SurfaceMuted)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }

            Text(
                text = "Create Trip",
                style = MaterialTheme.typography.titleLarge,
                color = RhymeColors.InkPrimary
            )

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.SurfaceMuted)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RhymeColors.InkPrimary)
            }
        }

        // Main Step Content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            when (step) {
                0 -> StepWhereCard(
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    allSpots = allSpots,
                    onSelectDestination = { dest ->
                        destination = dest
                        step = 1
                    }
                )
                1 -> StepWhenCard(
                    destination = destination,
                    isFlexible = isFlexibleDates,
                    onFlexibleChange = { isFlexibleDates = it },
                    dayCount = dayCount,
                    onDayCountChange = { dayCount = it },
                    selectedStartDay = selectedStartDay,
                    onStartDayChange = { selectedStartDay = it },
                    dateFlexChip = dateFlexChip,
                    onDateFlexChipChange = { dateFlexChip = it },
                    onEditWhere = { step = 0 }
                )
                2 -> StepInterestsCard(
                    destination = destination,
                    dateRangeText = dateRangeText,
                    dayCount = dayCount,
                    selectedInterests = selectedInterests,
                    onToggleInterest = { item ->
                        if (item in selectedInterests) selectedInterests.remove(item) else selectedInterests.add(item)
                    },
                    onSurpriseMe = {
                        selectedInterests.clear()
                        selectedInterests.addAll(listOf("Popular", "Foodie", "History"))
                        step = 3
                    }
                )
                3 -> StepLodgingCard(
                    destination = destination,
                    selectedType = selectedLodgingType,
                    onSelectType = { type ->
                        selectedLodgingType = type
                        if (type == LodgingType.NONE) {
                            chosenLodging = null
                            step = 4
                        }
                    },
                    hotelQuery = hotelQuery,
                    onHotelQueryChange = { hotelQuery = it },
                    chosenLodging = chosenLodging,
                    onChooseLodging = { chosenLodging = it }
                )
                4 -> StepChooseSpotsCard(
                    destination = destination,
                    allSpots = allSpots,
                    selectedSpotIds = selectedSpotIds,
                    activeCategory = spotCategoryFilter,
                    onSelectCategory = { spotCategoryFilter = it },
                    showBanner = showPreviewTipBanner,
                    onDismissBanner = { showPreviewTipBanner = false },
                    onToggleSpot = { id ->
                        if (id in selectedSpotIds) selectedSpotIds.remove(id) else selectedSpotIds.add(id)
                    }
                )
                5 -> StepAnythingElseCard(
                    notes = customNotes,
                    onNotesChange = { customNotes = it },
                    onPlanWithAi = { step = 6 },
                    onSetupManually = {
                        val chosenSpots = allSpots.filter { it.id in selectedSpotIds }
                        onCreateComplete(
                            destination,
                            dayCount,
                            dateRangeText,
                            isFlexibleDates,
                            selectedInterests.toList(),
                            chosenLodging,
                            chosenSpots,
                            customNotes,
                            false
                        )
                    }
                )
            }
        }

        // Bottom Clear + Continue Bar (matching CreateTrip.mp4 frames 00:03–00:19)
        if (step in 1..4) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .shadow(4.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .clickable {
                            when (step) {
                                1 -> dayCount = 3
                                2 -> selectedInterests.clear()
                                3 -> chosenLodging = null
                                4 -> selectedSpotIds.clear()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Cancel, contentDescription = null, tint = RhymeColors.CatAttractions, modifier = Modifier.size(18.dp))
                    Text("Clear", style = MaterialTheme.typography.labelLarge, color = RhymeColors.CatAttractions)
                }

                RhymePrimaryPillButton(
                    text = "Continue",
                    badgeCount = if (step == 4) selectedSpotIds.size else null,
                    onClick = { step++ }
                )
            }
        }
    }
}

@Composable
private fun StepWhereCard(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    allSpots: List<Spot>,
    onSelectDestination: (DestinationOption) -> Unit
) {
    val filtered = SeedCatalog.popularDestinations.filter {
        searchQuery.isBlank() ||
            it.city.contains(searchQuery, true) ||
            it.country.contains(searchQuery, true)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x14000000))
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White)
                .border(1.5.dp, RhymeColors.RhymeBlue.copy(alpha = 0.28f), RoundedCornerShape(26.dp))
                .padding(18.dp)
        ) {
            Text("Where?", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search for Spots or Cities", color = RhymeColors.InkTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RhymeColors.InkTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RhymeColors.RhymeBlue,
                    unfocusedBorderColor = RhymeColors.BorderSubtle,
                    focusedContainerColor = RhymeColors.SurfaceElevated,
                    unfocusedContainerColor = RhymeColors.SurfaceElevated
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.heightIn(max = 310.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered) { dest ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectDestination(dest) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(dest.flag, fontSize = 20.sp)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dest.city, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                            Text(dest.country, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                        }
                        val savedCount = allSpots.count { it.city.equals(dest.city, true) }
                        if (savedCount > 0) {
                            Text(
                                text = "$savedCount spots",
                                style = MaterialTheme.typography.labelMedium,
                                color = RhymeColors.RhymeBlue
                            )
                        }
                    }
                }
            }
        }

        // Collapsed preview rows matching CreateTrip.mp4 frame 00:01
        CollapsedSummaryRow(label = "When", valueText = "Add dates", isAccent = true, onClick = {})
        CollapsedSummaryRow(label = "Preferences", valueText = "Add interests", isAccent = true, onClick = {})
    }
}

@Composable
private fun StepWhenCard(
    destination: DestinationOption,
    isFlexible: Boolean,
    onFlexibleChange: (Boolean) -> Unit,
    dayCount: Int,
    onDayCountChange: (Int) -> Unit,
    selectedStartDay: Int,
    onStartDayChange: (Int) -> Unit,
    dateFlexChip: String,
    onDateFlexChipChange: (String) -> Unit,
    onEditWhere: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CollapsedDestinationRow(destination = destination, onClick = onEditWhere)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x14000000))
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "When?",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Segmented Toggle: Flexible | Specific Dates
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(RhymeColors.SurfaceMuted)
                    .padding(4.dp)
            ) {
                listOf(true to "Flexible", false to "Specific Dates").forEach { (flexVal, title) ->
                    val active = isFlexible == flexVal
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) Color.White else Color.Transparent)
                            .clickable { onFlexibleChange(flexVal) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) RhymeColors.InkPrimary else RhymeColors.InkSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (isFlexible) {
                // Vertical Number Wheel look matching CreateTrip.mp4 frame 00:03
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    if (dayCount > 1) {
                        Text(
                            text = "${dayCount - 1}",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RhymeColors.InkTertiary.copy(alpha = 0.45f),
                            modifier = Modifier.clickable { onDayCountChange(dayCount - 1) }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(RhymeColors.SurfaceMuted.copy(alpha = 0.55f))
                            .padding(vertical = 10.dp),
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = { if (dayCount > 1) onDayCountChange(dayCount - 1) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                        }
                        Text(
                            text = "$dayCount",
                            fontSize = 54.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = RhymeColors.InkPrimary
                        )
                        IconButton(onClick = { if (dayCount < 10) onDayCountChange(dayCount + 1) }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase")
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Text(
                        text = "${dayCount + 1}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RhymeColors.InkTertiary.copy(alpha = 0.45f),
                        modifier = Modifier.clickable { if (dayCount < 10) onDayCountChange(dayCount + 1) }
                    )
                    Text("Days", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkSecondary)
                }
            } else {
                // June 2026 Calendar Grid matching CreateTrip.mp4 frame 00:04
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(1.dp, RhymeColors.BorderSubtle, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Text("June 2026", style = MaterialTheme.typography.titleMedium)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(1.dp, RhymeColors.BorderSubtle, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach { wd ->
                        Text(wd, style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                val endDay = (selectedStartDay + dayCount - 1).coerceAtMost(30)
                for (week in 0 until 5) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (dow in 0 until 7) {
                            val d = week * 7 + dow
                            if (d in 1..30) {
                                val inRange = d in selectedStartDay..endDay
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (inRange) RhymeColors.DarkPill else Color.Transparent)
                                        .clickable { onStartDayChange(d) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$d",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (inRange) Color.White else RhymeColors.InkPrimary
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.size(34.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Exact Date / 1 day / 2 days / 3 days chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Exact Date" to 3, "2 days" to 2, "3 days" to 3, "5 days" to 5).forEach { (chip, daysVal) ->
                        val selected = dateFlexChip == chip
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceMuted)
                                .border(
                                    1.dp,
                                    if (selected) RhymeColors.RhymeBlue else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    onDateFlexChipChange(chip)
                                    onDayCountChange(daysVal)
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = chip,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) RhymeColors.RhymeBlueDark else RhymeColors.InkSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepInterestsCard(
    destination: DestinationOption,
    dateRangeText: String,
    dayCount: Int,
    selectedInterests: List<String>,
    onToggleInterest: (String) -> Unit,
    onSurpriseMe: () -> Unit
) {
    val interests = listOf(
        "Popular" to "🔥",
        "Museums" to "🏛️",
        "Nature" to "🌿",
        "Foodie" to "🍲",
        "History" to "🏺",
        "Shopping" to "🛍️"
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CollapsedDestinationRow(destination = destination, onClick = {})
        CollapsedSummaryRow(label = "When", valueText = "$dayCount Days · $dateRangeText", isAccent = false, onClick = {})

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x14000000))
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("What do you like?", style = MaterialTheme.typography.titleLarge)

            interests.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { (label, emoji) ->
                        val active = label in selectedInterests
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (active) RhymeColors.RhymeBlueSoft.copy(alpha = 0.55f) else Color.White)
                                .border(
                                    width = if (active) 1.8.dp else 1.dp,
                                    color = if (active) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable { onToggleInterest(label) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(emoji, fontSize = 16.sp)
                            Text(label, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                        }
                    }
                }
            }

            // "Skip, Surprise me" pill matching CreateTrip.mp4 frame 00:06
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                    .clickable(onClick = onSurpriseMe)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("✨", fontSize = 14.sp)
                    Text("Skip, Surprise me", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkPrimary)
                }
            }
        }
    }
}

@Composable
private fun StepLodgingCard(
    destination: DestinationOption,
    selectedType: LodgingType,
    onSelectType: (LodgingType) -> Unit,
    hotelQuery: String,
    onHotelQueryChange: (String) -> Unit,
    chosenLodging: TripLodging?,
    onChooseLodging: (TripLodging) -> Unit
) {
    val cityHotels = remember(destination.city, hotelQuery) {
        val base = SeedCatalog.sampleHotelsByCity[destination.city]
            ?: listOf(
                TripLodging("h_gen_1", "Grand Hotel ${destination.city}", LodgingType.HOTEL, destination.city, 4.8, 640, destination.coverUrl, destination.lat + 0.004, destination.lng + 0.004),
                TripLodging("h_gen_2", "Boutique Stay ${destination.city}", LodgingType.HOTEL, destination.city, 4.7, 410, destination.coverUrl, destination.lat - 0.003, destination.lng + 0.002)
            )
        base.filter { hotelQuery.isBlank() || it.name.contains(hotelQuery, true) }
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(20.dp))
            Text(destination.city, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(destination.country, style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkSecondary)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Where are you sleeping?", style = MaterialTheme.typography.titleLarge)
            Text("Skip if you haven't decided yet", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)

            listOf(
                LodgingType.HOTEL to "🛏️",
                LodgingType.AIRBNB to "🏠",
                LodgingType.FRIENDS to "👥",
                LodgingType.NONE to "🕒"
            ).forEach { (type, icon) ->
                val active = selectedType == type
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (active) RhymeColors.RhymeBlueSoft.copy(alpha = 0.45f) else Color.White)
                        .border(
                            if (active) 1.8.dp else 1.dp,
                            if (active) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                            RoundedCornerShape(18.dp)
                        )
                        .clickable { onSelectType(type) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(icon, fontSize = 18.sp)
                    Column {
                        Text(type.label, style = MaterialTheme.typography.titleSmall)
                        if (type == LodgingType.NONE) {
                            Text("Not booked yet", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkTertiary)
                        }
                    }
                }
            }

            if (selectedType == LodgingType.HOTEL) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Add Hotel", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = hotelQuery,
                    onValueChange = onHotelQueryChange,
                    placeholder = { Text("Search for Hotels (e.g. iQ Hotel)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                cityHotels.forEach { hotel ->
                    val isPicked = chosenLodging?.id == hotel.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isPicked) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceElevated)
                            .clickable { onChooseLodging(hotel) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpotImageThumbnail(
                            imageUrl = hotel.imageUrl,
                            category = SpotCategory.HOTEL,
                            cornerRadius = 10.dp,
                            modifier = Modifier.size(46.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(hotel.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${hotel.city} · ★ ${hotel.rating} · ${hotel.reviewCount} reviews",
                                style = MaterialTheme.typography.bodySmall,
                                color = RhymeColors.InkSecondary
                            )
                        }
                        Icon(
                            imageVector = if (isPicked) Icons.Rounded.CheckCircle else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = RhymeColors.RhymeBlue
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepChooseSpotsCard(
    destination: DestinationOption,
    allSpots: List<Spot>,
    selectedSpotIds: List<String>,
    activeCategory: String,
    onSelectCategory: (String) -> Unit,
    showBanner: Boolean,
    onDismissBanner: () -> Unit,
    onToggleSpot: (String) -> Unit
) {
    val citySpots = remember(destination.city, allSpots, activeCategory) {
        val base = allSpots.filter { it.city.equals(destination.city, true) }.ifEmpty { allSpots }
        if (activeCategory == "All") base else base.filter { it.category.label.equals(activeCategory, true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(26.dp))
            .background(Color.White)
            .padding(16.dp)
    ) {
        // Filter chips bar (All, Attractions, Cafe, Restaurant, Museum)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cats = listOf("All", "Attractions", "Cafe", "Restaurant", "Museum", "Shopping")
            items(cats) { cat ->
                val active = activeCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (active) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
                        .clickable { onSelectCategory(cat) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) Color.White else RhymeColors.InkSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "${selectedSpotIds.size} of 100 spots added",
            style = MaterialTheme.typography.labelLarge,
            color = RhymeColors.InkSecondary
        )

        if (showBanner) {
            Spacer(modifier = Modifier.height(10.dp))
            // Exact blue banner from CreateTrip.mp4 frame 00:17
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RhymeColors.RhymeBlue)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "👆 Tap spots to include in your AI itinerary",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = Color.White,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onDismissBanner)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(citySpots, key = { _, s -> s.id }) { idx, spot ->
                val checked = spot.id in selectedSpotIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onToggleSpot(spot.id) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.size(60.dp)) {
                        SpotImageThumbnail(
                            imageUrl = spot.imageUrl,
                            category = spot.category,
                            cornerRadius = 14.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(0xBB1C1C1E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${idx + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(spot.name, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                        Text(
                            spot.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary,
                            maxLines = 2
                        )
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
    }
}

@Composable
private fun StepAnythingElseCard(
    notes: String,
    onNotesChange: (String) -> Unit,
    onPlanWithAi: () -> Unit,
    onSetupManually: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x14000000))
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White)
            .padding(22.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.EditNote, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(34.dp))
            Text("optional", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkTertiary)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Anything else we\nshould know?",
            style = MaterialTheme.typography.headlineLarge,
            color = RhymeColors.InkPrimary
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Warm Note Box matching CreateTrip.mp4 frame 00:21
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(RhymeColors.WarmNoteBg)
                .border(1.dp, RhymeColors.WarmNoteBorder, RoundedCornerShape(20.dp))
                .padding(14.dp)
        ) {
            OutlinedTextField(
                value = notes,
                onValueChange = onNotesChange,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = RhymeColors.InkPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
            )
            Text(
                text = "🪶 Add your own notes",
                style = MaterialTheme.typography.labelMedium,
                color = RhymeColors.WarmNoteAccent,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        RhymePrimaryPillButton(
            text = "✨ Yes, plan it for me!",
            onClick = onPlanWithAi,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        TextButton(
            onClick = onSetupManually,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "No, I'll set-up manually",
                style = MaterialTheme.typography.titleSmall,
                color = RhymeColors.InkSecondary
            )
        }
    }
}

@Composable
private fun AiTripPlanningLiveScreen(
    destination: DestinationOption,
    dayCount: Int,
    spots: List<Spot>,
    aiMemories: List<String>,
    onStopOrCancel: () -> Unit,
    onFinished: () -> Unit
) {
    var stage by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        for (s in 1..5) {
            delay(680)
            stage = s
        }
        delay(850)
        onFinished()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Real Street Map Backdrop (matching CreateTrip.mp4 frames 00:23–00:34)
        RhymeMapView(
            spots = spots,
            showRecenterButton = false,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
        )

        // Top floating bar with "rhyme" pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onStopOrCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.9f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }

            Box(
                modifier = Modifier
                    .shadow(8.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.95f))
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_rhyme_wordmark),
                    contentDescription = "rhyme",
                    tint = RhymeColors.InkPrimary,
                    modifier = Modifier.height(20.dp)
                )
            }

            Spacer(modifier = Modifier.size(38.dp))
        }

        // Bottom Animated AI Cards Sheet
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .shadow(24.dp, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(Color.White)
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stage < 5) {
                    AiStepCard(
                        title = "Analyzing trip details",
                        subtitle = "Cities, dates, pace, travel style",
                        done = stage >= 1
                    )
                    if (stage >= 1) {
                        AiStepCard(
                            title = "Reviewing your saved spots",
                            subtitle = "Distance, clustering, must-see vs flexible",
                            done = stage >= 2
                        )
                    }
                    if (stage >= 2) {
                        AiStepCard(
                            title = "Checked your memory",
                            subtitle = aiMemories.firstOrNull() ?: "Walkable neighborhoods & local dining",
                            done = stage >= 3
                        )
                    }
                    if (stage >= 3) {
                        AiStepCard(
                            title = "Checking local travel blogs",
                            subtitle = "Grouping ${spots.size} places in ${destination.city} by walkability…",
                            done = stage >= 4
                        )
                    }
                } else {
                    // Ready to plan summary card (matching CreateTrip.mp4 frame 00:32)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(RhymeColors.SurfaceElevated)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("✨ Ready to plan", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "I've got everything I need. Placing it into $dayCount days now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RhymeColors.InkSecondary
                        )
                        HorizontalDivider(color = RhymeColors.BorderSubtle)
                        SummaryCheckRow("Your memory", "applied")
                        SummaryCheckRow("Your spots & lists", "${spots.size} places")
                        SummaryCheckRow("Sources read", "4 guides")
                        SummaryCheckRow("Route optimization", "walkable")
                    }
                }
            }

            // Bottom status bar ("Analyzing your trip... | Stop")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (stage >= 5) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = RhymeColors.SuccessGreen)
                        Text("Analysis complete", style = MaterialTheme.typography.titleSmall, color = RhymeColors.SuccessGreen)
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = RhymeColors.WarmNoteAccent
                        )
                        Text("Analyzing your trip...", style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkSecondary)
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(RhymeColors.DangerRedBg)
                        .clickable(onClick = onStopOrCancel)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(RhymeColors.DangerRed)
                    )
                    Text("Stop", style = MaterialTheme.typography.labelLarge, color = RhymeColors.DangerRed)
                }
            }
        }
    }
}

@Composable
private fun AiStepCard(title: String, subtitle: String, done: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (done) RhymeColors.SurfaceElevated else RhymeColors.RhymeBlueSoft.copy(alpha = 0.55f))
            .border(
                1.dp,
                if (done) RhymeColors.BorderSubtle else RhymeColors.RhymeBlue.copy(alpha = 0.25f),
                RoundedCornerShape(18.dp)
            )
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (done) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = RhymeColors.SuccessGreen, modifier = Modifier.size(18.dp))
            } else {
                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = RhymeColors.RhymeBlue)
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
    }
}

@Composable
private fun SummaryCheckRow(label: String, rightText: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = RhymeColors.InkSecondary, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkPrimary)
        }
        Text(rightText, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
    }
}

@Composable
private fun CollapsedDestinationRow(destination: DestinationOption, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Where", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(destination.flag, fontSize = 18.sp)
            Column(horizontalAlignment = Alignment.End) {
                Text(destination.city, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                Text(destination.country, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
        }
    }
}

@Composable
private fun CollapsedSummaryRow(label: String, valueText: String, isAccent: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
        Text(
            valueText,
            style = MaterialTheme.typography.titleSmall,
            color = if (isAccent) RhymeColors.RhymeBlue else RhymeColors.InkPrimary
        )
    }
}
