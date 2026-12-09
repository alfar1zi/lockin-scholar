package com.lockin.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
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

@Composable
fun warmSageSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = LockInColors.SurfacePure,
    checkedTrackColor = LockInColors.Accent,
    uncheckedThumbColor = LockInColors.SurfacePure,
    uncheckedTrackColor = LockInColors.SurfaceAlt,
    uncheckedBorderColor = LockInColors.Border
)

@Composable
fun warmSageSliderColors() = SliderDefaults.colors(
    thumbColor = LockInColors.Accent,
    activeTrackColor = LockInColors.Accent,
    inactiveTrackColor = LockInColors.SurfaceAlt,
    activeTickColor = LockInColors.SurfacePure,
    inactiveTickColor = LockInColors.Subtle.copy(alpha = 0.5f)
)

@Composable
fun warmSageTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LockInColors.Accent,
    unfocusedBorderColor = LockInColors.Hairline,
    focusedContainerColor = LockInColors.SurfacePure,
    unfocusedContainerColor = LockInColors.SurfacePure,
    cursorColor = LockInColors.Accent,
    focusedLabelColor = LockInColors.Accent,
    unfocusedLabelColor = LockInColors.Muted,
    focusedTextColor = LockInColors.Ink,
    unfocusedTextColor = LockInColors.Ink
)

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
        targetValue = if (isActive) progress.coerceIn(0.015f, 1f) else 0f,
        animationSpec = tween(durationMillis = 360, easing = EmilEaseOut),
        label = "pomodoroProgress"
    )
    val trackColor = LockInColors.SurfaceAlt
    val haptic = LocalHapticFeedback.current
    val orbInteraction = remember { MutableInteractionSource() }
    val orbPressed by orbInteraction.collectIsPressedAsState()
    val orbScale by animateFloatAsState(
        targetValue = if (orbPressed && onClick != null) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "orbPressScale"
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = orbScale
                scaleY = orbScale
            }
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = orbInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 7.5.dp.toPx()
            val arcMargin = 11.dp.toPx()
            val arcSize = Size(this.size.width - arcMargin * 2, this.size.height - arcMargin * 2)
            val innerRadius = (this.size.minDimension / 2f) - arcMargin - strokePx
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Recessed soft outer ring halo for tactile groove depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x161F2620), Color.Transparent),
                    center = Offset(center.x, center.y + 4.dp.toPx()),
                    radius = innerRadius + strokePx * 1.4f
                ),
                radius = innerRadius + strokePx * 1.3f,
                center = Offset(center.x, center.y + 3.dp.toPx())
            )

            // Elevated sunlit ceramic-glass center disc
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF7F9F4), Color(0xFFEDF1E8)),
                    startY = center.y - innerRadius,
                    endY = center.y + innerRadius
                ),
                radius = innerRadius.coerceAtLeast(10f)
            )
            // Directional specular inner rim (bright top meniscus -> soft sage-stone bottom)
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), Color(0xFFD5DCD0)),
                    startY = center.y - innerRadius,
                    endY = center.y + innerRadius
                ),
                radius = innerRadius.coerceAtLeast(10f),
                style = Stroke(width = 1.25.dp.toPx())
            )

            // Unfilled recessed timer track
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(arcMargin, arcMargin),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Filled glossy Liquid Glass arc animates smoothly down to 0% without snapping
            if (animatedProgress > 0.004f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(ringColor, ringColor.copy(alpha = 0.82f), ringColor)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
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
                AnimatedContent(
                    targetState = centerSub,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "orbSubLabel"
                ) { sub ->
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = ringColor
                    )
                }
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
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300, easing = EmilEaseOut),
        label = "metricRingProgress"
    )
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            val inset = sw / 2f
            val arcSz = Size((this.size.width - sw).coerceAtLeast(1f), (this.size.height - sw).coerceAtLeast(1f))
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSz,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            if (animProgress > 0.005f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * animProgress.coerceIn(0.02f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSz,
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
 * iOS 26 Liquid Glass InsetGroupedList container:
 * multi-layer ambient shadow + vertical porcelain-glass gradient + overhead specular rim.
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
                elevation = 9.dp,
                shape = shape,
                ambientColor = Color(0xFF1F2620).copy(alpha = 0.08f),
                spotColor = Color(0xFF1F2620).copy(alpha = 0.11f)
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFFAFBF7), Color(0xFFF3F5EE))
                )
            )
            .border(
                width = 1.1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), Color(0xFFD2D8CB).copy(alpha = 0.72f))
                ),
                shape = shape
            )
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.22f
                    ),
                    cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                )
            },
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
                .imePadding()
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
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 280, easing = EmilEaseOut),
        label = "calmProgress"
    )
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(trackColor)
    ) {
        if (animProgress > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animProgress)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(color)
            )
        }
    }
}

