package travel.rhyme.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.model.RelaxThemePreset
import travel.rhyme.app.ui.components.RelaxWordmark
import travel.rhyme.app.ui.components.RhymePrimaryPillButton
import travel.rhyme.app.ui.components.bouncyClickable
import travel.rhyme.app.ui.theme.RhymeColors

@Composable
fun SimpleLoginScreen(
    initialName: String,
    initialHandle: String,
    initialHomeCity: String,
    activeTheme: RelaxThemePreset,
    onSelectTheme: (RelaxThemePreset) -> Unit,
    onLogin: (displayName: String, handle: String, homeCity: String) -> Unit,
    onImportBackupUri: (Uri) -> Unit,
    onImportBackupRawJson: (String) -> Unit,
    onViewOnboarding: () -> Unit
) {
    val context = LocalContext.current
    var displayName by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var handle by rememberSaveable(initialHandle) { mutableStateOf(initialHandle) }
    var homeCity by rememberSaveable(initialHomeCity) { mutableStateOf(initialHomeCity) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var pastedJson by remember { mutableStateOf("") }

    val openJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onImportBackupUri(uri)
    }

    val infinite = rememberInfiniteTransition(label = "loginFloat")
    val floatY by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "floatY"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RhymeColors.LaunchBackground)
    ) {
        Image(
            painter = painterResource(R.drawable.loader_map),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (RhymeColors.isDark) 0.08f else 0.25f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onViewOnboarding) {
                    Text(
                        text = "App Tour",
                        style = MaterialTheme.typography.labelLarge,
                        color = RhymeColors.InkSecondary
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.flow3d_earth),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 26.dp)
                            .offset(y = floatY.dp)
                            .size(54.dp)
                    )
                    Image(
                        painter = painterResource(R.drawable.flow3d_map),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 26.dp)
                            .offset(y = (-floatY).dp)
                            .size(54.dp)
                    )
                    Crossfade(
                        targetState = activeTheme.appIconRes,
                        animationSpec = tween(260),
                        label = "loginThemeIconCrossfade"
                    ) { iconRes ->
                        Image(
                            painter = painterResource(iconRes),
                            contentDescription = "Relax",
                            modifier = Modifier
                                .size(84.dp)
                                .shadow(16.dp, RoundedCornerShape(24.dp))
                                .clip(RoundedCornerShape(24.dp))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                RelaxWordmark(fontSize = 30.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Make it yours · Local-first profile & JSON backup",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RhymeColors.InkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Main Personal Setup Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x16000000))
                    .clip(RoundedCornerShape(28.dp))
                    .background(RhymeColors.SurfaceWhite)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(28.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Set Up Your Traveller Profile",
                    style = MaterialTheme.typography.headlineSmall,
                    color = RhymeColors.InkPrimary
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Your Name") },
                    placeholder = { Text("Enter your name") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = RhymeColors.RhymeBlue)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("Handle (optional)") },
                    placeholder = { Text("@yourhandle") },
                    leadingIcon = {
                        Icon(Icons.Rounded.AlternateEmail, contentDescription = null, tint = RhymeColors.InkSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = homeCity,
                    onValueChange = { homeCity = it },
                    label = { Text("Home City (optional)") },
                    placeholder = { Text("e.g. London, Toronto, Sydney...") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_city),
                            contentDescription = null,
                            tint = RhymeColors.RhymeBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Theme Swatch Strip right on setup so user personalizes immediately
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Choose Your Theme",
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.InkSecondary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(RelaxThemePreset.entries) { preset ->
                            val selected = preset == activeTheme
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceMuted)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .bouncyClickable(haptic = true) { onSelectTheme(preset) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Image(
                                    painter = painterResource(preset.appIconRes),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .border(0.5.dp, RhymeColors.BorderSubtle, RoundedCornerShape(5.dp))
                                )
                                Text(
                                    text = preset.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RhymeColors.InkPrimary
                                )
                            }
                        }
                    }
                }

                RhymePrimaryPillButton(
                    text = "Continue to Relax",
                    enabled = displayName.isNotBlank(),
                    backgroundColor = RhymeColors.RhymeBlue,
                    onClick = {
                        val normalizedHandle = handle.trim().let { raw ->
                            if (raw.isBlank()) {
                                val slug = displayName.trim().lowercase(java.util.Locale.US).replace(Regex("[^a-z0-9]"), "")
                                if (slug.isBlank()) "@traveller" else "@$slug"
                            } else if (raw.startsWith("@")) raw else "@$raw"
                        }
                        onLogin(displayName.trim(), normalizedHandle, homeCity.trim())
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = RhymeColors.BorderSubtle)
                    Text("OR RESTORE JSON BACKUP", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary)
                    HorizontalDivider(modifier = Modifier.weight(1f), color = RhymeColors.BorderSubtle)
                }

                OutlinedButton(
                    onClick = {
                        openJsonLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                    },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_backup_cloud),
                        contentDescription = null,
                        tint = RhymeColors.RhymeBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restore from JSON Backup File", style = MaterialTheme.typography.labelLarge, color = RhymeColors.InkPrimary)
                }

                TextButton(
                    onClick = { showPasteJsonDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_copy),
                        contentDescription = null,
                        tint = RhymeColors.InkSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Paste JSON Backup from Clipboard", style = MaterialTheme.typography.labelMedium, color = RhymeColors.InkSecondary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showPasteJsonDialog) {
        AlertDialog(
            onDismissRequest = { showPasteJsonDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("Restore Relax JSON Backup", color = RhymeColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste an exported Relax JSON backup below to restore your profile, spots, lists, trips & passport.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                    OutlinedTextField(
                        value = pastedJson,
                        onValueChange = { pastedJson = it },
                        placeholder = { Text("{\n  \"spots\": [...],\n  \"trips\": [...]\n}") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    )
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clip.isNullOrBlank()) pastedJson = clip
                        }
                    ) {
                        Text("Paste from Clipboard", color = RhymeColors.RhymeBlue, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pastedJson.isNotBlank()) {
                            onImportBackupRawJson(pastedJson)
                            showPasteJsonDialog = false
                            pastedJson = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Restore Backup")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteJsonDialog = false }) { Text("Cancel") }
            }
        )
    }
}
