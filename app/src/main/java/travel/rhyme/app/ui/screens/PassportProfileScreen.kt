package travel.rhyme.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.data.BundledGeoData
import travel.rhyme.app.data.GeoAssetsLoader
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.InteractiveGlobeCanvas
import travel.rhyme.app.ui.components.RhymePrimaryPillButton
import travel.rhyme.app.ui.theme.RhymeColors
import travel.rhyme.app.ui.theme.SignatureFamily
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassportProfileScreen(
    profile: UserProfile,
    spots: List<Spot>,
    listsCount: Int,
    tripsCount: Int,
    flights: List<TrackedFlight>,
    geoData: BundledGeoData,
    onToggleCountry: (String) -> Unit,
    onAddFlight: (TrackedFlight) -> Unit,
    onRemoveFlight: (String) -> Unit,
    onAddAiMemory: (String) -> Unit,
    onRemoveAiMemory: (String) -> Unit,
    onUpdateProfile: (String, String, Boolean, Boolean, Boolean) -> Unit,
    onExportBackupUri: (Uri) -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupUri: (Uri) -> Unit,
    onImportBackupRawJson: (String) -> Unit,
    onSignOut: () -> Unit,
    onShowToast: (String) -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val context = LocalContext.current
    var activeSection by remember { mutableStateOf("Passport") } // Passport | Flights | Memory | Backup | Settings
    var ultravioletMode by remember { mutableStateOf(false) }
    var showStampPickerSheet by remember { mutableStateOf(false) }
    var showAddFlightSheet by remember { mutableStateOf(false) }
    var showProCardOverlay by remember { mutableStateOf(false) }
    var showPasteBackupDialog by remember { mutableStateOf(false) }
    var pasteBackupInput by remember { mutableStateOf("") }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) onExportBackupUri(uri)
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onImportBackupUri(uri)
    }

    val visitedSet = remember(profile.visitedCountryCodes) { profile.visitedCountryCodes.toSet() }
    val totalDistanceKm = remember(flights) { flights.sumOf { it.distanceKm } + visitedSet.size * 1240 }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(if (ultravioletMode) Color(0xFF0B081B) else RhymeColors.BackgroundLight)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: Profile Identity + UV Blacklight Toggle + Pro Card Badge
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(RhymeColors.RhymeBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.displayName.take(2).uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = if (ultravioletMode) Color.White else RhymeColors.InkPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RhymeColors.RhymeBlue)
                                    .clickable { showProCardOverlay = true }
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text("PRO", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        Text(
                            text = "Member since ${profile.memberSince} · ${profile.handle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ultravioletMode) Color.White.copy(alpha = 0.7f) else RhymeColors.InkSecondary
                        )
                    }
                }

                // UV Blacklight Toggle (matching PassportBlacklightButton in OnboardingKit!)
                IconButton(
                    onClick = { ultravioletMode = !ultravioletMode },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (ultravioletMode) Color(0xFF4C1D95) else Color.White)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flare,
                        contentDescription = "UV Passport Light",
                        tint = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.CatLodgingPurple
                    )
                }
            }
        }

        // Interactive 3D Orthographic Globe Card (powered by BeenKit world_countries.geojson!)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x22000000))
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (ultravioletMode) Color(0xFF14102E) else Color.White)
                    .border(
                        1.dp,
                        if (ultravioletMode) Color(0xFF3B2F78) else RhymeColors.BorderSubtle,
                        RoundedCornerShape(28.dp)
                    )
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_been_wreath),
                            contentDescription = null,
                            tint = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.RhymeBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Your Travel Globe",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (ultravioletMode) Color.White else RhymeColors.InkPrimary
                        )
                    }
                    Text(
                        text = "Drag to spin 3D",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ultravioletMode) Color(0xFFA78BFA) else RhymeColors.InkTertiary
                    )
                }

                InteractiveGlobeCanvas(
                    countries = geoData.countryPolygons,
                    visitedIso2Codes = visitedSet,
                    flights = flights,
                    spots = spots,
                    ultravioletMode = ultravioletMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(265.dp)
                )

                // Lifetime Travel Stats Strip (Countries · Flights · Spots · Distance)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (ultravioletMode) Color(0xFF1E1842) else RhymeColors.SurfaceElevated)
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatColumn("${visitedSet.size}", "Countries", ultravioletMode)
                    StatColumn("${flights.size}", "Flights", ultravioletMode)
                    StatColumn("${spots.size}", "Spots", ultravioletMode)
                    StatColumn("${totalDistanceKm / 1000}k km", "Distance", ultravioletMode)
                }
            }
        }

        // Section Pills: Passport | Flights | AI Memory | Backup | Settings
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Passport" to "🛂 My Stamps",
                    "Flights" to "✈️ My Flights",
                    "Memory" to "🧠 AI Memory",
                    "Backup" to "💾 JSON Backup",
                    "Settings" to "⚙️ Settings"
                ).forEach { (key, title) ->
                    item {
                        val selected = activeSection == key
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (selected) RhymeColors.RhymeBlue else Color.White)
                                .border(1.dp, if (selected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                                .clickable { activeSection = key }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else RhymeColors.InkPrimary
                            )
                        }
                    }
                }
            }
        }

        when (activeSection) {
            "Passport" -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "My Passport Stamps",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (ultravioletMode) Color.White else RhymeColors.InkPrimary
                        )
                        TextButton(onClick = { showStampPickerSheet = true }) {
                            Text("+ Add Country", color = RhymeColors.RhymeBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Stamp Grid Card
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (ultravioletMode) Color(0xFF14102E) else RhymeColors.LaunchBackground)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val stampRows = profile.visitedCountryCodes.chunked(3)
                        stampRows.forEach { rowCodes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowCodes.forEach { code ->
                                    val cName = geoData.countryPolygons.find { it.iso2 == code }?.name ?: code
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (ultravioletMode) Color(0xFF221B4B) else Color.White)
                                            .border(
                                                1.2.dp,
                                                if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.RhymeBlue.copy(alpha = 0.45f),
                                                RoundedCornerShape(16.dp)
                                            )
                                            .clickable { onToggleCountry(code) }
                                            .padding(vertical = 12.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(GeoAssetsLoader.iso2ToFlag(code), fontSize = 26.sp)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = cName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.InkPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "STAMPED",
                                            fontSize = 9.sp,
                                            color = RhymeColors.RhymeBlue,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                repeat(3 - rowCodes.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        HorizontalDivider(color = RhymeColors.BorderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = profile.displayName,
                                fontFamily = SignatureFamily,
                                fontSize = 22.sp,
                                color = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.RhymeBlueDark
                            )
                            TextButton(onClick = { showProCardOverlay = true }) {
                                Text("View 3D Pro Card →", color = RhymeColors.RhymeBlue)
                            }
                        }
                    }
                }
            }

            "Flights" -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("My Flights", style = MaterialTheme.typography.titleLarge)
                        Button(
                            onClick = { showAddFlightSheet = true },
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                        ) {
                            Text("+ Track Flight")
                        }
                    }
                }

                items(flights, key = { it.id }) { fl ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.White)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${fl.airlineName} · ${fl.flightNumber}", style = MaterialTheme.typography.titleSmall)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(RhymeColors.SuccessGreenBg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(fl.status.label, style = MaterialTheme.typography.labelSmall, color = RhymeColors.SuccessGreen)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(fl.fromIata, style = MaterialTheme.typography.headlineMedium)
                                Text(fl.fromCity, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                                Text(fl.departureTime, style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painter = painterResource(R.drawable.ic_flight_plane), contentDescription = null, tint = RhymeColors.RhymeBlue)
                                Text("Nonstop · ${fl.durationText}", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkSecondary)
                                Text("${fl.distanceKm} km", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkTertiary)
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(fl.toIata, style = MaterialTheme.typography.headlineMedium)
                                Text(fl.toCity, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                                Text(fl.arrivalTime, style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(fl.departureDate, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            TextButton(onClick = { onRemoveFlight(fl.id) }) {
                                Text("Remove", color = RhymeColors.DangerRed, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            "Memory" -> {
                item {
                    var newMemory by remember { mutableStateOf("") }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painter = painterResource(R.drawable.ic_ai_memory), contentDescription = null, tint = RhymeColors.RhymeBlue)
                            Text("AI Travel Memory", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            "What Rhyme remembers about you, reused on every trip. You're always in control.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )

                        profile.aiMemories.forEach { mem ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(RhymeColors.RhymeBlueSoft.copy(alpha = 0.55f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("✨ $mem", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove",
                                    tint = RhymeColors.InkSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { onRemoveAiMemory(mem) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newMemory,
                                onValueChange = { newMemory = it },
                                placeholder = { Text("e.g. Vegetarian, window seats, boutique stays") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (newMemory.isNotBlank()) {
                                        onAddAiMemory(newMemory)
                                        newMemory = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Add")
                            }
                        }
                    }
                }
            }

            "Backup" -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = RhymeColors.RhymeBlue)
                            Text("JSON Backup & Restore", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            "Export your entire Rhyme account (${spots.size} spots, $listsCount lists, $tripsCount trips, ${visitedSet.size} passport stamps, ${flights.size} flights & AI memories) into a single portable .json file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )

                        RhymePrimaryPillButton(
                            text = "Export JSON Backup File",
                            backgroundColor = RhymeColors.RhymeBlue,
                            leadingIcon = {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                val cleanHandle = profile.handle.removePrefix("@").ifBlank { "traveller" }
                                saveBackupLauncher.launch("rhyme_backup_${cleanHandle}.json")
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val jsonPayload = onExportBackupJson()
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Rhyme JSON Backup", jsonPayload))
                                    onShowToast("Copied JSON backup to clipboard")
                                },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy JSON")
                            }

                            OutlinedButton(
                                onClick = {
                                    val jsonPayload = onExportBackupJson()
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_SUBJECT, "Rhyme JSON Backup (${profile.displayName})")
                                        putExtra(Intent.EXTRA_TEXT, jsonPayload)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share JSON Backup"))
                                },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share JSON")
                            }
                        }

                        HorizontalDivider(color = RhymeColors.BorderSubtle)

                        Text("Restore from Backup", style = MaterialTheme.typography.titleSmall)

                        OutlinedButton(
                            onClick = {
                                openBackupLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Import JSON Backup File")
                        }

                        TextButton(
                            onClick = { showPasteBackupDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Or Paste Raw JSON Text to Restore", color = RhymeColors.RhymeBlue)
                        }
                    }
                }
            }

            "Settings" -> {
                item {
                    var name by remember(profile.displayName) { mutableStateOf(profile.displayName) }
                    var bio by remember(profile.bio) { mutableStateOf(profile.bio) }
                    var saveUnsorted by remember(profile.saveStraightToUnsorted) { mutableStateOf(profile.saveStraightToUnsorted) }
                    var metric by remember(profile.useMetricUnits) { mutableStateOf(profile.useMetricUnits) }
                    var celsius by remember(profile.useCelsius) { mutableStateOf(profile.useCelsius) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Profile & Preferences", style = MaterialTheme.typography.titleLarge)

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Display Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            label = { Text("Bio") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("One tap saves to Unsorted", style = MaterialTheme.typography.titleSmall)
                                Text("Skip choosing a list every time you save", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            }
                            Switch(checked = saveUnsorted, onCheckedChange = { saveUnsorted = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Distance Unit (Metric km)", style = MaterialTheme.typography.titleSmall)
                            Switch(checked = metric, onCheckedChange = { metric = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Temperature (Celsius °C)", style = MaterialTheme.typography.titleSmall)
                            Switch(checked = celsius, onCheckedChange = { celsius = it })
                        }

                        RhymePrimaryPillButton(
                            text = "Save Profile Changes",
                            backgroundColor = RhymeColors.RhymeBlue,
                            onClick = { onUpdateProfile(name, bio, saveUnsorted, metric, celsius) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = { activeSection = "Backup" },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("JSON Backup & Restore")
                        }

                        OutlinedButton(
                            onClick = onReplayOnboarding,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Show Welcome Onboarding Flow")
                        }

                        TextButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.textButtonColors(contentColor = RhymeColors.DangerRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out (Return to Login / Switch Backup)")
                        }
                    }
                }
            }
        }
    }

    if (showPasteBackupDialog) {
        AlertDialog(
            onDismissRequest = { showPasteBackupDialog = false },
            containerColor = Color.White,
            title = { Text("Paste JSON Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pasteBackupInput,
                        onValueChange = { pasteBackupInput = it },
                        placeholder = { Text("Paste exported Rhyme JSON here...") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    )
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clip.isNullOrBlank()) pasteBackupInput = clip
                        }
                    ) {
                        Text("Paste from Clipboard", color = RhymeColors.RhymeBlue)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pasteBackupInput.isNotBlank()) {
                            onImportBackupRawJson(pasteBackupInput)
                            showPasteBackupDialog = false
                            pasteBackupInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteBackupDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Add Country Stamp Sheet (searches all 240+ countries from world_countries.geojson!)
    if (showStampPickerSheet) {
        var q by remember { mutableStateOf("") }
        val countries = remember(geoData.countryPolygons, q) {
            geoData.countryPolygons
                .filter { it.iso2.length == 2 && (q.isBlank() || it.name.contains(q, true)) }
                .distinctBy { it.iso2 }
                .sortedBy { it.name }
        }
        ModalBottomSheet(onDismissRequest = { showStampPickerSheet = false }, containerColor = Color.White) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Add Countries to Passport", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    placeholder = { Text("Search countries...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(countries) { c ->
                        val visited = c.iso2 in visitedSet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleCountry(c.iso2) }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${c.flag}  ${c.name}", style = MaterialTheme.typography.titleSmall)
                            Icon(
                                imageVector = if (visited) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                contentDescription = null,
                                tint = if (visited) RhymeColors.RhymeBlue else RhymeColors.InkTertiary
                            )
                        }
                    }
                }
            }
        }
    }

    // Add Flight Sheet (searches bundled airports.json & airlines.json!)
    if (showAddFlightSheet) {
        var fromQuery by remember { mutableStateOf("JFK") }
        var toQuery by remember { mutableStateOf("NRT") }
        var flightNum by remember { mutableStateOf("NH 110") }
        var depDate by remember { mutableStateOf("Nov 18, 2026") }

        ModalBottomSheet(onDismissRequest = { showAddFlightSheet = false }, containerColor = Color.White) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Track a Flight", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Search ${geoData.airports.size} airports & ${geoData.airlines.size} airlines on your globe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fromQuery,
                        onValueChange = { fromQuery = it.uppercase() },
                        label = { Text("From IATA") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = toQuery,
                        onValueChange = { toQuery = it.uppercase() },
                        label = { Text("To IATA") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = flightNum,
                    onValueChange = { flightNum = it.uppercase() },
                    label = { Text("Flight Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = depDate,
                    onValueChange = { depDate = it },
                    label = { Text("Departure Date") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                RhymePrimaryPillButton(
                    text = "Track on Globe",
                    backgroundColor = RhymeColors.RhymeBlue,
                    onClick = {
                        val fromAp = geoData.airports.firstOrNull { it.iata.equals(fromQuery.trim(), true) }
                        val toAp = geoData.airports.firstOrNull { it.iata.equals(toQuery.trim(), true) }
                        val airlinePrefix = flightNum.take(2).trim()
                        val airline = geoData.airlines.firstOrNull { it.iata.equals(airlinePrefix, true) }

                        val fCountry = fromAp?.country ?: "US"
                        val tCountry = toAp?.country ?: "JP"
                        val fCoords = geoData.countryPhotos[fCountry]
                        val tCoords = geoData.countryPhotos[tCountry]
                        val fLat = fCoords?.lat ?: 40.6413
                        val fLng = fCoords?.lng ?: -73.7781
                        val tLat = tCoords?.lat ?: 35.6762
                        val tLng = tCoords?.lng ?: 139.6503
                        val distKm = SmartLocationParser.haversineMeters(fLat, fLng, tLat, tLng) / 1000

                        onAddFlight(
                            TrackedFlight(
                                id = "fl_${UUID.randomUUID().toString().take(6)}",
                                airlineCode = airline?.iata ?: airlinePrefix,
                                airlineName = airline?.name ?: "International Air",
                                flightNumber = flightNum.ifBlank { "RH 101" },
                                fromIata = fromAp?.iata ?: fromQuery.take(3).ifBlank { "JFK" },
                                fromCity = fromAp?.city ?: "New York",
                                fromCountryCode = fCountry,
                                fromLat = fLat,
                                fromLng = fLng,
                                toIata = toAp?.iata ?: toQuery.take(3).ifBlank { "NRT" },
                                toCity = toAp?.city ?: "Tokyo",
                                toCountryCode = tCountry,
                                toLat = tLat,
                                toLng = tLng,
                                departureDate = depDate,
                                departureTime = "10:15 AM",
                                arrivalTime = "2:30 PM +1",
                                durationText = "${(distKm / 820).coerceAtLeast(2)}h 15m",
                                distanceKm = distKm,
                                status = FlightStatus.ON_TIME
                            )
                        )
                        showAddFlightSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // 3D Tilt Rhyme Pro Membership Card Overlay (matching RhymeProCardTiltView!)
    if (showProCardOverlay) {
        var rotX by remember { mutableFloatStateOf(0f) }
        var rotY by remember { mutableFloatStateOf(0f) }

        AlertDialog(
            onDismissRequest = { showProCardOverlay = false },
            containerColor = Color.Transparent,
            confirmButton = {},
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(225.dp)
                            .graphicsLayer {
                                rotationX = rotX
                                rotationY = rotY
                                cameraDistance = 14f * density
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragEnd = { rotX = 0f; rotY = 0f }
                                ) { change, drag ->
                                    change.consume()
                                    rotY = (rotY + drag.x * 0.15f).coerceIn(-22f, 22f)
                                    rotX = (rotX - drag.y * 0.15f).coerceIn(-22f, 22f)
                                }
                            }
                            .shadow(24.dp, RoundedCornerShape(24.dp))
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF0B132B),
                                        Color(0xFF0077CC),
                                        Color(0xFF00D4FF),
                                        Color(0xFF1C2541)
                                    ),
                                    start = Offset(0f, 0f),
                                    end = Offset(700f + rotY * 12f, 500f + rotX * 12f)
                                )
                            )
                            .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                            .padding(22.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_rhyme_wordmark),
                                    contentDescription = "rhyme",
                                    tint = Color.White,
                                    modifier = Modifier.height(22.dp)
                                )
                                Text(
                                    "PRO PASS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Column {
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = "Unlimited Imports · AI Planner · ${visitedSet.size} Countries",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showProCardOverlay = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = RhymeColors.InkPrimary),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Drag card to tilt 3D · Close")
                    }
                }
            }
        )
    }
}

@Composable
private fun StatColumn(value: String, label: String, dark: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = if (dark) Color.White else RhymeColors.InkPrimary,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (dark) Color.White.copy(alpha = 0.7f) else RhymeColors.InkSecondary
        )
    }
}
