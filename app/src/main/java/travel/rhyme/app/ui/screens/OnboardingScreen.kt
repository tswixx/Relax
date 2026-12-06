package travel.rhyme.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.ui.components.*
import travel.rhyme.app.ui.theme.CaveatFamily
import travel.rhyme.app.ui.theme.RhymeColors
import travel.rhyme.app.ui.theme.SignatureFamily

@Composable
fun OnboardingScreen(
    onFinishOnboarding: (List<String>) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val selectedVibes = remember { mutableStateListOf("Popular", "Foodie", "Hidden Gems") }

    BackHandler(enabled = step > 0) {
        step--
    }

    val infinite = rememberInfiniteTransition(label = "onbFloat")
    val bob by infinite.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob"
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
                .alpha(if (RhymeColors.isDark) 0.08f else 0.28f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 0) {
                    IconButton(
                        onClick = { step-- },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(RhymeColors.SurfaceWhite)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
                    }
                } else {
                    Spacer(modifier = Modifier.size(38.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { idx ->
                        val width by animateDpAsState(
                            targetValue = if (idx == step) 28.dp else 12.dp,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "dotW"
                        )
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(if (idx <= step) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle)
                        )
                    }
                }

                TextButton(onClick = { onFinishOnboarding(selectedVibes.toList()) }) {
                    Text("Skip", color = RhymeColors.InkSecondary, style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInHorizontally(spring(dampingRatio = 0.8f)) { it / 3 }) togetherWith
                        (fadeOut(tween(180)) + slideOutHorizontally { -it / 4 })
                },
                modifier = Modifier.weight(1f),
                label = "onboardingStep"
            ) { currentStep ->
                when (currentStep) {
                    0 -> OnboardingHeroStep(bobOffset = bob)
                    1 -> OnboardingWorkflowShowcaseStep()
                    2 -> OnboardingVibeQuizStep(
                        selectedVibes = selectedVibes,
                        onToggle = { vibe ->
                            if (vibe in selectedVibes) selectedVibes.remove(vibe) else selectedVibes.add(vibe)
                        }
                    )
                    else -> OnboardingPassportKeepsakeStep()
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            RhymePrimaryPillButton(
                text = when (step) {
                    0 -> "Get Started"
                    1 -> "Continue"
                    2 -> "Save Preferences"
                    else -> "Enter Relax"
                },
                backgroundColor = if (step == 3) RhymeColors.RhymeBlue else RhymeColors.DarkPill,
                onClick = {
                    if (step < 3) step++ else onFinishOnboarding(selectedVibes.toList())
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun OnboardingHeroStep(bobOffset: Float) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.flow3d_earth),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 18.dp, top = 8.dp)
                    .offset(y = bobOffset.dp)
                    .size(72.dp)
            )
            Image(
                painter = painterResource(R.drawable.flow3d_camera),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 18.dp, top = 14.dp)
                    .offset(y = (-bobOffset).dp)
                    .size(68.dp)
            )
            Image(
                painter = painterResource(R.drawable.flow3d_beach),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 26.dp, bottom = 10.dp)
                    .offset(y = (-bobOffset * 0.7f).dp)
                    .size(66.dp)
            )
            Image(
                painter = painterResource(R.drawable.flow3d_statue),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 6.dp)
                    .offset(y = (bobOffset * 0.8f).dp)
                    .size(68.dp)
            )

            Image(
                painter = painterResource(RhymeColors.activePreset.appIconRes),
                contentDescription = "Relax",
                modifier = Modifier
                    .size(114.dp)
                    .shadow(20.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        RelaxWordmark(fontSize = 32.sp)

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "You save the spots.\nWe'll handle the rest.",
            style = MaterialTheme.typography.displayMedium,
            color = RhymeColors.InkPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Import real locations from TikTok, Instagram, Google Maps, screenshots & notes — mapped worldwide and organized into walkable itineraries.",
            style = MaterialTheme.typography.bodyLarge,
            color = RhymeColors.InkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(RhymeColors.SurfaceWhite)
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_been_wreath),
                contentDescription = null,
                tint = RhymeColors.RhymeBlue,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Built for Real Travellers · Every City Worldwide",
                style = MaterialTheme.typography.labelLarge,
                color = RhymeColors.InkPrimary
            )
        }
    }
}

