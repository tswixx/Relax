package travel.rhyme.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import travel.rhyme.app.model.AppMainTab
import travel.rhyme.app.model.SourceType
import travel.rhyme.app.ui.components.ConfettiBurstOverlay
import travel.rhyme.app.ui.components.CustomTabBar
import travel.rhyme.app.ui.components.RhymeToastPill
import travel.rhyme.app.ui.screens.*
import travel.rhyme.app.ui.theme.LauncherIconManager
import travel.rhyme.app.ui.theme.RhymeTheme
import travel.rhyme.app.viewmodel.RhymeViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: RhymeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !viewModel.isHydrated.value }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            ),
            navigationBarStyle = SystemBarStyle.auto(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            )
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val state by viewModel.appState.collectAsState()
            RhymeTheme(preset = state.profile.themePreset) {
                RhymeAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (viewModel.isHydrated.value) {
            viewModel.syncExternalWidgetStyleIfChanged()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && viewModel.isHydrated.value) {
            LauncherIconManager.syncLauncherIcon(
                context = applicationContext,
                targetPreset = viewModel.appState.value.profile.themePreset,
                forceLauncherCacheFlush = true
            )
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.let { shared ->
                        viewModel.handleIncomingShareText(shared)
                    }
                } else if (intent.type?.startsWith("image/") == true) {
                    val singleUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    if (singleUri != null) {
                        viewModel.handleIncomingShareImages(listOf(singleUri))
                    } else {
                        viewModel.setShowAddImportSheet(true)
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (intent.type?.startsWith("image/") == true) {
                    val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                    }
                    if (!uris.isNullOrEmpty()) {
                        viewModel.handleIncomingShareImages(uris)
                    } else {
                        viewModel.setShowAddImportSheet(true)
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri?.scheme == "relax" && uri.host == "trip") {
                    val tripId = uri.getQueryParameter("id")
                    if (!tripId.isNullOrBlank()) {
                        viewModel.handleIncomingOpenTripFromWidget(tripId)
                    }
                } else {
                    val codeParam = uri?.getQueryParameter("code") ?: uri?.toString()
                    if (!codeParam.isNullOrBlank()) {
                        viewModel.handleIncomingDeepLinkCode(codeParam)
                    }
                }
            }
        }
        intent.action = null
    }
}

