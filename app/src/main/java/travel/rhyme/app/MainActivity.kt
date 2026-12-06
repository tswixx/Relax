package travel.rhyme.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import travel.rhyme.app.model.AppMainTab
import travel.rhyme.app.model.SourceType
import travel.rhyme.app.ui.components.ConfettiBurstOverlay
import travel.rhyme.app.ui.components.CustomTabBar
import travel.rhyme.app.ui.components.RhymeToastPill
import travel.rhyme.app.ui.screens.*
import travel.rhyme.app.ui.theme.RhymeTheme
import travel.rhyme.app.viewmodel.RhymeViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: RhymeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            )
        )
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        setContent {
            RhymeTheme {
                RhymeAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.let { shared ->
                        viewModel.handleIncomingShareText(shared)
                    }
                } else if (intent.type?.startsWith("image/") == true) {
                    viewModel.setShowAddImportSheet(true)
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                val code = uri?.lastPathSegment
                if (!code.isNullOrBlank()) {
                    viewModel.joinTripByCode(code)
                }
            }
        }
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
    val toastMessage by viewModel.toastMessage.collectAsState()
    val showConfetti by viewModel.showConfetti.collectAsState()

    val activeTrip = state.trips.find { it.id == selectedTripId }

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
                    existingSpotsCount = state.spots.size,
                    existingTripsCount = state.trips.size,
                    onLogin = { name, handle -> viewModel.loginSimple(name, handle) },
                    onImportBackupUri = { uri -> viewModel.importBackupFromUri(uri) },
                    onImportBackupRawJson = { raw -> viewModel.importBackupFromRawJson(raw) },
                    onViewOnboarding = { viewModel.replayOnboarding() }
                )
            }

            showCreateTripWizard -> {
                CreateTripWizardScreen(
                    allSpots = state.spots,
                    aiMemories = state.profile.aiMemories,
                    onClose = { viewModel.setShowCreateTripWizard(false) },
                    onCreateComplete = { dest, days, dateRange, flex, interests, lodging, spots, notes, autoPlan ->
                        val createdId = viewModel.createTripFromWizard(
                            destination = dest,
                            dayCount = days,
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
                    onBack = { viewModel.openTrip(null) },
                    onSpotClick = { viewModel.openSpotDetail(it) },
                    onAddSpotToTrip = { spotId, dayNum -> viewModel.addSpotToTrip(activeTrip.id, spotId, dayNum) },
                    onReorderStops = { dayNum, orderedIds -> viewModel.reorderOrMoveTripStops(activeTrip.id, dayNum, orderedIds) },
                    onMoveStopsToDay = { fromD, toD, ids -> viewModel.moveStopsToDay(activeTrip.id, fromD, toD, ids) },
                    onDeleteStopsFromDay = { dNum, ids -> viewModel.deleteStopsFromDay(activeTrip.id, dNum, ids) },
                    onUndoEdit = { viewModel.undoLastTripEdit(activeTrip.id) },
                    onAddLodging = { viewModel.addLodgingToTrip(activeTrip.id, it) },
                    onRunAiAssistant = { prompt -> viewModel.optimizeTripWithAi(activeTrip.id, prompt) },
                    onShowToast = { viewModel.showToast(it) }
                )
            }

            else -> {
                when (activeTab) {
                    AppMainTab.TRIPS -> TripsScreen(
                        trips = state.trips,
                        flights = state.flights,
                        visitedCountriesCount = state.profile.visitedCountryCodes.size,
                        onOpenTrip = { viewModel.openTrip(it) },
                        onCreateTripClick = { viewModel.setShowCreateTripWizard(true) },
                        onImportClick = { viewModel.setShowAddImportSheet(true) },
                        onJoinTripCode = { code ->
                            if (!viewModel.joinTripByCode(code)) {
                                viewModel.showToast("Invalid code")
                            }
                        },
                        onOpenPassportTab = { viewModel.selectTab(AppMainTab.PASSPORT) }
                    )

                    AppMainTab.SPOTS -> SpotsScreen(
                        spots = state.spots,
                        lists = state.lists,
                        folders = state.folders,
                        importHistory = state.importHistory,
                        selectedListId = selectedListId,
                        onOpenList = { viewModel.openList(it) },
                        onSpotClick = { viewModel.openSpotDetail(it) },
                        onCreateList = { name, folderId -> viewModel.createList(name, folderId) },
                        onCreateFolder = { viewModel.createFolder(it) },
                        onToggleFolder = { viewModel.toggleFolderExpanded(it) },
                        onApplyAutoSort = { viewModel.applyAutoSortProposals(it) },
                        onOpenAddImport = { viewModel.setShowAddImportSheet(true) }
                    )

                    AppMainTab.EXPLORE -> ExploreScreen(
                        reels = state.reels,
                        allSpots = state.spots,
                        lists = state.lists,
                        onToggleLike = { viewModel.toggleReelLike(it) },
                        onToggleBookmark = { viewModel.toggleReelBookmark(it) },
                        onSpotClick = { viewModel.openSpotDetail(it) },
                        onSaveExtractedSpots = { spots, listId, newListName, srcTitle ->
                            viewModel.saveExtractedSpots(spots, listId, newListName, srcTitle, SourceType.EXPLORE)
                        }
                    )

                    AppMainTab.PASSPORT -> PassportProfileScreen(
                        profile = state.profile,
                        spots = state.spots,
                        listsCount = state.lists.size,
                        tripsCount = state.trips.size,
                        flights = state.flights,
                        geoData = geoData,
                        onToggleCountry = { viewModel.toggleVisitedCountry(it) },
                        onAddFlight = { viewModel.addTrackedFlight(it) },
                        onRemoveFlight = { viewModel.removeTrackedFlight(it) },
                        onAddAiMemory = { viewModel.addAiMemory(it) },
                        onRemoveAiMemory = { viewModel.removeAiMemory(it) },
                        onUpdateProfile = { name, bio, unsorted, metric, celsius ->
                            viewModel.updateProfile(name, bio, unsorted, metric, celsius)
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

                // Floating Frosted Bottom Tab Bar
                CustomTabBar(
                    activeTab = activeTab,
                    onSelectTab = {
                        viewModel.openList(null)
                        viewModel.selectTab(it)
                    },
                    onCenterAddClick = { viewModel.setShowAddImportSheet(true) },
                    darkTranslucent = activeTab == AppMainTab.EXPLORE,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        // Universal Add & Import Sheet
        if (showAddImportSheet) {
            AddImportModalSheet(
                allSpots = state.spots,
                lists = state.lists,
                initialSharedText = pendingSharedText,
                onConsumeSharedText = { viewModel.consumePendingSharedText() },
                onDismiss = { viewModel.setShowAddImportSheet(false) },
                onStartCreateTrip = { viewModel.setShowCreateTripWizard(true) },
                onSaveExtractedSpots = { spots, listId, newListName, title, srcType ->
                    viewModel.saveExtractedSpots(spots, listId, newListName, title, srcType)
                },
                onSaveAsTrip = { dest, days, spots, title ->
                    val newTripId = viewModel.createTripFromWizard(
                        destination = dest,
                        dayCount = days,
                        dateRangeText = "$days Days · Planned",
                        isFlexibleDates = true,
                        interests = listOf("Popular"),
                        lodging = null,
                        selectedSpots = spots,
                        notes = title,
                        autoPlanWithAi = true
                    )
                    viewModel.openTrip(newTripId)
                    viewModel.showToast("Saved $days-day Trip!", withConfetti = true)
                }
            )
        }

        // Global Spot Detail Sheet
        selectedSpot?.let { spot ->
            SpotDetailSheet(
                spot = spot,
                lists = state.lists,
                trips = state.trips,
                onDismiss = { viewModel.openSpotDetail(null) },
                onAssignToList = { listId -> viewModel.assignSpotToList(spot.id, listId) },
                onAddToTrip = { tripId, dayNum -> viewModel.addSpotToTrip(tripId, spot.id, dayNum) },
                onSaveNote = { note -> viewModel.updateSpotNote(spot.id, note) },
                onDeleteSpot = { viewModel.deleteSpot(spot.id) }
            )
        }

        // Confetti Celebration Overlay
        ConfettiBurstOverlay(
            visible = showConfetti,
            onDone = { viewModel.clearConfetti() }
        )

        // Floating Toast Pill
        RhymeToastPill(
            message = toastMessage,
            onDismiss = { viewModel.clearToast() },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp)
        )
    }
}
