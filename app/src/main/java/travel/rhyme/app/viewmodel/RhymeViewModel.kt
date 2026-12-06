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
import travel.rhyme.app.ui.theme.RhymeColors
import travel.rhyme.app.widget.RelaxCountdownWidgetReceiver
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val Context.relaxDataStore by preferencesDataStore(name = "relax_app_state_v2")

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

    private val _liveSocialReels = MutableStateFlow<List<ExploreReel>>(emptyList())
    val liveSocialReels: StateFlow<List<ExploreReel>> = _liveSocialReels.asStateFlow()

    private val _isLoadingReels = MutableStateFlow(false)
    val isLoadingReels: StateFlow<Boolean> = _isLoadingReels.asStateFlow()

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

    private val _pendingSharedImageUris = MutableStateFlow<List<Uri>>(emptyList())
    val pendingSharedImageUris: StateFlow<List<Uri>> = _pendingSharedImageUris.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _showConfetti = MutableStateFlow(false)
    val showConfetti: StateFlow<Boolean> = _showConfetti.asStateFlow()

    private var previousTripSnapshot: Trip? = null

    init {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val prefs = context.relaxDataStore.data.firstOrNull()
            val savedJson = prefs?.get(stateKey)
            if (!savedJson.isNullOrBlank()) {
                runCatching {
                    json.decodeFromString<PersistedAppState>(savedJson)
                }.onSuccess { restored ->
                    RhymeColors.applyPreset(restored.profile.themePreset)
                    _appState.value = restored
                    RelaxCountdownWidgetReceiver.syncTripsToWidget(context, restored.trips)
                }
            }
        }
        viewModelScope.launch {
            _geoData.value = GeoAssetsLoader.load(getApplication())
        }
        refreshSocialVideos()
    }

    private fun updateAndPersist(transform: (PersistedAppState) -> PersistedAppState) {
        val updated = transform(_appState.value)
        RhymeColors.applyPreset(updated.profile.themePreset)
        _appState.value = updated
        _selectedSpot.value?.let { sel ->
            _selectedSpot.value = updated.spots.find { it.id == sel.id }
        }
        val ctx = getApplication<Application>()
        RelaxCountdownWidgetReceiver.syncTripsToWidget(ctx, updated.trips)
        viewModelScope.launch {
            runCatching {
                val serialized = json.encodeToString(updated)
                ctx.relaxDataStore.edit { prefs ->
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
        // Check if shared text is a functional Relax Share Code (RLXT- / RLXL-)!
        if (sharedText.contains("RLXT-") || sharedText.contains("RLXL-") || sharedText.contains("relax://join")) {
            if (importShareCode(sharedText)) return
        }
        _pendingSharedText.value = sharedText
        _showAddImportSheet.value = true
    }

    fun handleIncomingShareImages(uris: List<Uri>) {
        _pendingSharedImageUris.value = uris
        _showAddImportSheet.value = true
    }

    fun consumePendingSharedText() {
        _pendingSharedText.value = null
    }

    fun consumePendingSharedImages() {
        _pendingSharedImageUris.value = emptyList()
    }

    fun showToast(msg: String, withConfetti: Boolean = false) {
        _toastMessage.value = msg
        if (withConfetti) _showConfetti.value = true
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearConfetti() {
        _showConfetti.value = false
    }

    // ---- Simple Local Login, Actual Join Date, Themes & JSON Backup ----
    fun loginSimple(displayName: String, handle: String, homeCity: String = "") {
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            val recordedJoin = if (state.profile.joinedAtEpochMillis > 0L) {
                state.profile.joinedAtEpochMillis
            } else {
                now
            }
            state.copy(
                profile = state.profile.copy(
                    displayName = displayName.trim(),
                    handle = handle.trim(),
                    homeCity = homeCity.trim().ifBlank { state.profile.homeCity },
                    joinedAtEpochMillis = recordedJoin,
                    isLoggedIn = true,
                    hasCompletedOnboarding = true
                )
            )
        }
        showToast("Welcome to Relax, ${displayName.trim().ifBlank { "Traveller" }}!")
    }

    fun signOut() {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(isLoggedIn = false))
        }
        showToast("Signed out")
    }

    fun loadOptionalStarterInspiration() {
        updateAndPersist { state ->
            val (starterSpots, starterLists, starterTrips) = SeedCatalog.buildOptionalStarterPack(state.profile.displayName)
            state.copy(
                spots = (starterSpots + state.spots).distinctBy { it.id },
                lists = (starterLists + state.lists).distinctBy { it.id },
                trips = (starterTrips + state.trips).distinctBy { it.id },
                profile = state.profile.copy(
                    visitedCountryCodes = (state.profile.visitedCountryCodes + "JP").distinct()
                )
            )
        }
        showToast("Added Kyoto starter example", withConfetti = true)
    }

    fun setThemePreset(preset: RelaxThemePreset) {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(themePreset = preset))
        }
        showToast("Theme: ${preset.displayName}")
    }

    fun setMapStyle(style: MapTileStyle) {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(mapStyle = style))
        }
    }

    fun cycleCountdownWidgetStyle() {
        val all = CountdownWidgetStyle.entries
        updateAndPersist { state ->
            val next = all[(all.indexOf(state.profile.countdownWidgetStyle) + 1) % all.size]
            state.copy(profile = state.profile.copy(countdownWidgetStyle = next))
        }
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
            if (ok) showToast("Exported Relax JSON backup!", withConfetti = true)
            else showToast("Could not write backup file")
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
            showToast("Invalid Relax JSON backup format")
            return
        }

        val now = System.currentTimeMillis()
        updateAndPersist {
            parsed.copy(
                profile = parsed.profile.copy(
                    joinedAtEpochMillis = if (parsed.profile.joinedAtEpochMillis > 0L) parsed.profile.joinedAtEpochMillis else now,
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
                (state.profile.aiMemories + "Prefers ${selectedInterests.joinToString(", ")}").distinct()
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
        homeCity: String,
        saveStraightToUnsorted: Boolean,
        useMetricUnits: Boolean,
        useCelsius: Boolean
    ) {
        updateAndPersist { state ->
            state.copy(
                profile = state.profile.copy(
                    displayName = displayName.ifBlank { state.profile.displayName },
                    bio = bio,
                    homeCity = homeCity,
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
        showToast("Saved to AI memory")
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

    // ---- Functional Share Codes (Cross-Device Trip & List Codes) ----
    fun generateShareCodeForTrip(trip: Trip): String {
        return ShareCodeCodec.encodeTripShareCode(
            trip = trip,
            allSpots = _appState.value.spots,
            sharedBy = _appState.value.profile.displayName
        )
    }

    fun generateShareCodeForList(list: SpotList): String {
        return ShareCodeCodec.encodeListShareCode(
            list = list,
            allSpots = _appState.value.spots,
            sharedBy = _appState.value.profile.displayName
        )
    }

    fun importShareCode(rawCodeOrLink: String): Boolean {
        val clean = rawCodeOrLink.trim()
        if (clean.isBlank()) return false

        // 1. Decode self-contained cross-device RLXT- or RLXL- share payload!
        val decoded = ShareCodeCodec.decodeShareInput(clean)
        if (decoded != null) {
            when (decoded) {
                is DecodedSharePayload.TripPayload -> {
                    val bundle = decoded.bundle
                    val newTripId = "trip_${UUID.randomUUID().toString().take(8)}"
                    val meCollab = currentOwnerCollaborator()
                    val senderCollab = Collaborator(
                        id = "c_${bundle.sharedBy.hashCode()}",
                        name = bundle.sharedBy,
                        initials = bundle.sharedBy.split(" ").mapNotNull { it.firstOrNull()?.uppercaseChar() }.take(2).joinToString("").ifBlank { "TR" },
                        avatarColorHex = 0xFFFF9D00,
                        role = "Creator"
                    )
                    val importedTrip = bundle.trip.copy(
                        id = newTripId,
                        collaborators = (listOf(senderCollab, meCollab) + bundle.trip.collaborators).distinctBy { it.name },
                        createdAt = System.currentTimeMillis()
                    )
                    updateAndPersist { state ->
                        val mergedSpots = (bundle.spots + state.spots).distinctBy { it.id }
                        state.copy(
                            spots = mergedSpots,
                            trips = listOf(importedTrip) + state.trips,
                            profile = state.profile.copy(
                                visitedCountryCodes = (state.profile.visitedCountryCodes + listOfNotNull(importedTrip.countryCode.takeIf { it.length == 2 })).distinct()
                            )
                        )
                    }
                    _activeTab.value = AppMainTab.TRIPS
                    _selectedTripId.value = newTripId
                    showToast("Imported \"${importedTrip.title}\" from ${bundle.sharedBy}!", withConfetti = true)
                    return true
                }

                is DecodedSharePayload.ListPayload -> {
                    val bundle = decoded.bundle
                    val newListId = "list_${UUID.randomUUID().toString().take(8)}"
                    val updatedSpots = bundle.spots.map { sp ->
                        sp.copy(listIds = (sp.listIds + newListId).distinct(), isUnsorted = false)
                    }
                    val importedList = bundle.list.copy(
                        id = newListId,
                        subtitle = "Shared by ${bundle.sharedBy}",
                        createdAt = System.currentTimeMillis()
                    )
                    updateAndPersist { state ->
                        val existingMap = state.spots.associateBy { it.id }.toMutableMap()
                        for (sp in updatedSpots) {
                            val prev = existingMap[sp.id]
                            existingMap[sp.id] = if (prev != null) {
                                prev.copy(listIds = (prev.listIds + newListId).distinct(), isUnsorted = false)
                            } else sp
                        }
                        state.copy(
                            spots = existingMap.values.toList(),
                            lists = listOf(importedList) + state.lists
                        )
                    }
                    _activeTab.value = AppMainTab.SPOTS
                    _selectedListId.value = newListId
                    showToast("Imported list \"${importedList.name}\" (${updatedSpots.size} spots)!", withConfetti = true)
                    return true
                }
            }
        }

        // 2. Also match local trip ID prefix if on same device
        val localTrip = _appState.value.trips.firstOrNull {
            it.inviteCode.equals(clean, true) || it.id.endsWith(clean, true)
        }
        if (localTrip != null) {
            _selectedTripId.value = localTrip.id
            showToast("Opened ${localTrip.title}")
            return true
        }

        return false
    }

    private fun currentOwnerCollaborator(): Collaborator {
        val name = _appState.value.profile.displayName.ifBlank { "You" }
        val initials = name.split(" ").mapNotNull { it.firstOrNull()?.uppercaseChar() }.take(2).joinToString("").ifBlank { "ME" }
        return Collaborator("c_me", name, initials, 0xFF00A3FF, "Editor")
    }

    // ---- Worldwide Places, Map Pin Drop & Spots Management ----
    fun dropPinOnWorldMap(lat: Double, lng: Double, targetListId: String? = null) {
        viewModelScope.launch {
            showToast("Pinning location...")
            val spot = WorldPlacesService.reverseGeocodeSpot(lat, lng)
            val listIds = listOfNotNull(targetListId)
            val readySpot = spot.copy(
                listIds = listIds,
                isUnsorted = listIds.isEmpty(),
                createdAt = System.currentTimeMillis()
            )
            updateAndPersist { state ->
                state.copy(
                    spots = listOf(readySpot) + state.spots,
                    profile = state.profile.copy(
                        visitedCountryCodes = (state.profile.visitedCountryCodes + listOfNotNull(readySpot.countryCode.takeIf { it.length == 2 })).distinct()
                    )
                )
            }
            _selectedSpot.value = readySpot
            showToast("Pinned ${readySpot.name}!")
        }
    }

    fun createList(name: String, folderId: String? = null, initialSpotIds: List<String> = emptyList()): String {
        val listId = "list_${UUID.randomUUID().toString().take(8)}"
        val cover = _appState.value.spots.firstOrNull { it.id in initialSpotIds }?.imageUrl.orEmpty()
        val newList = SpotList(
            id = listId,
            name = name.trim().ifBlank { "Saved Collection" },
            subtitle = "Personal list",
            coverUrl = cover,
            folderId = folderId,
            collaborators = listOf(currentOwnerCollaborator()),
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

    fun deleteList(listId: String) {
        updateAndPersist { state ->
            state.copy(
                lists = state.lists.filterNot { it.id == listId },
                spots = state.spots.map { sp ->
                    val nextIds = sp.listIds - listId
                    sp.copy(listIds = nextIds, isUnsorted = nextIds.isEmpty())
                }
            )
        }
        if (_selectedListId.value == listId) _selectedListId.value = null
        showToast("Deleted list")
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
        sourceTitle: String = "Imported Places",
        sourceType: SourceType = SourceType.EXPLORE
    ) {
        if (spotsToSave.isEmpty()) return
        val saveDirectUnsorted = _appState.value.profile.saveStraightToUnsorted && targetListId == null && newListName == null
        val resolvedListId = when {
            saveDirectUnsorted -> null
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
                        isUnsorted = updatedLists.isEmpty(),
                        imageUrl = existing.imageUrl.ifBlank { incoming.imageUrl }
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
                sourceUrlOrSummary = "${savedIds.size} verified place(s)",
                spotIds = savedIds,
                timestampText = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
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
        showToast("Saved ${spotsToSave.size} spot(s) to $listLabel", withConfetti = true)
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

    fun updateSpotDetails(
        spotId: String,
        name: String,
        category: SpotCategory,
        durationMinutes: Int,
        personalNote: String
    ) {
        updateAndPersist { state ->
            state.copy(
                spots = state.spots.map {
                    if (it.id == spotId) {
                        it.copy(
                            name = name.trim().ifBlank { it.name },
                            category = category,
                            defaultDurationMinutes = durationMinutes.coerceIn(15, 480),
                            personalNote = personalNote
                        )
                    } else it
                }
            )
        }
        showToast("Updated place details")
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
                                subtitle = "Auto-sorted collection",
                                coverUrl = spotCover,
                                collaborators = listOf(currentOwnerCollaborator())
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

    // ---- Trips, Countdowns & Smart AI Itinerary ----
    fun createTripFromWizard(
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
    ): String {
        val tripId = "trip_${UUID.randomUUID().toString().take(8)}"
        val days = if (autoPlanWithAi) {
            SmartLocationParser.buildOptimizedDays(
                spots = selectedSpots,
                dayCount = dayCount,
                preferredTransport = TransportMode.WALKING,
                startHour = 9
            )
        } else {
            (1..dayCount.coerceAtLeast(1)).map { d ->
                TripDay(dayNumber = d, areaTitle = "${destination.city} · Day $d", startHour = 9)
            }
        }

        val coverPhoto = destination.coverUrl.ifBlank {
            selectedSpots.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty()
        }

        val newTrip = Trip(
            id = tripId,
            title = customTitle.trim().ifBlank { "$dayCount-Day ${destination.city} Trip" },
            destination = destination.city,
            country = destination.country,
            countryCode = destination.countryCode,
            centerLat = destination.lat,
            centerLng = destination.lng,
            coverUrl = coverPhoto,
            dateRangeText = dateRangeText,
            startDateIso = if (isFlexibleDates) "" else startDateIso,
            endDateIso = if (isFlexibleDates) "" else endDateIso,
            isFlexibleDates = isFlexibleDates,
            days = days,
            unplannedSpotIds = if (autoPlanWithAi) emptyList() else selectedSpots.map { it.id },
            lodgings = listOfNotNull(lodging),
            checklist = listOf(
                TripChecklistItem("chk_1", "Passport / ID & boarding passes"),
                TripChecklistItem("chk_2", "Download offline area map for ${destination.city}")
            ),
            collaborators = listOf(currentOwnerCollaborator()),
            inviteCode = tripId.takeLast(6),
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
                    visitedCountryCodes = (state.profile.visitedCountryCodes + listOfNotNull(destination.countryCode.takeIf { it.length == 2 })).distinct()
                )
            )
        }
        return tripId
    }

    fun updateTripTitleAndDates(
        tripId: String,
        newTitle: String,
        startDate: LocalDate,
        endDate: LocalDate
    ) {
        val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        val rangeText = "${startDate.format(fmt)} - ${endDate.format(fmt)}"
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id == tripId) {
                        trip.copy(
                            title = newTitle.trim().ifBlank { trip.title },
                            startDateIso = startDate.toString(),
                            endDateIso = endDate.toString(),
                            dateRangeText = rangeText,
                            isFlexibleDates = false
                        )
                    } else trip
                }
            )
        }
        showToast("Updated trip dates & countdown")
    }

    fun duplicateTrip(tripId: String) {
        val source = _appState.value.trips.find { it.id == tripId } ?: return
        val copyTrip = source.copy(
            id = "trip_${UUID.randomUUID().toString().take(8)}",
            title = "${source.title} (Copy)",
            createdAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            state.copy(trips = listOf(copyTrip) + state.trips)
        }
        showToast("Duplicated ${source.title}")
    }

    fun deleteTrip(tripId: String) {
        updateAndPersist { state ->
            state.copy(trips = state.trips.filterNot { it.id == tripId })
        }
        if (_selectedTripId.value == tripId) _selectedTripId.value = null
        showToast("Deleted trip")
    }

    fun toggleTripChecklistItem(tripId: String, itemId: String) {
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) trip
                    else trip.copy(
                        checklist = trip.checklist.map {
                            if (it.id == itemId) it.copy(isChecked = !it.isChecked) else it
                        }
                    )
                }
            )
        }
    }

    fun addTripChecklistItem(tripId: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) trip
                    else trip.copy(
                        checklist = trip.checklist + TripChecklistItem("chk_${UUID.randomUUID().toString().take(6)}", clean)
                    )
                }
            )
        }
    }

    fun updateDayStartTime(tripId: String, dayNumber: Int, hour: Int, minute: Int) {
        updateAndPersist { state ->
            val spotMap = state.spots.associateBy { it.id }
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) return@map trip
                    previousTripSnapshot = trip
                    trip.copy(
                        days = trip.days.map { d ->
                            if (d.dayNumber == dayNumber) {
                                SmartLocationParser.recomputeDayTimeline(
                                    d.copy(startHour = hour, startMinute = minute),
                                    spotMap,
                                    trip.preferredTransport
                                )
                            } else d
                        }
                    )
                }
            )
        }
        showToast("Updated Day $dayNumber start time")
    }

    fun updateStopDuration(tripId: String, dayNumber: Int, spotId: String, newDurationMins: Int) {
        updateAndPersist { state ->
            val spotMap = state.spots.associateBy { it.id }
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) return@map trip
                    previousTripSnapshot = trip
                    trip.copy(
                        days = trip.days.map { d ->
                            if (d.dayNumber == dayNumber) {
                                val updatedStops = d.stops.map { st ->
                                    if (st.spotId == spotId) st.copy(durationMinutes = newDurationMins) else st
                                }
                                SmartLocationParser.recomputeDayTimeline(
                                    d.copy(stops = updatedStops),
                                    spotMap,
                                    trip.preferredTransport
                                )
                            } else d
                        }
                    )
                }
            )
        }
    }

    fun addNewDayToTrip(tripId: String) {
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) trip
                    else {
                        val nextNum = trip.days.size + 1
                        trip.copy(
                            days = trip.days + TripDay(dayNumber = nextNum, areaTitle = "${trip.destination} · Day $nextNum", startHour = 9)
                        )
                    }
                }
            )
        }
        showToast("Added new day to trip")
    }

    fun addSpotToTrip(tripId: String, spot: Spot, dayNumber: Int? = null) {
        updateAndPersist { state ->
            val existingSpots = (listOf(spot) + state.spots).distinctBy { it.id }
            val spotMap = existingSpots.associateBy { it.id }
            state.copy(
                spots = existingSpots,
                trips = state.trips.map { trip ->
                    if (trip.id != tripId) return@map trip
                    previousTripSnapshot = trip
                    if (dayNumber == null) {
                        trip.copy(unplannedSpotIds = (trip.unplannedSpotIds + spot.id).distinct())
                    } else {
                        val updatedDays = trip.days.map { day ->
                            if (day.dayNumber == dayNumber && day.stops.none { it.spotId == spot.id }) {
                                val withNew = day.copy(stops = day.stops + TripStop(spotId = spot.id, durationMinutes = spot.defaultDurationMinutes))
                                SmartLocationParser.recomputeDayTimeline(withNew, spotMap, trip.preferredTransport)
                            } else day
                        }
                        trip.copy(
                            days = updatedDays,
                            unplannedSpotIds = trip.unplannedSpotIds - spot.id
                        )
                    }
                }
            )
        }
        showToast("Added ${spot.name} to trip")
    }

    fun reorderOrMoveTripStops(tripId: String, dayNumber: Int, orderedSpotIds: List<String>) {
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
                            SmartLocationParser.recomputeDayTimeline(day.copy(stops = stops), spotMap, trip.preferredTransport)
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
        showToast("Moved ${spotIds.size} stop(s) to Day $toDayNumber")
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
            state.copy(trips = state.trips.map { if (it.id == tripId) snap else it })
        }
        previousTripSnapshot = null
        showToast("Undone")
    }

    suspend fun askRelaxAi(tripId: String, prompt: String): AssistantMessage {
        val currentState = _appState.value
        val trip = currentState.trips.find { it.id == tripId }
            ?: return AssistantMessage("err", false, "Could not find active trip.")
        previousTripSnapshot = trip

        val result = RelaxAiEngine.processTripRequest(
            trip = trip,
            allSpots = currentState.spots,
            userMemories = currentState.profile.aiMemories,
            prompt = prompt
        )

        updateAndPersist { state ->
            val mergedSpots = (result.newlyDiscoveredSpots + state.spots).distinctBy { it.id }
            state.copy(
                spots = mergedSpots,
                trips = state.trips.map { if (it.id == tripId) result.updatedTrip else it }
            )
        }
        return result.replyMessage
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
        showToast("Saved stay: ${lodging.name}")
    }

    // ---- Live Social Media Travel Videos ----
    fun refreshSocialVideos(
        searchQuery: String = "",
        countryFilter: String = "All",
        categoryFilter: String = "All"
    ) {
        viewModelScope.launch {
            _isLoadingReels.value = true
            val fetched = SocialMediaService.fetchLiveSocialVideos(
                searchQuery = searchQuery,
                countryFilter = countryFilter,
                categoryFilter = categoryFilter
            )
            if (fetched.isNotEmpty()) {
                val bookmarkedIds = _appState.value.reels.filter { it.isBookmarked }.map { it.id }.toSet()
                val likedIds = _appState.value.reels.filter { it.isLiked }.map { it.id }.toSet()
                _liveSocialReels.value = fetched.map { r ->
                    r.copy(
                        isBookmarked = r.id in bookmarkedIds,
                        isLiked = r.id in likedIds
                    )
                }
            } else if (searchQuery.isNotBlank() || countryFilter != "All") {
                _liveSocialReels.value = emptyList()
            }
            _isLoadingReels.value = false
        }
    }

    fun addCustomSocialVideoByUrl(rawUrl: String) {
        viewModelScope.launch {
            showToast("Fetching social video...")
            val post = SocialMediaService.fetchPostMetadataFromUrl(rawUrl)
            val (city, country, cc) = SocialMediaService.inferPlaceHintFromCaption(
                "${post.title} ${post.description}",
                ""
            )
            val customReel = ExploreReel(
                id = "custom_${UUID.randomUUID().toString().take(8)}",
                creatorHandle = post.authorHandle,
                creatorRole = post.sourceType.displayName,
                caption = listOf(post.title, post.description).filter { it.isNotBlank() }.joinToString(" · "),
                country = country,
                countryCode = cc,
                city = city,
                filterCategory = SmartLocationParser.inferCategory(post.title).label,
                coverUrl = post.thumbnailUrl,
                videoStreamUrl = post.videoStreamUrl,
                originalPostUrl = post.resolvedUrl,
                sourcePlatform = post.sourceType.displayName,
                viewsText = "Saved Link",
                likesCount = 1,
                isBookmarked = true
            )
            _liveSocialReels.value = listOf(customReel) + _liveSocialReels.value
            updateAndPersist { state ->
                state.copy(reels = listOf(customReel) + state.reels)
            }
            showToast("Added video from ${post.sourceType.displayName}!")
        }
    }

    fun toggleReelLike(reel: ExploreReel) {
        val nextLiked = !reel.isLiked
        val updatedReel = reel.copy(
            isLiked = nextLiked,
            likesCount = (reel.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
        )
        _liveSocialReels.value = _liveSocialReels.value.map { if (it.id == reel.id) updatedReel else it }
        updateAndPersist { state ->
            val others = state.reels.filterNot { it.id == reel.id }
            state.copy(reels = if (nextLiked || updatedReel.isBookmarked) listOf(updatedReel) + others else others)
        }
    }

    fun toggleReelBookmark(reel: ExploreReel) {
        val nextSaved = !reel.isBookmarked
        val updatedReel = reel.copy(isBookmarked = nextSaved)
        _liveSocialReels.value = _liveSocialReels.value.map { if (it.id == reel.id) updatedReel else it }
        updateAndPersist { state ->
            val others = state.reels.filterNot { it.id == reel.id }
            state.copy(reels = if (nextSaved || updatedReel.isLiked) listOf(updatedReel) + others else others)
        }
        showToast(if (nextSaved) "Bookmarked video" else "Removed bookmark")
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
