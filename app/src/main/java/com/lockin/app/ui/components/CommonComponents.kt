package com.lockin.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lockin.app.R
import com.lockin.app.service.PdfAndDocumentManager
import com.lockin.app.ui.theme.LockInColors

@Composable
fun PhosphorIcon(
    @DrawableRes resId: Int,
    contentDescription: String? = null,
    tint: Color = LockInColors.Ink,
    size: Dp = 20.dp
) {
    Icon(
        painter = painterResource(resId),
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(size)
    )
}

/**
 * Emil Kowalski Design Engineering easing tokens:
 * - EmilEaseOut: strong ease-out for entering/exiting UI and tactile press feedback (<220ms)
 * - EmilEaseInOut: strong ease-in-out for on-screen morphing and 500ms Pomodoro phase transitions
 */
val EmilEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
val EmilEaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

/**
 * Calm Pomodoro Progress Ring following Warm Sage & Linen rules:
 * - Slim 7dp rounded-cap stroke over Warm Stone track (#EAECE4 / #272F2A)
 * - Smooth 500ms phase color transition (Focus -> Short Break -> Long Break), zero blinking
 * - Tabular-nums center readout to prevent horizontal jitter every second
 */
@Composable
fun OpalFocusOrb(
    isActive: Boolean,
    progress: Float,
    centerLabel: String,
    centerSub: String,
    size: Dp = 200.dp,
    phaseMode: String = "DEEP_WORK",
    onClick: (() -> Unit)? = null
) {
    val targetRingColor = when (phaseMode) {
        "SHORT_BREAK" -> LockInColors.ShortBreak
        "LONG_BREAK" -> LockInColors.LongBreak
        else -> LockInColors.Accent
    }
    val ringColor by animateColorAsState(
        targetValue = targetRingColor,
        animationSpec = tween(durationMillis = 500, easing = EmilEaseInOut),
        label = "pomodoroPhaseRing"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 260, easing = EmilEaseOut),
        label = "pomodoroProgress"
    )
    val trackColor = LockInColors.SurfaceAlt
    val innerSurface = LockInColors.Surface
    val borderColor = LockInColors.Hairline

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 7.dp.toPx()
            val arcMargin = 10.dp.toPx()
            val arcSize = Size(this.size.width - arcMargin * 2, this.size.height - arcMargin * 2)
            val innerRadius = (this.size.minDimension / 2f) - arcMargin - strokePx

            // Quiet paper-linen center disc with crisp 1dp border
            drawCircle(color = innerSurface, radius = innerRadius.coerceAtLeast(10f))
            drawCircle(
                color = borderColor,
                radius = innerRadius.coerceAtLeast(10f),
                style = Stroke(width = 1.dp.toPx())
            )

            // Unfilled timer track
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(arcMargin, arcMargin),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Filled calm arc (0% when idle so there is no distracting sliver at 12 o'clock)
            val sweep = if (isActive) animatedProgress.coerceAtLeast(0.015f) else 0f
            if (sweep > 0.005f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * sweep,
                    useCenter = false,
                    topLeft = Offset(arcMargin, arcMargin),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = if (size >= 200.dp) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displaySmall,
                color = LockInColors.Ink
            )
            if (centerSub.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = centerSub,
                    style = MaterialTheme.typography.labelSmall,
                    color = ringColor
                )
            }
        }
    }
}

/**
 * Calm subject category indicator: 6dp dot + Muted text (#556157 / #9AA69C),
 * avoiding noisy colorful subject badges that increase cognitive load.
 */
@Composable
fun SubjectDotLabel(
    label: String,
    dotColor: Color = LockInColors.Accent,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LockInColors.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OpalMineralBadge(
    @DrawableRes iconRes: Int,
    accent: Color = LockInColors.Accent,
    size: Dp = 42.dp
) {
    val shape = CircleShape
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(LockInColors.AccentBg)
            .border(width = 1.dp, color = LockInColors.Hairline, shape = shape),
        contentAlignment = Alignment.Center
    ) {
        PhosphorIcon(resId = iconRes, tint = accent, size = size * 0.50f)
    }
}

