package travel.rhyme.app.ui.screens

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import travel.rhyme.app.R
import travel.rhyme.app.data.AuthVerificationService
import travel.rhyme.app.model.RelaxThemePreset
import travel.rhyme.app.ui.components.RelaxWordmark
import travel.rhyme.app.ui.components.RhymePrimaryPillButton
import travel.rhyme.app.ui.components.bouncyClickable
import travel.rhyme.app.ui.theme.RhymeColors
import java.util.Locale

private enum class AuthTabMode {
    EMAIL_CODE,
    QUICK_LOCAL
}

@Composable
fun SimpleLoginScreen(
    initialName: String,
    initialHandle: String,
    initialHomeCity: String,
    initialEmail: String = "",
    activeTheme: RelaxThemePreset,
    onSelectTheme: (RelaxThemePreset) -> Unit,
    onLogin: (displayName: String, handle: String, homeCity: String, email: String, authProvider: String) -> Unit,
    onShowToast: (String) -> Unit = {},
    onImportBackupUri: (Uri) -> Unit,
    onImportBackupRawJson: (String) -> Unit,
    onViewOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var authTab by rememberSaveable { mutableStateOf(AuthTabMode.EMAIL_CODE) }

    // Email + 6-Digit Verification Code state
    var emailInput by rememberSaveable(initialEmail) { mutableStateOf(initialEmail) }
    var emailNameInput by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var codeStepActive by rememberSaveable { mutableStateOf(false) }
    var enteredOtp by rememberSaveable { mutableStateOf("") }
    var isSendingCode by remember { mutableStateOf(false) }
    var resendSecondsLeft by rememberSaveable { mutableIntStateOf(0) }
    var localCodeBanner by rememberSaveable { mutableStateOf<String?>(null) }
    var otpError by remember { mutableStateOf<String?>(null) }

    // Quick Local Profile state
    var displayName by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var handle by rememberSaveable(initialHandle) { mutableStateOf(initialHandle) }
    var homeCity by rememberSaveable(initialHomeCity) { mutableStateOf(initialHomeCity) }

    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var pastedJson by remember { mutableStateOf("") }

    LaunchedEffect(resendSecondsLeft) {
        if (resendSecondsLeft > 0) {
            delay(1_000L)
            resendSecondsLeft -= 1
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onImportBackupUri(uri)
    }

    // Native Android Google Account Chooser (directs user to choose or sign in/up with a Google Account)
    val googleAccountLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val googleEmail = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.trim().orEmpty()
            if (googleEmail.isNotBlank()) {
                val (derivedName, derivedHandle) = AuthVerificationService.nameAndHandleFromEmail(googleEmail)
                val finalName = displayName.trim().ifBlank { emailNameInput.trim() }.ifBlank { derivedName }
                onLogin(finalName, derivedHandle, homeCity.trim(), googleEmail, "GOOGLE")
            }
        }
    }

    fun dispatchOtpNow() {
        val cleanEmail = emailInput.trim()
        if (!AuthVerificationService.isValidEmail(cleanEmail)) {
            otpError = "Please enter a valid email address"
            return
        }
        otpError = null
        isSendingCode = true
        scope.launch {
            val res = AuthVerificationService.sendEmailVerificationCode(context, cleanEmail)
            isSendingCode = false
            codeStepActive = true
            enteredOtp = ""
            resendSecondsLeft = 30
            localCodeBanner = res.fallbackPreviewCode
            when {
                res.sentViaEmailRelay -> onShowToast("6-digit verification code sent to $cleanEmail!")
                res.postedNotification -> onShowToast("Verification code sent—check your notification banner!")
                else -> onShowToast("Verification code generated for $cleanEmail")
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        dispatchOtpNow()
    }

    fun triggerSendEmailCode() {
        val cleanEmail = emailInput.trim()
        if (!AuthVerificationService.isValidEmail(cleanEmail)) {
            otpError = "Please enter a valid email address"
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            dispatchOtpNow()
        }
    }

    fun launchGoogleSignInOrSignUp() {
        runCatching {
            @Suppress("DEPRECATION")
            val chooserIntent = AccountManager.newChooseAccountIntent(
                null,
                null,
                arrayOf("com.google"),
                true,
                "Choose or add a Google Account to sign in to Relax",
                null,
                null,
                null
            )
            googleAccountLauncher.launch(chooserIntent)
        }.onFailure {
            // Fallback on devices without Google Play Services authenticator
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://accounts.google.com/signin"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            onShowToast("Opening Google Account sign-in")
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
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onViewOnboarding) {
                    Text("Tour", color = RhymeColors.InkSecondary)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.flow3d_earth),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 26.dp)
                            .offset(y = floatY.dp)
                            .size(50.dp)
                    )
                    Image(
                        painter = painterResource(R.drawable.flow3d_map),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 26.dp)
                            .offset(y = (-floatY).dp)
                            .size(50.dp)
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
                                .size(82.dp)
                                .shadow(16.dp, RoundedCornerShape(24.dp))
                                .clip(RoundedCornerShape(24.dp))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                RelaxWordmark(fontSize = 30.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Sign in or sign up to personalize your trips",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RhymeColors.InkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Main Sign-In / Sign-Up Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x16000000))
                    .clip(RoundedCornerShape(28.dp))
                    .background(RhymeColors.SurfaceWhite)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(28.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Prominent Google Sign-In / Sign-Up Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(RhymeColors.SurfaceElevated)
                        .border(1.3.dp, RhymeColors.BorderSubtle, RoundedCornerShape(26.dp))
                        .bouncyClickable(haptic = true, onClick = { launchGoogleSignInOrSignUp() })
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo_google),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Continue with Google",
                        style = MaterialTheme.typography.titleSmall,
                        color = RhymeColors.InkPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Divider "or"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = RhymeColors.BorderSubtle)
                    Text("OR", style = MaterialTheme.typography.labelSmall, color = RhymeColors.InkTertiary)
                    HorizontalDivider(modifier = Modifier.weight(1f), color = RhymeColors.BorderSubtle)
                }

                // Segmented Switcher: Email Code vs Quick Local Profile
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RhymeColors.SurfaceMuted)
                        .padding(4.dp)
                ) {
                    listOf(
                        AuthTabMode.EMAIL_CODE to "Email + Code",
                        AuthTabMode.QUICK_LOCAL to "Quick Profile"
                    ).forEach { (tab, label) ->
                        val selected = authTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) RhymeColors.SurfaceWhite else Color.Transparent)
                                .bouncyClickable(haptic = true) {
                                    authTab = tab
                                    otpError = null
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) RhymeColors.InkPrimary else RhymeColors.InkSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                if (authTab == AuthTabMode.EMAIL_CODE) {
                    if (!codeStepActive) {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = {
                                emailInput = it
                                otpError = null
                            },
                            label = { Text("Email Address") },
                            placeholder = { Text("you@example.com") },
                            leadingIcon = {
                                Icon(Icons.Rounded.MailOutline, contentDescription = null, tint = RhymeColors.RhymeBlue)
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = emailNameInput,
                            onValueChange = { emailNameInput = it },
                            label = { Text("Your Name (optional)") },
                            placeholder = { Text("e.g. Alex") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = RhymeColors.InkSecondary)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (otpError != null) {
                            Text(
                                text = otpError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = RhymeColors.DangerRed
                            )
                        }

                        RhymePrimaryPillButton(
                            text = if (isSendingCode) "Sending 6-Digit Code..." else "Send Verification Code",
                            enabled = emailInput.isNotBlank() && !isSendingCode,
                            backgroundColor = RhymeColors.RhymeBlue,
                            onClick = { triggerSendEmailCode() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Enter 6-Digit Code",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RhymeColors.InkPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Sent for ${emailInput.trim()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RhymeColors.InkSecondary
                                    )
                                }
                                TextButton(onClick = {
                                    codeStepActive = false
                                    enteredOtp = ""
                                    otpError = null
                                }) {
                                    Text("Change email", color = RhymeColors.RhymeBlue)
                                }
                            }

                            AnimatedVisibility(visible = localCodeBanner != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(RhymeColors.RhymeBlueSoft)
                                        .bouncyClickable {
                                            localCodeBanner?.let { enteredOtp = it }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Verification Code: ${localCodeBanner.orEmpty()}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = RhymeColors.RhymeBlueDark,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Also sent to device notifications · Tap to fill",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RhymeColors.InkSecondary
                                        )
                                    }
                                    Icon(Icons.Rounded.ContentPasteGo, contentDescription = null, tint = RhymeColors.RhymeBlue, modifier = Modifier.size(18.dp))
                                }
                            }

                            // 6-Digit OTP Input Boxes
                            BasicTextField(
                                value = enteredOtp,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(6)
                                    enteredOtp = digits
                                    otpError = null
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                decorationBox = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        repeat(6) { idx ->
                                            val ch = enteredOtp.getOrNull(idx)?.toString().orEmpty()
                                            val isFocusedSlot = enteredOtp.length == idx
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(52.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(RhymeColors.SurfaceElevated)
                                                    .border(
                                                        width = if (isFocusedSlot || ch.isNotEmpty()) 1.8.dp else 1.dp,
                                                        color = if (isFocusedSlot || ch.isNotEmpty()) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                                        shape = RoundedCornerShape(14.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = ch,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    color = RhymeColors.InkPrimary,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                            )

                            if (otpError != null) {
                                Text(
                                    text = otpError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RhymeColors.DangerRed
                                )
                            }

                            RhymePrimaryPillButton(
                                text = "Verify Code & Sign In",
                                enabled = enteredOtp.length == 6,
                                backgroundColor = RhymeColors.RhymeBlue,
                                onClick = {
                                    if (AuthVerificationService.verifyCode(emailInput, enteredOtp)) {
                                        val cleanEmail = emailInput.trim()
                                        val (derivedName, derivedHandle) = AuthVerificationService.nameAndHandleFromEmail(cleanEmail)
                                        val chosenName = emailNameInput.trim().ifBlank { derivedName }
                                        onLogin(chosenName, derivedHandle, homeCity.trim(), cleanEmail, "EMAIL")
                                    } else {
                                        otpError = "Invalid or expired 6-digit code. Please try again."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                TextButton(
                                    enabled = resendSecondsLeft == 0 && !isSendingCode,
                                    onClick = { dispatchOtpNow() }
                                ) {
                                    Text(
                                        text = if (resendSecondsLeft > 0) "Resend code in ${resendSecondsLeft}s" else "Resend 6-digit code",
                                        color = if (resendSecondsLeft > 0) RhymeColors.InkTertiary else RhymeColors.RhymeBlue
                                    )
                                }
                            }
                        }
                    }
                } else {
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

                    RhymePrimaryPillButton(
                        text = "Continue to Relax",
                        enabled = displayName.isNotBlank(),
                        backgroundColor = RhymeColors.RhymeBlue,
                        onClick = {
                            val normalizedHandle = handle.trim().let { raw ->
                                if (raw.isBlank()) {
                                    val slug = displayName.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
                                    if (slug.isBlank()) "@traveller" else "@$slug"
                                } else if (raw.startsWith("@")) raw else "@$raw"
                            }
                            onLogin(displayName.trim(), normalizedHandle, homeCity.trim(), "", "LOCAL")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Theme Swatch Strip right on setup
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Choose Your Theme & App Icon",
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
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Restore Existing JSON Backup Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(RhymeColors.SurfaceElevated)
                    .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_backup_cloud),
                        contentDescription = null,
                        tint = RhymeColors.RhymeBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Already have a Relax backup?",
                        style = MaterialTheme.typography.titleSmall,
                        color = RhymeColors.InkPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { openJsonLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import .json")
                    }
                    OutlinedButton(
                        onClick = { showPasteJsonDialog = true },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste JSON")
                    }
                }
            }
        }
    }

    if (showPasteJsonDialog) {
        AlertDialog(
            onDismissRequest = { showPasteJsonDialog = false },
            containerColor = RhymeColors.SurfaceWhite,
            title = { Text("Restore Profile from JSON", color = RhymeColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paste the contents of your exported relax_backup.json file below:",
                        style = MaterialTheme.typography.bodySmall,
                        color = RhymeColors.InkSecondary
                    )
                    OutlinedTextField(
                        value = pastedJson,
                        onValueChange = { pastedJson = it },
                        placeholder = { Text("{\"spots\": [...], \"trips\": [...]}") },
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
                        Text("Paste from Clipboard", color = RhymeColors.RhymeBlue)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportBackupRawJson(pastedJson)
                        showPasteJsonDialog = false
                    },
                    enabled = pastedJson.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = RhymeColors.RhymeBlue)
                ) {
                    Text("Restore Backup", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteJsonDialog = false }) {
                    Text("Cancel", color = RhymeColors.InkSecondary)
                }
            }
        )
    }
}
