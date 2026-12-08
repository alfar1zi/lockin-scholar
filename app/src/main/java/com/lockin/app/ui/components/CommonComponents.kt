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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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

private const val OPAL_MINERAL_ORB_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uActive;

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - 0.5 * uRes) / min(uRes.x, uRes.y);
    float d = length(uv);
    if (d > 0.47) return half4(0.0);

    float z = sqrt(max(0.0001, 0.2209 - d * d));
    float3 n = normalize(float3(uv.x, uv.y, z));

    // Iridescent mineral caustic waves inspired by Opal's obsidian + opal gem palette
    float w1 = sin(uv.x * 5.2 + uTime * 0.9 + cos(uv.y * 4.4 - uTime * 0.7));
    float w2 = cos(uv.y * 5.8 - uTime * 1.1 + sin(uv.x * 3.8 + uTime * 0.6));
    float fresnel = pow(1.0 - max(n.z, 0.0), 2.1);

    float3 obsidian = float3(0.045, 0.045, 0.052);
    float3 brass = float3(0.88, 0.66, 0.28);     // #DFA947
    float3 champagne = float3(0.97, 0.83, 0.53); // #F7D488
    float3 warmBronze = float3(0.66, 0.46, 0.12);// #A8761F
    float3 ivory = float3(0.96, 0.96, 0.95);     // #F5F5F4

    float activeBoost = mix(0.65, 1.18, uActive);
    float3 col = obsidian;
    col += mix(brass, champagne, 0.5 + 0.5 * w1) * (0.24 + 0.20 * w1) * (0.35 + 0.65 * fresnel) * activeBoost;
    col += mix(warmBronze, ivory, 0.5 + 0.5 * w2) * (0.14 + 0.12 * w2) * (0.30 + 0.70 * fresnel) * activeBoost;

    // Glass specular reflection upper-left
    float3 lightDir = normalize(float3(-0.48, -0.56, 0.68));
    float spec = pow(max(dot(n, lightDir), 0.0), 28.0);
    col += float3(1.0, 0.98, 0.94) * spec * 0.68;

    // Crisp monochrome champagne rim glow
    col += mix(brass, champagne, fresnel) * pow(fresnel, 3.2) * 0.45 * activeBoost;

    float edgeAlpha = smoothstep(0.47, 0.445, d);
    return half4(col, edgeAlpha);
}
"""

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

            // Filled calm arc (smooth 500ms phase shift, zero flashing)
            val sweep = if (isActive) animatedProgress.coerceAtLeast(0.015f) else animatedProgress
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
                style = MaterialTheme.typography.displaySmall,
                color = LockInColors.Ink
            )
            if (centerSub.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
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
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0.02f, 1f),
                useCenter = false,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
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
 * Calm Soft Linen / Deep Moss container with crisp 1dp border (#DCE0D5 / #2D3530)
 * instead of heavy drop shadows or noisy glass gradients.
 */
@Composable
fun BentoTile(
    modifier: Modifier = Modifier,
    containerColor: Color = LockInColors.Surface,
    accentGlow: Color? = null,
    cornerRadius: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = if (accentGlow == LockInColors.Urgent) {
        LockInColors.Urgent.copy(alpha = 0.40f)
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
            .clip(shape)
            .background(containerColor)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else Modifier
            )
            .padding(16.dp),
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
                alpha = if (enabled) 1f else 0.50f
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
                targetValue = if (selected) LockInColors.Surface else Color.Transparent,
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
                    .defaultMinSize(minHeight = 38.dp)
                    .graphicsLayer {
                        scaleX = tabScale
                        scaleY = tabScale
                    }
                    .clip(tabShape)
                    .background(tabBg)
                    .then(
                        if (selected) {
                            Modifier.border(width = 1.dp, color = LockInColors.Hairline, shape = tabShape)
                        } else Modifier
                    )
                    .clickable(
                        interactionSource = tabInteraction,
                        indication = null,
                        onClick = { onSelect(idx) }
                    )
                    .padding(horizontal = if (evenFit) 6.dp else 14.dp, vertical = 9.dp),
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
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(68.dp)
            .shadow(
                elevation = if (LockInColors.isDark) 10.dp else 6.dp,
                shape = dockShape,
                ambientColor = Color.Black.copy(alpha = if (LockInColors.isDark) 0.45f else 0.10f),
                spotColor = Color.Black.copy(alpha = if (LockInColors.isDark) 0.55f else 0.14f)
            )
            .clip(dockShape)
            .background(LockInColors.Surface)
            .border(width = 1.dp, color = LockInColors.Hairline, shape = dockShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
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