@Composable
fun CircularMetricRing(
    progress: Float,
    color: Color,
    size: Dp = 46.dp,
    strokeWidth: Dp = 4.5.dp,
    centerText: String
) {
    val trackColor = LockInColors.SurfaceAlt
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            if (progress > 0.005f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0.02f, 1f),
                    useCenter = false,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = centerText,
            style = MaterialTheme.typography.labelSmall,
            color = LockInColors.Ink,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * True iOS Large Title screen header (Things 3 / Apple Health aesthetic):
 * clean 30sp Bold title with optional quiet muted subtitle and single sleek trailing slot.
 */
@Composable
fun IosLargeHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = LockInColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = LockInColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/**
 * Quiet section title with optional right-aligned text action (iOS editorial style).
 */
@Composable
fun IosSectionLabel(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = LockInColors.Muted,
            fontWeight = FontWeight.SemiBold
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = LockInColors.Accent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAction() }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * iOS InsetGroupedList container: elevated pure-linen rounded card for clean stacked rows.
 */
@Composable
fun IosInsetGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 2.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.04f),
                spotColor = Color.Black.copy(alpha = 0.06f)
            )
            .clip(shape)
            .background(LockInColors.Surface)
            .border(width = 0.75.dp, color = LockInColors.Hairline, shape = shape),
        content = content
    )
}

@Composable
fun IosGroupDivider(startIndent: Dp = 18.dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = 18.dp)
            .height(0.65.dp)
            .background(LockInColors.Hairline)
    )
}

/**
 * Progressive-disclosure row inside an IosInsetGroup:
 * concise 1-line title + optional subtle subtitle + right-side value + quiet chevron.
 */
@Composable
fun IosDisclosureRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color = LockInColors.Muted,
    leadingDotColor: Color? = null,
    @DrawableRes leadingIconRes: Int? = null,
    leadingIconTint: Color = LockInColors.Accent,
    muted: Boolean = false,
    titleMaxLines: Int = 1,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIconRes != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (muted) LockInColors.SurfaceAlt else LockInColors.AccentBg),
                contentAlignment = Alignment.Center
            ) {
                PhosphorIcon(resId = leadingIconRes, tint = if (muted) LockInColors.Subtle else leadingIconTint, size = 16.dp)
            }
            Spacer(Modifier.width(12.dp))
        } else if (leadingDotColor != null) {
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(leadingDotColor)
                )
            }
            Spacer(Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (muted) LockInColors.Muted else LockInColors.Ink,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (muted) LockInColors.Subtle else LockInColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = if (muted) LockInColors.Subtle else valueColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(6.dp))
        PhosphorIcon(resId = R.drawable.ic_caret_right, tint = LockInColors.Subtle, size = 15.dp)
    }
}

/**
 * Android 35 safe ModalBottomSheet wrapper:
 * guarantees >= 52dp bottom clearance above 3-button or gesture navigation bars
 * so sheet CTAs and bottom rows are never obscured.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalmBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().coerceAtLeast(52.dp)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = LockInColors.SurfacePure,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = navBottom),
            content = content
        )
    }
}

/**
 * Clean flat rounded progress bar without Material 3 stop-dots or artificial 0% stubs.
 */
@Composable
fun CalmProgressBar(
    progress: Float,
    color: Color = LockInColors.Accent,
    trackColor: Color = LockInColors.SurfaceAlt,
    height: Dp = 5.dp,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(trackColor)
    ) {
        if (clamped > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(color)
            )
        }
    }
}

/**
 * Borderless iOS-style secondary text tab row with crisp active underline,
 * preventing stacked double segmented pill boxes inside Focus sub-screens.
 */
@Composable
fun QuietSubTabRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Column(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(idx) }
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) LockInColors.Ink else LockInColors.Subtle,
                    maxLines = 1
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(if (selected) 22.dp else 0.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(LockInColors.Accent)
                )
            }
        }
    }
}

/**
 * Ultra-clean 1-line contextual pill banner (for pending diagnostic or app update)
 * instead of multi-paragraph alert boxes.
 */
@Composable
fun IosSlimBanner(
    title: String,
    badge: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LockInColors.AccentBg)
            .border(0.75.dp, LockInColors.Accent.copy(alpha = 0.22f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(LockInColors.Accent)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = LockInColors.AccentHi,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium,
                color = LockInColors.Accent,
                fontWeight = FontWeight.SemiBold
            )
            PhosphorIcon(R.drawable.ic_caret_right, tint = LockInColors.Accent, size = 14.dp)
        }
    }
}

