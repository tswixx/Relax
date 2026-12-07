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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import travel.rhyme.app.data.*
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.theme.LauncherIconManager
import travel.rhyme.app.ui.theme.RhymeColors
import travel.rhyme.app.widget.RelaxCountdownWidgetReceiver
import java.net.URI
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

    private val _isHydrated = MutableStateFlow(false)
    val isHydrated: StateFlow<Boolean> = _isHydrated.asStateFlow()
    private val pendingPostHydrationActions = mutableListOf<() -> Unit>()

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

    private val _pendingSharedImageUris = MutableStateFlow<List<Uri>>(emptyList())
    val pendingSharedImageUris: StateFlow<List<Uri>> = _pendingSharedImageUris.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _showConfetti = MutableStateFlow(false)
    val showConfetti: StateFlow<Boolean> = _showConfetti.asStateFlow()

    private var previousTripSnapshot: Trip? = null
    private var iconSyncJob: Job? = null

    init {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val prefs = runCatching { context.relaxDataStore.data.firstOrNull() }.getOrNull()
            val savedJson = prefs?.get(stateKey)
            if (!savedJson.isNullOrBlank()) {
                runCatching {
                    json.decodeFromString<PersistedAppState>(savedJson)
                }.onSuccess { restored ->
                    val migrated = backfillSavedInputsIfNeeded(restored)
                    val externalWidgetStyle = RelaxCountdownWidgetReceiver.getStoredWidgetStyle(context)
                    val syncedState = if (externalWidgetStyle != null && externalWidgetStyle != migrated.profile.countdownWidgetStyle) {
                        migrated.copy(profile = migrated.profile.copy(countdownWidgetStyle = externalWidgetStyle))
                    } else migrated
                    RhymeColors.applyPreset(syncedState.profile.themePreset)
                    _appState.value = syncedState
                    RelaxCountdownWidgetReceiver.syncTripsToWidget(
                        context = context,
                        trips = syncedState.trips,
                        themePreset = syncedState.profile.themePreset,
                        widgetStyle = syncedState.profile.countdownWidgetStyle
                    )
                    LauncherIconManager.syncLauncherIcon(context, syncedState.profile.themePreset)
                }
            }
            _isHydrated.value = true

            val queued = synchronized(pendingPostHydrationActions) {
                pendingPostHydrationActions.toList().also { pendingPostHydrationActions.clear() }
            }
            queued.forEach { action -> action() }

            // Single serialized collector so concurrent state updates never race when writing DataStore
            _appState
                .drop(1)
                .collectLatest { latestState ->
                    runCatching {
                        val serialized = withContext(Dispatchers.Default) {
                            json.encodeToString(latestState)
                        }
                        context.relaxDataStore.edit { editPrefs ->
                            editPrefs[stateKey] = serialized
                        }
                    }
                }
        }
        viewModelScope.launch {
            _geoData.value = GeoAssetsLoader.load(getApplication())
        }
    }

    private fun runWhenHydrated(block: () -> Unit) {
        if (_isHydrated.value) {
            block()
        } else {
            synchronized(pendingPostHydrationActions) {
                if (_isHydrated.value) block() else pendingPostHydrationActions.add(block)
            }
        }
    }

    private fun updateAndPersist(transform: (PersistedAppState) -> PersistedAppState) {
        var latest: PersistedAppState? = null
        _appState.update { current ->
            transform(current).also { latest = it }
        }
        val updated = latest ?: _appState.value
        RhymeColors.applyPreset(updated.profile.themePreset)
        _selectedSpot.value?.let { sel ->
            _selectedSpot.value = updated.spots.find { it.id == sel.id }
        }
        RelaxCountdownWidgetReceiver.syncTripsToWidget(
            context = getApplication(),
            trips = updated.trips,
            themePreset = updated.profile.themePreset,
            widgetStyle = updated.profile.countdownWidgetStyle
        )
    }

    /**
     * Ensures any videos, links, notes, or custom reels the user previously added before `savedInputs`
     * existed are seamlessly present in their personal Saved Vault.
     */
    private fun backfillSavedInputsIfNeeded(state: PersistedAppState): PersistedAppState {
        val existingUrls = state.savedInputs.mapNotNull { it.originalUrl.takeIf { u -> u.isNotBlank() } }.toMutableSet()
        val existingIds = state.savedInputs.map { it.id }.toMutableSet()
        val additions = mutableListOf<SavedInputItem>()

        // 1. User-saved or custom reels
        for (reel in state.reels) {
            val migId = "mig_reel_${reel.id}"
            if (migId in existingIds) continue
            if (reel.originalPostUrl.isNotBlank() && reel.originalPostUrl in existingUrls) continue
            val isVid = reel.videoStreamUrl.isNotBlank() ||
                reel.sourcePlatform.equals("TikTok", true) ||
                reel.sourcePlatform.equals("YouTube", true) ||
                reel.sourcePlatform.equals("Instagram", true)
            additions.add(
                SavedInputItem(
                    id = migId,
                    kind = if (isVid) SavedInputKind.VIDEO else SavedInputKind.SOCIAL_POST,
                    sourceType = when {
                        reel.sourcePlatform.contains("tiktok", true) -> SourceType.TIKTOK
                        reel.sourcePlatform.contains("instagram", true) -> SourceType.INSTAGRAM
                        reel.sourcePlatform.contains("youtube", true) -> SourceType.YOUTUBE
                        else -> SourceType.WEB
                    },
                    title = reel.caption.lineSequence().firstOrNull()?.take(80)?.ifBlank { "Saved Video" } ?: "Saved Video",
                    captionOrBody = reel.caption,
                    originalUrl = reel.originalPostUrl,
                    videoStreamUrl = reel.videoStreamUrl,
                    thumbnailOrImageUri = reel.coverUrl,
                    authorOrDomain = reel.creatorHandle,
                    city = reel.city.takeUnless { it.equals("Worldwide", true) }.orEmpty(),
                    country = reel.country.takeUnless { it.equals("Explore", true) }.orEmpty(),
                    countryCode = reel.countryCode,
                    spotIds = reel.spotIds
                )
            )
            if (reel.originalPostUrl.isNotBlank()) existingUrls.add(reel.originalPostUrl)
            existingIds.add(migId)
        }

        // 2. Spots with an imported sourceUrl not yet represented
        state.spots
            .filter { it.sourceUrl.isNotBlank() && it.sourceUrl !in existingUrls }
            .groupBy { it.sourceUrl }
            .forEach { (url, groupSpots) ->
                val lead = groupSpots.first()
                val kind = inferSavedKind(lead.sourceType, url, "")
                val matchingTrip = state.trips.firstOrNull { t ->
                    val tIds = (t.days.flatMap { d -> d.stops.map { s -> s.spotId } } + t.unplannedSpotIds).toSet()
                    groupSpots.any { it.id in tIds }
                }
                additions.add(
                    SavedInputItem(
                        id = "mig_src_${url.hashCode()}",
                        kind = kind,
                        sourceType = lead.sourceType,
                        title = lead.sourceTitle.ifBlank { lead.name },
                        captionOrBody = groupSpots.joinToString(" · ") { it.name },
                        originalUrl = url,
                        thumbnailOrImageUri = lead.imageUrl,
                        authorOrDomain = domainFromUrl(url).ifBlank { lead.sourceType.displayName },
                        city = lead.city,
                        country = lead.country,
                        countryCode = lead.countryCode,
                        tripId = matchingTrip?.id,
                        spotIds = groupSpots.map { it.id },
                        createdAt = lead.createdAt
                    )
                )
                existingUrls.add(url)
            }

        // 3. Trip notes entered during Trip Wizard
        for (trip in state.trips) {
            val migTripNoteId = "mig_tripnote_${trip.id}"
            if (trip.tripNotes.isNotBlank() && migTripNoteId !in existingIds &&
                state.savedInputs.none { it.tripId == trip.id && it.captionOrBody == trip.tripNotes }
            ) {
                additions.add(
                    SavedInputItem(
                        id = migTripNoteId,
                        kind = SavedInputKind.NOTE,
                        sourceType = SourceType.NOTES,
                        title = "${trip.title} · Trip Notes",
                        captionOrBody = trip.tripNotes,
                        thumbnailOrImageUri = trip.coverUrl,
                        authorOrDomain = trip.destination,
                        city = trip.destination,
                        country = trip.country,
                        countryCode = trip.countryCode,
                        tripId = trip.id,
                        createdAt = trip.createdAt
                    )
                )
                existingIds.add(migTripNoteId)
            }
        }

        return if (additions.isEmpty()) state else state.copy(
            savedInputs = (state.savedInputs + additions).sortedByDescending { it.createdAt }
        )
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
        runWhenHydrated {
            if (sharedText.contains("RLXT-") || sharedText.contains("RLXL-") || sharedText.contains("relax://join")) {
                if (importShareCode(sharedText)) return@runWhenHydrated
            }
            _pendingSharedText.value = sharedText
            if (_appState.value.profile.isLoggedIn && _appState.value.profile.hasCompletedOnboarding) {
                _showAddImportSheet.value = true
            }
        }
    }

    fun handleIncomingShareImages(uris: List<Uri>) {
        runWhenHydrated {
            _pendingSharedImageUris.value = uris
            if (_appState.value.profile.isLoggedIn && _appState.value.profile.hasCompletedOnboarding) {
                _showAddImportSheet.value = true
            }
        }
    }

    fun handleIncomingDeepLinkCode(codeParam: String) {
        runWhenHydrated {
            if (!importShareCode(codeParam)) {
                showToast("Invalid or expired Relax share link")
            }
        }
    }

    fun handleIncomingOpenTripFromWidget(tripId: String) {
        runWhenHydrated {
            val found = _appState.value.trips.find { it.id == tripId }
            if (found != null) {
                _activeTab.value = AppMainTab.TRIPS
                _selectedListId.value = null
                _showCreateTripWizard.value = false
                _selectedTripId.value = found.id
            } else {
                _activeTab.value = AppMainTab.TRIPS
            }
        }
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

    private fun resetTransientNavigation() {
        _selectedTripId.value = null
        _selectedListId.value = null
        _selectedSpot.value = null
        _showCreateTripWizard.value = false
        _showAddImportSheet.value = false
    }

    // ---- Google Sign-In, Email OTP Code Verification & Local Profile ----
    fun loginSimple(
        displayName: String,
        handle: String,
        homeCity: String = "",
        email: String = "",
        authProvider: String = "LOCAL"
    ) {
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
                    email = email.trim().ifBlank { state.profile.email },
                    authProvider = authProvider,
                    homeCity = homeCity.trim().ifBlank { state.profile.homeCity },
                    joinedAtEpochMillis = recordedJoin,
                    isLoggedIn = true,
                    hasCompletedOnboarding = true
                )
            )
        }
        if (!_pendingSharedText.value.isNullOrBlank() || _pendingSharedImageUris.value.isNotEmpty()) {
            _showAddImportSheet.value = true
        }
        LauncherIconManager.syncLauncherIcon(getApplication(), _appState.value.profile.themePreset)
        showToast("Welcome to Relax, ${displayName.trim().ifBlank { "Traveller" }}!")
    }

    fun signOut() {
        resetTransientNavigation()
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(isLoggedIn = false))
        }
        showToast("Signed out")
    }

    fun loadOptionalStarterInspiration() {
        updateAndPersist { state ->
            val (starterSpots, starterLists, starterTrips) = SeedCatalog.buildOptionalStarterPack(state.profile.displayName)
            val starterTrip = starterTrips.firstOrNull()
            val sampleSavedNote = if (starterTrip != null && state.savedInputs.none { it.id == "starter_kyoto_note" }) {
                listOf(
                    SavedInputItem(
                        id = "starter_kyoto_note",
                        kind = SavedInputKind.NOTE,
                        sourceType = SourceType.NOTES,
                        title = "Kyoto Saved cafés & temple notes",
                        captionOrBody = "Morning espresso at Weekenders Coffee Tominokoji, stroll Nishiki Market before noon, golden hour at Kiyomizu-dera & Fushimi Inari.",
                        thumbnailOrImageUri = starterTrip.coverUrl,
                        authorOrDomain = "Kyoto, Japan",
                        city = "Kyoto",
                        country = "Japan",
                        countryCode = "JP",
                        tripId = starterTrip.id,
                        spotIds = starterSpots.map { it.id }
                    )
                )
            } else emptyList()

            state.copy(
                spots = (starterSpots + state.spots).distinctBy { it.id },
                lists = (starterLists + state.lists).distinctBy { it.id },
                trips = (starterTrips + state.trips).distinctBy { it.id },
                savedInputs = sampleSavedNote + state.savedInputs,
                profile = state.profile.copy(
                    visitedCountryCodes = (state.profile.visitedCountryCodes + "JP").distinct()
                )
            )
        }
        showToast("Added Kyoto starter example", withConfetti = true)
    }

    fun setThemePreset(preset: RelaxThemePreset, applyLauncherIconNow: Boolean = true) {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(themePreset = preset))
        }
        showToast("Theme & app icon: ${preset.displayName}")
        if (applyLauncherIconNow) {
            iconSyncJob?.cancel()
            iconSyncJob = viewModelScope.launch {
                val context = getApplication<Application>()
                val snapshot = _appState.value
                runCatching {
                    val serialized = withContext(Dispatchers.Default) {
                        json.encodeToString(snapshot)
                    }
                    context.relaxDataStore.edit { editPrefs ->
                        editPrefs[stateKey] = serialized
                    }
                }
                LauncherIconManager.syncLauncherIcon(
                    context = context,
                    targetPreset = preset,
                    forceLauncherCacheFlush = false
                )
            }
        }
    }

    fun setMapStyle(style: MapTileStyle) {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(mapStyle = style))
        }
    }

    fun cycleCountdownWidgetStyle() {
        val all = CountdownWidgetStyle.entries
        var chosen = CountdownWidgetStyle.DUAL_HORIZON
        updateAndPersist { state ->
            val next = all[(all.indexOf(state.profile.countdownWidgetStyle) + 1) % all.size]
            chosen = next
            state.copy(profile = state.profile.copy(countdownWidgetStyle = next))
        }
        showToast("Home widget style: ${chosen.label}")
    }

    fun setCountdownWidgetStyle(style: CountdownWidgetStyle) {
        updateAndPersist { state ->
            state.copy(profile = state.profile.copy(countdownWidgetStyle = style))
        }
        showToast("Home widget style: ${style.label}")
    }

    fun syncExternalWidgetStyleIfChanged() {
        val ext = RelaxCountdownWidgetReceiver.getStoredWidgetStyle(getApplication()) ?: return
        if (ext != _appState.value.profile.countdownWidgetStyle) {
            updateAndPersist { state ->
                state.copy(profile = state.profile.copy(countdownWidgetStyle = ext))
            }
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

        resetTransientNavigation()
        val now = System.currentTimeMillis()
        updateAndPersist {
            val hydrated = backfillSavedInputsIfNeeded(parsed)
            hydrated.copy(
                profile = hydrated.profile.copy(
                    joinedAtEpochMillis = if (hydrated.profile.joinedAtEpochMillis > 0L) hydrated.profile.joinedAtEpochMillis else now,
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
        resetTransientNavigation()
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
                    displayName = displayName.trim().ifBlank { state.profile.displayName },
                    bio = bio,
                    homeCity = homeCity.trim(),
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
                        inviteCode = newTripId.takeLast(6),
                        collaborators = (listOf(senderCollab, meCollab) + bundle.trip.collaborators).distinctBy { it.name },
                        createdAt = System.currentTimeMillis()
                    )
                    updateAndPersist { state ->
                        val existingMap = state.spots.associateBy { it.id }.toMutableMap()
                        for (incoming in bundle.spots) {
                            if (incoming.id !in existingMap) {
                                existingMap[incoming.id] = incoming.copy(listIds = emptyList(), isUnsorted = true)
                            }
                        }
                        state.copy(
                            spots = existingMap.values.toList(),
                            trips = listOf(importedTrip) + state.trips
                        )
                    }
                    _showCreateTripWizard.value = false
                    _showAddImportSheet.value = false
                    _selectedListId.value = null
                    _activeTab.value = AppMainTab.TRIPS
                    _selectedTripId.value = newTripId
                    showToast("Imported \"${importedTrip.title}\" from ${bundle.sharedBy}!", withConfetti = true)
                    return true
                }

                is DecodedSharePayload.ListPayload -> {
                    val bundle = decoded.bundle
                    val newListId = "list_${UUID.randomUUID().toString().take(8)}"
                    val sanitizedSpots = bundle.spots.map { sp ->
                        sp.copy(listIds = listOf(newListId), isUnsorted = false)
                    }
                    val importedList = bundle.list.copy(
                        id = newListId,
                        folderId = null,
                        subtitle = "Shared by ${bundle.sharedBy}",
                        createdAt = System.currentTimeMillis()
                    )
                    updateAndPersist { state ->
                        val existingMap = state.spots.associateBy { it.id }.toMutableMap()
                        for (sp in sanitizedSpots) {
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
                    _showCreateTripWizard.value = false
                    _showAddImportSheet.value = false
                    _selectedTripId.value = null
                    _activeTab.value = AppMainTab.SPOTS
                    _selectedListId.value = newListId
                    showToast("Imported list \"${importedList.name}\" (${sanitizedSpots.size} spots)!", withConfetti = true)
                    return true
                }
            }
        }

        val localTrip = _appState.value.trips.firstOrNull {
            it.inviteCode.equals(clean, true) || it.id.endsWith(clean, true)
        }
        if (localTrip != null) {
            _showAddImportSheet.value = false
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
                state.copy(spots = listOf(readySpot) + state.spots)
            }
            _selectedSpot.value = readySpot
            showToast("Pinned ${readySpot.name}!")
        }
    }

    fun createList(name: String, folderId: String? = null, initialSpotIds: List<String> = emptyList()): String {
        val listId = "list_${UUID.randomUUID().toString().take(8)}"
        updateAndPersist { state ->
            val cover = state.spots.firstOrNull { it.id in initialSpotIds }?.imageUrl.orEmpty()
            val newList = SpotList(
                id = listId,
                name = name.trim().ifBlank { "Saved Collection" },
                subtitle = "Personal list",
                coverUrl = cover,
                folderId = folderId,
                collaborators = listOf(currentOwnerCollaborator()),
                createdAt = System.currentTimeMillis()
            )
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
            val remainingListIds = state.lists.filterNot { it.id == listId }.map { it.id }.toSet()
            state.copy(
                lists = state.lists.filterNot { it.id == listId },
                spots = state.spots.map { sp ->
                    val nextIds = sp.listIds.filter { it in remainingListIds }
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
        sourceType: SourceType = SourceType.EXPLORE,
        rawInputContent: String = "",
        persistedMediaUris: List<String> = emptyList(),
        linkedTripId: String? = null
    ) {
        if (spotsToSave.isEmpty() && rawInputContent.isBlank() && persistedMediaUris.isEmpty()) return

        var createdOrTargetName = "Unsorted"
        updateAndPersist { state ->
            val saveDirectUnsorted = state.profile.saveStraightToUnsorted && targetListId == null && newListName == null
            var updatedLists = state.lists
            val resolvedListId: String? = when {
                saveDirectUnsorted -> null
                !newListName.isNullOrBlank() -> {
                    val freshListId = "list_${UUID.randomUUID().toString().take(8)}"
                    val cover = spotsToSave.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl
                        ?: persistedMediaUris.firstOrNull().orEmpty()
                    val freshList = SpotList(
                        id = freshListId,
                        name = newListName.trim().ifBlank { "Saved Collection" },
                        subtitle = "Personal list",
                        coverUrl = cover,
                        collaborators = listOf(currentOwnerCollaborator()),
                        createdAt = System.currentTimeMillis()
                    )
                    updatedLists = listOf(freshList) + state.lists
                    createdOrTargetName = freshList.name
                    freshListId
                }
                !targetListId.isNullOrBlank() -> {
                    createdOrTargetName = state.lists.find { it.id == targetListId }?.name ?: "List"
                    targetListId
                }
                else -> null
            }

            val existingById = state.spots.associateBy { it.id }.toMutableMap()
            val savedIds = mutableListOf<String>()

            for (incoming in spotsToSave) {
                val existing = existingById[incoming.id]
                    ?: existingById.values.firstOrNull {
                        it.name.equals(incoming.name, true) && it.city.equals(incoming.city, true)
                    }
                if (existing != null) {
                    val updatedSpotLists = if (resolvedListId != null) {
                        (existing.listIds + resolvedListId).distinct()
                    } else existing.listIds
                    val updated = existing.copy(
                        listIds = updatedSpotLists,
                        isUnsorted = updatedSpotLists.isEmpty(),
                        imageUrl = existing.imageUrl.ifBlank { incoming.imageUrl },
                        sourceUrl = existing.sourceUrl.ifBlank { incoming.sourceUrl },
                        sourceTitle = existing.sourceTitle.ifBlank { incoming.sourceTitle }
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

            val updatedSavedInputs = appendVaultEntryFromImport(
                currentInputs = state.savedInputs,
                sourceType = sourceType,
                sourceTitle = sourceTitle,
                rawInputContent = rawInputContent,
                persistedMediaUris = persistedMediaUris,
                spots = spotsToSave,
                savedSpotIds = savedIds,
                tripId = linkedTripId
            )

            state.copy(
                lists = updatedLists,
                spots = existingById.values.sortedByDescending { it.createdAt },
                importHistory = if (savedIds.isNotEmpty()) listOf(historyEntry) + state.importHistory else state.importHistory,
                savedInputs = updatedSavedInputs
            )
        }

        if (spotsToSave.isNotEmpty()) {
            showToast("Saved ${spotsToSave.size} spot(s) to $createdOrTargetName", withConfetti = true)
        } else {
            showToast("Saved to your Vault!")
        }
    }

    private fun appendVaultEntryFromImport(
        currentInputs: List<SavedInputItem>,
        sourceType: SourceType,
        sourceTitle: String,
        rawInputContent: String,
        persistedMediaUris: List<String>,
        spots: List<Spot>,
        savedSpotIds: List<String>,
        tripId: String?
    ): List<SavedInputItem> {
        if (sourceType == SourceType.MANUAL && rawInputContent.isBlank() && persistedMediaUris.isEmpty()) {
            return currentInputs
        }
        val firstUrl = Regex("https?://[^\\s<>\"']+").find(rawInputContent)?.value
            ?: spots.firstOrNull { it.sourceUrl.isNotBlank() }?.sourceUrl.orEmpty()
        val leadSpot = spots.firstOrNull()
        val kind = when {
            persistedMediaUris.isNotEmpty() && sourceType == SourceType.SCREENSHOT -> SavedInputKind.SCREENSHOT
            else -> inferSavedKind(sourceType, firstUrl, rawInputContent)
        }

        // Deduplicate if same URL already exists: merge spotIds and tripId
        if (firstUrl.isNotBlank()) {
            val existingIdx = currentInputs.indexOfFirst { it.originalUrl.equals(firstUrl, true) }
            if (existingIdx >= 0) {
                val prev = currentInputs[existingIdx]
                val merged = prev.copy(
                    spotIds = (prev.spotIds + savedSpotIds).distinct(),
                    tripId = tripId ?: prev.tripId,
                    thumbnailOrImageUri = prev.thumbnailOrImageUri.ifBlank {
                        persistedMediaUris.firstOrNull() ?: leadSpot?.imageUrl.orEmpty()
                    }
                )
                return currentInputs.toMutableList().apply { set(existingIdx, merged) }
            }
        }

        val cleanBody = rawInputContent.trim().ifBlank {
            spots.joinToString(" · ") { it.name }
        }
        val item = SavedInputItem(
            id = "vault_${UUID.randomUUID().toString().take(8)}",
            kind = kind,
            sourceType = sourceType,
            title = sourceTitle.ifBlank {
                cleanBody.lineSequence().firstOrNull()?.take(72)?.ifBlank { sourceType.displayName } ?: sourceType.displayName
            },
            captionOrBody = cleanBody,
            originalUrl = firstUrl,
            videoStreamUrl = if (isDirectPlayableVideoUrl(firstUrl)) firstUrl else "",
            thumbnailOrImageUri = persistedMediaUris.firstOrNull()
                ?: leadSpot?.imageUrl.orEmpty(),
            extraImageUris = if (persistedMediaUris.size > 1) persistedMediaUris.drop(1) else emptyList(),
            authorOrDomain = domainFromUrl(firstUrl).ifBlank { sourceType.displayName },
            city = leadSpot?.city.orEmpty(),
            country = leadSpot?.country.orEmpty(),
            countryCode = leadSpot?.countryCode.orEmpty(),
            tripId = tripId,
            spotIds = savedSpotIds,
            createdAt = System.currentTimeMillis()
        )
        return listOf(item) + currentInputs
    }

    fun assignSpotToList(spotId: String, listId: String) {
        var added = true
        updateAndPersist { state ->
            state.copy(
                spots = state.spots.map { spot ->
                    if (spot.id == spotId) {
                        val nextIds = if (listId in spot.listIds) {
                            added = false
                            spot.listIds - listId
                        } else {
                            added = true
                            (spot.listIds + listId).distinct()
                        }
                        spot.copy(
                            listIds = nextIds,
                            isUnsorted = nextIds.isEmpty()
                        )
                    } else spot
                }
            )
        }
        val listName = _appState.value.lists.find { it.id == listId }?.name ?: "List"
        showToast(if (added) "Added to $listName" else "Removed from $listName")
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
            val remainingSpots = state.spots.filterNot { it.id == spotId }
            val spotMap = remainingSpots.associateBy { it.id }
            val cleanedTrips = state.trips.map { trip ->
                val hadStop = trip.days.any { d -> d.stops.any { it.spotId == spotId } }
                val updatedDays = if (hadStop) {
                    trip.days.map { day ->
                        if (day.stops.any { it.spotId == spotId }) {
                            SmartLocationParser.recomputeDayTimeline(
                                day.copy(stops = day.stops.filterNot { it.spotId == spotId }),
                                spotMap,
                                trip.preferredTransport
                            )
                        } else day
                    }
                } else trip.days
                trip.copy(
                    days = updatedDays,
                    unplannedSpotIds = trip.unplannedSpotIds - spotId
                )
            }
            val cleanedHistory = state.importHistory.map { h ->
                h.copy(spotIds = h.spotIds - spotId)
            }
            val cleanedInputs = state.savedInputs.map { inp ->
                inp.copy(spotIds = inp.spotIds - spotId)
            }
            state.copy(
                spots = remainingSpots,
                trips = cleanedTrips,
                importHistory = cleanedHistory,
                savedInputs = cleanedInputs
            )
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
        autoPlanWithAi: Boolean,
        rawImportedSource: String = "",
        importedSourceType: SourceType = SourceType.MANUAL,
        persistedMediaUris: List<String> = emptyList()
    ): String {
        val tripId = "trip_${UUID.randomUUID().toString().take(8)}"
        val safeDayCount = dayCount.coerceIn(1, 30)
        val days = if (autoPlanWithAi) {
            SmartLocationParser.buildOptimizedDays(
                spots = selectedSpots,
                dayCount = safeDayCount,
                preferredTransport = TransportMode.WALKING,
                startHour = 9
            )
        } else {
            (1..safeDayCount).map { d ->
                TripDay(dayNumber = d, areaTitle = "${destination.city} · Day $d", startHour = 9)
            }
        }

        val coverPhoto = destination.coverUrl.ifBlank {
            selectedSpots.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl
                ?: persistedMediaUris.firstOrNull().orEmpty()
        }

        val resolvedTitle = customTitle.trim().ifBlank { "$safeDayCount-Day ${destination.city} Trip" }
        val newTrip = Trip(
            id = tripId,
            title = resolvedTitle,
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
                TripChecklistItem("chk_2", "Check saved places & offline map for ${destination.city}")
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

            var updatedInputs = state.savedInputs
            if (rawImportedSource.isNotBlank() || persistedMediaUris.isNotEmpty()) {
                updatedInputs = appendVaultEntryFromImport(
                    currentInputs = updatedInputs,
                    sourceType = importedSourceType,
                    sourceTitle = resolvedTitle,
                    rawInputContent = rawImportedSource,
                    persistedMediaUris = persistedMediaUris,
                    spots = selectedSpots,
                    savedSpotIds = selectedSpots.map { it.id },
                    tripId = tripId
                )
            } else if (notes.isNotBlank()) {
                updatedInputs = listOf(
                    SavedInputItem(
                        id = "vault_${UUID.randomUUID().toString().take(8)}",
                        kind = SavedInputKind.NOTE,
                        sourceType = SourceType.NOTES,
                        title = "$resolvedTitle · Notes",
                        captionOrBody = notes.trim(),
                        thumbnailOrImageUri = coverPhoto,
                        authorOrDomain = destination.city,
                        city = destination.city,
                        country = destination.country,
                        countryCode = destination.countryCode,
                        tripId = tripId,
                        spotIds = selectedSpots.map { it.id }
                    )
                ) + updatedInputs
            }

            state.copy(
                spots = existingById.values.toList(),
                trips = listOf(newTrip) + state.trips,
                savedInputs = updatedInputs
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
        val safeEnd = if (endDate.isBefore(startDate)) startDate else endDate
        val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        val rangeText = "${startDate.format(fmt)} - ${safeEnd.format(fmt)}"
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { trip ->
                    if (trip.id == tripId) {
                        trip.copy(
                            title = newTitle.trim().ifBlank { trip.title },
                            startDateIso = startDate.toString(),
                            endDateIso = safeEnd.toString(),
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
        val newId = "trip_${UUID.randomUUID().toString().take(8)}"
        val copyTrip = source.copy(
            id = newId,
            title = "${source.title} (Copy)",
            inviteCode = newId.takeLast(6),
            createdAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            state.copy(trips = listOf(copyTrip) + state.trips)
        }
        showToast("Duplicated ${source.title}")
    }

    fun deleteTrip(tripId: String) {
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.filterNot { it.id == tripId },
                savedInputs = state.savedInputs.map { if (it.tripId == tripId) it.copy(tripId = null) else it }
            )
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
                        val nextNum = (trip.days.maxOfOrNull { it.dayNumber } ?: 0) + 1
                        val startParsed = runCatching { if (trip.startDateIso.isNotBlank()) LocalDate.parse(trip.startDateIso) else null }.getOrNull()
                        val updatedEndIso = if (startParsed != null && !trip.isFlexibleDates) {
                            startParsed.plusDays((nextNum - 1).coerceAtLeast(0).toLong()).toString()
                        } else trip.endDateIso
                        val updatedRange = if (startParsed != null && updatedEndIso.isNotBlank() && !trip.isFlexibleDates) {
                            val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
                            "${startParsed.format(fmt)} - ${LocalDate.parse(updatedEndIso).format(fmt)}"
                        } else trip.dateRangeText

                        trip.copy(
                            days = trip.days + TripDay(dayNumber = nextNum, areaTitle = "${trip.destination} · Day $nextNum", startHour = 9),
                            endDateIso = updatedEndIso,
                            dateRangeText = updatedRange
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
                        val baseDays = trip.days.ifEmpty {
                            listOf(TripDay(dayNumber = 1, areaTitle = "${trip.destination} · Day 1", startHour = 9))
                        }
                        val targetDayExists = baseDays.any { it.dayNumber == dayNumber }
                        val effectiveTargetDay = if (targetDayExists) dayNumber else baseDays.first().dayNumber
                        val updatedDays = baseDays.map { day ->
                            if (day.dayNumber == effectiveTargetDay && day.stops.none { it.spotId == spot.id }) {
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
                                day.stops.find { it.spotId == id }
                                    ?: TripStop(spotId = id, durationMinutes = spotMap[id]?.defaultDurationMinutes ?: 90)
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
                    val fromDayStopsById = trip.days.find { it.dayNumber == fromDayNumber }
                        ?.stops
                        ?.associateBy { it.spotId }
                        .orEmpty()
                    val updatedDays = trip.days.map { day ->
                        when (day.dayNumber) {
                            fromDayNumber -> SmartLocationParser.recomputeDayTimeline(
                                day.copy(stops = day.stops.filterNot { it.spotId in spotIds }),
                                spotMap,
                                trip.preferredTransport
                            )
                            toDayNumber -> {
                                val added = spotIds
                                    .filter { id -> day.stops.none { it.spotId == id } }
                                    .map { id ->
                                        fromDayStopsById[id]
                                            ?: TripStop(spotId = id, durationMinutes = spotMap[id]?.defaultDurationMinutes ?: 90)
                                    }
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
            prompt = prompt,
            useCelsius = currentState.profile.useCelsius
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

    // ---- Personal Saved Vault (Your Videos, Posts, Links, Screenshots & Notes) ----
    fun saveDirectItemToVault(
        rawInput: String,
        titleOverride: String = "",
        tripId: String? = null
    ) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val urlMatch = Regex("https?://[^\\s<>\"']+").find(trimmed)?.value
            val isUrl = urlMatch != null ||
                trimmed.startsWith("www.", true) ||
                trimmed.contains("tiktok.com", true) ||
                trimmed.contains("instagram.com", true) ||
                trimmed.contains("youtube.com", true) ||
                trimmed.contains("youtu.be", true) ||
                trimmed.contains("maps.app.goo.gl", true) ||
                trimmed.contains("google.com/maps", true)

            val linkedTrip = _appState.value.trips.find { it.id == tripId }

            if (isUrl) {
                showToast("Saving link to your Vault...")
                val normalizedUrl = urlMatch ?: "https://$trimmed"
                val post = SocialMediaService.fetchPostMetadataFromUrl(normalizedUrl)
                val (hintCity, hintCountry, hintCc) = SocialMediaService.inferPlaceHintFromCaption(
                    "${post.title} ${post.description}",
                    linkedTrip?.destination.orEmpty()
                )
                val kind = when {
                    post.videoStreamUrl.isNotBlank() ||
                        post.sourceType in setOf(SourceType.TIKTOK, SourceType.YOUTUBE) ||
                        normalizedUrl.contains("/reel", true) ||
                        normalizedUrl.contains("/shorts", true) -> SavedInputKind.VIDEO
                    post.sourceType == SourceType.INSTAGRAM -> SavedInputKind.SOCIAL_POST
                    else -> SavedInputKind.WEB_LINK
                }
                val item = SavedInputItem(
                    id = "vault_${UUID.randomUUID().toString().take(8)}",
                    kind = kind,
                    sourceType = post.sourceType,
                    title = titleOverride.trim().ifBlank { post.title.ifBlank { domainFromUrl(post.resolvedUrl) } },
                    captionOrBody = post.description.ifBlank { trimmed },
                    originalUrl = post.resolvedUrl,
                    videoStreamUrl = post.videoStreamUrl,
                    thumbnailOrImageUri = post.thumbnailUrl,
                    authorOrDomain = post.authorHandle.ifBlank { domainFromUrl(post.resolvedUrl) },
                    city = linkedTrip?.destination ?: hintCity.takeUnless { it == "Worldwide" }.orEmpty(),
                    country = linkedTrip?.country ?: hintCountry.takeUnless { it == "Explore" }.orEmpty(),
                    countryCode = linkedTrip?.countryCode ?: hintCc,
                    tripId = tripId,
                    createdAt = System.currentTimeMillis()
                )
                updateAndPersist { state ->
                    state.copy(savedInputs = listOf(item) + state.savedInputs.filterNot { it.originalUrl.equals(item.originalUrl, true) && item.originalUrl.isNotBlank() })
                }
                showToast("Saved ${post.sourceType.displayName} to your Vault!")
            } else {
                val item = SavedInputItem(
                    id = "vault_${UUID.randomUUID().toString().take(8)}",
                    kind = SavedInputKind.NOTE,
                    sourceType = SourceType.NOTES,
                    title = titleOverride.trim().ifBlank {
                        trimmed.lineSequence().firstOrNull()?.take(64)?.ifBlank { "Trip Note" } ?: "Trip Note"
                    },
                    captionOrBody = trimmed,
                    thumbnailOrImageUri = linkedTrip?.coverUrl.orEmpty(),
                    authorOrDomain = linkedTrip?.destination?.ifBlank { "Personal Note" } ?: "Personal Note",
                    city = linkedTrip?.destination.orEmpty(),
                    country = linkedTrip?.country.orEmpty(),
                    countryCode = linkedTrip?.countryCode.orEmpty(),
                    tripId = tripId,
                    createdAt = System.currentTimeMillis()
                )
                updateAndPersist { state ->
                    state.copy(savedInputs = listOf(item) + state.savedInputs)
                }
                showToast("Saved note to your Vault!")
            }
        }
    }

    fun savePickedMediaToVault(
        uris: List<Uri>,
        caption: String,
        tripId: String?,
        isVideo: Boolean
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val persisted = SocialMediaService.persistMediaUrisToLocalVault(
                context = ctx,
                uris = uris,
                defaultExt = if (isVideo) "mp4" else "jpg"
            )
            if (persisted.isEmpty()) return@launch
            val linkedTrip = _appState.value.trips.find { it.id == tripId }
            val defaultTitle = when {
                caption.isNotBlank() -> caption.lineSequence().first().take(64)
                isVideo -> "Saved Trip Video"
                persisted.size > 1 -> "${persisted.size} Saved Screenshots"
                else -> "Saved Screenshot"
            }
            val item = SavedInputItem(
                id = "vault_${UUID.randomUUID().toString().take(8)}",
                kind = if (isVideo) SavedInputKind.VIDEO else SavedInputKind.SCREENSHOT,
                sourceType = if (isVideo) SourceType.MANUAL else SourceType.SCREENSHOT,
                title = defaultTitle,
                captionOrBody = caption.trim(),
                videoStreamUrl = if (isVideo) persisted.first() else "",
                thumbnailOrImageUri = persisted.first(),
                extraImageUris = if (!isVideo && persisted.size > 1) persisted.drop(1) else emptyList(),
                authorOrDomain = linkedTrip?.title ?: "Saved from Device",
                city = linkedTrip?.destination.orEmpty(),
                country = linkedTrip?.country.orEmpty(),
                countryCode = linkedTrip?.countryCode.orEmpty(),
                tripId = tripId,
                createdAt = System.currentTimeMillis()
            )
            updateAndPersist { state ->
                state.copy(savedInputs = listOf(item) + state.savedInputs)
            }
            showToast(if (isVideo) "Added video to your Vault!" else "Added screenshot(s) to your Vault!")
        }
    }

    fun assignSavedInputToTrip(inputId: String, tripId: String?) {
        updateAndPersist { state ->
            state.copy(
                savedInputs = state.savedInputs.map {
                    if (it.id == inputId) it.copy(tripId = tripId) else it
                }
            )
        }
        val tripTitle = _appState.value.trips.find { it.id == tripId }?.title
        showToast(if (tripTitle != null) "Linked to $tripTitle" else "Unlinked from trip")
    }

    fun deleteSavedInput(inputId: String) {
        updateAndPersist { state ->
            state.copy(savedInputs = state.savedInputs.filterNot { it.id == inputId })
        }
        showToast("Removed from Vault")
    }

    // ---- Trip Budget, Expenses & Boarding Pass / PDF Ticket Attachments ----
    fun updateTripBudget(tripId: String, budgetLimit: Double, currencySymbol: String) {
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { t ->
                    if (t.id == tripId) {
                        t.copy(
                            budgetLimit = budgetLimit.coerceAtLeast(0.0),
                            budgetCurrency = currencySymbol.trim().ifBlank { "$" }
                        )
                    } else t
                }
            )
        }
        showToast("Updated trip budget")
    }

    fun addTripExpense(
        tripId: String,
        title: String,
        amount: Double,
        category: ExpenseCategory,
        note: String = ""
    ) {
        if (title.isBlank() || amount <= 0.0) return
        val newExpense = TripExpense(
            id = "exp_${UUID.randomUUID().toString().take(8)}",
            title = title.trim(),
            amount = amount,
            category = category,
            note = note.trim()
        )
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { t ->
                    if (t.id == tripId) t.copy(expenses = listOf(newExpense) + t.expenses) else t
                }
            )
        }
        showToast("Logged expense: ${newExpense.title}")
    }

    fun deleteTripExpense(tripId: String, expenseId: String) {
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { t ->
                    if (t.id == tripId) t.copy(expenses = t.expenses.filterNot { it.id == expenseId }) else t
                }
            )
        }
        showToast("Removed expense")
    }

    fun attachTripDocument(
        tripId: String,
        uri: Uri,
        customTitle: String,
        kind: TripAttachmentKind
    ) {
        viewModelScope.launch {
            val saved = SocialMediaService.persistDocumentAttachmentToVault(getApplication(), uri)
            if (saved == null) {
                showToast("Could not attach file")
                return@launch
            }
            val (localUri, detectedTitle, mime) = saved
            val attachment = TripAttachment(
                id = "att_${UUID.randomUUID().toString().take(8)}",
                title = customTitle.trim().ifBlank { detectedTitle },
                kind = kind,
                localUriString = localUri,
                mimeType = mime
            )
            updateAndPersist { state ->
                state.copy(
                    trips = state.trips.map { t ->
                        if (t.id == tripId) t.copy(attachments = listOf(attachment) + t.attachments) else t
                    }
                )
            }
            showToast("Attached ${attachment.title}")
        }
    }

    fun deleteTripAttachment(tripId: String, attachmentId: String) {
        updateAndPersist { state ->
            state.copy(
                trips = state.trips.map { t ->
                    if (t.id == tripId) t.copy(attachments = t.attachments.filterNot { it.id == attachmentId }) else t
                }
            )
        }
        showToast("Removed attachment")
    }

    // ---- Flights Tracker ----
    fun addTrackedFlight(flight: TrackedFlight) {
        updateAndPersist { state ->
            state.copy(flights = listOf(flight) + state.flights)
        }
        showToast("Tracking ${flight.flightNumber} (${flight.fromIata} → ${flight.toIata})")
    }

    fun removeTrackedFlight(flightId: String) {
        updateAndPersist { state ->
            state.copy(flights = state.flights.filterNot { it.id == flightId })
        }
        showToast("Removed flight")
    }

    companion object {
        fun isDirectPlayableVideoUrl(url: String): Boolean {
            if (url.isBlank()) return false
            val p = url.substringBefore("?").lowercase(Locale.US)
            return p.endsWith(".mp4") || p.endsWith(".m3u8") || p.endsWith(".webm") || p.endsWith(".mov")
        }

        fun domainFromUrl(url: String): String {
            if (url.isBlank()) return ""
            return runCatching {
                URI(url).host?.removePrefix("www.").orEmpty()
            }.getOrDefault("")
        }

        fun inferSavedKind(sourceType: SourceType, url: String, rawText: String): SavedInputKind {
            val lowerUrl = url.lowercase(Locale.US)
            return when {
                isDirectPlayableVideoUrl(url) -> SavedInputKind.VIDEO
                sourceType == SourceType.TIKTOK || sourceType == SourceType.YOUTUBE -> SavedInputKind.VIDEO
                lowerUrl.contains("tiktok.com") || lowerUrl.contains("youtube.com") || lowerUrl.contains("youtu.be") ||
                    lowerUrl.contains("/reel/") || lowerUrl.contains("/shorts/") -> SavedInputKind.VIDEO
                sourceType == SourceType.INSTAGRAM || lowerUrl.contains("instagram.com") -> SavedInputKind.SOCIAL_POST
                sourceType == SourceType.SCREENSHOT -> SavedInputKind.SCREENSHOT
                sourceType == SourceType.NOTES && url.isBlank() -> SavedInputKind.NOTE
                url.isNotBlank() || sourceType == SourceType.GOOGLE_MAPS || sourceType == SourceType.WEB -> SavedInputKind.WEB_LINK
                rawText.isNotBlank() -> SavedInputKind.NOTE
                else -> SavedInputKind.WEB_LINK
            }
        }
    }
}