/**
 * Borderless iOS-style secondary text tab row with crisp spring-animated underline,
 * preventing stacked double segmented pill boxes inside Focus sub-screens.
 */
@Composable
fun QuietSubTabRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val textColor by animateColorAsState(
                targetValue = if (selected) LockInColors.Ink else LockInColors.Subtle,
                animationSpec = tween(durationMillis = 160, easing = EmilEaseOut),
                label = "subTabColor"
            )
            val underlineW by animateDpAsState(
                targetValue = if (selected) 24.dp else 0.dp,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                label = "subTabUnderline"
            )
            Column(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        }
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(underlineW)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(LockInColors.Accent)
                )
            }
        }
    }
}

/**
 * Tactile Liquid Glass 1-line contextual pill banner with overhead specular sheen.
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
            .shadow(
                elevation = 5.dp,
                shape = shape,
                ambientColor = LockInColors.Accent.copy(alpha = 0.14f),
                spotColor = LockInColors.Accent.copy(alpha = 0.18f)
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFEEF5F1), Color(0xFFDFEAE4))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.85f), LockInColors.Accent.copy(alpha = 0.26f))
                ),
                shape = shape
            )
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
 * Tactile iOS 26 Liquid Glass Card:
 * sculpted ceramic gradient, directional overhead specular rim, and dynamic press elevation.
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
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.98f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "tilePressScale"
    )
    val elev by animateDpAsState(
        targetValue = if (pressed && onClick != null) 3.dp else 10.dp,
        animationSpec = tween(durationMillis = 120, easing = EmilEaseOut),
        label = "tileElev"
    )
    val topFill = if (containerColor == LockInColors.Surface) Color(0xFFFFFFFF) else containerColor
    val midFill = if (containerColor == LockInColors.Surface) Color(0xFFFAFBF7) else containerColor
    val bottomFill = if (containerColor == LockInColors.Surface) Color(0xFFF2F5ED) else containerColor
    val rimBottom = when (accentGlow) {
        LockInColors.Urgent -> LockInColors.Urgent.copy(alpha = 0.38f)
        LockInColors.Accent -> LockInColors.Accent.copy(alpha = 0.28f)
        else -> Color(0xFFCFD6C8).copy(alpha = 0.72f)
    }
    val shadowTint = when (accentGlow) {
        LockInColors.Accent -> LockInColors.Accent.copy(alpha = 0.14f)
        LockInColors.Urgent -> LockInColors.Urgent.copy(alpha = 0.14f)
        else -> Color(0xFF1F2620).copy(alpha = 0.10f)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = elev,
                shape = shape,
                ambientColor = shadowTint,
                spotColor = shadowTint
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(colors = listOf(topFill, midFill, bottomFill))
            )
            .border(
                width = 1.15.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), rimBottom)
                ),
                shape = shape
            )
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.28f
                    ),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
                )
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    )
                } else Modifier
            )
            .padding(18.dp),
        content = content
    )
}

/**
 * Tactile iOS 26 Liquid Glass Primary Button:
 * sculpted Sage vertical depth gradient, colored lift shadow, spring press & haptic feedback.
 */
