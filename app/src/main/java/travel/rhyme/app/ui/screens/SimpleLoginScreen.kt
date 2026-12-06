package travel.rhyme.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import travel.rhyme.app.R
import travel.rhyme.app.ui.components.RhymePrimaryPillButton
import travel.rhyme.app.ui.theme.RhymeColors

@Composable
fun SimpleLoginScreen(
    initialName: String,
    initialHandle: String,
    existingSpotsCount: Int,
    existingTripsCount: Int,
    onLogin: (displayName: String, handle: String) -> Unit,
    onImportBackupUri: (Uri) -> Unit,
    onImportBackupRawJson: (String) -> Unit,
    onViewOnboarding: () -> Unit
) {
    val context = LocalContext.current
    var displayName by remember(initialName) { mutableStateOf(initialName) }
    var handle by remember(initialHandle) { mutableStateOf(initialHandle) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var pastedJson by remember { mutableStateOf("") }

    val openJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportBackupUri(uri)
        }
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
        // Subtle map texture from OnboardingKit
        Image(
            painter = painterResource(R.drawable.loader_map),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.26f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: Onboarding tour button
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

            // Brand Hero Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.flow3d_earth),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 26.dp)
                            .offset(y = floatY.dp)
                            .size(56.dp)
                    )
                    Image(
                        painter = painterResource(R.drawable.flow3d_map),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 26.dp)
                            .offset(y = (-floatY).dp)
                            .size(56.dp)
                    )
                    Image(
                        painter = painterResource(R.drawable.rhyme_icon),
                        contentDescription = "Rhyme",
                        modifier = Modifier
                            .size(88.dp)
                            .shadow(16.dp, RoundedCornerShape(24.dp))
                            .clip(RoundedCornerShape(24.dp))
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Icon(
                    painter = painterResource(R.drawable.ic_rhyme_wordmark),
                    contentDescription = "rhyme",
                    tint = RhymeColors.InkPrimary,
                    modifier = Modifier.height(28.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Local-first travel profile · No cloud sign-in required",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RhymeColors.InkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Main Simple Login + JSON Backup Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x16000000))
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(28.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sign In",
                        style = MaterialTheme.typography.headlineSmall,
                        color = RhymeColors.InkPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(RhymeColors.RhymeBlueSoft)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$existingSpotsCount spots · $existingTripsCount trips",
                            style = MaterialTheme.typography.labelSmall,
                            color = RhymeColors.RhymeBlueDark
                        )
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    placeholder = { Text("e.g. Alex Rivera") },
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
                    label = { Text("Handle") },
                    placeholder = { Text("e.g. @alexroams") },
                    leadingIcon = {
                        Icon(Icons.Rounded.AlternateEmail, contentDescription = null, tint = RhymeColors.InkSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                RhymePrimaryPillButton(
                    text = "Continue to Rhyme",
                    enabled = displayName.isNotBlank(),
                    backgroundColor = RhymeColors.RhymeBlue,
                    onClick = {
                        val normalizedHandle = handle.trim().let {
                            if (it.isBlank()) "@${displayName.trim().lowercase().replace(" ", "")}"
                            else if (it.startsWith("@")) it else "@$it"
                        }
                        onLogin(displayName.trim(), normalizedHandle)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // Divider: OR JSON BACKUP
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = RhymeColors.BorderSubtle)
                    Text(
                        text = "OR JSON BACKUP",
                        style = MaterialTheme.typography.labelSmall,
                        color = RhymeColors.InkTertiary
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = RhymeColors.BorderSubtle)
                }

                // Restore from JSON File Button
                OutlinedButton(
                    onClick = {
                        openJsonLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                    },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(vertical = 13.dp, horizontal = 16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = RhymeColors.RhymeBlue,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Restore from JSON Backup File",
                        style = MaterialTheme.typography.labelLarge,
                        color = RhymeColors.InkPrimary
                    )
                }

                // Paste JSON Backup Button
                TextButton(
                    onClick = { showPasteJsonDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = RhymeColors.InkSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Paste JSON Backup from Clipboard",
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.InkSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.OfflinePin,
                    contentDescription = null,
                    tint = RhymeColors.SuccessGreen,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "All data stays on device · Export JSON anytime in Profile",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }
        }
    }

    if (showPasteJsonDialog) {
        AlertDialog(
            onDismissRequest = { showPasteJsonDialog = false },
            containerColor = Color.White,
            title = { Text("Restore from JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste a previously exported Rhyme JSON backup below to restore your profile, spots, lists, trips & passport.",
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
                            .height(170.dp)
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
