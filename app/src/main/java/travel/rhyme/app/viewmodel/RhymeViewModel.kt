package travel.rhyme.app.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import travel.rhyme.app.data.*
import travel.rhyme.app.model.*
import java.util.UUID

private val Context.rhymeDataStore by preferencesDataStore(name = "rhyme_app_state_v1")

class RhymeViewModel(application: Application) : AndroidViewModel(application) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val prettyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val stateKey = stringPreferencesKey("persisted_json")

    private val _appState = MutableStateFlow(SeedCatalog.buildInitialState())
    val appState: StateFlow<PersistedAppState> = _appState.asStateFlow()

    private val _geoData = MutableStateFlow(BundledGeoData())
    val geoData: StateFlow<BundledGeoData> = _geoData.asStateFlow()

    private val _activeTab = MutableStateFlow(AppMainTab.TRIPS)
    val activeTab: StateFlow<AppMainTab> = _activeTab.asStateFlow()

    private val _selectedTripId = MutableStateFlow<String?>(null)
    val selectedTripId: StateFlow<String?> = _selectedTripId.asStateFlow()

    private val _selectedListId = MutableStateFlow<String?>(null)
    val selectedListId: StateFlow<String?> = _selectedListId.asStateFlow()

    private val _selectedSpot = MutableStateFlow<Spot?>(null)
    val selectedSpot: StateFlow<Spot?> = _selectedSpot.asStateFlow()

    private val _showCreateTripWizard = MutableStateFlow(false)
    val showCreateTripWizard: StateFlow<Boolean> = _showCreateTripWizard.asStateFlow()

    private val _showAddImportSheet = MutableStateFlow(false)
    val showAddImportSheet: StateFlow<Boolean> = _showAddImportSheet.asStateFlow()

    private val _pendingSharedText = MutableStateFlow<String?>(null)
    val pendingSharedText: StateFlow<String?> = _pendingSharedText.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _showConfetti = MutableStateFlow(false)
    val showConfetti: StateFlow<Boolean> = _showConfetti.asStateFlow()

    // Single-step undo buffer for trip edits
    private var previousTripSnapshot: Trip? = null

    init {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val prefs = context.rhymeDataStore.data.firstOrNull()
            val savedJson = prefs?.get(stateKey)
            if (!savedJson.isNullOrBlank()) {
                runCatching {
                    json.decodeFromString<PersistedAppState>(savedJson)
                }.onSuccess { restored ->
                    _appState.value = restored
                }
            }
        }
        viewModelScope.launch {
            _geoData.value = GeoAssetsLoader.load(getApplication())
        }
    }

    private fun updateAndPersist(transform: (PersistedAppState) -> PersistedAppState) {
        val updated = transform(_appState.value)
        _appState.value = updated
        // Keep selected spot synchronized if edited
        _selectedSpot.value?.let { sel ->
            _selectedSpot.value = updated.spots.find { it.id == sel.id }
        }
        viewModelScope.launch {
            runCatching {
                val serialized = json.encodeToString(updated)
                getApplication<Application>().rhymeDataStore.edit { prefs ->
                    prefs[stateKey] = serialized
                }
            }
        }
    }

    fun selectTab(tab: AppMainTab) {
        _activeTab.value = tab
    }

    fun openTrip(tripId: String?) {
        _selectedTripId.value = tripId
    }

    fun openList(listId: String?) {
        _selectedListId.value = listId
    }

    fun openSpotDetail(spot: Spot?) {
        _selectedSpot.value = spot
    }

    fun setShowCreateTripWizard(show: Boolean) {
        _showCreateTripWizard.value = show
    }

    fun setShowAddImportSheet(show: Boolean) {
        _showAddImportSheet.value = show
    }

    fun handleIncomingShareText(sharedText: String) {
        _pendingSharedText.value = sharedText
        _showAddImportSheet.value = true
    }

    fun consumePendingSharedText() {
        _pendingSharedText.value = null
    }

    fun showToast(msg: String, withConfetti: Boolean = false) {
        _toastMessage.value = msg
        if (withConfetti) {
            _showConfetti.value = true
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearConfetti() {
        _showConfetti.value = false
    }

    // ---- Simple Local Login, Onboarding & JSON Backup System ----
    fun loginSimple(displayName: String, handle: String) {
        updateAndPersist { state ->
            state.copy(
                profile = state.profile.copy(
                    displayName = displayName.ifBlank { state.profile.displayName },
                    handle = handle.ifBlank { state.profile.handle },
                    isLoggedIn = true,
                    hasCompletedOnboarding = true
                )
            )
        }
        showToast("Welcome, ${displayName.ifBlank { "Traveller" }}!")
    }

    fun signOut() {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(isLoggedIn = false))
        }
        showToast("Signed out")
    }

    fun exportBackupJson(): String {
        return prettyJson.encodeToString(_appState.value)
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val payload = exportBackupJson()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } != null
                }.getOrDefault(false)
            }
            if (ok) {
                showToast("Exported JSON backup file!", withConfetti = true)
            } else {
                showToast("Could not write backup file")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val rawText = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                        it.readText()
                    }
                }.getOrNull()
            }
            if (rawText.isNullOrBlank()) {
                showToast("Could not read JSON file")
                return@launch
            }
            importBackupFromRawJson(rawText)
        }
    }

    fun importBackupFromRawJson(rawJson: String) {
        val parsed = runCatching {
            json.decodeFromString<PersistedAppState>(rawJson.trim())
        }.getOrNull()

        if (parsed == null) {
            showToast("Invalid Rhyme JSON backup format")
            return
        }

        updateAndPersist {
            parsed.copy(
                profile = parsed.profile.copy(
                    isLoggedIn = true,
                    hasCompletedOnboarding = true
                )
            )
        }
        showToast(
            "Restored ${parsed.spots.size} spots & ${parsed.trips.size} trips!",
            withConfetti = true
        )
    }

    fun completeOnboarding(selectedInterests: List<String> = emptyList()) {
        updateAndPersist { state ->
            val updatedMemories = if (selectedInterests.isNotEmpty()) {
                (state.profile.aiMemories + "Loves ${selectedInterests.joinToString(", ")}").distinct()
            } else state.profile.aiMemories
            state.copy(
                profile = state.profile.copy(
                    hasCompletedOnboarding = true,
                    aiMemories = updatedMemories
                )
            )
        }
    }

    fun replayOnboarding() {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(hasCompletedOnboarding = false))
        }
    }

    fun updateProfile(
        displayName: String,
        bio: String,
        saveStraightToUnsorted: Boolean,
        useMetricUnits: Boolean,
        useCelsius: Boolean
    ) {
        updateAndPersist { state ->
            state.copy(
                profile = state.profile.copy(
                    displayName = displayName.ifBlank { state.profile.displayName },
                    bio = bio,
                    saveStraightToUnsorted = saveStraightToUnsorted,
                    useMetricUnits = useMetricUnits,
                    useCelsius = useCelsius
                )
            )
        }
        showToast("Saved profile changes")
    }

    fun addAiMemory(memoryText: String) {
        val clean = memoryText.trim()
        if (clean.isBlank()) return
        updateAndPersist { state ->
            state.copy(
                profile = state.profile.copy(
                    aiMemories = (state.profile.aiMemories + clean).distinct()
                )
            )
        }
        showToast("Saved to memory")
    }

    fun removeAiMemory(memoryText: String) {
        updateAndPersist { state ->
            state.copy(
                profile = state.profile.copy(
                    aiMemories = state.profile.aiMemories - memoryText
                )
            )
        }
    }

    fun toggleVisitedCountry(iso2: String) {
        if (iso2.isBlank()) return
        updateAndPersist { state ->
            val current = state.profile.visitedCountryCodes
            val updated = if (iso2 in current) current - iso2 else current + iso2
            state.copy(profile = state.profile.copy(visitedCountryCodes = updated))
        }
    }

    // ---- Spots, Lists & Folders ----
    fun createList(name: String, folderId: String? = null, initialSpotIds: List<String> = emptyList()): String {
        val listId = "list_${UUID.randomUUID().toString().take(8)}"
        val cover = _appState.value.spots.firstOrNull { it.id in initialSpotIds }?.imageUrl
            ?: "https://images.unsplash.com/photo-1488646953014-85cb44e25828?w=600&q=80"
        val newList = SpotList(
            id = listId,
            name = name.trim().ifBlank { "My Saved List" },
            subtitle = "Curated spots",
            coverUrl = cover,
            folderId = folderId,
            collaborators = listOf(SeedCatalog.defaultCollaborators.first()),
            shareCode = UUID.randomUUID().toString().take(6),
            createdAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            val updatedSpots = state.spots.map { spot ->
                if (spot.id in initialSpotIds) {
                    spot.copy(listIds = (spot.listIds + listId).distinct(), isUnsorted = false)
                } else spot
            }
            state.copy(lists = listOf(newList) + state.lists, spots = updatedSpots)
        }
        return listId
    }

    fun createFolder(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val newFolder = SpotFolder("folder_${UUID.randomUUID().toString().take(6)}", clean, true)
        updateAndPersist { state ->
            state.copy(folders = state.folders + newFolder)
        }
        showToast("Created folder \"$clean\"")
    }

    fun toggleFolderExpanded(folderId: String) {
        updateAndPersist { state ->
            state.copy(
                folders = state.folders.map {
                    if (it.id == folderId) it.copy(isExpanded = !it.isExpanded) else it
                }
            )
        }
    }

    fun saveExtractedSpots(
        spotsToSave: List<Spot>,
        targetListId: String?,
        newListName: String? = null,
        sourceTitle: String = "Imported Spots",
        sourceType: SourceType = SourceType.EXPLORE
    ) {
        if (spotsToSave.isEmpty()) return
        val resolvedListId = when {
            !newListName.isNullOrBlank() -> createList(newListName)
            !targetListId.isNullOrBlank() -> targetListId
            else -> null
        }

        updateAndPersist { state ->
            val existingById = state.spots.associateBy { it.id }.toMutableMap()
            val savedIds = mutableListOf<String>()

            for (incoming in spotsToSave) {
                val existing = existingById[incoming.id]
                    ?: existingById.values.firstOrNull {
                        it.name.equals(incoming.name, true) && it.city.equals(incoming.city, true)
                    }
                if (existing != null) {
                    val updatedLists = if (resolvedListId != null) {
                        (existing.listIds + resolvedListId).distinct()
                    } else existing.listIds
                    val updated = existing.copy(
                        listIds = updatedLists,
                        isUnsorted = updatedLists.isEmpty()
                    )
                    existingById[existing.id] = updated
                    savedIds.add(existing.id)
                } else {
                    val listIds = listOfNotNull(resolvedListId)
                    val fresh = incoming.copy(
                        listIds = listIds,
                        isUnsorted = listIds.isEmpty(),
                        createdAt = System.currentTimeMillis()
                    )
                    existingById[fresh.id] = fresh
                    savedIds.add(fresh.id)
                }
            }

            val historyEntry = ImportHistoryEntry(
                id = "imp_${UUID.randomUUID().toString().take(6)}",
                title = sourceTitle,
                sourceType = sourceType,
                sourceUrlOrSummary = "${savedIds.size} spots imported",
                spotIds = savedIds,
                timestampText = "Just now"
            )

            val newCountries = spotsToSave.map { it.countryCode }.filter { it.length == 2 }
            state.copy(
                spots = existingById.values.sortedByDescending { it.createdAt },
                importHistory = listOf(historyEntry) + state.importHistory,
                profile = state.profile.copy(
                    visitedCountryCodes = (state.profile.visitedCountryCodes + newCountries).distinct()
                )
            )
        }
        val listLabel = _appState.value.lists.find { it.id == resolvedListId }?.name ?: "Unsorted"
        showToast("Saved ${spotsToSave.size} spots to $listLabel", withConfetti = true)
    }

    fun assignSpotToList(spotId: String, listId: String) {
        updateAndPersist { state ->
            state.copy(
                spots = state.spots.map { spot ->
                    if (spot.id == spotId) {
                        spot.copy(
                            listIds = (spot.listIds + listId).distinct(),
                            isUnsorted = false
                        )
                    } else spot
                }
            )
        }
        val listName = _appState.value.lists.find { it.id == listId }?.name ?: "List"
        showToast("Added to $listName")
    }

    fun updateSpotNote(spotId: String, note: String) {
        updateAndPersist { state ->
            state.copy(
                spots = state.spots.map {
                    if (it.id == spotId) it.copy(personalNote = note) else it
                }
            )
        }
        showToast("Saved notes")
    }

    fun deleteSpot(spotId: String) {
        updateAndPersist { state ->
            state.copy(spots = state.spots.filterNot { it.id == spotId })
        }
        if (_selectedSpot.value?.id == spotId) _selectedSpot.value = null
        showToast("Removed from saved spots")
    }

    fun applyAutoSortProposals(proposals: List<AutoSortProposal>) {
        val accepted = proposals.filter { it.isAccepted }
        if (accepted.isEmpty()) return

        updateAndPersist { state ->
            val currentLists = state.lists.toMutableList()
            val newListNameToId = mutableMapOf<String, String>()

            for (prop in accepted) {
                if (prop.isNewList && prop.targetListName !in newListNameToId) {
                    val existing = currentLists.firstOrNull { it.name.equals(prop.targetListName, true) }
                    if (existing != null) {
                        newListNameToId[prop.targetListName] = existing.id
                    } else {
                        val newId = "list_${UUID.randomUUID().toString().take(8)}"
                        val spotCover = state.spots.find { it.id == prop.spotId }?.imageUrl.orEmpty()
                        currentLists.add(
                            0,
                            SpotList(
                                id = newId,
                                name = prop.targetListName,
                                subtitle = "AI Auto-sorted collection",
                                coverUrl = spotCover,
                                collaborators = listOf(SeedCatalog.defaultCollaborators.first()),
                                shareCode = UUID.randomUUID().toString().take(6)
                            )
                        )
                        newListNameToId[prop.targetListName] = newId
                    }
                }
            }

            val proposalBySpot = accepted.associateBy { it.spotId }
            val updatedSpots = state.spots.map { spot ->
                val prop = proposalBySpot[spot.id]
                if (prop != null) {
                    val targetId = prop.targetListId ?: newListNameToId[prop.targetListName]
                    if (targetId != null) {
                        spot.copy(listIds = (spot.listIds + targetId).distinct(), isUnsorted = false)
                    } else spot
                } else spot
            }

            state.copy(lists = currentLists, spots = updatedSpots)
        }
        showToast("${accepted.size} sorted for you!", withConfetti = true)
    }

    // ---- Trips & AI Itinerary Creation ----
    fun createTripFromWizard(
        destination: DestinationOption,
        dayCount: Int,
        dateRangeText: String,
        isFlexibleDates: Boolean,
        interests: List<String>,
        lodging: TripLodging?,
        selectedSpots: List<Spot>,
        notes: String,
        autoPlanWithAi: Boolean
    ): String {
        val tripId = "trip_${UUID.randomUUID().toString().take(8)}"

        // Ensure all selected spots exist in state
        val days = if (autoPlanWithAi) {
            SmartLocationParser.buildOptimizedDays(
                spots = selectedSpots,
                dayCount = dayCount,
                preferredTransport = TransportMode.WALKING,
                startHour = 9
            )
        } else {
            (1..dayCount.coerceAtLeast(1)).map { d ->
                TripDay(dayNumber = d, areaTitle = "${destination.city} Day $d", startHour = 9)
            }
        }

        val newTrip = Trip(
            id = tripId,
            title = "$dayCount-Day ${destination.city} Trip",
            destination = destination.city,
            country = destination.country,
            countryCode = destination.countryCode,
            flag = destination.flag,
            coverUrl = destination.coverUrl,
            dateRangeText = dateRangeText,
            isFlexibleDates = isFlexibleDates,
            days = days,
            unplannedSpotIds = if (autoPlanWithAi) emptyList() else selectedSpots.map { it.id },
            lodgings = listOfNotNull(lodging),
            collaborators = listOf(SeedCatalog.defaultCollaborators.first()),
            inviteCode = UUID.randomUUID().toString().take(6),
            interests = interests,
            tripNotes = notes,
            createdAt = System.currentTimeMillis()
        )

        updateAndPersist { state ->
            val existingById = state.spots.associateBy { it.id }.toMutableMap()
            for (sp in selectedSpots) {
                if (sp.id !in existingById) existingById[sp.id] = sp
            }
            state.copy(
                spots = existingById.values.toList(),
                trips = listOf(newTrip) + state.trips,
                profile = state.profile.copy(
                    visitedCountryCodes = (state.profile.visitedCountryCodes + destination.countryCode).distinct()
                )
            )
        }
        return tripId
    }

    fun joinTripByCode(code: String): Boolean {
        val clean = code.trim().lowercase()
        if (clean.length < 3) return false
        val existing = _appState.value.trips.firstOrNull { it.inviteCode.equals(clean, true) }
        if (existing != null) {
            _selectedTripId.value = existing.id
            showToast("Trip found! Joined ${existing.title}", withConfetti = true)
            return true
        }
        // Create a shared collaborative trip when entering a friend's code
        val dest = SeedCatalog.popularDestinations.first { it.city == "Barcelona" }
        val bcnSpots = _appState.value.spots.filter { it.city == "Barcelona" }
        val joinedTrip = Trip(
            id = "trip_joined_$clean",
            title = "Barcelona Friends Trip",
            destination = dest.city,
            country = dest.country,
            countryCode = dest.countryCode,
            flag = dest.flag,
            coverUrl = dest.coverUrl,
            dateRangeText = "Jul 14 - Jul 16",
            days = SmartLocationParser.buildOptimizedDays(bcnSpots, 2),
            collaborators = SeedCatalog.defaultCollaborators,
            inviteCode = clean,
            createdAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            state.copy(trips = listOf(joinedTrip) + state.trips)
        }
        _selectedTripId.value = joinedTrip.id
        showToast("Joined Barcelona Friends Trip!", withConfetti = true)
        return true
    }

    fun addSpotToTrip(tripId: String, spotId: String, dayNumber: Int? = null) {
        updateAndPersist { state ->
            val spotMap = state.spots.associateBy { it.id }
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) return@map trip
                    previousTripSnapshot = trip
                    if (dayNumber == null) {
                        trip.copy(unplannedSpotIds = (trip.unplannedSpotIds + spotId).distinct())
                    } else {
                        val updatedDays = trip.days.map { day ->
                            if (day.dayNumber == dayNumber && day.stops.none { it.spotId == spotId }) {
                                val withNew = day.copy(stops = day.stops + TripStop(spotId = spotId))
                                SmartLocationParser.recomputeDayTimeline(withNew, spotMap, trip.preferredTransport)
                            } else day
                        }
                        trip.copy(
                            days = updatedDays,
                            unplannedSpotIds = trip.unplannedSpotIds - spotId
                        )
                    }
                }
            )
        }
        showToast("Added spot to trip")
    }

    fun reorderOrMoveTripStops(
        tripId: String,
        dayNumber: Int,
        orderedSpotIds: List<String>
    ) {
        updateAndPersist { state ->
            val spotMap = state.spots.associateBy { it.id }
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) return@map trip
                    previousTripSnapshot = trip
                    val updatedDays = trip.days.map { day ->
                        if (day.dayNumber == dayNumber) {
                            val stops = orderedSpotIds.map { id ->
                                day.stops.find { it.spotId == id } ?: TripStop(spotId = id)
                            }
                            SmartLocationParser.recomputeDayTimeline(
                                day.copy(stops = stops),
                                spotMap,
                                trip.preferredTransport
                            )
                        } else day
                    }
                    trip.copy(days = updatedDays)
                }
            )
        }
    }

    fun moveStopsToDay(tripId: String, fromDayNumber: Int, toDayNumber: Int, spotIds: Set<String>) {
        if (spotIds.isEmpty() || fromDayNumber == toDayNumber) return
        updateAndPersist { state ->
            val spotMap = state.spots.associateBy { it.id }
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) return@map trip
                    previousTripSnapshot = trip
                    val updatedDays = trip.days.map { day ->
                        when (day.dayNumber) {
                            fromDayNumber -> SmartLocationParser.recomputeDayTimeline(
                                day.copy(stops = day.stops.filterNot { it.spotId in spotIds }),
                                spotMap,
                                trip.preferredTransport
                            )
                            toDayNumber -> {
                                val added = spotIds.filter { id -> day.stops.none { it.spotId == id } }
                                    .map { TripStop(spotId = it) }
                                SmartLocationParser.recomputeDayTimeline(
                                    day.copy(stops = day.stops + added),
                                    spotMap,
                                    trip.preferredTransport
                                )
                            }
                            else -> day
                        }
                    }
                    trip.copy(days = updatedDays)
                }
            )
        }
        showToast("Moved ${spotIds.size} spot(s) to Day $toDayNumber")
    }

    fun deleteStopsFromDay(tripId: String, dayNumber: Int, spotIds: Set<String>, keepInUnplanned: Boolean = true) {
        if (spotIds.isEmpty()) return
        updateAndPersist { state ->
            val spotMap = state.spots.associateBy { it.id }
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) return@map trip
                    previousTripSnapshot = trip
                    val updatedDays = trip.days.map { day ->
                        if (day.dayNumber == dayNumber) {
                            SmartLocationParser.recomputeDayTimeline(
                                day.copy(stops = day.stops.filterNot { it.spotId in spotIds }),
                                spotMap,
                                trip.preferredTransport
                            )
                        } else day
                    }
                    val updatedUnplanned = if (keepInUnplanned) {
                        (trip.unplannedSpotIds + spotIds).distinct()
                    } else trip.unplannedSpotIds
                    trip.copy(days = updatedDays, unplannedSpotIds = updatedUnplanned)
                }
            )
        }
        showToast("Removed ${spotIds.size} stop(s) from Day $dayNumber")
    }

    fun undoLastTripEdit(tripId: String) {
        val snap = previousTripSnapshot ?: return
        if (snap.id != tripId) return
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { if (it.id == tripId) snap else it }
            )
        }
        previousTripSnapshot = null
        showToast("Undone")
    }

    fun optimizeTripWithAi(tripId: String, prompt: String): AssistantMessage {
        val lower = prompt.lowercase()
        var replyText = "Optimized your route to minimize walking distance and backtracking."
        var badge = "Optimized the trip"

        updateAndPersist { state ->
            val spotMap = state.spots.associateBy { it.id }.toMutableMap()
            val updatedTrips = state.trips.map { trip ->
                if (trip.id != tripId) return@map trip
                previousTripSnapshot = trip

                when {
                    lower.contains("coffee") || lower.contains("cafe") || lower.contains("café") -> {
                        val existingCafe = state.spots.firstOrNull {
                            it.city.equals(trip.destination, true) && it.category == SpotCategory.CAFE
                        } ?: Spot(
                            id = "spot_cafe_${UUID.randomUUID().toString().take(6)}",
                            name = "${trip.destination} Specialty Roasters",
                            description = "Cozy neighborhood espresso bar loved by locals for morning pour-overs.",
                            address = "Central Quarter, ${trip.destination}",
                            city = trip.destination,
                            country = trip.country,
                            countryCode = trip.countryCode,
                            flag = trip.flag,
                            lat = (trip.days.firstOrNull()?.stops?.firstOrNull()?.let { spotMap[it.spotId]?.lat } ?: 41.895) + 0.003,
                            lng = (trip.days.firstOrNull()?.stops?.firstOrNull()?.let { spotMap[it.spotId]?.lng } ?: 12.482) + 0.003,
                            category = SpotCategory.CAFE,
                            imageUrl = "https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?w=700&q=80",
                            defaultDurationMinutes = 45
                        ).also { spotMap[it.id] = it }

                        val updatedDays = trip.days.map { day ->
                            if (day.dayNumber == 1) {
                                val newStops = listOf(TripStop(existingCafe.id)) +
                                    day.stops.filterNot { it.spotId == existingCafe.id }
                                SmartLocationParser.recomputeDayTimeline(day.copy(stops = newStops), spotMap, trip.preferredTransport)
                            } else day
                        }
                        replyText = "Added ${existingCafe.name} as your first morning stop on Day 1 and refreshed arrival times."
                        badge = "Added to Day 1"
                        trip.copy(
                            days = updatedDays,
                            unplannedSpotIds = trip.unplannedSpotIds - existingCafe.id
                        )
                    }
                    lower.contains("even") || lower.contains("balance") || lower.contains("unplanned") || lower.contains("fit") -> {
                        val allIds = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds).distinct()
                        val allSpots = allIds.mapNotNull { spotMap[it] }
                        val balancedDays = SmartLocationParser.buildOptimizedDays(
                            spots = allSpots,
                            dayCount = trip.days.size.coerceAtLeast(2),
                            preferredTransport = trip.preferredTransport
                        )
                        replyText = "Balanced ${allSpots.size} places evenly across ${balancedDays.size} days, including any unplanned spots."
                        badge = "Balanced your days"
                        trip.copy(days = balancedDays, unplannedSpotIds = emptyList())
                    }
                    lower.contains("one more day") || lower.contains("add day") || lower.contains("spread") -> {
                        val newCount = (trip.days.size + 1).coerceAtMost(10)
                        val allIds = (trip.days.flatMap { d -> d.stops.map { it.spotId } } + trip.unplannedSpotIds).distinct()
                        val allSpots = allIds.mapNotNull { spotMap[it] }
                        val spreadDays = SmartLocationParser.buildOptimizedDays(
                            spots = allSpots,
                            dayCount = newCount,
                            preferredTransport = trip.preferredTransport
                        )
                        replyText = "Added Day $newCount and spread your itinerary out for a more relaxed, walkable pace."
                        badge = "Spread across $newCount days"
                        trip.copy(days = spreadDays, unplannedSpotIds = emptyList())
                    }
                    lower.contains("transit") || lower.contains("drive") || lower.contains("walk") -> {
                        val newMode = when {
                            lower.contains("transit") -> TransportMode.TRANSIT
                            lower.contains("drive") -> TransportMode.DRIVING
                            else -> TransportMode.WALKING
                        }
                        val reTimed = trip.days.map {
                            SmartLocationParser.optimizeSingleDay(it, spotMap, newMode)
                        }
                        replyText = "Switched travel estimates to ${newMode.label} and re-ordered each day for smooth connections."
                        badge = "Updated to ${newMode.label}"
                        trip.copy(days = reTimed, preferredTransport = newMode)
                    }
                    else -> {
                        val optimizedDays = trip.days.map {
                            SmartLocationParser.optimizeSingleDay(it, spotMap, trip.preferredTransport)
                        }
                        trip.copy(days = optimizedDays)
                    }
                }
            }
            state.copy(spots = spotMap.values.toList(), trips = updatedTrips)
        }
        return AssistantMessage(
            id = "msg_${UUID.randomUUID().toString().take(6)}",
            isUser = false,
            text = replyText,
            actionBadge = badge
        )
    }

    fun addLodgingToTrip(tripId: String, lodging: TripLodging) {
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id == tripId) {
                        trip.copy(lodgings = (trip.lodgings.filterNot { it.name == lodging.name } + lodging))
                    } else trip
                }
            )
        }
        showToast("Added ${lodging.name}")
    }

    // ---- Explore Reels ----
    fun toggleReelLike(reelId: String) {
        updateAndPersist { state ->
            state.copy(
                reels = state.reels.map { reel ->
                    if (reel.id == reelId) {
                        val nextLiked = !reel.isLiked
                        reel.copy(
                            isLiked = nextLiked,
                            likesCount = reel.likesCount + if (nextLiked) 1 else -1
                        )
                    } else reel
                }
            )
        }
    }

    fun toggleReelBookmark(reelId: String) {
        var nowSaved = false
        updateAndPersist { state ->
            state.copy(
                reels = state.reels.map { reel ->
                    if (reel.id == reelId) {
                        nowSaved = !reel.isBookmarked
                        reel.copy(isBookmarked = nowSaved)
                    } else reel
                }
            )
        }
        showToast(if (nowSaved) "Saved reel to library" else "Removed bookmark")
    }

    // ---- Flights Tracker ----
    fun addTrackedFlight(flight: TrackedFlight) {
        updateAndPersist { state ->
            val newCountries = listOf(flight.fromCountryCode, flight.toCountryCode).filter { it.length == 2 }
            state.copy(
                flights = listOf(flight) + state.flights,
                profile = state.profile.copy(
                    visitedCountryCodes = (state.profile.visitedCountryCodes + newCountries).distinct()
                )
            )
        }
        showToast("Tracking ${flight.flightNumber} (${flight.fromIata} → ${flight.toIata})")
    }

    fun removeTrackedFlight(flightId: String) {
        updateAndPersist { state ->
            state.copy(flights = state.flights.filterNot { it.id == flightId })
        }
        showToast("Removed flight")
    }
}