@Composable
fun LiquidGlassPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "primaryBtnScale"
    )
    val elev by animateDpAsState(
        targetValue = if (!enabled || pressed) 2.dp else 9.dp,
        animationSpec = tween(durationMillis = 120, easing = EmilEaseOut),
        label = "primaryBtnElev"
    )
    val topColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color(0xFF8B9D92)
            destructive -> if (pressed) Color(0xFF964640) else Color(0xFFBC645E)
            pressed -> Color(0xFF436154)
            else -> Color(0xFF5D8171)
        },
        animationSpec = tween(durationMillis = 140, easing = EmilEaseOut),
        label = "primaryBtnTop"
    )
    val bottomColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color(0xFF74877C)
            destructive -> if (pressed) Color(0xFF7E3A35) else Color(0xFF964640)
            pressed -> Color(0xFF334D41)
            else -> Color(0xFF3E5C4F)
        },
        animationSpec = tween(durationMillis = 140, easing = EmilEaseOut),
        label = "primaryBtnBottom"
    )
    val shadowColor = when {
        !enabled -> Color.Transparent
        destructive -> LockInColors.Urgent.copy(alpha = 0.28f)
        else -> Color(0xFF2B4439).copy(alpha = 0.34f)
    }

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = elev,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(brush = Brush.verticalGradient(colors = listOf(topColor, bottomColor)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.48f), Color.White.copy(alpha = 0.06f))
                ),
                shape = shape
            )
            .drawWithContent {
                drawContent()
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.42f), Color.Transparent)
                    ),
                    start = Offset(18.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 18.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.25.dp.toPx()
                )
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Tactile Frosted Warm Stone Secondary Button with soft ceramic gradient, spring press & haptic feedback.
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
    val shape = RoundedCornerShape(16.dp)
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "secondaryBtnScale"
    )
    val elev by animateDpAsState(
        targetValue = if (!enabled || pressed) 1.dp else 4.dp,
        animationSpec = tween(durationMillis = 120, easing = EmilEaseOut),
        label = "secondaryBtnElev"
    )
    val isDestructiveTint = tint == LockInColors.Urgent
    val fillBrush = if (isDestructiveTint) {
        Brush.verticalGradient(listOf(Color(0xFFF9EFEF), Color(0xFFF0DFDD)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFF7F8F4), Color(0xFFE7EBE1)))
    }
    val borderBrush = if (isDestructiveTint) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), LockInColors.Urgent.copy(alpha = 0.34f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), Color(0xFFCCD2C4).copy(alpha = 0.80f)))
    }

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 38.dp else 46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.55f
            }
            .shadow(
                elevation = elev,
                shape = shape,
                ambientColor = Color(0xFF1F2620).copy(alpha = 0.08f),
                spotColor = Color(0xFF1F2620).copy(alpha = 0.10f)
            )
            .clip(shape)
            .background(fillBrush)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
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
    val evenFit = options.size <= 4 && options.isNotEmpty()
    val trackShape = RoundedCornerShape(16.dp)
    val tabShape = RoundedCornerShape(12.dp)
    val haptic = LocalHapticFeedback.current

    if (evenFit) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .clip(trackShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFE3E7DD), Color(0xFFECEFE7))
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFCDD3C6), Color.White.copy(alpha = 0.85f))
                    ),
                    shape = trackShape
                )
                .padding(4.dp)
        ) {
            val count = options.size
            val slotW = maxWidth / count
            val safeIdx = selectedIndex.coerceIn(0, count - 1)
            val indicatorOffset by animateDpAsState(
                targetValue = slotW * safeIdx,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 430f),
                label = "segPillSlide"
            )
            // Spring-sliding Liquid Glass active indicator capsule
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotW)
                    .height(36.dp)
                    .shadow(
                        elevation = 4.dp,
                        shape = tabShape,
                        ambientColor = Color(0xFF1F2620).copy(alpha = 0.08f),
                        spotColor = Color(0xFF1F2620).copy(alpha = 0.12f)
                    )
                    .clip(tabShape)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFFFFFFFF), Color(0xFFF4F6F0))
                        )
                    )
                    .border(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White, Color(0xFFD5DCD0))
                        ),
                        shape = tabShape
                    )
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { idx, label ->
                    val selected = idx == safeIdx
                    val tabInteraction = remember { MutableInteractionSource() }
                    val tabPressed by tabInteraction.collectIsPressedAsState()
                    val tabScale by animateFloatAsState(
                        targetValue = if (tabPressed) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 500f),
                        label = "segTabScale"
                    )
                    val tabText by animateColorAsState(
                        targetValue = if (selected) LockInColors.Ink else LockInColors.Muted,
                        animationSpec = tween(durationMillis = 160, easing = EmilEaseOut),
                        label = "segTabText"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .graphicsLayer {
                                scaleX = tabScale
                                scaleY = tabScale
                            }
                            .clip(tabShape)
                            .clickable(
                                interactionSource = tabInteraction,
                                indication = null,
                                onClick = {
                                    if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(idx)
                                }
                            )
                            .padding(horizontal = 6.dp),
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
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(trackShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFE3E7DD), Color(0xFFECEFE7))
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFCDD3C6), Color.White.copy(alpha = 0.85f))
                    ),
                    shape = trackShape
                )
                .padding(4.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                val tabText by animateColorAsState(
                    targetValue = if (selected) LockInColors.Ink else LockInColors.Muted,
                    animationSpec = tween(durationMillis = 160, easing = EmilEaseOut),
                    label = "segTabTextScroll"
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .then(
                            if (selected) {
                                Modifier
                                    .shadow(4.dp, tabShape)
                                    .clip(tabShape)
                                    .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F6F0))))
                                    .border(0.9.dp, Brush.verticalGradient(listOf(Color.White, Color(0xFFD5DCD0))), tabShape)
                            } else Modifier.clip(tabShape)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = tabText,
                        maxLines = 1
                    )
                }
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
    val pillShape = RoundedCornerShape(50)
    val haptic = LocalHapticFeedback.current
    val count = items.size.coerceAtLeast(1)
    val safeIdx = selectedIndex.coerceIn(0, count - 1)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .height(66.dp)
            .shadow(
                elevation = 14.dp,
                shape = dockShape,
                ambientColor = Color(0xFF1F2620).copy(alpha = 0.12f),
                spotColor = Color(0xFF1F2620).copy(alpha = 0.16f)
            )
            .clip(dockShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFBFFFFFF), Color(0xF5F8FAF5), Color(0xF2EDF1E8))
                )
            )
            .border(
                width = 1.25.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White, Color(0xFFCCD4C6).copy(alpha = 0.78f))
                ),
                shape = dockShape
            )
            .padding(horizontal = 7.dp, vertical = 6.dp)
    ) {
        val slotW = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = slotW * safeIdx,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
            label = "dockPillSlide"
        )
        // Spring-sliding Liquid Glass selection halo
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(slotW)
                .fillMaxHeight()
                .clip(pillShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFEAF3EE), Color(0xFFD6E5DD))
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.90f), LockInColors.Accent.copy(alpha = 0.20f))
                    ),
                    shape = pillShape
                )
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { idx, (label, iconRes) ->
                val selected = idx == safeIdx
                val navInteraction = remember { MutableInteractionSource() }
                val navPressed by navInteraction.collectIsPressedAsState()
                val navScale by animateFloatAsState(
                    targetValue = if (navPressed) 0.95f else 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
                    label = "navItemScale"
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
                        .clickable(
                            interactionSource = navInteraction,
                            indication = null,
                            onClick = {
                                if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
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
