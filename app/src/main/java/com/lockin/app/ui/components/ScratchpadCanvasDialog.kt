package com.lockin.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import java.io.ByteArrayOutputStream
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.lockin.app.R
import com.lockin.app.domain.ScratchpadAnalyzer
import com.lockin.app.domain.ScratchpadPoint
import com.lockin.app.service.AiCoachUiState
import com.lockin.app.ui.theme.LockInColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs

data class InkStroke(
    val points: List<Offset>,
    val isEraser: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ScratchpadAnalysisResult(
    val recognizedText: String = "",
    val detectedStepsCount: Int = 0,
    val strokesCount: Int = 0,
    val erasesCount: Int = 0,
    val efficiencyRating: String = "",
    val workflowFeedback: String = "",
    val candidateAnswer: String? = null,
    val stepAuditSummary: String = "",
    val renderedPngBytes: ByteArray? = null
)

/**
 * Keeps per-problem scratchpad strokes alive across accidental closes or reopening
 * the same problem, preventing lost handwritten derivations during study sessions.
 */
object ScratchpadDraftStore {
    private const val MAX_DRAFTS = 30
    private val lock = Any()
    private val drafts = LinkedHashMap<String, Pair<List<InkStroke>, Int>>(16, 0.75f, true)

    fun get(problemKey: String): Pair<List<InkStroke>, Int>? = synchronized(lock) {
        drafts[problemKey]?.let { (list, erases) -> list.toList() to erases }
    }

    fun save(problemKey: String, strokes: List<InkStroke>, erasesCount: Int) = synchronized(lock) {
        if (problemKey.isBlank()) return
        if (strokes.isEmpty()) {
            drafts.remove(problemKey)
            return
        }
        drafts[problemKey] = strokes.toList() to erasesCount
        while (drafts.size > MAX_DRAFTS) {
            val eldest = drafts.entries.firstOrNull()?.key ?: break
            drafts.remove(eldest)
        }
    }

    fun clear(problemKey: String) = synchronized(lock) {
        drafts.remove(problemKey)
    }

    fun clearAll() = synchronized(lock) {
        drafts.clear()
    }
}

@Composable
fun ScratchpadCanvasDialog(
    problemPrompt: String,
    problemKey: String = problemPrompt,
    expectedAnswer: String? = null,
    solutionSteps: List<String> = emptyList(),
    aiCoachState: AiCoachUiState = AiCoachUiState(),
    hasAiKey: Boolean = false,
    onRequestAiAudit: ((ScratchpadAnalysisResult) -> Unit)? = null,
    onDismiss: () -> Unit,
    onAnalysisComplete: (ScratchpadAnalysisResult) -> Unit
) {
    val initialDraft = remember(problemKey) { ScratchpadDraftStore.get(problemKey) }
    val strokes = remember(problemKey) {
        mutableStateListOf<InkStroke>().apply {
            initialDraft?.first?.let { addAll(it) }
        }
    }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var erasesCount by remember(problemKey) { mutableIntStateOf(initialDraft?.second ?: 0) }
    var isEraserMode by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var showExitDialog by remember { mutableStateOf(false) }

    var analyzing by remember { mutableStateOf(false) }
    var analysisResult by remember(problemKey) { mutableStateOf<ScratchpadAnalysisResult?>(null) }
    val scope = rememberCoroutineScope()

    fun persistDraft() {
        ScratchpadDraftStore.save(problemKey, strokes.toList(), erasesCount)
    }

    fun requestClose() {
        if (strokes.isNotEmpty()) {
            persistDraft()
            showExitDialog = true
        } else {
            onDismiss()
        }
    }

    BackHandler(onBack = { requestClose() })

    Scaffold(
        modifier = Modifier.fillMaxSize().background(LockInColors.Bg),
        containerColor = LockInColors.Bg,
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LockInColors.Surface)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(LockInColors.SurfaceAlt)
                                    .clickable { requestClose() },
                                contentAlignment = Alignment.Center
                            ) {
                                PhosphorIcon(R.drawable.ic_close, contentDescription = "Tutup", tint = LockInColors.Ink, size = 18.dp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Canvas", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                                Text(String.format("%.1fx", zoom), style = MaterialTheme.typography.labelSmall, color = LockInColors.Muted)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            CanvasToolChip(label = "-", onClick = { zoom = (zoom - 0.25f).coerceIn(0.6f, 4.0f) })
                            CanvasToolChip(label = "1x", onClick = { zoom = 1f; pan = Offset.Zero })
                            CanvasToolChip(label = "+", onClick = { zoom = (zoom + 0.25f).coerceIn(0.6f, 4.0f) })
                        }
                    }

                    if (problemPrompt.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LockInColors.SurfaceBand)
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = problemPrompt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LockInColors.Ink,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth().background(LockInColors.Surface)) {
                    AnimatedVisibility(visible = analysisResult != null) {
                        analysisResult?.let { res ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState())
                                    .background(LockInColors.SurfaceAlt)
                                    .border(0.75.dp, LockInColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Deteksi: ${res.efficiencyRating}", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.Bold)
                                    Text("${res.detectedStepsCount} baris | ${res.strokesCount} goresan", style = MaterialTheme.typography.labelSmall, color = LockInColors.Muted)
                                }
                                if (res.recognizedText.isNotBlank()) {
                                    Text("Tulisan terbaca: ${res.recognizedText}", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                                if (res.stepAuditSummary.isNotBlank()) {
                                    Text("Audit Langkah: ${res.stepAuditSummary}", style = MaterialTheme.typography.bodySmall, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                                }
                                if (!res.candidateAnswer.isNullOrBlank()) {
                                    Text("Kandidat jawaban: ${res.candidateAnswer}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                                }
                                Text(res.workflowFeedback, style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)

                                if (onRequestAiAudit != null) {
                                    Spacer(Modifier.height(2.dp))
                                    LiquidGlassButton(
                                        onClick = { onRequestAiAudit(res) },
                                        enabled = !aiCoachState.isLoading,
                                        compact = true,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        PhosphorIcon(R.drawable.ic_sparkles, tint = LockInColors.AccentHi, size = 14.dp)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = when {
                                                aiCoachState.isLoading && aiCoachState.activeContext == "CANVAS" -> "Membedah coretan dengan AI Vision..."
                                                hasAiKey -> "Bedah Baris demi Baris (AI Vision)"
                                                else -> "Aktifkan AI Vision di Recap -> AI Coach"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LockInColors.Ink,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                if (aiCoachState.activeContext == "CANVAS") {
                                    aiCoachState.responseText?.takeIf { it.isNotBlank() }?.let { aiText ->
                                        Text(
                                            text = aiText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LockInColors.Ink
                                        )
                                    }
                                    aiCoachState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LockInColors.Urgent
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassButton(
                            onClick = {
                                persistDraft()
                                if (analysisResult != null) {
                                    analysisResult?.let(onAnalysisComplete)
                                    onDismiss()
                                } else if (strokes.isNotEmpty() && !analyzing) {
                                    analyzing = true
                                    val snapshotStrokes = strokes.toList()
                                    val curErases = erasesCount
                                    scope.launch {
                                        val result = analyzeInkWorkflow(snapshotStrokes, curErases, expectedAnswer, solutionSteps)
                                        analysisResult = result
                                        onAnalysisComplete(result)
                                        analyzing = false
                                        onDismiss()
                                    }
                                } else {
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.weight(0.36f)
                        ) {
                            Text("Simpan", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        LiquidGlassPrimaryButton(
                            onClick = {
                                if (strokes.isEmpty() || analyzing) return@LiquidGlassPrimaryButton
                                persistDraft()
                                analyzing = true
                                val snapshotStrokes = strokes.toList()
                                val curErases = erasesCount
                                scope.launch {
                                    val result = analyzeInkWorkflow(snapshotStrokes, curErases, expectedAnswer, solutionSteps)
                                    analysisResult = result
                                    onAnalysisComplete(result)
                                    analyzing = false
                                }
                            },
                            enabled = strokes.isNotEmpty() && !analyzing,
                            modifier = Modifier.weight(0.64f)
                        ) {
                            PhosphorIcon(R.drawable.ic_sparkles, tint = LockInColors.OnAccent, size = 15.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (analyzing) "Analisis..." else "Analisis",
                                color = LockInColors.OnAccent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            // Drawing surface (1-finger ink, 2-finger pinch zoom & pan, tightly clipped to viewport)
            // systemGestureExclusion prevents Android edge back-swipe from firing while drawing near bezel!
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .systemGestureExclusion()
                    .clipToBounds()
                    .background(LockInColors.CanvasPaper)
                    .pointerInput(isEraserMode) {
                            awaitEachGesture {
                                val first = awaitFirstDown(requireUnconsumed = false)
                                var drawing = true
                                var pts = mutableListOf((first.position - pan) / zoom)
                                activePoints = pts.toList()

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedChanges = event.changes.filter { it.pressed }
                                    if (pressedChanges.isEmpty()) {
                                        if (drawing && pts.isNotEmpty()) {
                                            strokes.add(InkStroke(pts.toList(), isEraser = isEraserMode))
                                            if (isEraserMode) erasesCount++
                                            persistDraft()
                                        }
                                        activePoints = emptyList()
                                        break
                                    }

                                    if (pressedChanges.size >= 2) {
                                        // Multi-touch -> zoom & pan cleanly without leaving stray dots
                                        drawing = false
                                        activePoints = emptyList()
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        zoom = (zoom * zoomChange).coerceIn(0.6f, 4.0f)
                                        pan += panChange
                                        event.changes.forEach { it.consume() }
                                    } else if (drawing) {
                                        val p = pressedChanges.first()
                                        val worldPt = (p.position - pan) / zoom
                                        val last = pts.lastOrNull()
                                        if (last == null || (worldPt - last).getDistance() > 2.5f) {
                                            pts.add(worldPt)
                                            activePoints = pts.toList()
                                        }
                                        p.consume()
                                    }
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        withTransform({
                            translate(pan.x, pan.y)
                            scale(zoom, zoom, pivot = Offset.Zero)
                        }) {
                            if (showGrid) {
                                val step = 48f
                                val invZoom = (1f / zoom.coerceAtLeast(0.5f))
                                val leftW = (-pan.x * invZoom) - step
                                val rightW = ((size.width - pan.x) * invZoom) + step
                                val topW = (-pan.y * invZoom) - step
                                val bottomW = ((size.height - pan.y) * invZoom) + step
                                val minC = (leftW / step).toInt()
                                val maxC = (rightW / step).toInt()
                                val minR = (topW / step).toInt()
                                val maxR = (bottomW / step).toInt()
                                val dotColor = LockInColors.CanvasDot
                                val pts = ArrayList<Offset>(((maxR - minR + 1).coerceAtLeast(0) * (maxC - minC + 1).coerceAtLeast(0)).coerceAtMost(1200))
                                for (r in minR..maxR) {
                                    val y = r * step
                                    for (c in minC..maxC) {
                                        pts.add(Offset(c * step, y))
                                    }
                                }
                                if (pts.isNotEmpty()) {
                                    drawPoints(
                                        points = pts,
                                        pointMode = PointMode.Points,
                                        color = dotColor,
                                        strokeWidth = 3.2f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            val paperBg = LockInColors.CanvasPaper
                            val inkCol = LockInColors.Ink
                            fun drawInk(pts: List<Offset>, eraser: Boolean) {
                                if (pts.isEmpty()) return
                                if (pts.size == 1) {
                                    drawCircle(
                                        color = if (eraser) paperBg else inkCol,
                                        radius = if (eraser) 14f else 2.8f,
                                        center = pts.first()
                                    )
                                    return
                                }
                                val path = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    for (i in 1 until pts.size) {
                                        val prev = pts[i - 1]
                                        val cur = pts[i]
                                        quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                                    }
                                    lineTo(pts.last().x, pts.last().y)
                                }
                                drawPath(
                                    path = path,
                                    color = if (eraser) paperBg else inkCol,
                                    style = Stroke(
                                        width = if (eraser) 28f else 4.2f,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            strokes.forEach { st -> drawInk(st.points, st.isEraser) }
                            if (activePoints.isNotEmpty()) drawInk(activePoints, isEraserMode)
                        }
                    }

                    // Bottom-right quick tool strip inside canvas
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(LockInColors.SurfaceGlass)
                            .border(1.dp, LockInColors.Hairline, RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (!isEraserMode) LockInColors.AccentBg else Color.Transparent)
                                .clickable { isEraserMode = false }
                                .padding(6.dp)
                        ) {
                            PhosphorIcon(R.drawable.ic_pencil, tint = if (!isEraserMode) LockInColors.Accent else LockInColors.Muted, size = 16.dp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isEraserMode) LockInColors.AccentBg else Color.Transparent)
                                .clickable { isEraserMode = true }
                                .padding(6.dp)
                        ) {
                            PhosphorIcon(R.drawable.ic_eraser, tint = if (isEraserMode) LockInColors.Accent else LockInColors.Muted, size = 16.dp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (strokes.isNotEmpty()) {
                                        val removed = strokes.removeAt(strokes.lastIndex)
                                        if (!removed.isEraser) erasesCount++
                                        persistDraft()
                                    }
                                }
                                .padding(6.dp)
                        ) {
                            PhosphorIcon(R.drawable.ic_undo, tint = LockInColors.Ink, size = 16.dp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    erasesCount = 0
                                    strokes.clear()
                                    analysisResult = null
                                    ScratchpadDraftStore.clear(problemKey)
                                }
                                .padding(6.dp)
                        ) {
                            PhosphorIcon(R.drawable.ic_trash, tint = LockInColors.Muted, size = 16.dp)
                        }
                        CanvasToolChip(
                            label = if (showGrid) "Grid" else "Polos",
                            active = showGrid,
                            onClick = { showGrid = !showGrid }
                        )
                    }
                }
            }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Keluar dari Canvas?") },
            text = {
                Text("Coretanmu tersimpan otomatis untuk soal ini. Pilih Simpan & Tutup agar tetap bisa dilanjutkan lagi nanti, atau Buang untuk menghapus.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitDialog = false
                        persistDraft()
                        analysisResult?.let(onAnalysisComplete)
                        onDismiss()
                    }
                ) { Text("Simpan & Tutup", color = LockInColors.AccentHi, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showExitDialog = false
                            ScratchpadDraftStore.clear(problemKey)
                            onDismiss()
                        }
                    ) { Text("Buang", color = LockInColors.Urgent) }
                    TextButton(onClick = { showExitDialog = false }) { Text("Lanjut Coret") }
                }
            }
        )
    }
        }

@Composable
private fun CanvasToolChip(label: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) LockInColors.AccentBg else LockInColors.SurfaceAlt)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) LockInColors.AccentHi else LockInColors.Ink,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private suspend fun analyzeInkWorkflow(
    strokes: List<InkStroke>,
    erasesCount: Int,
    expectedAnswer: String? = null,
    solutionSteps: List<String> = emptyList()
): ScratchpadAnalysisResult = withContext(Dispatchers.Default) {
    // Filter out draw strokes that were mostly covered by a subsequent eraser stroke
    val survivingDrawStrokes = mutableListOf<InkStroke>()
    for (idx in strokes.indices) {
        val st = strokes[idx]
        if (st.isEraser || st.points.isEmpty()) continue
        val laterErasers = strokes.subList(idx + 1, strokes.size).filter { it.isEraser && it.points.isNotEmpty() }
        if (laterErasers.isEmpty()) {
            survivingDrawStrokes.add(st)
        } else {
            val eraserRadiusSq = 20f * 20f
            val erasedPts = st.points.count { pt ->
                laterErasers.any { er ->
                    er.points.any { ep ->
                        val dx = pt.x - ep.x
                        val dy = pt.y - ep.y
                        dx * dx + dy * dy <= eraserRadiusSq
                    }
                }
            }
            if (erasedPts.toFloat() / st.points.size.toFloat() < 0.72f) {
                survivingDrawStrokes.add(st)
            }
        }
    }

    val pointLists = survivingDrawStrokes.map { st -> st.points.map { ScratchpadPoint(it.x, it.y) } }
    if (pointLists.isEmpty()) {
        val empty = ScratchpadAnalyzer.analyzeGeometry(emptyList(), erasesCount, emptyList())
        return@withContext ScratchpadAnalysisResult(
            strokesCount = empty.strokesCount,
            erasesCount = empty.erasesCount,
            detectedStepsCount = empty.detectedStepsCount,
            efficiencyRating = empty.efficiencyRating,
            workflowFeedback = empty.workflowFeedback,
            candidateAnswer = null
        )
    }

    val allPts = survivingDrawStrokes.flatMap { it.points }
    val minX = allPts.minOf { it.x }
    val maxX = allPts.maxOf { it.x }
    val minY = allPts.minOf { it.y }
    val maxY = allPts.maxOf { it.y }
    val spanW = (maxX - minX).coerceAtLeast(80f)
    val spanH = (maxY - minY).coerceAtLeast(80f)

    // Aspect-preserving normalized bitmap so zoomed/wide equations don't stretch vertically
    val maxDim = 1100
    val pad = 64f
    val rawAspect = spanW / spanH
    val bmpW: Int
    val bmpH: Int
    if (rawAspect >= 1f) {
        bmpW = maxDim
        bmpH = (maxDim / rawAspect).toInt().coerceIn(420, maxDim)
    } else {
        bmpH = maxDim
        bmpW = (maxDim * rawAspect).toInt().coerceIn(420, maxDim)
    }
    val scale = minOf((bmpW - pad * 2) / spanW, (bmpH - pad * 2) / spanH)
    val strokeW = (maxOf(bmpW, bmpH) * 0.0085f).coerceIn(5.5f, 11f)

    val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(AndroidColor.WHITE)

    val inkPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        style = AndroidPaint.Style.STROKE
        strokeWidth = strokeW
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    val inkDotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        style = AndroidPaint.Style.FILL
    }
    val eraserPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = AndroidPaint.Style.STROKE
        strokeWidth = strokeW * 6.5f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    val eraserDotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = AndroidPaint.Style.FILL
    }

    // Replay ALL strokes in chronological order so erased ink is genuinely removed before ML Kit OCR
    for (st in strokes) {
        if (st.points.isEmpty()) continue
        if (st.points.size == 1) {
            val pt = st.points.first()
            val cx = (pt.x - minX) * scale + pad
            val cy = (pt.y - minY) * scale + pad
            val r = if (st.isEraser) strokeW * 3.25f else (strokeW * 0.65f).coerceAtLeast(3.5f)
            canvas.drawCircle(cx, cy, r, if (st.isEraser) eraserDotPaint else inkDotPaint)
            continue
        }
        val path = AndroidPath()
        val first = st.points.first()
        var prevX = (first.x - minX) * scale + pad
        var prevY = (first.y - minY) * scale + pad
        path.moveTo(prevX, prevY)
        for (i in 1 until st.points.size) {
            val pt = st.points[i]
            val curX = (pt.x - minX) * scale + pad
            val curY = (pt.y - minY) * scale + pad
            path.quadTo(prevX, prevY, (prevX + curX) / 2f, (prevY + curY) / 2f)
            prevX = curX
            prevY = curY
        }
        path.lineTo(prevX, prevY)
        canvas.drawPath(path, if (st.isEraser) eraserPaint else inkPaint)
    }

    // Offline ML Kit OCR sorted cleanly top-to-bottom by line bounding boxes; close native client cleanly
    val rawOcrLines = runCatching {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val input = InputImage.fromBitmap(bmp, 0)
        suspendCancellableCoroutine<List<String>> { cont ->
            cont.invokeOnCancellation { runCatching { recognizer.close() } }
            recognizer.process(input)
                .addOnSuccessListener { visionText ->
                    val sortedLines = visionText.textBlocks
                        .flatMap { it.lines }
                        .sortedBy { it.boundingBox?.top ?: 0 }
                        .map { it.text.trim() }
                        .filter { it.isNotBlank() }
                    if (cont.isActive) cont.resume(sortedLines)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(emptyList())
                }
                .addOnCompleteListener {
                    runCatching { recognizer.close() }
                }
        }
    }.getOrDefault(emptyList())

    val pngBytes = runCatching {
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
        baos.toByteArray()
    }.getOrNull()
    bmp.recycle()

    val normalizedLines = ScratchpadAnalyzer.normalizeMathOcr(rawOcrLines)
    val recognized = normalizedLines.joinToString(" | ")
    val telemetry = ScratchpadAnalyzer.analyzeGeometry(pointLists, erasesCount, normalizedLines)
    val stepAudit = ScratchpadAnalyzer.auditDerivationLines(normalizedLines, expectedAnswer, solutionSteps)

    ScratchpadAnalysisResult(
        recognizedText = recognized,
        detectedStepsCount = telemetry.detectedStepsCount,
        strokesCount = telemetry.strokesCount,
        erasesCount = telemetry.erasesCount,
        efficiencyRating = telemetry.efficiencyRating,
        workflowFeedback = telemetry.workflowFeedback,
        candidateAnswer = telemetry.candidateAnswer,
        stepAuditSummary = stepAudit.summary,
        renderedPngBytes = pngBytes
    )
}
