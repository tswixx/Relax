package travel.rhyme.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import travel.rhyme.app.R
import travel.rhyme.app.ui.theme.RethinkSansFamily
import travel.rhyme.app.ui.theme.RhymeColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/**
 * Physics-based bouncy press-and-release interaction modifier matching sleek iOS spring feel.
 */
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
    haptic: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bouncyScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (haptic) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
        )
}

/**
 * Signature "relax" wordmark preserving the exact RethinkSans ExtraBold geometry & route-pin dot.
 */
@Composable
fun RelaxWordmark(
    color: Color = RhymeColors.InkPrimary,
    accentColor: Color = RhymeColors.RhymeBlue,
    fontSize: TextUnit = 26.sp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "relax",
            fontFamily = RethinkSansFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = (-1.1).sp,
            color = color
        )
        Spacer(modifier = Modifier.width(2.dp))
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size((fontSize.value * 0.27f).dp)
                .clip(CircleShape)
                .background(accentColor)
        )
    }
}

/**
 * Clean vector-first ISO Country badge (replaces flag emojis everywhere).
 */
@Composable
fun CountryIsoBadge(
    countryCode: String,
    modifier: Modifier = Modifier
) {
    val code = countryCode.uppercase(Locale.US).take(2).ifBlank { "GL" }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(RhymeColors.RhymeBlueSoft)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_globe_outline),
            contentDescription = null,
            tint = RhymeColors.RhymeBlue,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = code,
            style = MaterialTheme.typography.labelSmall,
            color = RhymeColors.RhymeBlueDark,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Silky 3D cylindrical scrolling wheel picker with snap fling + haptic tick on each item.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T> RelaxWheelPicker(
    items: List<T>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    itemLabel: (T) -> String,
    visibleCount: Int = 5,
    itemHeight: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val safeInitial = selectedIndex.coerceIn(0, items.lastIndex)
    val halfPad = visibleCount / 2
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptic = LocalHapticFeedback.current
    val itemHeightPx = with(LocalDensity.current) { itemHeight.toPx() }
    val coroutineScope = rememberCoroutineScope()

    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelectedIndexChange by rememberUpdatedState(onSelectedIndexChange)

    val centeredIndex by remember(items.size) {
        derivedStateOf {
            val offsetItems = (listState.firstVisibleItemScrollOffset / itemHeightPx.coerceAtLeast(1f))
            (listState.firstVisibleItemIndex + if (offsetItems > 0.5f) 1 else 0)
                .coerceIn(0, items.lastIndex)
        }
    }

    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var userDragging by remember { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            userDragging = true
        } else if (!listState.isScrollInProgress) {
            userDragging = false
        }
    }

    LaunchedEffect(centeredIndex) {
        if (userDragging && !isProgrammaticScroll && centeredIndex != currentSelectedIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentOnSelectedIndexChange(centeredIndex)
        }
    }

    LaunchedEffect(selectedIndex, items.size) {
        val clamped = selectedIndex.coerceIn(0, items.lastIndex)
        if (!listState.isScrollInProgress && centeredIndex != clamped) {
            isProgrammaticScroll = true
            try {
                listState.scrollToItem(clamped)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    Box(
        modifier = modifier.height(itemHeight * visibleCount),
        contentAlignment = Alignment.Center
    ) {
        // Center frosted selection bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .clip(RoundedCornerShape(14.dp))
                .background(RhymeColors.RhymeBlueSoft.copy(alpha = 0.72f))
                .border(1.dp, RhymeColors.RhymeBlue.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
        )

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight * halfPad),
            modifier = Modifier.fillMaxSize()
        ) {
            items(items.size) { index ->
                val distFromCenter by remember {
                    derivedStateOf {
                        val firstIdx = listState.firstVisibleItemIndex
                        val frac = listState.firstVisibleItemScrollOffset / itemHeightPx.coerceAtLeast(1f)
                        (index - (firstIdx + frac))
                    }
                }

                val absDist = abs(distFromCenter).coerceAtMost(2.5f)
                val alphaFactor = (1f - absDist * 0.34f).coerceIn(0.22f, 1f)
                val scaleFactor = (1f - absDist * 0.1f).coerceIn(0.8f, 1.05f)
                val rotX = (-distFromCenter * 22f).coerceIn(-55f, 55f)
                val isCenter = index == centeredIndex

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            alpha = alphaFactor
                            scaleX = scaleFactor
                            scaleY = scaleFactor
                            rotationX = rotX
                            cameraDistance = 12f * density
                        }
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSelectedIndexChange(index)
                            coroutineScope.launch {
                                isProgrammaticScroll = true
                                try {
                                    listState.animateScrollToItem(index)
                                } finally {
                                    isProgrammaticScroll = false
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = itemLabel(items[index]),
                        style = if (isCenter) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCenter) RhymeColors.InkPrimary else RhymeColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Scrolling 3-Wheel Date Picker for Departure Date & Going-Home Date.
 */
@Composable
fun RelaxDateWheelSelector(
    startDate: LocalDate,
    endDate: LocalDate,
    onDatesChanged: (LocalDate, LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingReturnDate by remember { mutableStateOf(false) }
    val activeDate = if (editingReturnDate) endDate else startDate

    val years = remember(startDate.year, endDate.year) {
        val nowYear = LocalDate.now().year
        val minYear = minOf(nowYear - 2, startDate.year, endDate.year)
        val maxYear = maxOf(nowYear + 5, startDate.year, endDate.year)
        (minYear..maxYear).toList()
    }
    val months = remember { (1..12).toList() }
    val daysInActiveMonth = remember(activeDate.year, activeDate.monthValue) {
        val ym = YearMonth.of(activeDate.year, activeDate.monthValue)
        (1..ym.lengthOfMonth()).toList()
    }

    fun updateActive(newYear: Int = activeDate.year, newMonth: Int = activeDate.monthValue, newDay: Int = activeDate.dayOfMonth) {
        val maxDay = YearMonth.of(newYear, newMonth).lengthOfMonth()
        val updated = LocalDate.of(newYear, newMonth, newDay.coerceIn(1, maxDay))
        if (editingReturnDate) {
            val safeEnd = if (updated.isBefore(startDate)) startDate else updated
            onDatesChanged(startDate, safeEnd)
        } else {
            val span = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(1)
            val shiftedEnd = if (endDate.isBefore(updated)) updated.plusDays(span) else endDate
            onDatesChanged(updated, shiftedEnd)
        }
    }

    val totalDays = (ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1).coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Departure vs Going-Home Date Toggle Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RhymeColors.SurfaceMuted)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                false to ("Depart · ${startDate.month.getDisplayName(TextStyle.SHORT, Locale.US)} ${startDate.dayOfMonth}"),
                true to ("Go Home · ${endDate.month.getDisplayName(TextStyle.SHORT, Locale.US)} ${endDate.dayOfMonth}")
            ).forEach { (isReturn, label) ->
                val selected = editingReturnDate == isReturn
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) RhymeColors.SurfaceWhite else Color.Transparent)
                        .bouncyClickable { editingReturnDate = isReturn }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) RhymeColors.RhymeBlue else RhymeColors.InkSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // 3D Scrolling Month | Day | Year Wheels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RelaxWheelPicker(
                items = months,
                selectedIndex = (activeDate.monthValue - 1).coerceIn(0, 11),
                onSelectedIndexChange = { idx -> updateActive(newMonth = months[idx]) },
                itemLabel = { m -> java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.US) },
                modifier = Modifier.weight(1.2f)
            )
            RelaxWheelPicker(
                items = daysInActiveMonth,
                selectedIndex = (activeDate.dayOfMonth - 1).coerceIn(0, daysInActiveMonth.lastIndex),
                onSelectedIndexChange = { idx -> updateActive(newDay = daysInActiveMonth[idx]) },
                itemLabel = { d -> "$d" },
                modifier = Modifier.weight(0.9f)
            )
            RelaxWheelPicker(
                items = years,
                selectedIndex = years.indexOf(activeDate.year).coerceAtLeast(0),
                onSelectedIndexChange = { idx -> updateActive(newYear = years[idx]) },
                itemLabel = { y -> "$y" },
                modifier = Modifier.weight(1.1f)
            )
        }

        // Quick Span Presets + Trip Summary Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(3, 5, 7, 10).forEach { span ->
                    val active = totalDays == span
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceMuted)
                            .bouncyClickable {
                                onDatesChanged(startDate, startDate.plusDays((span - 1).toLong()))
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${span}d",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) RhymeColors.RhymeBlueDark else RhymeColors.InkSecondary
                        )
                    }
                }
            }

            Text(
                text = "$totalDays Days Total",
                style = MaterialTheme.typography.labelLarge,
                color = RhymeColors.RhymeBlue
            )
        }
    }
}

data class SheetOptionItem<T>(
    val value: T,
    val title: String,
    val subtitle: String = "",
    @param:DrawableRes val iconRes: Int? = null
)

/**
 * Sleek scrolling bottom-sheet selector replacing clunky dropdowns and dialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> RelaxSelectionSheet(
    title: String,
    options: List<SheetOptionItem<T>>,
    selectedValue: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RhymeColors.SurfaceWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = RhymeColors.InkPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(options) { item ->
                    val isSelected = item.value == selectedValue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (isSelected) RhymeColors.RhymeBlueSoft else RhymeColors.SurfaceElevated)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) RhymeColors.RhymeBlue else RhymeColors.BorderSubtle,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .bouncyClickable(haptic = true) {
                                onSelect(item.value)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (item.iconRes != null) {
                            Icon(
                                painter = painterResource(item.iconRes),
                                contentDescription = null,
                                tint = RhymeColors.RhymeBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = RhymeColors.InkPrimary
                            )
                            if (item.subtitle.isNotBlank()) {
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RhymeColors.InkSecondary
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check_circle),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
