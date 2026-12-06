package travel.rhyme.app.ui.components

import android.net.Uri
import androidx.annotation.RawRes
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.delay
import travel.rhyme.app.R
import travel.rhyme.app.model.Collaborator
import travel.rhyme.app.model.SpotCategory
import travel.rhyme.app.ui.theme.RhymeColors
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun SpotImageThumbnail(
    imageUrl: String,
    category: SpotCategory = SpotCategory.ATTRACTIONS,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    SubcomposeAsyncImage(
        model = imageUrl.ifBlank { null },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape),
        loading = {
            FallbackCategoryArt(category = category)
        },
        error = {
            FallbackCategoryArt(category = category)
        }
    )
}

@Composable
private fun FallbackCategoryArt(category: SpotCategory) {
    val accent = category.accentColor()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.25f),
                        accent.copy(alpha = 0.08f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(category.iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
fun CategoryBadgePill(
    category: SpotCategory,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(category.badgeBgColor())
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            painter = painterResource(category.iconRes),
            contentDescription = null,
            tint = category.accentColor(),
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelSmall,
            color = category.accentColor(),
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun CollaboratorAvatarRow(
    collaborators: List<Collaborator>,
    onAddClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-8).dp)
    ) {
        collaborators.take(4).forEach { collab ->
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(collab.avatarColorHex))
                    .border(2.dp, RhymeColors.SurfaceWhite, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = collab.initials,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (onAddClick != null) {
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.RhymeBlueSoft)
                    .border(1.2.dp, RhymeColors.RhymeBlue, CircleShape)
                    .bouncyClickable(haptic = true, onClick = onAddClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add_people),
                    contentDescription = "Invite Friends",
                    tint = RhymeColors.RhymeBlue,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun RhymePrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backgroundColor: Color = RhymeColors.DarkPill,
    leadingIcon: (@Composable () -> Unit)? = null,
    badgeCount: Int? = null
) {
    val contentCol = if (backgroundColor == RhymeColors.RhymeBlueSoft) {
        RhymeColors.RhymeBlueDark
    } else if (backgroundColor == RhymeColors.DarkPill) {
        RhymeColors.DarkPillContent
    } else {
        Color.White
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = backgroundColor,
            contentColor = contentCol,
            disabledContainerColor = RhymeColors.SurfaceMuted,
            disabledContentColor = RhymeColors.InkTertiary
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            leadingIcon?.invoke()
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badgeCount != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(contentCol.copy(alpha = 0.2f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentCol,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun RhymeScannerView(
    title: String,
    subtitle: String = "Extracting real places & coordinates...",
    isDoneExternal: Boolean? = null,
    brandLogoRes: Int? = null,
    onFinished: () -> Unit = {}
) {
    var progress by remember { mutableFloatStateOf(0.08f) }
    var notifyDone by remember { mutableStateOf(false) }

    LaunchedEffect(isDoneExternal) {
        if (isDoneExternal == null) {
            val steps = 24
            for (i in 1..steps) {
                delay(55)
                progress = (i.toFloat() / steps.toFloat()).coerceAtMost(1f)
            }
            delay(350)
            onFinished()
        } else if (!isDoneExternal) {
            while (progress < 0.9f) {
                delay(120)
                progress = (progress + 0.04f).coerceAtMost(0.9f)
            }
        } else {
            progress = 1f
            delay(320)
            onFinished()
        }
    }

    val infinite = rememberInfiniteTransition(label = "scannerFloat")
    val floatOffset by infinite.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "floatY"
    )

    val isDone = progress >= 0.99f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!isDone) {
                Image(
                    painter = painterResource(R.drawable.flow3d_earth),
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = 8.dp, y = floatOffset.dp)
                        .size(70.dp)
                )
                Image(
                    painter = painterResource(R.drawable.flow3d_statue),
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = (-8).dp, y = (-floatOffset).dp)
                        .size(72.dp)
                )
            }

            Box(
                modifier = Modifier.size(132.dp),
                contentAlignment = Alignment.Center
            ) {
                val bracketColor = if (isDone) RhymeColors.SuccessGreen.copy(alpha = 0.4f) else RhymeColors.BorderSubtle
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 4.dp.toPx()
                    val r = 20.dp.toPx()
                    drawArc(bracketColor, 180f, 90f, false, Offset(0f, 0f), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(bracketColor, 270f, 90f, false, Offset(size.width - r * 2, 0f), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(bracketColor, 90f, 90f, false, Offset(0f, size.height - r * 2), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(bracketColor, 0f, 90f, false, Offset(size.width - r * 2, size.height - r * 2), Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                }

                if (isDone) {
                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(RhymeColors.SuccessGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Complete",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                } else if (brandLogoRes != null) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .offset(y = (floatOffset * 0.45f).dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(RhymeColors.SurfaceElevated)
                            .border(1.2.dp, RhymeColors.BorderSubtle, RoundedCornerShape(22.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(brandLogoRes),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                } else {
                    Image(
                        painter = painterResource(R.drawable.flow3d_map),
                        contentDescription = null,
                        modifier = Modifier
                            .size(82.dp)
                            .offset(y = (floatOffset * 0.5f).dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = if (isDone) "Places matched on map!" else title,
            style = MaterialTheme.typography.headlineMedium,
            color = RhymeColors.InkPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isDone) "Verified coordinates & details" else subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = RhymeColors.InkSecondary
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(0.84f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Geocoding",
                style = MaterialTheme.typography.labelMedium,
                color = RhymeColors.InkSecondary
            )
            Text(
                text = "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = if (isDone) RhymeColors.SuccessGreen else RhymeColors.RhymeBlue,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .height(12.dp)
                .clip(CircleShape)
                .background(RhymeColors.SurfaceMuted)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .clip(CircleShape)
                    .background(if (isDone) RhymeColors.SuccessGreen else RhymeColors.RhymeBlue)
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(RhymeColors.SurfaceMuted.copy(alpha = 0.7f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsNone,
                        contentDescription = null,
                        tint = RhymeColors.InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Get notified when done",
                        style = MaterialTheme.typography.titleSmall,
                        color = RhymeColors.InkPrimary
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Relax saves your places automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = RhymeColors.InkSecondary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (notifyDone) RhymeColors.SuccessGreen else RhymeColors.DarkPill)
                    .bouncyClickable { notifyDone = !notifyDone }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (notifyDone) "Active" else "Confirm",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (notifyDone) Color.White else RhymeColors.DarkPillContent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private data class ConfettiPiece(
    val xFrac: Float,
    val speed: Float,
    val sizeDp: Float,
    val color: Color,
    val angleOffset: Float
)

@Composable
fun ConfettiBurstOverlay(
    visible: Boolean,
    onDone: () -> Unit
) {
    if (!visible) return

    val pieces = remember {
        val palette = listOf(
            Color(0xFF00A3FF),
            Color(0xFFFF4569),
            Color(0xFFFF9D00),
            Color(0xFF34C759),
            Color(0xFFF45DFF),
            Color(0xFFFFD60A)
        )
        List(52) {
            ConfettiPiece(
                xFrac = Random.nextFloat(),
                speed = 0.55f + Random.nextFloat() * 0.75f,
                sizeDp = 6f + Random.nextFloat() * 8f,
                color = palette[it % palette.size],
                angleOffset = Random.nextFloat() * 360f
            )
        }
    }

    val anim = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        anim.snapTo(0f)
        anim.animateTo(1f, animationSpec = tween(1900, easing = LinearOutSlowInEasing))
        onDone()
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val t = anim.value
        val alpha = (1f - (t - 0.65f).coerceAtLeast(0f) / 0.35f).coerceIn(0f, 1f)
        pieces.forEachIndexed { idx, p ->
            val drift = sin((t * 6f) + idx) * 28f
            val x = p.xFrac * size.width + drift
            val y = (t * p.speed * size.height * 0.95f) - 20f
            rotate(degrees = p.angleOffset + t * 280f, pivot = Offset(x, y)) {
                drawRoundRect(
                    color = p.color.copy(alpha = alpha),
                    topLeft = Offset(x, y),
                    size = Size(p.sizeDp.dp.toPx(), (p.sizeDp * 0.55f).dp.toPx()),
                    cornerRadius = CornerRadius(3f, 3f)
                )
            }
        }
    }
}

@Composable
fun RhymeToastPill(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(message) {
        if (message != null) {
            delay(2400)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .shadow(14.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(RhymeColors.SurfaceWhite)
                .border(1.dp, RhymeColors.BorderSubtle, RoundedCornerShape(28.dp))
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.SuccessGreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                color = RhymeColors.InkPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun RawVideoGuidePlayer(
    @RawRes rawResId: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val exoPlayer = remember(rawResId) {
        ExoPlayer.Builder(context).build().apply {
            val uri = Uri.parse("android.resource://${context.packageName}/$rawResId")
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> exoPlayer.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                player = exoPlayer
            }
        },
        update = { view ->
            if (view.player != exoPlayer) view.player = exoPlayer
        },
        modifier = modifier
    )
}
