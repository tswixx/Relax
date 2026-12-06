package travel.rhyme.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import travel.rhyme.app.R
import travel.rhyme.app.data.DestinationOption
import travel.rhyme.app.data.SeedCatalog
import travel.rhyme.app.data.SmartLocationParser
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
    MANUAL_PLACE,
    SCANNING,
    REVIEW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddImportModalSheet(
    allSpots: List<Spot>,
    lists: List<SpotList>,
    initialSharedText: String?,
    onConsumeSharedText: () -> Unit,
    onDismiss: () -> Unit,
    onStartCreateTrip: () -> Unit,
    onSaveExtractedSpots: (List<Spot>, String?, String?, String, SourceType) -> Unit,
    onSaveAsTrip: (DestinationOption, Int, List<Spot>, String) -> Unit
) {
    val context = LocalContext.current

    var mode by remember {
        mutableStateOf(
            if (!initialSharedText.isNullOrBlank()) {
                if (initialSharedText.contains("http", true)) ImportFlowMode.LINK else ImportFlowMode.NOTES
            } else ImportFlowMode.MENU
        )
    }

    var textInput by remember { mutableStateOf(initialSharedText.orEmpty()) }
    var activeSourceType by remember { mutableStateOf(SourceType.NOTES) }
    var extractedTitle by remember { mutableStateOf("") }
    val extractedSpots = remember { mutableStateListOf<Spot>() }
    val selectedReviewIds = remember { mutableStateListOf<String>() }

    // Screenshot picker state
    val pickedImageUris = remember { mutableStateListOf<Uri>() }
    val selectedPresetPhotos = remember { mutableStateListOf(0, 1, 2, 3) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)
    ) { uris ->
        pickedImageUris.clear()
        pickedImageUris.addAll(uris)
    }

    LaunchedEffect(initialSharedText) {
        if (!initialSharedText.isNullOrBlank()) {
            textInput = initialSharedText
            onConsumeSharedText()
        }
    }

    fun runExtraction(input: String, source: SourceType) {
        activeSourceType = source
        val (title, parsed) = SmartLocationParser.extractSpotsFromText(input, source, allSpots)
        extractedTitle = title
        extractedSpots.clear()
        extractedSpots.addAll(parsed)
        selectedReviewIds.clear()
        selectedReviewIds.addAll(parsed.map { it.id })
        mode = ImportFlowMode.SCANNING
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 16.dp, bottom = 12.dp)
        ) {
            when (mode) {
                ImportFlowMode.MENU -> ImportMainMenu(
                    onSelectLink = {
                        textInput = ""
                        mode = ImportFlowMode.LINK
                    },
                    onSelectNotes = {
                        textInput = "Italy trip 2026\n• The Colosseum\n• The Pantheon\n• Trevi Fountain\n• Vatican Museums\n• Piazza di Spagna"
                        mode = ImportFlowMode.NOTES
                    },
                    onSelectScreenshot = { mode = ImportFlowMode.SCREENSHOT },
                    onSelectMapsList = {
                        textInput = "https://maps.app.goo.gl/tokyoeats"
                        mode = ImportFlowMode.MAPS_LIST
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
                    onExtract = { runExtraction(textInput, SourceType.NOTES) }
                )

                ImportFlowMode.LINK -> ImportLinkStep(
                    urlText = textInput,
                    onUrlChange = { textInput = it },
                    onBack = { mode = ImportFlowMode.MENU },
                    onExtract = {
                        val st = when {
                            textInput.contains("tiktok", true) -> SourceType.TIKTOK
                            textInput.contains("instagram", true) -> SourceType.INSTAGRAM
                            else -> SourceType.WEB
                        }
                        runExtraction(textInput.ifBlank { "https://instagram.com/reel/paris-guide" }, st)
                    }
                )

                ImportFlowMode.MAPS_LIST -> ImportMapsListStep(
                    urlText = textInput,
                    onUrlChange = { textInput = it },
                    onBack = { mode = ImportFlowMode.MENU },
                    onExtract = { runExtraction(textInput.ifBlank { "https://maps.app.goo.gl/tokyoeats" }, SourceType.GOOGLE_MAPS) }
                )

                ImportFlowMode.SCREENSHOT -> ImportScreenshotStep(
                    pickedUris = pickedImageUris,
                    selectedPresets = selectedPresetPhotos,
                    onTogglePreset = { idx ->
                        if (idx in selectedPresetPhotos) selectedPresetPhotos.remove(idx) else selectedPresetPhotos.add(idx)
                    },
                    onLaunchGallery = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onBack = { mode = ImportFlowMode.MENU },
                    onExtract = {
                        runExtraction(
                            "The 8 most iconic places to visit in Rome\n• The Colosseum\n• The Pantheon\n• Trevi Fountain\n• Piazza di Spagna\n• Mercato di Campo de' Fiori\n• Vatican Museums",
                            SourceType.SCREENSHOT
                        )
                    }
                )

                ImportFlowMode.MANUAL_PLACE -> ManualAddPlaceStep(
                    onBack = { mode = ImportFlowMode.MENU },
                    onSaveManualSpot = { newSpot ->
                        onSaveExtractedSpots(listOf(newSpot), lists.firstOrNull()?.id, null, "Added manually", SourceType.MANUAL)
                        onDismiss()
                    }
                )

                ImportFlowMode.SCANNING -> RhymeScannerView(
                    title = when (activeSourceType) {
                        SourceType.GOOGLE_MAPS -> "Importing your list..."
                        SourceType.NOTES -> "Reading your notes..."
                        SourceType.SCREENSHOT -> "Scanning screenshots..."
                        else -> "Detecting spots..."
                    },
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
                    onBack = { mode = ImportFlowMode.MENU },
                    onClose = onDismiss,
                    onSaveToList = { chosenListId, newListName ->
                        val chosen = extractedSpots.filter { it.id in selectedReviewIds }
                        onSaveExtractedSpots(chosen, chosenListId, newListName, extractedTitle, activeSourceType)
                        onDismiss()
                    },
                    onSaveThreeDayTrip = { dayCount ->
                        val chosen = extractedSpots.filter { it.id in selectedReviewIds }
                        val mainCity = chosen.firstOrNull()?.city ?: "Rome"
                        val dest = SeedCatalog.popularDestinations.firstOrNull { it.city.equals(mainCity, true) }
                            ?: SeedCatalog.popularDestinations.first()
                        onSaveAsTrip(dest, dayCount, chosen, extractedTitle)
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
                Text("Save & Plan", style = MaterialTheme.typography.headlineSmall)
                Text("Import spots from anywhere or start a trip", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }

        // 2x2 Grid of Import Options
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ImportOptionTile(
                title = "Import via Link",
                subtitle = "TikTok, IG & blogs",
                iconRes = R.drawable.ic_import_url,
                bg = RhymeColors.RhymeBlueSoft,
                onClick = onSelectLink,
                modifier = Modifier.weight(1f)
            )
            ImportOptionTile(
                title = "Import Notes",
                subtitle = "Turn text lists into trips",
                iconRes = R.drawable.ic_import_notes,
                bg = RhymeColors.WarmNoteBg,
                onClick = onSelectNotes,
                modifier = Modifier.weight(1f)
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ImportOptionTile(
                title = "Screenshots",
                subtitle = "Upload · Scan · Save",
                iconRes = R.drawable.ic_import_image,
                bg = RhymeColors.CatAttractionsBg,
                onClick = onSelectScreenshot,
                modifier = Modifier.weight(1f)
            )
            ImportOptionTile(
                title = "Google Maps List",
                subtitle = "Paste shared list link",
                iconRes = R.drawable.ic_location_scan,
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
                .clickable(onClick = onSelectManualPlace)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, tint = RhymeColors.RhymeBlue)
            Column(modifier = Modifier.weight(1f)) {
                Text("Add a Place Manually", style = MaterialTheme.typography.titleSmall)
                Text("Search or drop any custom spot on your map", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = RhymeColors.InkTertiary)
        }

        RhymePrimaryPillButton(
            text = "✨ Plan a New Trip",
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
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(painter = painterResource(iconRes), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
    }
}

// Matches ImportNotes.mp4 frames 00:01–00:04 pixel-for-pixel!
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Import from Notes", style = MaterialTheme.typography.titleLarge)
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
                placeholder = { Text("Paste your notes here...") },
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
                        .clickable(onClick = onPasteClipboard)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Paste", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        // Exact Pink TIPS Card from ImportNotes.mp4 frame 00:01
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
                    Text("TIPS", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
                Text("Works best with lists like", style = MaterialTheme.typography.titleSmall, color = RhymeColors.TipsPinkAccent)
            }
            Text("• Eiffel Tower, Paris\n• Louvre Museum\n• Café de Flore", style = MaterialTheme.typography.bodySmall, color = RhymeColors.TipsPinkAccent)
        }

        RhymePrimaryPillButton(
            text = "Extract Notes",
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Import via Link", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.size(38.dp))
        }

        // Video Tutorial Slider from bundle (TikTok_Slider_1.mp4)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(RhymeColors.SurfaceMuted)
        ) {
            RawVideoGuidePlayer(rawResId = R.raw.tiktok_slider_1, modifier = Modifier.fillMaxSize())
        }

        Text(
            "Found a cool spot on Instagram, TikTok, or any travel blog? Paste the link below and Rhyme will extract every spot.",
            style = MaterialTheme.typography.bodyMedium,
            color = RhymeColors.InkSecondary
        )

        OutlinedTextField(
            value = urlText,
            onValueChange = onUrlChange,
            placeholder = { Text("https://tiktok.com/@creator/paris-cafes...") },
            leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = RhymeColors.RhymeBlue) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        // Quick preset demo links
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SuggestionChip(
                onClick = { onUrlChange("https://instagram.com/reel/paris-cafes-guide") },
                label = { Text("Paris IG Reel", style = MaterialTheme.typography.labelSmall) }
            )
            SuggestionChip(
                onClick = { onUrlChange("https://tiktok.com/@tokyo_bites/tokyo-ramen") },
                label = { Text("Tokyo TikTok", style = MaterialTheme.typography.labelSmall) }
            )
            SuggestionChip(
                onClick = { onUrlChange("https://blog.travel/barcelona-tapas") },
                label = { Text("Barcelona Blog", style = MaterialTheme.typography.labelSmall) }
            )
        }

        RhymePrimaryPillButton(
            text = "Extract Places",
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Import Google Maps List", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.size(38.dp))
        }

        Text(
            "Paste a Google Maps shared list link to import every saved pin straight onto your Rhyme map.",
            style = MaterialTheme.typography.bodyMedium,
            color = RhymeColors.InkSecondary
        )

        OutlinedTextField(
            value = urlText,
            onValueChange = onUrlChange,
            placeholder = { Text("https://maps.app.goo.gl/...") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        RhymePrimaryPillButton(
            text = "Import Maps List",
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onExtract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// Matches ImportScreenshot.mp4 frames 00:00–00:04!
@Composable
private fun ImportScreenshotStep(
    pickedUris: List<Uri>,
    selectedPresets: List<Int>,
    onTogglePreset: (Int) -> Unit,
    onLaunchGallery: () -> Unit,
    onBack: () -> Unit,
    onExtract: () -> Unit
) {
    val sampleThumbs = listOf(
        "https://images.unsplash.com/photo-1552832230-c0197dd311b5?w=400&q=80",
        "https://images.unsplash.com/photo-1583265627959-fb7042f5133b?w=400&q=80",
        "https://images.unsplash.com/photo-1525874684015-58379d421a52?w=400&q=80",
        "https://images.unsplash.com/photo-1531572753322-ad063cecc140?w=400&q=80",
        "https://images.unsplash.com/photo-1529260830199-42c24126f198?w=400&q=80",
        "https://images.unsplash.com/photo-1534445867742-43195f401b6c?w=400&q=80"
    )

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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Import via Screenshot", style = MaterialTheme.typography.titleLarge)
            Text(
                "${if (pickedUris.isNotEmpty()) pickedUris.size else selectedPresets.size}/9",
                style = MaterialTheme.typography.labelLarge,
                color = RhymeColors.InkSecondary
            )
        }

        if (pickedUris.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(195.dp)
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
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(210.dp)
            ) {
                items(sampleThumbs.indices.toList()) { idx ->
                    val checked = idx in selectedPresets
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onTogglePreset(idx) }
                    ) {
                        SpotImageThumbnail(sampleThumbs[idx], SpotCategory.ATTRACTIONS, 14.dp, Modifier.fillMaxSize())
                        Icon(
                            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (checked) RhymeColors.RhymeBlue else Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .size(22.dp)
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onLaunchGallery,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Select from device camera roll")
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(RhymeColors.TipsPinkBg)
                .padding(12.dp)
        ) {
            Text("TIPS · Works best with Maps Screenshots, Instagram Saves & Travel Lists", style = MaterialTheme.typography.labelMedium, color = RhymeColors.TipsPinkAccent)
        }

        RhymePrimaryPillButton(
            text = "Extract Pictures",
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = onExtract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ManualAddPlaceStep(
    onBack: () -> Unit,
    onSaveManualSpot: (Spot) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("Rome") }
    var category by remember { mutableStateOf(SpotCategory.CAFE) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Add Place", style = MaterialTheme.typography.titleLarge)
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Place Name") },
            placeholder = { Text("e.g. Pergamino Caffè") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = city,
            onValueChange = { city = it },
            label = { Text("City") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(SpotCategory.CAFE, SpotCategory.RESTAURANT, SpotCategory.ATTRACTIONS, SpotCategory.BAR, SpotCategory.SHOPPING, SpotCategory.HOTEL).forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat.label) }
                )
            }
        }

        RhymePrimaryPillButton(
            text = "Save Spot",
            enabled = name.isNotBlank(),
            backgroundColor = RhymeColors.RhymeBlue,
            onClick = {
                val dest = SeedCatalog.popularDestinations.firstOrNull { it.city.equals(city.trim(), true) }
                    ?: SeedCatalog.popularDestinations.first()
                val spot = Spot(
                    id = "spot_${UUID.randomUUID().toString().take(8)}",
                    name = name.trim(),
                    description = "Saved in ${city.trim()}, ${dest.country}",
                    address = "${name.trim()}, ${city.trim()}",
                    city = city.trim().ifBlank { dest.city },
                    country = dest.country,
                    countryCode = dest.countryCode,
                    flag = dest.flag,
                    lat = dest.lat + 0.004,
                    lng = dest.lng + 0.004,
                    category = category,
                    imageUrl = dest.coverUrl,
                    sourceType = SourceType.MANUAL,
                    createdAt = System.currentTimeMillis()
                )
                onSaveManualSpot(spot)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// Matches ImportNotes.mp4 00:05–00:07 & ImportMapsList.mp4 00:17–00:19 (Spots | Itinerary toggle!)
@Composable
private fun ImportedReviewStep(
    title: String,
    sourceType: SourceType,
    spots: List<Spot>,
    selectedIds: List<String>,
    lists: List<SpotList>,
    onToggleSpot: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onSaveToList: (String?, String?) -> Unit,
    onSaveThreeDayTrip: (Int) -> Unit
) {
    var viewTab by remember { mutableStateOf("Spots") } // Spots | Itinerary
    val previewDays = remember(spots) {
        SmartLocationParser.buildOptimizedDays(spots, dayCount = (spots.size / 3).coerceIn(2, 4))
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Imported from ${sourceType.displayName}", style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp).clip(CircleShape).background(RhymeColors.SurfaceMuted)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }

        // Source Header Card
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
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text("Saved from ${sourceType.displayName}", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }
        }

        // Segmented Toggle: 📍 Spots | ⇄ Itinerary (matching ImportNotes.mp4 frame 00:05!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(RhymeColors.SurfaceMuted)
                .padding(4.dp)
        ) {
            listOf("Spots" to "📍 Spots", "Itinerary" to "⇄ Itinerary").forEach { (key, label) ->
                val active = viewTab == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (active) Color.White else Color.Transparent)
                        .clickable { viewTab = key }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) RhymeColors.InkPrimary else RhymeColors.InkSecondary
                    )
                }
            }
        }

        if (viewTab == "Spots") {
            // Blue info banner ("We found N spots. Review matches before saving.")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RhymeColors.RhymeBlueSoft)
                    .padding(12.dp)
            ) {
                Text("We found ${spots.size} spots.", style = MaterialTheme.typography.titleSmall, color = RhymeColors.RhymeBlueDark)
                Text("Review matches before saving.", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(spots) { sp ->
                    val checked = sp.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleSpot(sp.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpotImageThumbnail(sp.imageUrl, sp.category, 12.dp, Modifier.size(50.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(sp.name, style = MaterialTheme.typography.titleSmall)
                                CategoryBadgePill(sp.category)
                            }
                            Text(sp.description, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1)
                        }
                        Icon(
                            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (checked) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle
                        )
                    }
                }
            }

            RhymePrimaryPillButton(
                text = "Save List (${selectedIds.size})",
                enabled = selectedIds.isNotEmpty(),
                onClick = { onSaveToList(null, title) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            // Pink Itinerary Banner ("A N-day trip · We grouped nearby spots into days.")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(RhymeColors.TipsPinkBg)
                    .padding(12.dp)
            ) {
                Text("A ${previewDays.size}-day trip in ${spots.firstOrNull()?.city ?: "your destination"}.", style = MaterialTheme.typography.titleSmall, color = RhymeColors.TipsPinkAccent)
                Text("We grouped nearby spots into walkable days.", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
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
                                Text("Day ${day.dayNumber}", style = MaterialTheme.typography.titleMedium)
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
                                Text(sp.name, style = MaterialTheme.typography.titleSmall)
                                CategoryBadgePill(sp.category)
                            }
                            Text(stop.startTime, style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkSecondary)
                        }
                    }
                }
            }

            RhymePrimaryPillButton(
                text = "Save ${previewDays.size}-day Trip",
                onClick = { onSaveThreeDayTrip(previewDays.size) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
