package travel.rhyme.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import travel.rhyme.app.R
import travel.rhyme.app.data.BundledGeoData
import travel.rhyme.app.data.DestinationOption
import travel.rhyme.app.data.WorldPlacesService
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

@Composable
fun CreateTripWizardScreen(
    allSpots: List<Spot>,
    geoData: BundledGeoData,
    mapStyle: MapTileStyle,
    aiMemories: List<String>,
    onClose: () -> Unit,
    onCreateComplete: (
        customTitle: String,
        destination: DestinationOption,
        dayCount: Int,
        startDateIso: String,
        endDateIso: String,
        dateRangeText: String,
        isFlexibleDates: Boolean,
        interests: List<String>,
        lodging: TripLodging?,
        selectedSpots: List<Spot>,
        notes: String,
        autoPlanWithAi: Boolean
    ) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var destination by remember {
        mutableStateOf(
            DestinationOption("Tokyo", "Japan", "Japan", "JP", 35.6762, 139.6503, "")
        )
    }
    var customTripTitle by remember { mutableStateOf("") }
    var cityQuery by remember { mutableStateOf("") }

    var isFlexibleDates by remember { mutableStateOf(false) }
    var flexibleDayCount by remember { mutableIntStateOf(4) }
    var startDate by remember { mutableStateOf(LocalDate.now().plusDays(14)) }
    var endDate by remember { mutableStateOf(LocalDate.now().plusDays(17)) }

    val selectedInterests = remember { mutableStateListOf("Popular", "Foodie") }
    var selectedLodgingType by remember { mutableStateOf(LodgingType.HOTEL) }
    var hotelQuery by remember { mutableStateOf("") }
    var chosenLodging by remember { mutableStateOf<TripLodging?>(null) }

    val candidateSpots = remember { mutableStateListOf<Spot>() }
    val selectedSpotIds = remember { mutableStateListOf<String>() }
    var isDiscoveringCitySpots by remember { mutableStateOf(false) }
    var spotCategoryFilter by remember { mutableStateOf("All") }
    var customNotes by remember { mutableStateOf("") }

    val effectiveDayCount = if (isFlexibleDates) {
        flexibleDayCount.coerceIn(1, 30)
    } else {
        (ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1).coerceIn(1, 30)
    }

    BackHandler(enabled = step > 0) {
        if (step < 6) step-- else onClose()
    }

    val fmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val dateRangeText = if (isFlexibleDates) {
        "$effectiveDayCount Days · Flexible"
    } else {
        "${startDate.format(fmt)} - ${endDate.format(fmt)}"
    }

    // Whenever user picks a destination city/town or updates interests, resolve its unique city banner & discover real places!
    LaunchedEffect(destination.city, destination.countryCode, selectedInterests.toList()) {
        val countryUrls = geoData.countryPhotos.values.map { it.url }.toSet()
        if (destination.coverUrl.isBlank() || destination.coverUrl in countryUrls) {
            val uniqueCover = WorldPlacesService.resolveUniquePlaceBanner(
                cityOrTown = destination.city,
                country = destination.country,
                countryCode = destination.countryCode,
                lat = destination.lat,
                lng = destination.lng,
                geoData = geoData
            )
            if (uniqueCover.isNotBlank() && uniqueCover != destination.coverUrl) {
                destination = destination.copy(coverUrl = uniqueCover)
            }
        }

        val prevSelectedCustom = candidateSpots.filter { it.id in selectedSpotIds && !it.city.equals(destination.city, true).not() }
        candidateSpots.clear()
        selectedSpotIds.clear()
        val savedInCity = allSpots.filter { it.city.equals(destination.city, true) }
        candidateSpots.addAll(savedInCity)
        savedInCity.forEach { selectedSpotIds.add(it.id) }
        prevSelectedCustom.forEach { sp ->
            if (candidateSpots.none { it.id == sp.id }) candidateSpots.add(sp)
            if (sp.id !in selectedSpotIds) selectedSpotIds.add(sp.id)
        }

        isDiscoveringCitySpots = true
        val discovered = WorldPlacesService.discoverRealSpotsForCity(
            destination = destination,
            vibes = selectedInterests.toList(),
            desiredCount = 12
        )
        for (sp in discovered) {
            if (candidateSpots.none { it.name.equals(sp.name, true) }) {
                candidateSpots.add(sp)
                if (selectedSpotIds.size < 6) selectedSpotIds.add(sp.id)
            }
        }
        isDiscoveringCitySpots = false
    }

    if (step == 6) {
        val chosenSpots = candidateSpots.filter { it.id in selectedSpotIds }
        AiTripPlanningLiveScreen(
            destination = destination,
            dayCount = effectiveDayCount,
            spots = chosenSpots,
            mapStyle = mapStyle,
            aiMemories = aiMemories,
            onStopOrCancel = onClose,
            onFinished = {
                onCreateComplete(
                    customTripTitle,
                    destination,
                    effectiveDayCount,
                    startDate.toString(),
                    endDate.toString(),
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

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (fadeIn() + slideInHorizontally(spring(dampingRatio = 0.82f)) { it / 4 }) togetherWith
                    (fadeOut() + slideOutHorizontally { -it / 5 })
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            label = "wizardStepAnim"
        ) { currentStep ->
            when (currentStep) {
                0 -> StepWhereWorldwideCard(
                    searchQuery = cityQuery,
                    onSearchChange = { cityQuery = it },
                    customTitle = customTripTitle,
                    onCustomTitleChange = { customTripTitle = it },
                    geoData = geoData,
                    allSpots = allSpots,
                    onSelectDestination = { dest ->
                        val prevDefaultTitle = "${destination.city} Trip"
                        destination = dest
                        if (customTripTitle.isBlank() || customTripTitle == prevDefaultTitle) {
                            customTripTitle = "${dest.city} Trip"
                        }
                        step = 1
                    }
                )
                1 -> StepWhenWheelCard(
                    destination = destination,
                    isFlexible = isFlexibleDates,
                    onFlexibleChange = { isFlexibleDates = it },
                    flexibleDays = flexibleDayCount,
                    onFlexibleDaysChange = { flexibleDayCount = it },
                    startDate = startDate,
                    endDate = endDate,
                    onDatesChange = { s, e ->
                        startDate = s
                        endDate = e
                    },
                    onEditWhere = { step = 0 }
                )
                2 -> StepInterestsCard(
                    destination = destination,
                    dateRangeText = dateRangeText,
                    dayCount = effectiveDayCount,
                    selectedInterests = selectedInterests,
                    onEditWhere = { step = 0 },
                    onEditWhen = { step = 1 },
                    onToggleInterest = { item ->
                        if (item in selectedInterests) selectedInterests.remove(item) else selectedInterests.add(item)
                    },
                    onSurpriseMe = {
                        selectedInterests.clear()
                        selectedInterests.addAll(listOf("Popular", "Foodie", "Hidden Gems"))
                        step = 3
                    }
                )
                3 -> StepLodgingWorldwideCard(
                    destination = destination,
                    selectedType = selectedLodgingType,
                    onEditWhere = { step = 0 },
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
                4 -> StepChooseAndSearchSpotsCard(
                    destination = destination,
                    candidateSpots = candidateSpots,
                    selectedSpotIds = selectedSpotIds,
                    isLoading = isDiscoveringCitySpots,
                    activeCategory = spotCategoryFilter,
                    onSelectCategory = { spotCategoryFilter = it },
                    onAddSearchedSpot = { sp ->
                        if (candidateSpots.none { it.name.equals(sp.name, true) }) {
                            candidateSpots.add(0, sp)
                        }
                        val existing = candidateSpots.first { it.name.equals(sp.name, true) }
                        if (existing.id !in selectedSpotIds) selectedSpotIds.add(existing.id)
                    },
                    onToggleSpot = { id ->
                        if (id in selectedSpotIds) selectedSpotIds.remove(id) else selectedSpotIds.add(id)
                    }
                )
                5 -> StepAnythingElseCard(
                    tripTitle = customTripTitle,
                    onTitleChange = { customTripTitle = it },
                    notes = customNotes,
                    onNotesChange = { customNotes = it },
                    onPlanWithAi = { step = 6 },
                    onSetupManually = {
                        val chosenSpots = candidateSpots.filter { it.id in selectedSpotIds }
                        onCreateComplete(
                            customTripTitle,
                            destination,
                            effectiveDayCount,
                            startDate.toString(),
                            endDate.toString(),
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
                        .background(RhymeColors.SurfaceWhite)
                        .bouncyClickable {
                            when (step) {
                                1 -> {
                                    flexibleDayCount = 4
                                    startDate = LocalDate.now().plusDays(14)
                                    endDate = LocalDate.now().plusDays(17)
                                }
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
                    Text("Reset", style = MaterialTheme.typography.labelLarge, color = RhymeColors.CatAttractions)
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
private fun StepWhereWorldwideCard(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    customTitle: String,
    onCustomTitleChange: (String) -> Unit,
    geoData: BundledGeoData,
    allSpots: List<Spot>,
    onSelectDestination: (DestinationOption) -> Unit
) {
    var results by remember { mutableStateOf<List<DestinationOption>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, geoData.worldCities.size) {
        if (searchQuery.isNotBlank()) delay(220)
        isSearching = true
        results = WorldPlacesService.searchCitiesAndTownsWorldwide(searchQuery, geoData, limit = 25)
        isSearching = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x14000000))
                .clip(RoundedCornerShape(26.dp))
                .background(RhymeColors.SurfaceWhite)
                .border(1.5.dp, RhymeColors.RhymeBlue.copy(alpha = 0.28f), RoundedCornerShape(26.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Where are you going?", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                if (isSearching) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = RhymeColors.RhymeBlue)
                }
            }
            Text(
                text = "Search any city, town, island, or village on Earth",
                style = MaterialTheme.typography.bodySmall,
                color = RhymeColors.InkSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Type any city or town (e.g. Positano, Banff, Hallstatt)...", color = RhymeColors.InkTertiary) },
                leadingIcon = {
                    Icon(painter = painterResource(R.drawable.ic_search_glass), contentDescription = null, tint = RhymeColors.InkTertiary, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = customTitle,
                onValueChange = onCustomTitleChange,
                placeholder = { Text("Custom Trip Name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(results) { dest ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .bouncyClickable(haptic = true) { onSelectDestination(dest) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (dest.coverUrl.isNotBlank()) {
                            SpotImageThumbnail(
                                imageUrl = dest.coverUrl,
                                cornerRadius = 11.dp,
                                modifier = Modifier.size(44.dp)
                            )
                        } else {
                            CountryIsoBadge(dest.countryCode)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(dest.city, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                                CountryIsoBadge(dest.countryCode)
                            }
                            Text(dest.subtitle.ifBlank { dest.country }, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                        }
                        val savedCount = allSpots.count { it.city.equals(dest.city, true) }
                        if (savedCount > 0) {
                            Text("$savedCount saved", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue)
                        } else {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        CollapsedSummaryRow(label = "When", valueText = "Scrolling date wheels", isAccent = true, onClick = {})
        CollapsedSummaryRow(label = "Preferences", valueText = "Travel style", isAccent = true, onClick = {})
    }
}

@Composable
private fun StepWhenWheelCard(
    destination: DestinationOption,
    isFlexible: Boolean,
    onFlexibleChange: (Boolean) -> Unit,
    flexibleDays: Int,
    onFlexibleDaysChange: (Int) -> Unit,
    startDate: LocalDate,
    endDate: LocalDate,
    onDatesChange: (LocalDate, LocalDate) -> Unit,
    onEditWhere: () -> Unit
) {
    val dayWheelItems = remember { (1..21).toList() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CollapsedDestinationRow(destination = destination, onClick = onEditWhere)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x14000000))
                .clip(RoundedCornerShape(26.dp))
                .background(RhymeColors.SurfaceWhite)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "When are you travelling?",
                style = MaterialTheme.typography.titleLarge,
                color = RhymeColors.InkPrimary,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Powers your Trip & Going-Home Countdown Widgets",
                style = MaterialTheme.typography.bodySmall,
                color = RhymeColors.InkSecondary,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(RhymeColors.SurfaceMuted)
                    .padding(4.dp)
            ) {
                listOf(false to "Specific Dates", true to "Flexible Days").forEach { (flexVal, title) ->
                    val active = isFlexible == flexVal
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) RhymeColors.SurfaceWhite else Color.Transparent)
                            .bouncyClickable(haptic = true) { onFlexibleChange(flexVal) }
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

            Spacer(modifier = Modifier.height(16.dp))

            if (isFlexible) {
                Text("Scroll to choose number of days", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                RelaxWheelPicker(
                    items = dayWheelItems,
                    selectedIndex = (flexibleDays - 1).coerceIn(0, dayWheelItems.lastIndex),
                    onSelectedIndexChange = { idx -> onFlexibleDaysChange(dayWheelItems[idx]) },
                    itemLabel = { d -> if (d == 1) "1 Day" else "$d Days" },
                    visibleCount = 5,
                    modifier = Modifier.fillMaxWidth(0.65f)
                )
            } else {
                RelaxDateWheelSelector(
                    startDate = startDate,
                    endDate = endDate,
                    onDatesChanged = onDatesChange
                )
            }
        }
    }
}

private data class InterestTileItem(
    val label: String,
    @param:DrawableRes val iconRes: Int
)

@Composable
private fun StepInterestsCard(
    destination: DestinationOption,
    dateRangeText: String,
    dayCount: Int,
    selectedInterests: List<String>,
    onEditWhere: () -> Unit,
    onEditWhen: () -> Unit,
    onToggleInterest: (String) -> Unit,
    onSurpriseMe: () -> Unit
) {
    val interests = listOf(
        InterestTileItem("Popular", R.drawable.ic_flame_orange),
        InterestTileItem("Museums", R.drawable.ic_vibe_museum),
        InterestTileItem("Nature", R.drawable.ic_vibe_nature),
        InterestTileItem("Foodie", R.drawable.ic_vibe_food),
        InterestTileItem("History", R.drawable.ic_vibe_history),
        InterestTileItem("Shopping", R.drawable.ic_cat_shopping)
    )

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CollapsedDestinationRow(destination = destination, onClick = onEditWhere)
        CollapsedSummaryRow(label = "When", valueText = "$dayCount Days · $dateRangeText", isAccent = false, onClick = onEditWhen)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x14000000))
                .clip(RoundedCornerShape(26.dp))
                .background(RhymeColors.SurfaceWhite)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("What do you like?", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)

            interests.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { item ->
                        val active = item.label in selectedInterests
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (active) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceWhite)
                                .border(
                                    width = if (active) 1.8.dp else 1.dp,
                                    color = if (active) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .bouncyClickable(haptic = true) { onToggleInterest(item.label) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(item.iconRes),
                                contentDescription = null,
                                tint = if (item.iconRes == R.drawable.ic_vibe_museum) RhymeColors.RhymeBlue else Color.Unspecified,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(item.label, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                    .bouncyClickable(haptic = true, onClick = onSurpriseMe)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painter = painterResource(R.drawable.ic_vibe_surprise), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(16.dp))
                    Text("Skip, Surprise me", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkPrimary)
                }
            }
        }
    }
}

@Composable
private fun StepLodgingWorldwideCard(
    destination: DestinationOption,
    selectedType: LodgingType,
    onEditWhere: () -> Unit,
    onSelectType: (LodgingType) -> Unit,
    hotelQuery: String,
    onHotelQueryChange: (String) -> Unit,
    chosenLodging: TripLodging?,
    onChooseLodging: (TripLodging) -> Unit
) {
    var liveHotels by remember { mutableStateOf<List<TripLodging>>(emptyList()) }
    var loadingHotels by remember { mutableStateOf(false) }

    LaunchedEffect(destination.city, hotelQuery, selectedType) {
        if (selectedType == LodgingType.NONE) return@LaunchedEffect
        if (hotelQuery.isNotBlank()) delay(250)
        loadingHotels = true
        val q = if (hotelQuery.isBlank()) "hotel ${destination.city}" else "$hotelQuery ${destination.city}"
        val spots = WorldPlacesService.searchPlacesWorldwide(
            query = q,
            biasLat = destination.lat,
            biasLng = destination.lng,
            limit = 6
        )
        liveHotels = spots.map { sp ->
            TripLodging(
                id = sp.id,
                name = sp.name,
                type = selectedType,
                city = destination.city,
                rating = sp.rating,
                reviewCount = 180,
                imageUrl = sp.imageUrl,
                lat = sp.lat,
                lng = sp.lng
            )
        }
        loadingHotels = false
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CollapsedDestinationRow(destination = destination, onClick = onEditWhere)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(RhymeColors.SurfaceWhite)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Where are you staying?", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
            Text("Search any real hotel or neighborhood in ${destination.city}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)

            listOf(
                LodgingType.HOTEL to R.drawable.ic_cat_hotel,
                LodgingType.AIRBNB to R.drawable.ic_action_hotel,
                LodgingType.FRIENDS to R.drawable.ic_vibe_friends,
                LodgingType.NONE to R.drawable.ic_clock
            ).forEach { (type, iconRes) ->
                val active = selectedType == type
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (active) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceWhite)
                        .border(
                            if (active) 1.8.dp else 1.dp,
                            if (active) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                            RoundedCornerShape(18.dp)
                        )
                        .bouncyClickable(haptic = true) { onSelectType(type) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = if (iconRes == R.drawable.ic_clock) RhymeColors.InkSecondary else Color.Unspecified,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(type.label, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                }
            }

            if (selectedType != LodgingType.NONE) {
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = hotelQuery,
                    onValueChange = onHotelQueryChange,
                    placeholder = { Text("Search hotels or enter your stay address...") },
                    trailingIcon = {
                        if (loadingHotels) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (hotelQuery.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    onChooseLodging(
                                        TripLodging(
                                            id = "stay_${UUID.randomUUID().toString().take(6)}",
                                            name = hotelQuery.trim(),
                                            type = selectedType,
                                            city = destination.city,
                                            lat = destination.lat,
                                            lng = destination.lng
                                        )
                                    )
                                }
                            ) {
                                Text("Use", color = RhymeColors.RhymeBlue)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                liveHotels.forEach { hotel ->
                    val isPicked = chosenLodging?.name == hotel.name
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isPicked) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceElevated)
                            .bouncyClickable { onChooseLodging(hotel) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpotImageThumbnail(hotel.imageUrl, SpotCategory.HOTEL, 10.dp, Modifier.size(44.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(hotel.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                            Text(hotel.city, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                        }
                        Icon(
                            imageVector = if (isPicked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isPicked) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepChooseAndSearchSpotsCard(
    destination: DestinationOption,
    candidateSpots: List<Spot>,
    selectedSpotIds: List<String>,
    isLoading: Boolean,
    activeCategory: String,
    onSelectCategory: (String) -> Unit,
    onAddSearchedSpot: (Spot) -> Unit,
    onToggleSpot: (String) -> Unit
) {
    var placeSearchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<Spot>>(emptyList()) }
    var isSearchingPlaces by remember { mutableStateOf(false) }

    LaunchedEffect(placeSearchQuery, destination.city) {
        val q = placeSearchQuery.trim()
        if (q.length < 2) {
            searchResults = emptyList()
            isSearchingPlaces = false
            return@LaunchedEffect
        }
        isSearchingPlaces = true
        delay(260)
        searchResults = WorldPlacesService.searchPlacesWorldwide(
            query = "$q ${destination.city}",
            biasLat = destination.lat,
            biasLng = destination.lng,
            limit = 6
        )
        isSearchingPlaces = false
    }

    val allCandidateSnapshot = candidateSpots.toList()
    val filteredSpots = remember(allCandidateSnapshot, activeCategory) {
        if (activeCategory == "All") allCandidateSnapshot
        else allCandidateSnapshot.filter { it.category.label.equals(activeCategory, true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(26.dp))
            .background(RhymeColors.SurfaceWhite)
            .padding(16.dp)
    ) {
        Text(
            text = "Places in ${destination.city}",
            style = MaterialTheme.typography.titleLarge,
            color = RhymeColors.InkPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Live Worldwide Venue Search Bar inside the trip builder!
        OutlinedTextField(
            value = placeSearchQuery,
            onValueChange = { placeSearchQuery = it },
            placeholder = { Text("Search any restaurant, café, street or sight in ${destination.city}...") },
            leadingIcon = { Icon(painter = painterResource(R.drawable.ic_search_glass), contentDescription = null, modifier = Modifier.size(17.dp)) },
            trailingIcon = {
                if (isSearchingPlaces) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else if (placeSearchQuery.isNotBlank()) {
                    IconButton(onClick = { placeSearchQuery = ""; searchResults = emptyList() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (searchResults.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RhymeColors.RhymeBlueSoft.copy(alpha = 0.5f))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                searchResults.take(4).forEach { sp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .bouncyClickable {
                                onAddSearchedSpot(sp)
                                placeSearchQuery = ""
                                searchResults = emptyList()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CategoryBadgePill(sp.category)
                        Text(sp.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.AddCircle, contentDescription = "Add", tint = RhymeColors.RhymeBlue, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cats = listOf("All", "Attractions", "Cafe", "Restaurant", "Museum", "Park", "Shopping")
            items(cats) { cat ->
                val active = activeCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (active) RhymeColors.DarkPill else RhymeColors.SurfaceMuted)
                        .bouncyClickable { onSelectCategory(cat) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) RhymeColors.DarkPillContent else RhymeColors.InkSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${selectedSpotIds.size} selected for route", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
            if (isLoading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = RhymeColors.RhymeBlue)
                    Text("Discovering ${destination.city}...", style = MaterialTheme.typography.labelSmall, color = RhymeColors.RhymeBlue)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(filteredSpots, key = { _, s -> s.id }) { idx, spot ->
                val checked = spot.id in selectedSpotIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .bouncyClickable(haptic = true) { onToggleSpot(spot.id) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.size(56.dp)) {
                        SpotImageThumbnail(spot.imageUrl, spot.category, 14.dp, Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .size(19.dp)
                                .clip(CircleShape)
                                .background(Color(0xBB1C1C1E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${idx + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(spot.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, modifier = Modifier.weight(1f, fill = false))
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
    }
}

@Composable
private fun StepAnythingElseCard(
    tripTitle: String,
    onTitleChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    onPlanWithAi: () -> Unit,
    onSetupManually: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .shadow(10.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x14000000))
            .clip(RoundedCornerShape(28.dp))
            .background(RhymeColors.SurfaceWhite)
            .padding(22.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painter = painterResource(R.drawable.ic_feather_note), contentDescription = null, tint = RhymeColors.WarmNoteAccent, modifier = Modifier.size(28.dp))
            Text("Personalize", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkTertiary)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Name & shape your trip",
            style = MaterialTheme.typography.headlineLarge,
            color = RhymeColors.InkPrimary
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = tripTitle,
            onValueChange = onTitleChange,
            label = { Text("Trip Title") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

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
                placeholder = { Text("Optional notes: e.g. slow mornings, vegetarian dinners, avoid long transit...") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = RhymeColors.InkPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        RhymePrimaryPillButton(
            text = "Build Walkable AI Itinerary",
            leadingIcon = {
                Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            },
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onPlanWithAi,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(
            onClick = onSetupManually,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Keep spots unplanned & arrange manually",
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
    mapStyle: MapTileStyle,
    aiMemories: List<String>,
    onStopOrCancel: () -> Unit,
    onFinished: () -> Unit
) {
    var stage by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        for (s in 1..5) {
            delay(520)
            stage = s
        }
        delay(650)
        onFinished()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RhymeMapView(
            spots = spots,
            mapStyle = mapStyle,
            showRecenterButton = false,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
        )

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
                    .background(RhymeColors.SurfaceWhite.copy(alpha = 0.92f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }

            Box(
                modifier = Modifier
                    .shadow(8.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(RhymeColors.SurfaceWhite.copy(alpha = 0.95f))
                    .padding(horizontal = 18.dp, vertical = 7.dp)
            ) {
                RelaxWordmark(fontSize = 20.sp)
            }

            Spacer(modifier = Modifier.size(38.dp))
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.65f)
                .shadow(24.dp, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(RhymeColors.SurfaceWhite)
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
                    AiStepCard("Mapping ${destination.city}, ${destination.country}", "Clustering ${spots.size} verified places", stage >= 1)
                    if (stage >= 1) AiStepCard("Running 2-opt route solver", "Uncrossing paths to minimize walking distance", stage >= 2)
                    if (stage >= 2) AiStepCard("Applying your AI travel memory", aiMemories.firstOrNull() ?: "Walkable daily pacing", stage >= 3)
                    if (stage >= 3) AiStepCard("Scheduling $dayCount balanced days", "Computing realistic stop & transit windows", stage >= 4)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(RhymeColors.SurfaceElevated)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                            Text("Itinerary Ready", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                        }
                        Text(
                            "Organized ${spots.size} places in ${destination.city} across $dayCount walkable days.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RhymeColors.InkSecondary
                        )
                        HorizontalDivider(color = RhymeColors.BorderSubtle)
                        SummaryCheckRow("Destination", "${destination.city}, ${destination.country}")
                        SummaryCheckRow("Places routed", "${spots.size} verified")
                        SummaryCheckRow("Route algorithm", "2-opt shortest path")
                    }
                }
            }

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
                        Text("Planning complete", style = MaterialTheme.typography.titleSmall, color = RhymeColors.SuccessGreen)
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.2.dp, color = RhymeColors.RhymeBlue)
                        Text("Building your trip...", style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkSecondary)
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(RhymeColors.DangerRedBg)
                        .bouncyClickable(onClick = onStopOrCancel)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(RhymeColors.DangerRed))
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
            .border(1.dp, if (done) RhymeColors.BorderSubtle else RhymeColors.RhymeBlue.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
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
            Icon(Icons.Rounded.Check, contentDescription = null, tint = RhymeColors.SuccessGreen, modifier = Modifier.size(15.dp))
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
            .background(RhymeColors.SurfaceWhite)
            .bouncyClickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Destination", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CountryIsoBadge(destination.countryCode)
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
            .background(RhymeColors.SurfaceWhite)
            .bouncyClickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkSecondary)
        Text(valueText, style = MaterialTheme.typography.titleSmall, color = if (isAccent) RhymeColors.RhymeBlue else RhymeColors.InkPrimary)
    }
}
