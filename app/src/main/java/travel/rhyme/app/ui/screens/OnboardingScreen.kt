package travel.rhyme.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import travel.rhyme.app.R
import travel.rhyme.app.ui.components.RawVideoGuidePlayer
import travel.rhyme.app.ui.components.RhymePrimaryPillButton
import travel.rhyme.app.ui.theme.CaveatFamily
import travel.rhyme.app.ui.theme.RhymeColors
import travel.rhyme.app.ui.theme.SignatureFamily

@Composable
fun OnboardingScreen(
    onFinishOnboarding: (List<String>) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val selectedVibes = remember { mutableStateListOf("Popular", "Foodie", "Hidden Gems") }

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
        // Subtle map texture from OnboardingKit loader_map.png
        Image(
            painter = painterResource(R.drawable.loader_map),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.28f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Back + Progress pills + Skip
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
                            .background(Color.White)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RhymeColors.InkPrimary)
                    }
                } else {
                    Spacer(modifier = Modifier.size(38.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { idx ->
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(if (idx == step) 28.dp else 12.dp)
                                .clip(CircleShape)
                                .background(if (idx <= step) RhymeColors.RhymeBlue else Color(0xFFDADCE0))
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
                modifier = Modifier.weight(1f),
                label = "onboardingStep"
            ) { currentStep ->
                when (currentStep) {
                    0 -> OnboardingHeroStep(bobOffset = bob)
                    1 -> OnboardingImportDemoStep()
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
                    else -> "Let's go"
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
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Floating 3D OnboardingKit icons around Rhyme App Icon
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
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

            // Center Rhyme Icon card
            Image(
                painter = painterResource(R.drawable.rhyme_icon),
                contentDescription = "Rhyme",
                modifier = Modifier
                    .size(116.dp)
                    .shadow(20.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Icon(
            painter = painterResource(R.drawable.ic_rhyme_wordmark),
            contentDescription = "rhyme",
            tint = RhymeColors.InkPrimary,
            modifier = Modifier.height(32.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "All your spots,\nAll in one place.",
            style = MaterialTheme.typography.displayMedium,
            color = RhymeColors.InkPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Save places from TikTok, Instagram, Google Maps, screenshots & notes — then turn them into walkable day-by-day trips.",
            style = MaterialTheme.typography.bodyLarge,
            color = RhymeColors.InkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 1M+ Users Laurel Wreath Badge
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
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
                text = "1M+ Rhyme Travellers",
                style = MaterialTheme.typography.labelLarge,
                color = RhymeColors.InkPrimary
            )
        }
    }
}

@Composable
private fun OnboardingImportDemoStep() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .height(300.dp)
                .shadow(18.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .border(3.dp, Color.White, RoundedCornerShape(28.dp))
        ) {
            RawVideoGuidePlayer(
                rawResId = R.raw.slider_4,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Save the spots.\nWe'll plan the trip.",
            style = MaterialTheme.typography.displayMedium,
            color = RhymeColors.InkPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Share any link, paste a note, or scan screenshots. Rhyme pins every spot on your map automatically.",
            style = MaterialTheme.typography.bodyLarge,
            color = RhymeColors.InkSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun OnboardingVibeQuizStep(
    selectedVibes: List<String>,
    onToggle: (String) -> Unit
) {
    val options = listOf(
        "Popular" to "🔥 Iconic landmarks",
        "Foodie" to "🍝 Local cafés & dining",
        "Hidden Gems" to "💎 Secret local spots",
        "Museums" to "🏛️ Art & architecture",
        "Nature" to "🌿 Parks & viewpoints",
        "Shopping" to "🛍️ Markets & boutiques"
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
            modifier = Modifier.size(80.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "That's the magic,\nTrips that feel like you.",
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            color = RhymeColors.InkPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "What do you love discovering when you travel?",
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
                    rowItems.forEach { (key, label) ->
                        val isSelected = key in selectedVibes
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isSelected) RhymeColors.RhymeBlueSoft else Color.White)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable { onToggle(key) }
                                .padding(horizontal = 14.dp, vertical = 16.dp)
                        ) {
                            Column {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RhymeColors.InkPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isSelected) "Added to AI memory" else "Tap to add",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) RhymeColors.RhymeBlueDark else RhymeColors.InkTertiary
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
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Passport Keepsake Card using stamp_photo.jpg & Signature.ttf from OnboardingKit
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(20.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White)
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(26.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RHYME TRAVEL PASS",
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
                        text = "APPROVED · 2026",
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
                text = "\"We sincerely hope that Rhyme makes your trip planning easier and more enjoyable.\"",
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
                        text = "Signed, Rhyme Team",
                        style = MaterialTheme.typography.labelMedium,
                        color = RhymeColors.InkSecondary
                    )
                    Text(
                        text = "Rhyme Team",
                        fontFamily = SignatureFamily,
                        fontSize = 24.sp,
                        color = RhymeColors.RhymeBlueDark
                    )
                }
                Image(
                    painter = painterResource(R.drawable.logo_sticker),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Welcome to Rhyme!",
            style = MaterialTheme.typography.headlineLarge,
            color = RhymeColors.InkPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Your map, saved lists, reels & AI itinerary builder are ready.",
            style = MaterialTheme.typography.bodyMedium,
            color = RhymeColors.InkSecondary,
            textAlign = TextAlign.Center
        )
    }
}