@Composable
private fun OnboardingWorkflowShowcaseStep() {
    val steps = listOf(
        Triple(R.drawable.ic_import_url, "1. Share Any Video, Link or Screenshot", "Relax reads real video captions, Maps URLs, and screenshot OCR to verify exact venues."),
        Triple(R.drawable.ic_passport_globe, "2. Pin Every City & Town on Earth", "Explore crisp Retina HD street maps and spin your 3D Travel Globe across 242 countries."),
        Triple(R.drawable.ic_optimize_trip, "3. Smart AI Routes & Live Countdowns", "2-opt route ordering eliminates backtracking, with Home Screen departure & going-home widgets.")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "From scroll to suitcase\nin minutes.",
            style = MaterialTheme.typography.displayMedium,
            color = RhymeColors.InkPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            steps.forEach { (iconRes, title, body) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x12000000))
                        .clip(RoundedCornerShape(22.dp))
                        .background(RhymeColors.SurfaceWhite)
                        .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(RhymeColors.RhymeBlueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = if (iconRes == R.drawable.ic_passport_globe) Color.Unspecified else RhymeColors.RhymeBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, color = RhymeColors.InkPrimary)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(body, style = MaterialTheme.typography.bodySmall, color = RhymeColors.InkSecondary)
                    }
                }
            }
        }
    }
}

private data class VibeOption(
    val key: String,
    val title: String,
    @param:DrawableRes val iconRes: Int
)

@Composable
private fun OnboardingVibeQuizStep(
    selectedVibes: List<String>,
    onToggle: (String) -> Unit
) {
    val options = listOf(
        VibeOption("Popular", "Iconic landmarks", R.drawable.ic_flame_orange),
        VibeOption("Foodie", "Local cafés & dining", R.drawable.ic_vibe_food),
        VibeOption("Hidden Gems", "Neighborhood secrets", R.drawable.ic_vibe_gem),
        VibeOption("Museums", "Art & architecture", R.drawable.ic_vibe_museum),
        VibeOption("Nature", "Parks & viewpoints", R.drawable.ic_vibe_nature),
        VibeOption("Shopping", "Markets & boutiques", R.drawable.ic_cat_shopping)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.flow3d_map),
            contentDescription = null,
            modifier = Modifier.size(76.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Trips shaped around\nhow you travel.",
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            color = RhymeColors.InkPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Choose what Relax's AI assistant should prioritize.",
            style = MaterialTheme.typography.bodyLarge,
            color = RhymeColors.InkSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            options.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { opt ->
                        val isSelected = opt.key in selectedVibes
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isSelected) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceWhite)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .bouncyClickable(haptic = true) { onToggle(opt.key) }
                                .padding(horizontal = 14.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val vibeTint = when (opt.iconRes) {
                                R.drawable.ic_vibe_gem, R.drawable.ic_vibe_museum -> RhymeColors.RhymeBlue
                                else -> Color.Unspecified
                            }
                            Icon(
                                painter = painterResource(opt.iconRes),
                                contentDescription = null,
                                tint = vibeTint,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = opt.key,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RhymeColors.InkPrimary
                                )
                                Text(
                                    text = opt.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RhymeColors.InkSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPassportKeepsakeStep() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(20.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(RhymeColors.SurfaceWhite)
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(26.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RELAX TRAVEL PASS",
                    style = MaterialTheme.typography.labelSmall,
                    color = RhymeColors.RhymeBlue,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .rotate(-6f)
                        .border(1.5.dp, RhymeColors.RhymeBlue, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "READY TO ROAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = RhymeColors.RhymeBlue
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Image(
                painter = painterResource(R.drawable.stamp_photo),
                contentDescription = "Passport Stamp Photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(165.dp)
                    .clip(RoundedCornerShape(18.dp))
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "\"We sincerely hope that Relax makes every journey calmer, smarter, and effortlessly yours.\"",
                fontFamily = CaveatFamily,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                color = RhymeColors.InkPrimary
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Signed, Relax Team",
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.InkSecondary
                    )
                    Text(
                        text = "Relax Team",
                        fontFamily = SignatureFamily,
                        fontSize = 24.sp,
                        color = RhymeColors.RhymeBlueDark
                    )
                }
                Image(
                    painter = painterResource(RhymeColors.activePreset.appIconRes),
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Welcome to Relax!",
            style = MaterialTheme.typography.headlineLarge,
            color = RhymeColors.InkPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Create your local profile or restore a JSON backup next.",
            style = MaterialTheme.typography.bodyMedium,
            color = RhymeColors.InkSecondary,
            textAlign = TextAlign.Center
        )
    }
}