@Composable
fun RhymeAppRoot(viewModel: RhymeViewModel) {
    val state by viewModel.appState.collectAsState()
    val geoData by viewModel.geoData.collectAsState()
    val activeTab by viewModel.activeTab.collectAsState()
    val selectedTripId by viewModel.selectedTripId.collectAsState()
    val selectedListId by viewModel.selectedListId.collectAsState()
    val selectedSpot by viewModel.selectedSpot.collectAsState()
    val showCreateTripWizard by viewModel.showCreateTripWizard.collectAsState()
    val showAddImportSheet by viewModel.showAddImportSheet.collectAsState()
    val pendingSharedText by viewModel.pendingSharedText.collectAsState()
    val pendingSharedImages by viewModel.pendingSharedImageUris.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val showConfetti by viewModel.showConfetti.collectAsState()

    val activeTrip = state.trips.find { it.id == selectedTripId }
    val isSetupComplete = state.profile.hasCompletedOnboarding && state.profile.isLoggedIn

    BackHandler(enabled = showCreateTripWizard || activeTrip != null || selectedListId != null) {
        when {
            showCreateTripWizard -> viewModel.setShowCreateTripWizard(false)
            activeTrip != null -> viewModel.openTrip(null)
            selectedListId != null -> viewModel.openList(null)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            !state.profile.hasCompletedOnboarding -> {
                OnboardingScreen(
                    onFinishOnboarding = { vibes -> viewModel.completeOnboarding(vibes) }
                )
            }

            !state.profile.isLoggedIn -> {
                SimpleLoginScreen(
                    initialName = state.profile.displayName,
                    initialHandle = state.profile.handle,
                    initialHomeCity = state.profile.homeCity,
                    initialEmail = state.profile.email,
                    activeTheme = state.profile.themePreset,
                    onSelectTheme = { viewModel.setThemePreset(it, applyLauncherIconNow = false) },
                    onLogin = { name, handle, homeCity, email, provider ->
                        viewModel.loginSimple(name, handle, homeCity, email, provider)
                    },
                    onShowToast = { viewModel.showToast(it) },
                    onImportBackupUri = { uri -> viewModel.importBackupFromUri(uri) },
                    onImportBackupRawJson = { raw -> viewModel.importBackupFromRawJson(raw) },
                    onViewOnboarding = { viewModel.replayOnboarding() }
                )
            }

            showCreateTripWizard -> {
                CreateTripWizardScreen(
                    allSpots = state.spots,
                    geoData = geoData,
                    mapStyle = state.profile.mapStyle,
                    aiMemories = state.profile.aiMemories,
                    onClose = { viewModel.setShowCreateTripWizard(false) },
                    onCreateComplete = { customTitle, dest, days, startIso, endIso, dateRange, flex, interests, lodging, spots, notes, autoPlan ->
                        val createdId = viewModel.createTripFromWizard(
                            customTitle = customTitle,
                            destination = dest,
                            dayCount = days,
                            startDateIso = startIso,
                            endDateIso = endIso,
                            dateRangeText = dateRange,
                            isFlexibleDates = flex,
                            interests = interests,
                            lodging = lodging,
                            selectedSpots = spots,
                            notes = notes,
                            autoPlanWithAi = autoPlan
                        )
                        viewModel.setShowCreateTripWizard(false)
                        viewModel.openTrip(createdId)
                        viewModel.showToast("Your trip is ready!", withConfetti = true)
                    }
                )
            }

            activeTrip != null -> {
                TripDetailScreen(
                    trip = activeTrip,
                    allSpots = state.spots,
                    mapStyle = state.profile.mapStyle,
                    useMetricUnits = state.profile.useMetricUnits,
                    useCelsius = state.profile.useCelsius,
                    onMapStyleChange = { viewModel.setMapStyle(it) },
                    onBack = { viewModel.openTrip(null) },
                    onSpotClick = { viewModel.openSpotDetail(it) },
                    onAddSpotToTrip = { spot, dayNum -> viewModel.addSpotToTrip(activeTrip.id, spot, dayNum) },
                    onAddNewDay = { viewModel.addNewDayToTrip(activeTrip.id) },
                    onUpdateTripTitleAndDates = { title, start, end ->
                        viewModel.updateTripTitleAndDates(activeTrip.id, title, start, end)
                    },
                    onUpdateDayStartTime = { dayNum, h, m ->
                        viewModel.updateDayStartTime(activeTrip.id, dayNum, h, m)
                    },
                    onUpdateStopDuration = { dayNum, spotId, mins ->
                        viewModel.updateStopDuration(activeTrip.id, dayNum, spotId, mins)
                    },
                    onToggleChecklist = { itemId -> viewModel.toggleTripChecklistItem(activeTrip.id, itemId) },
                    onAddChecklist = { text -> viewModel.addTripChecklistItem(activeTrip.id, text) },
                    onUpdateBudget = { limit, currency -> viewModel.updateTripBudget(activeTrip.id, limit, currency) },
                    onAddExpense = { title, amount, cat, note -> viewModel.addTripExpense(activeTrip.id, title, amount, cat, note) },
                    onDeleteExpense = { expId -> viewModel.deleteTripExpense(activeTrip.id, expId) },
                    onAttachDocument = { uri, title, kind -> viewModel.attachTripDocument(activeTrip.id, uri, title, kind) },
                    onDeleteAttachment = { attId -> viewModel.deleteTripAttachment(activeTrip.id, attId) },
                    onReorderStops = { dayNum, orderedIds -> viewModel.reorderOrMoveTripStops(activeTrip.id, dayNum, orderedIds) },
                    onMoveStopsToDay = { fromD, toD, ids -> viewModel.moveStopsToDay(activeTrip.id, fromD, toD, ids) },
                    onDeleteStopsFromDay = { dNum, ids -> viewModel.deleteStopsFromDay(activeTrip.id, dNum, ids) },
                    onUndoEdit = { viewModel.undoLastTripEdit(activeTrip.id) },
                    onGenerateShareCode = { viewModel.generateShareCodeForTrip(activeTrip) },
                    onRunAiAssistant = { prompt -> viewModel.askRelaxAi(activeTrip.id, prompt) },
                    onShowToast = { viewModel.showToast(it) }
                )
            }

            else -> {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(210)) togetherWith fadeOut(tween(180)) },
                    label = "mainTabTransition"
                ) { tab ->
                    when (tab) {
                        AppMainTab.TRIPS -> TripsScreen(
                            trips = state.trips,
                            flights = state.flights,
                            visitedCountriesCount = state.profile.visitedCountryCodes.size,
                            countdownWidgetStyle = state.profile.countdownWidgetStyle,
                            onCycleWidgetStyle = { viewModel.cycleCountdownWidgetStyle() },
                            onOpenTrip = { viewModel.openTrip(it) },
                            onCreateTripClick = { viewModel.setShowCreateTripWizard(true) },
                            onImportClick = { viewModel.setShowAddImportSheet(true) },
                            onJoinShareCode = { code ->
                                if (!viewModel.importShareCode(code)) {
                                    viewModel.showToast("Invalid Relax share code")
                                }
                            },
                            onShareTripCode = { trip -> viewModel.generateShareCodeForTrip(trip) },
                            onDuplicateTrip = { viewModel.duplicateTrip(it) },
                            onDeleteTrip = { viewModel.deleteTrip(it) },
                            onLoadStarterPack = { viewModel.loadOptionalStarterInspiration() },
                            onOpenPassportTab = { viewModel.selectTab(AppMainTab.PASSPORT) },
                            onShowToast = { viewModel.showToast(it) }
                        )

                        AppMainTab.SPOTS -> SpotsScreen(
                            spots = state.spots,
                            lists = state.lists,
                            folders = state.folders,
                            importHistory = state.importHistory,
                            selectedListId = selectedListId,
                            mapStyle = state.profile.mapStyle,
                            useMetricUnits = state.profile.useMetricUnits,
                            onMapStyleChange = { viewModel.setMapStyle(it) },
                            onLongPressMapLocation = { lat, lng, listId -> viewModel.dropPinOnWorldMap(lat, lng, listId) },
                            onOpenList = { viewModel.openList(it) },
                            onSpotClick = { viewModel.openSpotDetail(it) },
                            onCreateList = { name, folderId -> viewModel.createList(name, folderId) },
                            onDeleteList = { viewModel.deleteList(it) },
                            onCreateFolder = { viewModel.createFolder(it) },
                            onToggleFolder = { viewModel.toggleFolderExpanded(it) },
                            onApplyAutoSort = { viewModel.applyAutoSortProposals(it) },
                            onGenerateListShareCode = { list -> viewModel.generateShareCodeForList(list) },
                            onJoinShareCode = { code -> viewModel.importShareCode(code) },
                            onSaveWorldwideSpot = { spot, listId ->
                                viewModel.saveExtractedSpots(listOf(spot), listId, null, "Worldwide Search", SourceType.MANUAL)
                            },
                            onOpenAddImport = { viewModel.setShowAddImportSheet(true) },
                            onShowToast = { viewModel.showToast(it) }
                        )

                        AppMainTab.EXPLORE -> ExploreScreen(
                            savedInputs = state.savedInputs,
                            trips = state.trips,
                            allSpots = state.spots,
                            onOpenTrip = { viewModel.openTrip(it) },
                            onSpotClick = { viewModel.openSpotDetail(it) },
                            onOpenImportSheet = { viewModel.setShowAddImportSheet(true) },
                            onSaveDirectLinkOrNote = { raw, title, tripId ->
                                viewModel.saveDirectItemToVault(raw, title, tripId)
                            },
                            onSavePickedMedia = { uris, caption, tripId, isVideo ->
                                viewModel.savePickedMediaToVault(uris, caption, tripId, isVideo)
                            },
                            onAssignToTrip = { inputId, tripId ->
                                viewModel.assignSavedInputToTrip(inputId, tripId)
                            },
                            onDeleteInput = { viewModel.deleteSavedInput(it) },
                            onShowToast = { viewModel.showToast(it) }
                        )

                        AppMainTab.PASSPORT -> PassportProfileScreen(
                            profile = state.profile,
                            spots = state.spots,
                            listsCount = state.lists.size,
                            trips = state.trips,
                            flights = state.flights,
                            geoData = geoData,
                            onToggleCountry = { viewModel.toggleVisitedCountry(it) },
                            onSelectTheme = { viewModel.setThemePreset(it) },
                            onSelectMapStyle = { viewModel.setMapStyle(it) },
                            onCycleWidgetStyle = { viewModel.cycleCountdownWidgetStyle() },
                            onSelectWidgetStyle = { viewModel.setCountdownWidgetStyle(it) },
                            onAddFlight = { viewModel.addTrackedFlight(it) },
                            onRemoveFlight = { viewModel.removeTrackedFlight(it) },
                            onAddAiMemory = { viewModel.addAiMemory(it) },
                            onRemoveAiMemory = { viewModel.removeAiMemory(it) },
                            onUpdateProfile = { name, bio, homeCity, unsorted, metric, celsius ->
                                viewModel.updateProfile(name, bio, homeCity, unsorted, metric, celsius)
                            },
                            onExportBackupUri = { uri -> viewModel.exportBackupToUri(uri) },
                            onExportBackupJson = { viewModel.exportBackupJson() },
                            onImportBackupUri = { uri -> viewModel.importBackupFromUri(uri) },
                            onImportBackupRawJson = { raw -> viewModel.importBackupFromRawJson(raw) },
                            onSignOut = { viewModel.signOut() },
                            onShowToast = { viewModel.showToast(it) },
                            onReplayOnboarding = { viewModel.replayOnboarding() }
                        )
                    }
                }

                CustomTabBar(
                    activeTab = activeTab,
                    onSelectTab = {
                        viewModel.openList(null)
                        viewModel.selectTab(it)
                    },
                    onCenterAddClick = { viewModel.setShowAddImportSheet(true) },
                    darkTranslucent = false,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        if (isSetupComplete && showAddImportSheet) {
            AddImportModalSheet(
                allSpots = state.spots,
                lists = state.lists,
                geoData = geoData,
                initialSharedText = pendingSharedText,
                initialSharedImages = pendingSharedImages,
                onConsumeSharedText = { viewModel.consumePendingSharedText() },
                onConsumeSharedImages = { viewModel.consumePendingSharedImages() },
                onImportShareCode = { code -> viewModel.importShareCode(code) },
                onShowToast = { viewModel.showToast(it) },
                onDismiss = { viewModel.setShowAddImportSheet(false) },
                onStartCreateTrip = { viewModel.setShowCreateTripWizard(true) },
                onSaveExtractedSpots = { spots, listId, newListName, title, srcType, rawInput, persistedUris ->
                    viewModel.saveExtractedSpots(
                        spotsToSave = spots,
                        targetListId = listId,
                        newListName = newListName,
                        sourceTitle = title,
                        sourceType = srcType,
                        rawInputContent = rawInput,
                        persistedMediaUris = persistedUris,
                        linkedTripId = activeTrip?.id
                    )
                },
                onSaveAsTrip = { dest, days, spots, title, rawInput, srcType, persistedUris ->
                    val start = LocalDate.now().plusDays(14)
                    val end = start.plusDays((days - 1).coerceAtLeast(0).toLong())
                    val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
                    val newTripId = viewModel.createTripFromWizard(
                        customTitle = title,
                        destination = dest,
                        dayCount = days,
                        startDateIso = start.toString(),
                        endDateIso = end.toString(),
                        dateRangeText = "${start.format(fmt)} - ${end.format(fmt)}",
                        isFlexibleDates = false,
                        interests = listOf("Imported"),
                        lodging = null,
                        selectedSpots = spots,
                        notes = title,
                        autoPlanWithAi = true,
                        rawImportedSource = rawInput,
                        importedSourceType = srcType,
                        persistedMediaUris = persistedUris
                    )
                    viewModel.openTrip(newTripId)
                    viewModel.showToast("Saved $days-day Trip!", withConfetti = true)
                }
            )
        }

        if (isSetupComplete) {
            selectedSpot?.let { spot ->
                SpotDetailSheet(
                    spot = spot,
                    lists = state.lists,
                    trips = state.trips,
                    onDismiss = { viewModel.openSpotDetail(null) },
                    onAssignToList = { listId -> viewModel.assignSpotToList(spot.id, listId) },
                    onAddToTrip = { tripId, dayNum -> viewModel.addSpotToTrip(tripId, spot, dayNum) },
                    onSaveDetails = { name, cat, dur, note ->
                        viewModel.updateSpotDetails(spot.id, name, cat, dur, note)
                    },
                    onDeleteSpot = { viewModel.deleteSpot(spot.id) }
                )
            }
        }

        ConfettiBurstOverlay(
            visible = showConfetti,
            onDone = { viewModel.clearConfetti() }
        )

        RhymeToastPill(
            message = toastMessage,
            onDismiss = { viewModel.clearToast() },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp, start = 16.dp, end = 16.dp)
        )
    }
}
