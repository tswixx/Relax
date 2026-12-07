package travel.rhyme.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import travel.rhyme.app.R
import travel.rhyme.app.data.BundledGeoData
import travel.rhyme.app.data.DestinationOption
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.data.SocialMediaService
import travel.rhyme.app.data.WorldPlacesService
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.RhymeColors
import java.util.UUID

private enum class ImportFlowMode {
    MENU,
    LINK,
    NOTES,
    SCREENSHOT,
    MAPS_LIST,
    SHARE_CODE,
    MANUAL_PLACE,
    SCANNING,
    REVIEW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddImportModalSheet(
    allSpots: List<Spot>,
    lists: List<SpotList>,
    geoData: BundledGeoData,
    initialSharedText: String?,
    initialSharedImages: List<Uri>,
    onConsumeSharedText: () -> Unit,
    onConsumeSharedImages: () -> Unit,
    onImportShareCode: (String) -> Boolean,
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit,
    onStartCreateTrip: () -> Unit,
    onSaveExtractedSpots: (
        spots: List<Spot>,
        listId: String?,
        newListName: String?,
        title: String,
        sourceType: SourceType,
        rawInput: String,
        persistedMediaUris: List<String>
    ) -> Unit,
    onSaveAsTrip: (
        dest: DestinationOption,
        days: Int,
        spots: List<Spot>,
        title: String,
        rawInput: String,
        sourceType: SourceType,
        persistedMediaUris: List<String>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember {
        mutableStateOf(
            when {
                initialSharedImages.isNotEmpty() -> ImportFlowMode.SCREENSHOT
                !initialSharedText.isNullOrBlank() -> {
                    if (initialSharedText.contains("http", true)) ImportFlowMode.LINK else ImportFlowMode.NOTES
                }
                else -> ImportFlowMode.MENU
            }
        )
    }

    var textInput by remember { mutableStateOf(initialSharedText.orEmpty()) }
    var activeSourceType by remember { mutableStateOf(SourceType.NOTES) }
    var extractedTitle by remember { mutableStateOf("") }
    var lastRawInput by remember { mutableStateOf("") }
    val persistedVaultUris = remember { mutableStateListOf<String>() }
    var isExtractionDone by remember { mutableStateOf(false) }
    val extractedSpots = remember { mutableStateListOf<Spot>() }
    val selectedReviewIds = remember { mutableStateListOf<String>() }

    val pickedImageUris = remember { mutableStateListOf<Uri>().apply { addAll(initialSharedImages) } }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)
    ) { uris ->
        if (uris.isNotEmpty()) {
            pickedImageUris.clear()
            pickedImageUris.addAll(uris)
        }
    }

    BackHandler(enabled = mode != ImportFlowMode.MENU && mode != ImportFlowMode.SCANNING) {
        mode = ImportFlowMode.MENU
    }

    LaunchedEffect(initialSharedText) {
        if (!initialSharedText.isNullOrBlank()) {
            textInput = initialSharedText
            mode = if (initialSharedText.contains("http", true)) ImportFlowMode.LINK else ImportFlowMode.NOTES
            onConsumeSharedText()
        }
    }

    LaunchedEffect(initialSharedImages) {
        if (initialSharedImages.isNotEmpty()) {
            pickedImageUris.clear()
            pickedImageUris.addAll(initialSharedImages)
            mode = ImportFlowMode.SCREENSHOT
            onConsumeSharedImages()
        }
    }

    fun runRealExtraction(input: String, source: SourceType) {
        if (input.isBlank()) return
        activeSourceType = source
        lastRawInput = input
        persistedVaultUris.clear()
        isExtractionDone = false
        mode = ImportFlowMode.SCANNING
        scope.launch {
            val (title, parsed) = SmartLocationParser.extractSpotsFromAnyInput(
                rawInput = input,
                sourceType = source,
                geoData = geoData,
                existingCatalog = allSpots
            )
            extractedTitle = title
            extractedSpots.clear()
            extractedSpots.addAll(parsed)
            selectedReviewIds.clear()
            selectedReviewIds.addAll(parsed.map { it.id })
            isExtractionDone = true
        }
    }