/**
 * Calm Soft Linen container with whisper-quiet 0.75dp hairline and subtle ambient elevation.
 */
@Composable
fun BentoTile(
    modifier: Modifier = Modifier,
    containerColor: Color = LockInColors.Surface,
    accentGlow: Color? = null,
    cornerRadius: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = if (accentGlow == LockInColors.Urgent) {
        LockInColors.Urgent.copy(alpha = 0.35f)
    } else {
        LockInColors.Hairline
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = tween(durationMillis = 140, easing = EmilEaseOut),
        label = "tilePressScale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 2.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.04f),
                spotColor = Color.Black.copy(alpha = 0.06f)
            )
            .clip(shape)
            .background(containerColor)
            .border(width = 0.75.dp, color = borderColor, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else Modifier
            )
            .padding(18.dp),
        content = content
    )
}

/**
 * Primary CTA button: Deep Calm Sage (#4A6B5D / #7BA190) fill with calm pressed state
 * (#3B574B) and Emil Kowalski tactile press feedback (scale 0.97, 140ms strong ease-out).
 */
@Composable
fun LiquidGlassPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 140, easing = EmilEaseOut),
        label = "primaryBtnScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color(0xFF7B8E83)
            destructive -> LockInColors.Urgent
            pressed -> LockInColors.AccentPressed
            else -> LockInColors.Accent
        },
        animationSpec = tween(durationMillis = 140, easing = EmilEaseOut),
        label = "primaryBtnBg"
    )

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Calm neutral secondary button (Warm Stone #EAECE4 / #272F2A, Ink text):
 * used for Pause, Reset, Steps, and secondary actions without triggering urgency.
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LockInColors.Ink,
    compact: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 140, easing = EmilEaseOut),
        label = "secondaryBtnScale"
    )
    val isDestructiveTint = tint == LockInColors.Urgent
    val fill = if (isDestructiveTint) LockInColors.UrgentBg else LockInColors.SurfaceAlt
    val borderColor = if (isDestructiveTint) LockInColors.Urgent.copy(alpha = 0.35f) else LockInColors.Hairline

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 38.dp else 46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.50f
            }
            .clip(shape)
            .background(fill)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = if (compact) 8.dp else 11.dp
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun SegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val evenFit = options.size <= 4
    val trackShape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(LockInColors.SurfaceAlt)
            .border(width = 1.dp, color = LockInColors.Hairline, shape = trackShape)
            .padding(4.dp)
            .then(if (evenFit) Modifier else Modifier.horizontalScroll(rememberScrollState())),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val tabShape = RoundedCornerShape(10.dp)
            val tabInteraction = remember { MutableInteractionSource() }
            val tabPressed by tabInteraction.collectIsPressedAsState()
            val tabScale by animateFloatAsState(
                targetValue = if (tabPressed) 0.97f else 1f,
                animationSpec = tween(durationMillis = 120, easing = EmilEaseOut),
                label = "segTabScale"
            )
            val tabBg by animateColorAsState(
                targetValue = if (selected) LockInColors.SurfacePure else Color.Transparent,
                animationSpec = tween(durationMillis = 160, easing = EmilEaseOut),
                label = "segTabBg"
            )
            val tabText by animateColorAsState(
                targetValue = if (selected) LockInColors.Ink else LockInColors.Muted,
                animationSpec = tween(durationMillis = 160, easing = EmilEaseOut),
                label = "segTabText"
            )
            Box(
                modifier = Modifier
                    .then(if (evenFit) Modifier.weight(1f) else Modifier)
                    .defaultMinSize(minHeight = 36.dp)
                    .graphicsLayer {
                        scaleX = tabScale
                        scaleY = tabScale
                    }
                    .then(
                        if (selected) {
                            Modifier.shadow(
                                elevation = 2.dp,
                                shape = tabShape,
                                ambientColor = Color.Black.copy(alpha = 0.06f),
                                spotColor = Color.Black.copy(alpha = 0.08f)
                            )
                        } else Modifier
                    )
                    .clip(tabShape)
                    .background(tabBg)
                    .clickable(
                        interactionSource = tabInteraction,
                        indication = null,
                        onClick = { onSelect(idx) }
                    )
                    .padding(horizontal = if (evenFit) 6.dp else 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = tabText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun FloatingNavPill(
    items: List<Pair<String, Int>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val dockShape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .height(64.dp)
            .shadow(
                elevation = 8.dp,
                shape = dockShape,
                ambientColor = Color.Black.copy(alpha = 0.07f),
                spotColor = Color.Black.copy(alpha = 0.10f)
            )
            .clip(dockShape)
            .background(LockInColors.SurfacePure)
            .border(width = 0.75.dp, color = LockInColors.Hairline, shape = dockShape)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { idx, (label, iconRes) ->
            val selected = idx == selectedIndex
            val pillShape = RoundedCornerShape(50)
            val navInteraction = remember { MutableInteractionSource() }
            val navPressed by navInteraction.collectIsPressedAsState()
            val navScale by animateFloatAsState(
                targetValue = if (navPressed) 0.96f else 1f,
                animationSpec = tween(durationMillis = 120, easing = EmilEaseOut),
                label = "navItemScale"
            )
            val pillBg by animateColorAsState(
                targetValue = if (selected) LockInColors.AccentBg else Color.Transparent,
                animationSpec = tween(durationMillis = 160, easing = EmilEaseOut),
                label = "navPillBg"
            )
            val contentTint by animateColorAsState(
                targetValue = if (selected) LockInColors.AccentHi else LockInColors.Muted,
                animationSpec = tween(durationMillis = 160, easing = EmilEaseOut),
                label = "navTint"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = navScale
                        scaleY = navScale
                    }
                    .clip(pillShape)
                    .background(pillBg)
                    .clickable(
                        interactionSource = navInteraction,
                        indication = null,
                        onClick = { onSelect(idx) }
                    )
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                PhosphorIcon(
                    resId = iconRes,
                    contentDescription = label,
                    tint = contentTint,
                    size = 20.dp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentTint,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    fg: Color = LockInColors.AccentHi,
    bg: Color = LockInColors.AccentBg
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

fun openUrlInChrome(context: Context, url: String) {
    if (url.isBlank()) return
    val uri = Uri.parse(url)
    val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        setPackage("com.android.chrome")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chromeIntent) }
        .onFailure { runCatching { context.startActivity(fallbackIntent) } }
}

fun formatMinuteOfDay(minute: Int): String {
    val h = (minute / 60).coerceIn(0, 23)
    val m = (minute % 60).coerceIn(0, 59)
    return String.format("%02d:%02d", h, m)
}

fun dayOfWeekLabel(day: Int): String = when (day) {
    1 -> "Sen"
    2 -> "Sel"
    3 -> "Rab"
    4 -> "Kam"
    5 -> "Jum"
    6 -> "Sab"
    7 -> "Min"
    else -> "-"
}

@Composable
fun PdfViewerDialog(
    title: String,
    pdfPath: String,
    pdfManager: PdfAndDocumentManager,
    onDismiss: () -> Unit
) {
    var pages by remember(pdfPath) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var errorMsg by remember(pdfPath) { mutableStateOf<String?>(null) }
    var loading by remember(pdfPath) { mutableStateOf(true) }

    LaunchedEffect(pdfPath) {
        loading = true
        pdfManager.renderPdfThumbnails(pdfPath)
            .onSuccess { pages = it; errorMsg = null }
            .onFailure { errorMsg = it.message ?: "Gagal membuka PDF" }
        loading = false
    }

    DisposableEffect(pages) {
        onDispose {
            pages.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = LockInColors.Bg) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LockInColors.Surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = LockInColors.Ink,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { pdfManager.openFileExternally(pdfPath) }) {
                        PhosphorIcon(R.drawable.ic_external, contentDescription = "Buka eksternal", tint = LockInColors.Accent)
                    }
                    IconButton(onClick = onDismiss) {
                        PhosphorIcon(R.drawable.ic_close, contentDescription = "Tutup", tint = LockInColors.Ink, size = 18.dp)
                    }
                }
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = LockInColors.Accent)
                    }
                    errorMsg != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(errorMsg.orEmpty(), color = LockInColors.Urgent)
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(pages) { idx, bmp ->
                            Column {
                                Text("Halaman ${idx + 1}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                                Spacer(Modifier.height(4.dp))
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Halaman ${idx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
