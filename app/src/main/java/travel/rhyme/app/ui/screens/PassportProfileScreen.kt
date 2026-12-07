package travel.rhyme.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.data.AirportAsset
import travel.rhyme.app.data.BundledGeoData
import travel.rhyme.app.data.SmartLocationParser
import travel.rhyme.app.model.*
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.LauncherIconManager
import travel.rhyme.app.ui.theme.RhymeColors
import travel.rhyme.app.ui.theme.SignatureFamily
import travel.rhyme.app.widget.RelaxCountdownWidgetReceiver
import android.app.Activity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private data class PassportTabItem(
    val key: String,
    val label: String,
    @param:DrawableRes val iconRes: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassportProfileScreen(
    profile: UserProfile,
    spots: List<Spot>,
    listsCount: Int,
    trips: List<Trip>,
    flights: List<TrackedFlight>,
    geoData: BundledGeoData,
    onToggleCountry: (String) -> Unit,
    onSelectTheme: (RelaxThemePreset) -> Unit,
    onSelectMapStyle: (MapTileStyle) -> Unit,
    onCycleWidgetStyle: () -> Unit,
    onSelectWidgetStyle: (CountdownWidgetStyle) -> Unit = {},
    onAddFlight: (TrackedFlight) -> Unit,
    onRemoveFlight: (String) -> Unit,
    onAddAiMemory: (String) -> Unit,
    onRemoveAiMemory: (String) -> Unit,
    onUpdateProfile: (displayName: String, bio: String, homeCity: String, saveUnsorted: Boolean, metric: Boolean, celsius: Boolean) -> Unit,
    onExportBackupUri: (Uri) -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupUri: (Uri) -> Unit,
    onImportBackupRawJson: (String) -> Unit,
    onSignOut: () -> Unit,
    onShowToast: (String) -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val context = LocalContext.current
    var activeSection by remember { mutableStateOf("Passport") }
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
    val totalDistanceKm = remember(flights, visitedSet) { flights.sumOf { it.distanceKm } + visitedSet.size * 1240 }
    val displayTitle = profile.displayName.ifBlank { "Traveller" }
    val handleLabel = profile.handle.ifBlank { "@traveller" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(if (ultravioletMode) Color(0xFF0B081B) else RhymeColors.BackgroundLight)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: Profile Identity + Actual Join Date + UV Blacklight Toggle + Pro Card Badge
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(RhymeColors.RhymeBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = displayTitle.take(2).uppercase(Locale.US),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = if (ultravioletMode) Color.White else RhymeColors.InkPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RhymeColors.RhymeBlue)
                                    .bouncyClickable(haptic = true) { showProCardOverlay = true }
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text("PRO", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        Text(
                            text = "Joined since ${profile.formattedJoinDate()} · $handleLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ultravioletMode) Color.White.copy(alpha = 0.72f) else RhymeColors.InkSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (ultravioletMode) Color(0xFF4C1D95) else RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, CircleShape)
                        .bouncyClickable(haptic = true) { ultravioletMode = !ultravioletMode },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_uv_light),
                        contentDescription = "UV Passport Light",
                        tint = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.CatLodgingPurple,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Interactive 3D Orthographic Globe Card with Pinch-to-Zoom
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x22000000))
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (ultravioletMode) Color(0xFF14102E) else RhymeColors.SurfaceWhite)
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
                        text = "Drag to spin · Pinch to zoom",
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

                val distDisplay = UnitFormatters.formatTotalDistanceCompact(totalDistanceKm, profile.useMetricUnits)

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
                    StatColumn(distDisplay, "Distance", ultravioletMode)
                }
            }
        }

        // Vector-Icon Section Pills (Zero Emojis!)
        item {
            val sections = listOf(
                PassportTabItem("Passport", "My Stamps", R.drawable.ic_passport_globe),
                PassportTabItem("Themes", "Themes & Widgets", R.drawable.ic_sparkle_ai),
                PassportTabItem("Flights", "My Flights", R.drawable.ic_flight_plane),
                PassportTabItem("Memory", "AI Memory", R.drawable.ic_ai_memory),
                PassportTabItem("Backup", "JSON Backup", R.drawable.ic_backup_cloud),
                PassportTabItem("Settings", "Settings", R.drawable.ic_settings_gear)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sections) { sec ->
                    val selected = activeSection == sec.key
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) RhymeColors.RhymeBlue else RhymeColors.SurfaceWhite)
                            .border(1.dp, if (selected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                            .bouncyClickable(haptic = true) { activeSection = sec.key }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(sec.iconRes),
                            contentDescription = null,
                            tint = if (selected) Color.White else RhymeColors.RhymeBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = sec.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color.White else RhymeColors.InkPrimary
                        )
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

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (ultravioletMode) Color(0xFF14102E) else RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (profile.visitedCountryCodes.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_country),
                                    contentDescription = null,
                                    tint = RhymeColors.RhymeBlue,
                                    modifier = Modifier.size(30.dp)
                                )
                                Text("Stamp the countries you've visited", style = MaterialTheme.typography.titleMedium, color = if (ultravioletMode) Color.White else RhymeColors.InkPrimary)
                                Text("Countries light up on your 3D Travel Globe automatically.", style = MaterialTheme.typography.bodySmall, color = if (ultravioletMode) Color.White.copy(alpha = 0.7f) else RhymeColors.InkSecondary)
                                OutlinedButton(onClick = { showStampPickerSheet = true }, shape = RoundedCornerShape(18.dp)) {
                                    Text("Choose Visited Countries")
                                }
                            }
                        } else {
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
                                                .background(if (ultravioletMode) Color(0xFF221B4B) else RhymeColors.SurfaceElevated)
                                                .border(
                                                    1.2.dp,
                                                    if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.RhymeBlue.copy(alpha = 0.45f),
                                                    RoundedCornerShape(16.dp)
                                                )
                                                .bouncyClickable(haptic = true) { onToggleCountry(code) }
                                                .padding(vertical = 12.dp, horizontal = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(RhymeColors.RhymeBlueSoft),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = code.uppercase(Locale.US),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = RhymeColors.RhymeBlueDark,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = cName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.InkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
                        }

                        HorizontalDivider(color = RhymeColors.BorderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = displayTitle,
                                fontFamily = SignatureFamily,
                                fontSize = 22.sp,
                                color = if (ultravioletMode) Color(0xFF00E5FF) else RhymeColors.RhymeBlueDark
                            )
                            TextButton(onClick = { showProCardOverlay = true }) {
                                Text("View 3D Member Pass →", color = RhymeColors.RhymeBlue)
                            }
                        }
                    }
                }
            }

            "Themes" -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("App Themes & Icon", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                        Text(
                            "Personalize Relax with 7 light and OLED dark palettes. Your Apps Drawer icon refreshes automatically when returning to your Home Screen, or tap below to apply & pin right away.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )

                        RelaxThemePreset.entries.forEach { preset ->
                            val isSelected = profile.themePreset == preset
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSelected) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceElevated)
                                    .border(
                                        width = if (isSelected) 1.6.dp else 1.dp,
                                        color = if (isSelected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                        shape = RoundedCornerShape(18.dp)
                                    )
                                    .bouncyClickable(haptic = true) { onSelectTheme(preset) }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(preset.appIconRes),
                                    contentDescription = preset.displayName,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .shadow(4.dp, RoundedCornerShape(11.dp))
                                        .clip(RoundedCornerShape(11.dp))
                                        .border(
                                            width = if (isSelected) 1.5.dp else 0.8.dp,
                                            color = if (isSelected) Color(preset.previewPrimaryHex) else RhymeColors.BorderSubtle,
                                            shape = RoundedCornerShape(11.dp)
                                        )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.displayName, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                    Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = RhymeColors.RhymeBlue)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val pinned = LauncherIconManager.requestPinThemedShortcut(context, profile.themePreset)
                                    if (!pinned) {
                                        onShowToast("Pinned shortcuts not supported by your launcher")
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Pin Themed Icon", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = {
                                    val act = context as? Activity
                                    if (act != null) {
                                        onShowToast("Refreshing Apps Drawer icon to ${profile.themePreset.displayName}...")
                                        LauncherIconManager.applyIconAndGoHome(act, profile.themePreset)
                                    } else {
                                        LauncherIconManager.syncLauncherIcon(context, profile.themePreset, forceLauncherCacheFlush = true)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Apply to Drawer", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("World Map Layer", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MapTileStyle.entries) { style ->
                                FilterChip(
                                    selected = profile.mapStyle == style,
                                    onClick = { onSelectMapStyle(style) },
                                    label = { Text(style.label) }
                                )
                            }
                        }

                        HorizontalDivider(color = RhymeColors.BorderSubtle)

                        Text("Trip & Going-Home Countdown Widgets", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                        Text(
                            "Choose your preferred widget style below. Both existing and newly added Android Home Screen widgets adopt your selected style & theme automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CountdownWidgetStyle.entries.forEach { wStyle ->
                                val selected = profile.countdownWidgetStyle == wStyle
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectWidgetStyle(wStyle) },
                                    label = { Text(wStyle.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        val previewTrip = trips.firstOrNull() ?: Trip(
                            id = "preview",
                            title = "Sample Kyoto Escape",
                            destination = "Kyoto",
                            country = "Japan",
                            countryCode = "JP",
                            startDateIso = LocalDate.now().plusDays(12).toString(),
                            endDateIso = LocalDate.now().plusDays(19).toString()
                        )
                        TripCountdownWidgetCard(
                            trip = previewTrip,
                            style = profile.countdownWidgetStyle,
                            onCycleStyle = onCycleWidgetStyle,
                            onOpenTrip = onCycleWidgetStyle
                        )

                        RhymePrimaryPillButton(
                            text = "Add ${profile.countdownWidgetStyle.label} Widget to Home Screen",
                            backgroundColor = RhymeColors.RhymeBlue,
                            onClick = {
                                RelaxCountdownWidgetReceiver.syncTripsToWidget(
                                    context = context,
                                    trips = trips,
                                    themePreset = profile.themePreset,
                                    widgetStyle = profile.countdownWidgetStyle
                                )
                                val ok = RelaxCountdownWidgetReceiver.requestPinHomeScreenWidget(context)
                                if (!ok) {
                                    onShowToast("Style synced! Long-press your Home Screen → Widgets → Relax")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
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
                        Text(
                            "My Flights",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (ultravioletMode) Color.White else RhymeColors.InkPrimary
                        )
                        Button(
                            onClick = { showAddFlightSheet = true },
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                        ) {
                            Text("+ Track Flight")
                        }
                    }
                }

                if (flights.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(RhymeColors.SurfaceWhite)
                                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_flight_plane), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(28.dp))
                            Text("No flights tracked yet", style = MaterialTheme.typography.titleMedium, color = RhymeColors.InkPrimary)
                            Text("Add any flight across ${geoData.airports.size} world airports to plot live flight arcs on your 3D Globe.", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                        }
                    }
                }

                items(flights, key = { it.id }) { fl ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${fl.airlineName} · ${fl.flightNumber}", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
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
                                Text(fl.fromIata, style = MaterialTheme.typography.headlineMedium, color = RhymeColors.InkPrimary)
                                Text(fl.fromCity, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                                Text(fl.departureTime, style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkPrimary)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painter = painterResource(R.drawable.ic_flight_plane), contentDescription = null, tint = RhymeColors.RhymeBlue)
                                Text("Nonstop · ${fl.durationText}", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkSecondary)
                                Text(
                                    UnitFormatters.formatDistanceKm(fl.distanceKm.toDouble(), profile.useMetricUnits),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RhymeColors.InkTertiary
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(fl.toIata, style = MaterialTheme.typography.headlineMedium, color = RhymeColors.InkPrimary)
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
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painter = painterResource(R.drawable.ic_ai_memory), contentDescription = null, tint = RhymeColors.RhymeBlue)
                            Text("Relax AI Memory", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                        }
                        Text(
                            "Travel preferences Relax remembers across every trip you build or optimize.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RhymeColors.InkSecondary
                        )

                        profile.aiMemories.forEach { mem ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(RhymeColors.RhymeBlueSoft.copy(alpha = 0.6f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(painter = painterResource(R.drawable.ic_sparkle_ai), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(15.dp))
                                    Text(mem, style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkPrimary)
                                }
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove",
                                    tint = RhymeColors.InkSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .bouncyClickable { onRemoveAiMemory(mem) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newMemory,
                                onValueChange = { newMemory = it },
                                placeholder = { Text("e.g. Vegetarian, quiet boutique stays, morning walks") },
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
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_backup_cloud), contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(22.dp))
                            Text("JSON Backup & Restore", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                        }
                        Text(
                            "Export your entire Relax workspace (${spots.size} spots, $listsCount lists, ${trips.size} trips, ${visitedSet.size} passport stamps, ${flights.size} flights & AI memories) into a portable .json file.",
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
                                saveBackupLauncher.launch("relax_backup_${cleanHandle}.json")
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
                                    cm.setPrimaryClip(ClipData.newPlainText("Relax JSON Backup", jsonPayload))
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
                                    if (jsonPayload.toByteArray(Charsets.UTF_8).size > 400_000) {
                                        val cleanHandle = profile.handle.removePrefix("@").ifBlank { "traveller" }
                                        saveBackupLauncher.launch("relax_backup_${cleanHandle}.json")
                                    } else {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(Intent.EXTRA_SUBJECT, "Relax JSON Backup ($displayTitle)")
                                            putExtra(Intent.EXTRA_TEXT, jsonPayload)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(send, "Share Relax JSON Backup"))
                                        }.onFailure {
                                            onShowToast("Could not open share sheet; use Export File instead")
                                        }
                                    }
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

                        Text("Restore from Backup", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)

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
                    var homeCity by remember(profile.homeCity) { mutableStateOf(profile.homeCity) }
                    var saveUnsorted by remember(profile.saveStraightToUnsorted) { mutableStateOf(profile.saveStraightToUnsorted) }
                    var metric by remember(profile.useMetricUnits) { mutableStateOf(profile.useMetricUnits) }
                    var celsius by remember(profile.useCelsius) { mutableStateOf(profile.useCelsius) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(RhymeColors.SurfaceWhite)
                            .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Profile & Preferences", style = MaterialTheme.typography.titleLarge, color = RhymeColors.InkPrimary)
                        Text(
                            text = "Joined since ${profile.formattedJoinDate()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RhymeColors.RhymeBlue
                        )

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Display Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = homeCity,
                            onValueChange = { homeCity = it },
                            label = { Text("Home City") },
                            placeholder = { Text("e.g. San Francisco, London, Sydney") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            label = { Text("Travel Bio") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("One tap saves to Unsorted", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                Text("Skip choosing a list every time you save", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                            }
                            Switch(checked = saveUnsorted, onCheckedChange = { saveUnsorted = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Distance Unit (Metric km)", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                            Switch(checked = metric, onCheckedChange = { metric = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Temperature (Celsius °C)", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                            Switch(checked = celsius, onCheckedChange = { celsius = it })
                        }

                        RhymePrimaryPillButton(
                            text = "Save Profile Changes",
                            backgroundColor = RhymeColors.RhymeBlue,
                            onClick = { onUpdateProfile(name, bio, homeCity, saveUnsorted, metric, celsius) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = { activeSection = "Themes" },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Change App Theme (${profile.themePreset.displayName})")
                        }

                        OutlinedButton(
                            onClick = onReplayOnboarding,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Replay Welcome Tour")
                        }

                        if (profile.email.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(RhymeColors.SurfaceElevated)
                                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (profile.authProvider == "GOOGLE") R.drawable.ic_logo_google else R.drawable.ic_sparkle_ai
                                    ),
                                    contentDescription = null,
                                    tint = Color.Unspecified,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (profile.authProvider == "GOOGLE") "Signed in with Google" else "Verified Email Account",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RhymeColors.InkSecondary
                                    )
                                    Text(profile.email, style = MaterialTheme.typography.bodyMedium, color = RhymeColors.InkPrimary)
                                }
                            }
                        }

                        TextButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.textButtonColors(contentColor = RhymeColors.DangerRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out / Switch Account")
                        }
                    }
                }
            }
        }
    }

    if (showPasteBackupDialog) {
        AlertDialog(
            onDismissRequest = { showPasteBackupDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("Paste Relax JSON Backup", color = RhymeColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pasteBackupInput,
                        onValueChange = { pasteBackupInput = it },
                        placeholder = { Text("Paste exported Relax JSON here...") },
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

    if (showStampPickerSheet) {
        var q by remember { mutableStateOf("") }
        val countries = remember(geoData.countryPolygons, q) {
            geoData.countryPolygons
                .filter { it.iso2.length == 2 && (q.isBlank() || it.name.contains(q, true) || it.iso2.equals(q, true)) }
                .distinctBy { it.iso2 }
                .sortedBy { it.name }
        }
        ModalBottomSheet(
            onDismissRequest = { showStampPickerSheet = false },
            containerColor = RhymeColors.SurfaceWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Stamp Visited Countries", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    placeholder = { Text("Search ${geoData.countryPolygons.size} countries & territories...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(countries, key = { it.iso2 }) { c ->
                        val visited = c.iso2 in visitedSet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(haptic = true) { onToggleCountry(c.iso2) }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CountryIsoBadge(c.iso2)
                                Text(c.name, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                            }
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

    if (showAddFlightSheet) {
        AddFlightModalSheet(
            geoData = geoData,
            onDismiss = { showAddFlightSheet = false },
            onAddFlight = {
                onAddFlight(it)
                showAddFlightSheet = false
            }
        )
    }

    // 3D Tilt Relax Pro Membership Card Overlay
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
                            .height(228.dp)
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
                                        RhymeColors.RhymeBlueDark,
                                        RhymeColors.RhymeBlue,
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
                                RelaxWordmark(
                                    color = Color.White,
                                    accentColor = Color(0xFF7DD3FC),
                                    fontSize = 24.sp
                                )
                                Text(
                                    "MEMBER PASS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Column {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = "Joined ${profile.formattedJoinDate()} · ${visitedSet.size} Countries · ${spots.size} Spots",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.84f)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showProCardOverlay = false },
                        colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.SurfaceWhite, contentColor = RhymeColors.InkPrimary),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Drag card to tilt 3D · Close")
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFlightModalSheet(
    geoData: BundledGeoData,
    onDismiss: () -> Unit,
    onAddFlight: (TrackedFlight) -> Unit
) {
    var fromSearch by remember { mutableStateOf("") }
    var toSearch by remember { mutableStateOf("") }
    var selectedFrom by remember(geoData.airports.size) {
        mutableStateOf(geoData.airports.firstOrNull { it.iata == "JFK" })
    }
    var selectedTo by remember(geoData.airports.size) {
        mutableStateOf(geoData.airports.firstOrNull { it.iata == "HND" || it.iata == "NRT" })
    }
    var pickingOrigin by remember { mutableStateOf<Boolean?>(null) }
    var flightNum by remember { mutableStateOf("") }
    var depDate by remember { mutableStateOf(LocalDate.now().plusDays(14)) }

    val matchingAirports = remember(geoData.airports, fromSearch, toSearch, pickingOrigin) {
        val q = (if (pickingOrigin == true) fromSearch else toSearch).trim()
        if (pickingOrigin == null) emptyList()
        else geoData.airports.filter {
            q.isBlank() ||
                it.iata.contains(q, true) ||
                it.city.contains(q, true) ||
                it.name.contains(q, true)
        }.take(25)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RhymeColors.SurfaceWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Track a Flight on 3D Globe", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
            Text(
                "Choose any of ${geoData.airports.size} airports worldwide with exact GPS coordinates.",
                style = MaterialTheme.typography.bodySmall,
                color = RhymeColors.InkSecondary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, if (pickingOrigin == true) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .bouncyClickable(haptic = true) { pickingOrigin = if (pickingOrigin == true) null else true }
                        .padding(12.dp)
                ) {
                    Text("ORIGIN", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary)
                    Text(selectedFrom?.iata ?: "Select", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.InkPrimary)
                    Text(selectedFrom?.city ?: "Tap to search", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.dp, if (pickingOrigin == false) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .bouncyClickable(haptic = true) { pickingOrigin = if (pickingOrigin == false) null else false }
                        .padding(12.dp)
                ) {
                    Text("DESTINATION", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary)
                    Text(selectedTo?.iata ?: "Select", style = MaterialTheme.typography.headlineSmall, color = RhymeColors.RhymeBlue)
                    Text(selectedTo?.city ?: "Tap to search", style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1)
                }
            }

            if (pickingOrigin != null) {
                val activeQ = if (pickingOrigin == true) fromSearch else toSearch
                OutlinedTextField(
                    value = activeQ,
                    onValueChange = { if (pickingOrigin == true) fromSearch = it else toSearch = it },
                    placeholder = { Text("Search city, airport name, or IATA code...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.height(170.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matchingAirports, key = { it.iata + it.name }) { ap ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(RhymeColors.SurfaceElevated)
                                .bouncyClickable(haptic = true) {
                                    if (pickingOrigin == true) selectedFrom = ap else selectedTo = ap
                                    pickingOrigin = null
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${ap.city} (${ap.iata})", style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                                Text(ap.name, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            CountryIsoBadge(ap.country)
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = flightNum,
                    onValueChange = { flightNum = it.uppercase(Locale.US) },
                    label = { Text("Flight Number (optional, e.g. NH 109, BA 15)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Departure Date (Scroll Wheel)", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                RelaxDateWheelSelector(
                    startDate = depDate,
                    endDate = depDate,
                    onDatesChanged = { d, _ -> depDate = d }
                )
            }

            RhymePrimaryPillButton(
                text = if (selectedFrom != null && selectedTo != null && selectedFrom?.iata == selectedTo?.iata) {
                    "Pick Different Origin & Destination"
                } else {
                    "Plot Flight on Globe"
                },
                enabled = selectedFrom != null && selectedTo != null && selectedFrom?.iata != selectedTo?.iata,
                backgroundColor = RhymeColors.RhymeBlue,
                onClick = {
                    val fAp = selectedFrom ?: return@RhymePrimaryPillButton
                    val tAp = selectedTo ?: return@RhymePrimaryPillButton
                    if (fAp.iata == tAp.iata) return@RhymePrimaryPillButton
                    val prefix = Regex("^([A-Z0-9]{2})(?:\\s*|-)?\\d+").find(flightNum.trim())?.groupValues?.getOrNull(1)
                        ?: flightNum.takeWhile { it.isLetterOrDigit() }.take(2).uppercase(Locale.US)
                    val airline = geoData.airlines.firstOrNull { it.iata.equals(prefix, true) }

                    val fLat = if (fAp.lat != 0.0) fAp.lat else (geoData.countryPhotos[fAp.country]?.lat ?: 40.6413)
                    val fLng = if (fAp.lng != 0.0) fAp.lng else (geoData.countryPhotos[fAp.country]?.lng ?: -73.7781)
                    val tLat = if (tAp.lat != 0.0) tAp.lat else (geoData.countryPhotos[tAp.country]?.lat ?: 35.5494)
                    val tLng = if (tAp.lng != 0.0) tAp.lng else (geoData.countryPhotos[tAp.country]?.lng ?: 139.7798)
                    val distKm = (SmartLocationParser.haversineMeters(fLat, fLng, tLat, tLng) / 1000).coerceAtLeast(80)
                    val hours = (distKm / 830).coerceAtLeast(1)
                    val mins = ((distKm % 830) * 60 / 830)

                    onAddFlight(
                        TrackedFlight(
                            id = "fl_${UUID.randomUUID().toString().take(6)}",
                            airlineCode = airline?.iata ?: prefix.ifBlank { "RL" },
                            airlineName = airline?.name ?: "Direct Flight",
                            flightNumber = flightNum.ifBlank { "${fAp.iata}-${tAp.iata}" },
                            fromIata = fAp.iata,
                            fromCity = fAp.city,
                            fromCountryCode = fAp.country,
                            fromLat = fLat,
                            fromLng = fLng,
                            toIata = tAp.iata,
                            toCity = tAp.city,
                            toCountryCode = tAp.country,
                            toLat = tLat,
                            toLng = tLng,
                            departureDate = depDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)),
                            departureTime = "10:15 AM",
                            arrivalTime = "Arrival Local",
                            durationText = "${hours}h ${mins}m",
                            distanceKm = distKm,
                            status = FlightStatus.ON_TIME
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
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