    fun runScreenshotOcrExtraction() {
        if (pickedImageUris.isEmpty() && textInput.isBlank()) return
        activeSourceType = SourceType.SCREENSHOT
        isExtractionDone = false
        mode = ImportFlowMode.SCANNING
        scope.launch {
            val snapshotUris = pickedImageUris.toList()
            val savedMediaPaths = if (snapshotUris.isNotEmpty()) {
                SocialMediaService.persistMediaUrisToLocalVault(context, snapshotUris, "jpg")
            } else emptyList()
            persistedVaultUris.clear()
            persistedVaultUris.addAll(savedMediaPaths)

            val ocrText = if (snapshotUris.isNotEmpty()) {
                SocialMediaService.extractTextFromScreenshots(context, snapshotUris)
            } else ""
            val combined = listOf(ocrText, textInput).filter { it.isNotBlank() }.joinToString("\n")
            lastRawInput = combined
            val (title, parsed) = SmartLocationParser.extractSpotsFromAnyInput(
                rawInput = combined,
                sourceType = SourceType.SCREENSHOT,
                geoData = geoData,
                existingCatalog = allSpots
            )
            extractedTitle = title.ifBlank { "Scanned Screenshots (${snapshotUris.size})" }
            extractedSpots.clear()
            extractedSpots.addAll(parsed)
            selectedReviewIds.clear()
            selectedReviewIds.addAll(parsed.map { it.id })
            isExtractionDone = true
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RhymeColors.SurfaceWhite,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(top = 16.dp, bottom = 12.dp)
        ) {
            when (mode) {
                ImportFlowMode.MENU -> ImportMainMenu(
                    onSelectLink = {
                        textInput = ""
                        mode = ImportFlowMode.LINK
                    },
                    onSelectNotes = {
                        textInput = ""
                        mode = ImportFlowMode.NOTES
                    },
                    onSelectScreenshot = {
                        textInput = ""
                        mode = ImportFlowMode.SCREENSHOT
                    },
                    onSelectMapsList = {
                        textInput = ""
                        mode = ImportFlowMode.MAPS_LIST
                    },
                    onSelectShareCode = {
                        textInput = ""
                        mode = ImportFlowMode.SHARE_CODE
                    },
                    onSelectManualPlace = { mode = ImportFlowMode.MANUAL_PLACE },
                    onCreateTrip = {
                        onDismiss()
                        onStartCreateTrip()
                    },
                    onDismiss = onDismiss
                )

                ImportFlowMode.NOTES -> ImportNotesStep(
                    notesText = textInput,
                    onNotesChange = { textInput = it },
                    onPasteClipboard = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!clip.isNullOrBlank()) textInput = clip
                    },
                    onBack = { mode = ImportFlowMode.MENU },
                    onExtract = { runRealExtraction(textInput, SourceType.NOTES) }
                )

                ImportFlowMode.LINK -> ImportLinkStep(
                    urlText = textInput,
                    onUrlChange = { textInput = it },
                    onPasteClipboard = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!clip.isNullOrBlank()) textInput = clip
                    },
                    onBack = { mode = ImportFlowMode.MENU },
                    onExtract = {
                        val st = when {
                            textInput.contains("tiktok", true) -> SourceType.TIKTOK
                            textInput.contains("instagram", true) -> SourceType.INSTAGRAM
                            textInput.contains("youtube", true) || textInput.contains("youtu.be", true) -> SourceType.YOUTUBE
                            textInput.contains("maps", true) -> SourceType.GOOGLE_MAPS
                            else -> SourceType.WEB
                        }
                        runRealExtraction(textInput, st)
                    }
                )

                ImportFlowMode.MAPS_LIST -> ImportMapsListStep(
                    urlText = textInput,
                    onUrlChange = { textInput = it },
                    onPasteClipboard = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!clip.isNullOrBlank()) textInput = clip
                    },
                    onBack = { mode = ImportFlowMode.MENU },
                    onExtract = { runRealExtraction(textInput, SourceType.GOOGLE_MAPS) }
                )

                ImportFlowMode.SHARE_CODE -> ImportShareCodeStep(
                    codeText = textInput,
                    onCodeChange = { textInput = it },
                    onPasteClipboard = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!clip.isNullOrBlank()) textInput = clip
                    },
                    onBack = { mode = ImportFlowMode.MENU },
                    onJoin = {
                        if (onImportShareCode(textInput)) {
                            onDismiss()
                        } else {
                            onShowToast("Invalid Relax share code")
                        }
                    }
                )

                ImportFlowMode.SCREENSHOT -> ImportScreenshotStep(
                    pickedUris = pickedImageUris,
                    captionHint = textInput,
                    onCaptionHintChange = { textInput = it },
                    onLaunchGallery = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onClearPicked = { pickedImageUris.clear() },
                    onBack = { mode = ImportFlowMode.MENU },
                    onExtract = { runScreenshotOcrExtraction() }
                )

                ImportFlowMode.MANUAL_PLACE -> ManualAddPlaceStep(
                    geoData = geoData,
                    lists = lists,
                    onBack = { mode = ImportFlowMode.MENU },
                    onSaveManualSpot = { newSpot, chosenListId ->
                        onSaveExtractedSpots(listOf(newSpot), chosenListId, null, "Added by You", SourceType.MANUAL, "", emptyList())
                        onDismiss()
                    }
                )

                ImportFlowMode.SCANNING -> RhymeScannerView(
                    title = when (activeSourceType) {
                        SourceType.GOOGLE_MAPS -> "Reading Google Maps link..."
                        SourceType.NOTES -> "Geocoding places in your notes..."
                        SourceType.SCREENSHOT -> "Running OCR on screenshots..."
                        SourceType.TIKTOK, SourceType.INSTAGRAM, SourceType.YOUTUBE -> "Matching places from video..."
                        else -> "Geocoding real places..."
                    },
                    subtitle = "Reading captions, location tags & video frames",
                    isDoneExternal = isExtractionDone,
                    brandLogoRes = activeSourceType.brandLogoRes(),
                    onFinished = { mode = ImportFlowMode.REVIEW }
                )

                ImportFlowMode.REVIEW -> ImportedReviewStep(
                    title = extractedTitle,
                    sourceType = activeSourceType,
                    spots = extractedSpots,
                    selectedIds = selectedReviewIds,
                    lists = lists,
                    onToggleSpot = { id ->
                        if (id in selectedReviewIds) selectedReviewIds.remove(id) else selectedReviewIds.add(id)
                    },
                    onAddManualSpotToReview = { extraSpot ->
                        val tagged = extraSpot.copy(
                            sourceType = activeSourceType,
                            sourceTitle = extractedTitle.ifBlank { "Saved from ${activeSourceType.displayName}" }
                        )
                        if (extractedSpots.none { it.name.equals(tagged.name, true) && it.city.equals(tagged.city, true) }) {
                            extractedSpots.add(0, tagged)
                            selectedReviewIds.add(tagged.id)
                        }
                    },
                    onSaveVaultOnly = {
                        onSaveExtractedSpots(
                            emptyList(),
                            null,
                            null,
                            extractedTitle.ifBlank { "Saved ${activeSourceType.displayName}" },
                            activeSourceType,
                            lastRawInput,
                            persistedVaultUris.toList()
                        )
                        onDismiss()
                    },
                    onBack = { mode = ImportFlowMode.MENU },
                    onClose = onDismiss,
                    onSaveToList = { chosenListId, newListName ->
                        val chosen = extractedSpots.filter { it.id in selectedReviewIds }
                        onSaveExtractedSpots(
                            chosen,
                            chosenListId,
                            newListName,
                            extractedTitle,
                            activeSourceType,
                            lastRawInput,
                            persistedVaultUris.toList()
                        )
                        onDismiss()
                    },
                    onSaveTripFromExtracted = { dayCount ->
                        val chosen = extractedSpots.filter { it.id in selectedReviewIds }
                        if (chosen.isEmpty()) return@ImportedReviewStep
                        val lead = chosen.first()
                        val dest = DestinationOption(
                            city = lead.city,
                            subtitle = lead.country,
                            country = lead.country,
                            countryCode = lead.countryCode,
                            lat = lead.lat,
                            lng = lead.lng,
                            coverUrl = lead.imageUrl.ifBlank { geoData.resolvePlaceBanner(lead.city, lead.countryCode) }
                        )
                        onSaveAsTrip(
                            dest,
                            dayCount,
                            chosen,
                            extractedTitle,
                            lastRawInput,
                            activeSourceType,
                            persistedVaultUris.toList()
                        )
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun ImportMainMenu(
    onSelectLink: () -> Unit,
    onSelectNotes: () -> Unit,
    onSelectScreenshot: () -> Unit,
    onSelectMapsList: () -> Unit,
    onSelectShareCode: () -> Unit,
    onSelectManualPlace: () -> Unit,
    onCreateTrip: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Save & Plan", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                Text("Match places from any link, screenshot, or search", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RhymeColors.InkPrimary)
            }
        }

        // Cool Social Platform Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RhymeColors.SurfaceElevated)
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                .bouncyClickable(haptic = true, onClick = onSelectLink)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    R.drawable.ic_logo_tiktok,
                    R.drawable.ic_logo_instagram,
                    R.drawable.ic_logo_youtube,
                    R.drawable.ic_logo_google_maps
                ).forEach { logoRes ->
                    Icon(
                        painter = painterResource(logoRes),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Social & Video Importer", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkPrimary)
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary, modifier = Modifier.size(18.dp))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ImportOptionTile(
                title = "Import via Link",
                subtitle = "TikTok, YouTube, IG & blogs",
                iconRes = R.drawable.ic_import_url,
                iconTint = RhymeColors.RhymeBlue,
                bg = RhymeColors.RhymeBlueSoft,
                onClick = onSelectLink,
                modifier = Modifier.weight(1f)
            )
            ImportOptionTile(
                title = "Import Notes",
                subtitle = "Geocode your text lists",
                iconRes = R.drawable.ic_import_notes,
                iconTint = Color.Unspecified,
                bg = RhymeColors.WarmNoteBg,
                onClick = onSelectNotes,
                modifier = Modifier.weight(1f)
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ImportOptionTile(
                title = "Screenshots OCR",
                subtitle = "Scan saved photos for places",
                iconRes = R.drawable.ic_import_image,
                iconTint = Color.Unspecified,
                bg = RhymeColors.CatAttractionsBg,
                onClick = onSelectScreenshot,
                modifier = Modifier.weight(1f)
            )
            ImportOptionTile(
                title = "Google Maps Pin/List",
                subtitle = "Exact @lat,lng & place URLs",
                iconRes = R.drawable.ic_logo_google_maps,
                iconTint = Color.Unspecified,
                bg = RhymeColors.SuccessGreenBg,
                onClick = onSelectMapsList,
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = RhymeColors.BorderSubtle)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RhymeColors.SurfaceElevated)
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                .bouncyClickable(haptic = true, onClick = onSelectManualPlace)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = RhymeColors.RhymeBlue)
            Column(modifier = Modifier.weight(1f)) {
                Text("Search Any Place on Earth", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                Text("Find any café, restaurant, village, or town worldwide", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RhymeColors.SurfaceElevated)
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(18.dp))
                .bouncyClickable(haptic = true, onClick = onSelectShareCode)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(painter = painterResource(R.drawable.ic_scan_qr), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Join Trip or List via Share Code", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                Text("Paste a friend's RLXT- or RLXL- Relax code", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
        }

        RhymePrimaryPillButton(
            text = "Plan a New Trip",
            leadingIcon = {
                Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = RhymeColors.DarkPillContent, modifier = Modifier.size(18.dp))
            },
            onClick = onCreateTrip,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ImportOptionTile(
    title: String,
    subtitle: String,
    iconRes: Int,
    iconTint: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .bouncyClickable(haptic = true, onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(RhymeColors.SurfaceWhite),
            contentAlignment = Alignment.Center
        ) {
            Icon(painter = painterResource(iconRes), contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
    }
}

@Composable
private fun ImportNotesStep(
    notesText: String,
    onNotesChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onBack: () -> Unit,
    onExtract: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(38.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }
            Text("Import from Notes", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
            Spacer(modifier = Modifier.size(38.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(RhymeColors.SurfaceElevated)
                .border(
                    1.5.dp,
                    if (notesText.isNotBlank()) RhymeColors.SuccessGreen.copy(alpha = 0.5f) else RhymeColors.BorderSubtle,
                    RoundedCornerShape(22.dp)
                )
                .padding(12.dp)
        ) {
            OutlinedTextField(
                value = notesText,
                onValueChange = onNotesChange,
                placeholder = { Text("Paste or write your list of places & cities...\ne.g.\nLisbon Weekend\n- Time Out Market\n- Pastéis de Belém\n- Alfama") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (notesText.isNotBlank()) {
                    IconButton(
                        onClick = { onNotesChange("") },
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(RhymeColors.DangerRedBg)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear", tint = RhymeColors.DangerRed, modifier = Modifier.size(16.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(RhymeColors.RhymeBlue)
                        .bouncyClickable(haptic = true, onClick = onPasteClipboard)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Paste", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RhymeColors.TipsPinkBg)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(RhymeColors.TipsPinkAccent)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("SMART GEOCODING", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
                Text("Matches real venues worldwide", style = MaterialTheme.typography.titleSmall, color = RhymeColors.TipsPinkAccent)
            }
            Text("Include a city or country name anywhere in your note so Relax pins every restaurant, café, or landmark to the exact city.", style = MaterialTheme.typography.bodySmall, color = RhymeColors.TipsPinkAccent)
        }

        RhymePrimaryPillButton(
            text = "Extract & Geocode Notes",
            enabled = notesText.isNotBlank(),
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onExtract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ImportLinkStep(
    urlText: String,
    onUrlChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onBack: () -> Unit,
    onExtract: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }
            Text("Import via Link", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
            Spacer(modifier = Modifier.size(38.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(155.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(RhymeColors.SurfaceMuted)
        ) {
            RawVideoGuidePlayer(rawResId = R.raw.tiktok_slider_1, modifier = Modifier.fillMaxSize())
        }

        val detectedLogoSource = remember(urlText) {
            when {
                urlText.contains("tiktok", true) -> SourceType.TIKTOK
                urlText.contains("instagram", true) -> SourceType.INSTAGRAM
                urlText.contains("youtube", true) || urlText.contains("youtu.be", true) -> SourceType.YOUTUBE
                urlText.contains("maps", true) || urlText.contains("goo.gl", true) -> SourceType.GOOGLE_MAPS
                else -> null
            }
        }

        // Interactive Social Platform Badges (lights up to match your pasted URL!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(SourceType.TIKTOK, "TikTok", R.drawable.ic_logo_tiktok),
                Triple(SourceType.INSTAGRAM, "Instagram", R.drawable.ic_logo_instagram),
                Triple(SourceType.YOUTUBE, "YouTube", R.drawable.ic_logo_youtube),
                Triple(SourceType.GOOGLE_MAPS, "Maps", R.drawable.ic_logo_google_maps)
            ).forEach { (src, label, logo) ->
                val isDetected = detectedLogoSource == src
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDetected) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceElevated)
                        .border(
                            width = if (isDetected) 1.6.dp else 1.dp,
                            color = if (isDetected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        painter = painterResource(logo),
                        contentDescription = label,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDetected) RhymeColors.RhymeBlueDark else RhymeColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            "Paste any TikTok, Instagram Reel, YouTube Short, or Google Maps link. Relax reads the post caption, tagged POI, and on-screen video text via OCR.",
            style = MaterialTheme.typography.bodySmall,
            color = RhymeColors.InkSecondary
        )

        OutlinedTextField(
            value = urlText,
            onValueChange = onUrlChange,
            placeholder = { Text("https://vm.tiktok.com/... or https://instagram.com/reel/...") },
            leadingIcon = {
                val logoRes = detectedLogoSource?.brandLogoRes()
                if (logoRes != null) {
                    Icon(
                        painter = painterResource(logoRes),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(Icons.Rounded.Link, contentDescription = null, tint = RhymeColors.RhymeBlue)
                }
            },
            trailingIcon = {
                TextButton(onClick = onPasteClipboard) {
                    Text("Paste", color = RhymeColors.RhymeBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            shape = RoundedCornerShape(16.dp),
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        RhymePrimaryPillButton(
            text = "Extract Places from Link",
            enabled = urlText.isNotBlank(),
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onExtract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ImportMapsListStep(
    urlText: String,
    onUrlChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onBack: () -> Unit,
    onExtract: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }
            Text("Import Google Maps Link", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
            Spacer(modifier = Modifier.size(38.dp))
        }

        Text(
            "Paste any Google Maps place or shared link. Relax resolves redirects, reads exact @lat,lng coordinates, and pins the real location onto your map.",
            style = MaterialTheme.typography.bodyMedium,
            color = RhymeColors.InkSecondary
        )

        OutlinedTextField(
            value = urlText,
            onValueChange = onUrlChange,
            placeholder = { Text("https://maps.app.goo.gl/... or https://google.com/maps/place/...") },
            trailingIcon = {
                TextButton(onClick = onPasteClipboard) {
                    Text("Paste", color = RhymeColors.RhymeBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        RhymePrimaryPillButton(
            text = "Import Maps Location",
            enabled = urlText.isNotBlank(),
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onExtract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ImportShareCodeStep(
    codeText: String,
    onCodeChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onBack: () -> Unit,
    onJoin: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }
            Text("Join Shared Trip or List", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
            Spacer(modifier = Modifier.size(38.dp))
        }

        Text(
            "Paste a Relax share code (RLXT-... for full trips or RLXL-... for spot lists) shared by a friend.",
            style = MaterialTheme.typography.bodyMedium,
            color = RhymeColors.InkSecondary
        )

        OutlinedTextField(
            value = codeText,
            onValueChange = onCodeChange,
            placeholder = { Text("RLXT-... or RLXL-...") },
            trailingIcon = {
                TextButton(onClick = onPasteClipboard) {
                    Text("Paste", color = RhymeColors.RhymeBlue, fontWeight = FontWeight.Bold)
                }
            },
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        RhymePrimaryPillButton(
            text = "Import Shared Bundle",
            enabled = codeText.isNotBlank(),
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onJoin,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ImportScreenshotStep(
    pickedUris: List<Uri>,
    captionHint: String,
    onCaptionHintChange: (String) -> Unit,
    onLaunchGallery: () -> Unit,
    onClearPicked: () -> Unit,
    onBack: () -> Unit,
    onExtract: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }
            Text("Scan Screenshots (OCR)", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
            Text(
                "${pickedUris.size}/9",
                style = MaterialTheme.typography.labelLarge,
                color = RhymeColors.InkSecondary
            )
        }

        if (pickedUris.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(175.dp)
            ) {
                items(pickedUris) { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
            }
            TextButton(onClick = onClearPicked, modifier = Modifier.align(Alignment.End)) {
                Text("Clear selected images", color = RhymeColors.DangerRed)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.5.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                    .bouncyClickable(haptic = true, onClick = onLaunchGallery)
                    .padding(vertical = 28.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_import_image),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(34.dp)
                )
                Text("Tap to choose up to 9 screenshots", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                Text(
                    "On-device ML Kit OCR reads venue names & cities directly from TikTok, IG, Google Maps, or Notes screenshots.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }
        }

        OutlinedButton(
            onClick = onLaunchGallery,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (pickedUris.isEmpty()) "Select from Camera Roll" else "Change Selected Screenshots")
        }

        OutlinedTextField(
            value = captionHint,
            onValueChange = onCaptionHintChange,
            placeholder = { Text("Optional city context (e.g. Kyoto, Japan)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        RhymePrimaryPillButton(
            text = "Scan & Geocode Screenshots",
            enabled = pickedUris.isNotEmpty() || captionHint.isNotBlank(),
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onExtract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ManualAddPlaceStep(
    geoData: BundledGeoData,
    lists: List<SpotList>,
    onBack: () -> Unit,
    onSaveManualSpot: (Spot, String?) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var liveResults by remember { mutableStateOf<List<Spot>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    var customName by remember { mutableStateOf("") }
    var customCity by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(SpotCategory.CAFE) }
    var targetListId by remember { mutableStateOf<String?>(lists.firstOrNull()?.id) }
    var isSavingCustom by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            liveResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(300)
        liveResults = WorldPlacesService.searchPlacesWorldwide(q, limit = 10)
        isSearching = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }
            Column {
                Text("Search Any Place Worldwide", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                Text("Every city, town, village, café & landmark on Earth", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search e.g. Café de Flore Paris, Hallstatt, Banff...") },
            leadingIcon = { Icon(painter = painterResource(R.drawable.ic_search_glass), contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (lists.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = targetListId == null,
                        onClick = { targetListId = null },
                        label = { Text("Unsorted") }
                    )
                }
                items(lists) { l ->
                    FilterChip(
                        selected = targetListId == l.id,
                        onClick = { targetListId = l.id },
                        label = { Text(l.name) }
                    )
                }
            }
        }

        if (isSearching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = RhymeColors.RhymeBlue)
        }

        if (liveResults.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(liveResults, key = { it.id }) { spot ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(RhymeColors.SurfaceElevated)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                            .bouncyClickable(haptic = true) { onSaveManualSpot(spot, targetListId) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpotImageThumbnail(spot.imageUrl, spot.category, 10.dp, Modifier.size(48.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(spot.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                CountryIsoBadge(spot.countryCode)
                            }
                            Text("${spot.city}, ${spot.country} · ${spot.category.label}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1)
                        }
                        Icon(Icons.Rounded.AddCircle, contentDescription = "Add", tint = RhymeColors.RhymeBlue)
                    }
                }
            }
        } else {
            HorizontalDivider(color = RhymeColors.BorderSubtle)
            Text("Or create a custom named pin in any city/town:", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Place Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customCity,
                    onValueChange = { customCity = it },
                    label = { Text("City or Town") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SpotCategory.entries) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) }
                    )
                }
            }
            RhymePrimaryPillButton(
                text = if (isSavingCustom) "Geocoding..." else "Geocode & Save Custom Place",
                enabled = customName.isNotBlank() && customCity.isNotBlank() && !isSavingCustom,
                backgroundColor = RhymeColors.RhymeBlue,
                onClick = {
                    if (isSavingCustom) return@RhymePrimaryPillButton
                    isSavingCustom = true
                    scope.launch {
                        val exactVenue = WorldPlacesService.searchPlacesWorldwide(
                            query = "${customName.trim()} ${customCity.trim()}",
                            limit = 1
                        ).firstOrNull()
                        val cityOpt = if (exactVenue == null) {
                            WorldPlacesService.searchCitiesAndTownsWorldwide(customCity.trim(), geoData, limit = 1).firstOrNull()
                        } else null
                        val spot = exactVenue?.copy(
                            name = customName.trim(),
                            category = category,
                            sourceType = SourceType.MANUAL,
                            createdAt = System.currentTimeMillis()
                        ) ?: Spot(
                            id = "spot_${UUID.randomUUID().toString().take(8)}",
                            name = customName.trim(),
                            description = "Saved in ${cityOpt?.city ?: customCity.trim()}, ${cityOpt?.country ?: "World"}",
                            address = "${customName.trim()}, ${cityOpt?.city ?: customCity.trim()}",
                            city = cityOpt?.city ?: customCity.trim(),
                            country = cityOpt?.country ?: "International",
                            countryCode = cityOpt?.countryCode ?: "",
                            lat = cityOpt?.lat ?: 0.0,
                            lng = cityOpt?.lng ?: 0.0,
                            category = category,
                            imageUrl = cityOpt?.coverUrl.orEmpty(),
                            sourceType = SourceType.MANUAL,
                            createdAt = System.currentTimeMillis()
                        )
                        onSaveManualSpot(spot, targetListId)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ImportedReviewStep(
    title: String,
    sourceType: SourceType,
    spots: List<Spot>,
    selectedIds: List<String>,
    lists: List<SpotList>,
    onToggleSpot: (String) -> Unit,
    onAddManualSpotToReview: (Spot) -> Unit,
    onSaveVaultOnly: () -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onSaveToList: (String?, String?) -> Unit,
    onSaveTripFromExtracted: (Int) -> Unit
) {
    var viewTab by remember { mutableStateOf("Spots") }
    var showTargetListSheet by remember { mutableStateOf(false) }
    var extraSearchQuery by remember { mutableStateOf("") }
    var extraSearchResults by remember { mutableStateOf<List<Spot>>(emptyList()) }
    var isSearchingExtra by remember { mutableStateOf(false) }

    LaunchedEffect(extraSearchQuery) {
        val q = extraSearchQuery.trim()
        if (q.length < 2) {
            extraSearchResults = emptyList()
            isSearchingExtra = false
        } else {
            isSearchingExtra = true
            delay(260)
            val anchor = spots.firstOrNull()
            extraSearchResults = WorldPlacesService.searchPlacesWorldwide(
                query = q,
                biasLat = anchor?.lat,
                biasLng = anchor?.lng,
                sourceType = sourceType,
                sourceTitle = title,
                limit = 5
            )
            isSearchingExtra = false
        }
    }

    val selectedSpotsForPreview = remember(spots, selectedIds.toList()) {
        spots.filter { it.id in selectedIds }
    }
    val previewDays = remember(selectedSpotsForPreview) {
        SmartLocationParser.buildOptimizedDays(
            selectedSpotsForPreview,
            dayCount = (selectedSpotsForPreview.size / 3).coerceIn(1, 5)
        )
    }
    val spotMap = remember(spots) { spots.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                sourceType.brandLogoRes()?.let { logoRes ->
                    Icon(
                        painter = painterResource(logoRes),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text("Matched from ${sourceType.displayName}", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
            }
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RhymeColors.InkPrimary)
            }
        }

        // Quick search box to add any place spoken aloud in the video or missing from the caption
        OutlinedTextField(
            value = extraSearchQuery,
            onValueChange = { extraSearchQuery = it },
            placeholder = {
                Text(
                    if (spots.isEmpty()) "Search place shown in video (e.g. Shibuya Sky)..."
                    else "Add another place from this video..."
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RhymeColors.RhymeBlue) },
            trailingIcon = {
                if (extraSearchQuery.isNotBlank()) {
                    IconButton(onClick = { extraSearchQuery = "" }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (isSearchingExtra) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = RhymeColors.RhymeBlue)
        } else if (extraSearchResults.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                extraSearchResults.forEach { candidate ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .bouncyClickable(haptic = true) {
                                onAddManualSpotToReview(candidate)
                                extraSearchQuery = ""
                                extraSearchResults = emptyList()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(candidate.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${candidate.city}, ${candidate.country}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1)
                        }
                        Text("Add", style = MaterialTheme.typography.labelMedium, color = RhymeColors.RhymeBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (spots.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(painter = painterResource(R.drawable.ic_location_scan), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(28.dp))
                Text("No written venues in post caption", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                Text(
                    "If the creator only spoke the place names in audio, search & add them in the box above—or save this post straight to your Trip Vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack, shape = RoundedCornerShape(16.dp)) {
                        Text("Edit Input")
                    }
                    Button(
                        onClick = onSaveVaultOnly,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                    ) {
                        Text("Save to Trip Vault", color = Color.White)
                    }
                }
            }
            return
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SpotImageThumbnail(
                imageUrl = spots.firstOrNull()?.imageUrl.orEmpty(),
                cornerRadius = 14.dp,
                modifier = Modifier.size(56.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary, maxLines = 2)
                Text("${spots.firstOrNull()?.city ?: ""} · Verified coordinates", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(RhymeColors.SurfaceMuted)
                .padding(4.dp)
        ) {
            listOf(
                Triple("Spots", "Spots (${spots.size})", R.drawable.ic_map_pin),
                Triple("Itinerary", "Smart Itinerary", R.drawable.ic_optimize_trip)
            ).forEach { (key, label, iconRes) ->
                val active = viewTab == key
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (active) RhymeColors.SurfaceWhite else Color.Transparent)
                        .bouncyClickable(haptic = true) { viewTab = key }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(painter = painterResource(iconRes), contentDescription = null, tint = if (active) RhymeColors.RhymeBlue else RhymeColors.InkSecondary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) RhymeColors.InkPrimary else RhymeColors.InkSecondary
                    )
                }
            }
        }

        if (viewTab == "Spots") {
            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(spots, key = { it.id }) { sp ->
                    val checked = sp.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(haptic = true) { onToggleSpot(sp.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpotImageThumbnail(sp.imageUrl, sp.category, 12.dp, Modifier.size(50.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(sp.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                CategoryBadgePill(sp.category)
                            }
                            Text("${sp.city}, ${sp.country} · ${sp.description}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1)
                        }
                        Icon(
                            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (checked) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (lists.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showTargetListSheet = true },
                        enabled = selectedIds.isNotEmpty(),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Pick List")
                    }
                }
                RhymePrimaryPillButton(
                    text = "Save as New List (${selectedIds.size})",
                    enabled = selectedIds.isNotEmpty(),
                    onClick = { onSaveToList(null, title) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RhymeColors.TipsPinkBg)
                    .padding(12.dp)
            ) {
                Text("A ${previewDays.size}-day route in ${spots.firstOrNull()?.city ?: "your destination"}", style = MaterialTheme.typography.titleSmall, color = RhymeColors.TipsPinkAccent)
                Text("Clustered geographically with 2-opt route optimization.", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 250.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                previewDays.forEachIndexed { idx, day ->
                    val dayCol = RhymeColors.DayColors[idx % RhymeColors.DayColors.size]
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Day ${day.dayNumber}", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(dayCol)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(day.areaTitle, style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                            Text("${day.stops.size} stops", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                        }
                    }
                    items(day.stops) { stop ->
                        val sp = spotMap[stop.spotId] ?: return@items
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SpotImageThumbnail(sp.imageUrl, sp.category, 10.dp, Modifier.size(44.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sp.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                CategoryBadgePill(sp.category)
                            }
                            Text(stop.startTime, style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkSecondary)
                        }
                    }
                }
            }

            RhymePrimaryPillButton(
                text = "Create ${previewDays.size}-Day Trip",
                enabled = selectedIds.isNotEmpty(),
                onClick = { onSaveTripFromExtracted(previewDays.size) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showTargetListSheet) {
        RelaxSelectionSheet(
            title = "Save Spots to List",
            options = lists.map { l ->
                SheetOptionItem(l.id, l.name, l.subtitle, R.drawable.ic_bookmark_filled)
            },
            selectedValue = null,
            onSelect = { chosenId -> onSaveToList(chosenId, null) },
            onDismiss = { showTargetListSheet = false }
        )
    }
}
