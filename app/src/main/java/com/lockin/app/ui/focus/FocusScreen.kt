package com.lockin.app.ui.focus

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lockin.app.R
import com.lockin.app.domain.AcademicWritingEvaluation
import com.lockin.app.domain.AcademicWritingEvaluator
import com.lockin.app.domain.PracticeAndPromptGenerator
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.EmilEaseOut
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalFocusOrb
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.ScratchpadAnalysisResult
import com.lockin.app.ui.components.SegmentedPillBar
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.SubjectDotLabel
import com.lockin.app.ui.theme.LockInColors

private val ANTI_FILLER_BRIDGES = listOf(
    "Let me break this into two clear steps...",
    "First, let me identify the given condition...",
    "To make sure the sign is accurate, let me check...",
    "Therefore, putting both parts together gives..."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusScreen(state: MainUiState, vm: MainViewModel) {
    val context = LocalContext.current
    val isBeginnerStage = state.weaknessReport.recommendedDifficulty in setOf("ZERO_START", "FOUNDATION")

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0: Timer, 1: Speaking, 2: Soal, 3: Writing
    var pomodoroPhaseIdx by rememberSaveable { mutableIntStateOf(0) } // 0: Focus, 1: Short Break (5m), 2: Long Break (15m)
    var selectedMinutes by rememberSaveable { mutableIntStateOf(50) }
    var selectedCategory by rememberSaveable { mutableStateOf("MATH") }
    var selectedTargetId by rememberSaveable { mutableStateOf("math_b1_algebra") }
    var selectedTargetTitle by rememberSaveable { mutableStateOf("Blok 1: Aljabar & Persamaan") }
    var showTargetPickerSheet by remember { mutableStateOf(false) }

    // Smooth non-flashing phase transition to Short Break when a Focus session naturally completes at 00:00
    LaunchedEffect(state.timer.justFinishedPhase) {
        if (state.timer.justFinishedPhase == "DEEP_WORK" || state.timer.justFinishedPhase == "ORAL_MATH") {
            pomodoroPhaseIdx = 1
        }
    }

    // Speaking Lab state (0: Oral STEM, 1: IELTS Speaking, 2: Interview)
    var oralMode by rememberSaveable { mutableIntStateOf(0) }
    var seenInterviewIds by remember { mutableStateOf(setOf<String>()) }
    var seenIeltsIds by remember { mutableStateOf(setOf<String>()) }
    var currentOralMath by remember {
        mutableStateOf(PracticeAndPromptGenerator.generateMathOrPhysicsProblem("math_b1_algebra"))
    }
    var currentIeltsSpeaking by remember {
        mutableStateOf(PracticeAndPromptGenerator.nextIeltsSpeakingPrompt(emptySet()))
    }
    var currentInterview by remember {
        mutableStateOf(PracticeAndPromptGenerator.nextVariedInterviewPrompt(emptySet()))
    }
    var showOralHints by rememberSaveable { mutableStateOf(true) }
    var showAsrPanel by rememberSaveable { mutableStateOf(false) }
    val transcriptState by vm.speechTranscript.collectAsState()
    val lastSpeakingAudit by vm.lastSpeakingAudit.collectAsState()
    val isRecording = state.oralMeter.isRecording
    var playingId by remember { mutableStateOf<String?>(null) }

    // Practice Quiz state (Math + Physics & Control + Progressive Hint Ladder)
    var quizNodeId by rememberSaveable { mutableStateOf("ADAPTIVE") }
    var currentQuiz by remember(quizNodeId) {
        val target = if (quizNodeId == "ADAPTIVE") null else quizNodeId
        mutableStateOf(PracticeAndPromptGenerator.generateAdaptiveProblem(state.weaknessReport, target))
    }
    var quizStartedAtMs by remember(currentQuiz.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var elapsedQuizSec by remember(currentQuiz.id) { mutableIntStateOf(0) }
    var quizAnswerInput by remember { mutableStateOf("") }
    var showSolution by remember { mutableStateOf(false) }
    var lastAnswerCorrect by remember(currentQuiz.id) { mutableStateOf<Boolean?>(null) }
    var hintLevel by remember(currentQuiz.id) { mutableIntStateOf(0) }
    var lastCanvasResult by remember(currentQuiz.id) { mutableStateOf<ScratchpadAnalysisResult?>(null) }

    // Academic Writing Lab state (0: IELTS Task 2, 1: IELTS Task 1, 2: Research/Motivation)
    var writingTrackIdx by rememberSaveable { mutableIntStateOf(0) }
    val writingTrackKey = listOf("IELTS_TASK2", "IELTS_TASK1", "RESEARCH")[writingTrackIdx]
    var writingPromptIdx by rememberSaveable(writingTrackIdx) { mutableIntStateOf(0) }
    val trackPrompts = remember(writingTrackKey) { AcademicWritingEvaluator.promptsForTrack(writingTrackKey) }
    val activeWritingPrompt = trackPrompts[writingPromptIdx % trackPrompts.size]
    var writingDraft by rememberSaveable(activeWritingPrompt.id) { mutableStateOf("") }
    var writingStartedAtMs by remember(activeWritingPrompt.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var showWritingScaffold by rememberSaveable { mutableStateOf(true) }
    var lastWritingEval by remember(activeWritingPrompt.id) { mutableStateOf<AcademicWritingEvaluation?>(null) }

    LaunchedEffect(selectedTab, currentQuiz.id) {
        if (selectedTab == 2) {
            while (true) {
                elapsedQuizSec = ((System.currentTimeMillis() - quizStartedAtMs) / 1000L).toInt().coerceAtLeast(0)
                kotlinx.coroutines.delay(1000L)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            vm.stopOralPlayback()
            vm.stopEnglishTranscript()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.startOralRecording()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LockInColors.Bg)
            .padding(horizontal = 18.dp),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        item {
            SegmentedPillBar(
                options = listOf("Timer", "Speaking", "Soal", "Writing"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }

        if (selectedTab == 0) {
            // TAB 0: CALM POMODORO TIMER (Warm Sage Focus / Slate Blue Short Break / Warm Clay Long Break)
            item {
                val timer = state.timer
                val idleMode = when (pomodoroPhaseIdx) {
                    1 -> "SHORT_BREAK"
                    2 -> "LONG_BREAK"
                    else -> "DEEP_WORK"
                }
                val activePhaseMode = if (timer.isRunning) timer.mode else idleMode
                val idleMinutes = when (pomodoroPhaseIdx) {
                    1 -> 5
                    2 -> 15
                    else -> selectedMinutes
                }
                val displaySec = if (timer.isRunning) timer.remainingSeconds else idleMinutes * 60
                val progress = if (timer.isRunning && timer.totalSeconds > 0) {
                    (timer.totalSeconds - timer.remainingSeconds).toFloat() / timer.totalSeconds.toFloat()
                } else 0.04f

                val ringSubLabel = when {
                    activePhaseMode == "SHORT_BREAK" -> if (timer.isRunning) "ISTIRAHAT PENDEK" else "TARIK NAPAS · 5M"
                    activePhaseMode == "LONG_BREAK" -> if (timer.isRunning) "ISTIRAHAT PANJANG" else "PULIHKAN ENERGI · 15M"
                    timer.isRunning && timer.isPaused -> "SESI DIJEDA"
                    timer.isRunning -> "SHIELD AKTIF"
                    else -> "SIAP FOKUS"
                }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!timer.isRunning) {
                        SegmentedPillBar(
                            options = listOf("Fokus", "Istirahat 5m", "Istirahat 15m"),
                            selectedIndex = pomodoroPhaseIdx,
                            onSelect = { pomodoroPhaseIdx = it }
                        )
                        Spacer(Modifier.height(16.dp))
                    }

                    OpalFocusOrb(
                        isActive = timer.isRunning,
                        progress = progress,
                        phaseMode = activePhaseMode,
                        centerLabel = String.format("%02d:%02d", displaySec / 60, displaySec % 60),
                        centerSub = ringSubLabel,
                        size = 236.dp
                    )
                    Spacer(Modifier.height(16.dp))

                    if (activePhaseMode != "SHORT_BREAK" && activePhaseMode != "LONG_BREAK") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(LockInColors.Surface)
                                .border(1.dp, LockInColors.Hairline, RoundedCornerShape(16.dp))
                                .clickable(enabled = !timer.isRunning) { showTargetPickerSheet = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                SubjectDotLabel(
                                    label = if (timer.isRunning) timer.category else selectedCategory,
                                    dotColor = LockInColors.Accent
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (timer.isRunning) timer.title else selectedTargetTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LockInColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!timer.isRunning) {
                                PhosphorIcon(R.drawable.ic_caret_right, contentDescription = "Ganti target", tint = LockInColors.Muted, size = 18.dp)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }

                    if (!timer.isRunning) {
                        if (pomodoroPhaseIdx == 0) {
                            SegmentedPillBar(
                                options = listOf("25m", "50m", "90m", "15m"),
                                selectedIndex = when (selectedMinutes) {
                                    25 -> 0
                                    50 -> 1
                                    90 -> 2
                                    else -> 3
                                },
                                onSelect = { idx ->
                                    selectedMinutes = listOf(25, 50, 90, 15)[idx]
                                }
                            )
                            Spacer(Modifier.height(14.dp))
                        }

                        LiquidGlassPrimaryButton(
                            onClick = {
                                val title = when (pomodoroPhaseIdx) {
                                    1 -> "Istirahat Pendek"
                                    2 -> "Istirahat Panjang"
                                    else -> selectedTargetTitle
                                }
                                val mode = when (pomodoroPhaseIdx) {
                                    1 -> "SHORT_BREAK"
                                    2 -> "LONG_BREAK"
                                    else -> if (selectedMinutes == 15) "ORAL_MATH" else "DEEP_WORK"
                                }
                                vm.startFocusSession(
                                    title = title,
                                    category = if (pomodoroPhaseIdx == 0) selectedCategory else "BREAK",
                                    linkedId = if (pomodoroPhaseIdx == 0) selectedTargetId else "",
                                    mode = mode,
                                    minutes = idleMinutes
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            PhosphorIcon(R.drawable.ic_play, tint = LockInColors.OnAccent, size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (pomodoroPhaseIdx == 0) "Mulai · ${selectedMinutes}m" else "Mulai Istirahat · ${idleMinutes}m",
                                color = LockInColors.OnAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        // Neutral Warm Stone Pause/Resume button (never red/yellow so pausing feels calm)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidGlassButton(
                                onClick = { vm.pauseOrResumeTimer() },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                PhosphorIcon(if (timer.isPaused) R.drawable.ic_play else R.drawable.ic_pause, tint = LockInColors.Ink, size = 16.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(if (timer.isPaused) "Lanjut" else "Jeda", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                            }
                            LiquidGlassButton(
                                onClick = { vm.stopTimer() },
                                modifier = Modifier.weight(1f).height(48.dp),
                                tint = LockInColors.Urgent
                            ) {
                                PhosphorIcon(R.drawable.ic_stop, tint = LockInColors.Urgent, size = 16.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Selesai", color = LockInColors.Urgent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else if (selectedTab == 1) {
            // TAB 1: SPEAKING LAB (Oral STEM Math/Physics + IELTS Speaking + Interview + Anti-Filler Frame)
            item {
                SegmentedPillBar(
                    options = listOf("Oral STEM", "IELTS", "Interview"),
                    selectedIndex = oralMode,
                    onSelect = { oralMode = it }
                )
            }
            item {
                val activePromptText = when (oralMode) {
                    0 -> currentOralMath.question
                    1 -> currentIeltsSpeaking.prompt
                    else -> currentInterview.prompt
                }
                val activeSubLabel = when (oralMode) {
                    0 -> currentOralMath.topicLabel
                    1 -> "${currentIeltsSpeaking.part} · ${currentIeltsSpeaking.topic}"
                    else -> "Interview · ${currentInterview.category}"
                }
                val activeOutline = when (oralMode) {
                    0 -> currentOralMath.speakingFrame
                    1 -> currentIeltsSpeaking.prepOutline
                    else -> currentInterview.speakingFrame
                }
                val activeBridges = when (oralMode) {
                    1 -> currentIeltsSpeaking.bridgePhrases
                    else -> ANTI_FILLER_BRIDGES
                }

                BentoTile(accentGlow = if (isRecording) LockInColors.Urgent else LockInColors.Accent) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectDotLabel(label = activeSubLabel, dotColor = LockInColors.Accent, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            PromptHeaderActionRow(
                                onOpenCanvas = { vm.openScratchpad(activePromptText) {} },
                                onRefresh = {
                                    when (oralMode) {
                                        0 -> {
                                            val stemIds = listOf(
                                                "math_b1_algebra", "math_b2_functions", "math_b3_trig",
                                                "math_b4_calculus", "math_b7_matrices_vectors", "phys_mext_core"
                                            )
                                            currentOralMath = PracticeAndPromptGenerator.generateMathOrPhysicsProblem(stemIds.random())
                                        }
                                        1 -> {
                                            val nextSeen = seenIeltsIds + currentIeltsSpeaking.id
                                            seenIeltsIds = if (nextSeen.size >= 6) emptySet() else nextSeen
                                            currentIeltsSpeaking = PracticeAndPromptGenerator.nextIeltsSpeakingPrompt(seenIeltsIds)
                                        }
                                        else -> {
                                            val nextSeen = seenInterviewIds + currentInterview.id
                                            seenInterviewIds = if (nextSeen.size >= 10) emptySet() else nextSeen
                                            currentInterview = PracticeAndPromptGenerator.nextVariedInterviewPrompt(seenInterviewIds)
                                        }
                                    }
                                }
                            )
                        }

                        Text(activePromptText, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)

                        // Toggleable Guided English Structure & Anti-Filler Cue Card (auto-open for ZERO_START/FOUNDATION)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showOralHints) "Sembunyikan Panduan Bicara" else "Tampilkan Panduan & Frasa Anti-Hmm",
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.Accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { showOralHints = !showOralHints }
                                    .padding(vertical = 4.dp)
                            )
                            if (isBeginnerStage) {
                                StatusPill("Mode Terpandu", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                            }
                        }

                        AnimatedVisibility(
                            visible = showOralHints,
                            enter = fadeIn(tween(180, easing = EmilEaseOut)) + expandVertically(tween(200, easing = EmilEaseOut)),
                            exit = fadeOut(tween(120, easing = EmilEaseOut)) + shrinkVertically(tween(140, easing = EmilEaseOut))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LockInColors.Bg)
                                    .border(1.dp, LockInColors.Hairline, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Kerangka Bicara Terstruktur", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                activeOutline.forEach { step ->
                                    Text(step, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                                }
                                if (oralMode == 2 && currentInterview.keyPointsToHit.isNotEmpty()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text("Poin Inti", style = MaterialTheme.typography.labelSmall, color = LockInColors.Muted)
                                    currentInterview.keyPointsToHit.forEach { pt ->
                                        Text("* $pt", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text("Frasa Jembatan (Pengganti 'hmm / eee')", style = MaterialTheme.typography.labelSmall, color = LockInColors.ShortBreak)
                                activeBridges.forEach { phrase ->
                                    Text("• \"$phrase\"", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                                }
                            }
                        }

                        // Live Recording Telemetry + Real-time Anti-Filler Rescue Cue
                        if (state.oralMeter.isRecording) {
                            AnimatedVisibility(
                                visible = state.oralMeter.currentSilenceSec >= 2.0,
                                enter = fadeIn(tween(180, easing = EmilEaseOut)) + expandVertically(tween(200, easing = EmilEaseOut)),
                                exit = fadeOut(tween(120, easing = EmilEaseOut)) + shrinkVertically(tween(140, easing = EmilEaseOut))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(LockInColors.ShortBreakBg)
                                        .border(1.dp, LockInColors.ShortBreak.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("Jembatan Anti-Hmm (Jeda ${"%.1f".format(state.oralMeter.currentSilenceSec)}d)", style = MaterialTheme.typography.labelSmall, color = LockInColors.ShortBreak)
                                    Text(
                                        text = "Tarik napas pelan, lalu lanjutkan dengan: \"${activeBridges.first()}\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LockInColors.Ink
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                state.oralMeter.waveformBars.forEach { bar ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height((bar * 36).dp.coerceAtLeast(3.dp))
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (state.oralMeter.currentSilenceSec >= 3.5) LockInColors.Urgent else LockInColors.Good)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${state.oralMeter.elapsedSec}d · ${state.oralMeter.currentRmsDb.toInt()} dB · Jeda >5d: ${state.oralMeter.pausesOver5Sec}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (state.oralMeter.pausesOver5Sec > 0) LockInColors.Urgent else LockInColors.Good
                                )
                                StatusPill(
                                    text = state.oralMeter.liveSignalLabel,
                                    fg = when (state.oralMeter.liveSignalLabel) {
                                        "TERDENGAR ✓" -> LockInColors.Good
                                        "CLIPPING", "JEDA PANJANG" -> LockInColors.Urgent
                                        else -> LockInColors.AccentHi
                                    },
                                    bg = when (state.oralMeter.liveSignalLabel) {
                                        "TERDENGAR ✓" -> LockInColors.GoodBg
                                        "CLIPPING", "JEDA PANJANG" -> LockInColors.UrgentBg
                                        else -> LockInColors.AccentBg
                                    }
                                )
                            }
                        }

                        // Optional English ASR Transcript Panel (kept separate from AudioRecord so zero mic contention)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showAsrPanel) "Tutup Transkrip Inggris (ASR)" else "Uji Transkrip Inggris (ASR · Cek Filler & Isi)",
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.ShortBreak,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { showAsrPanel = !showAsrPanel }
                                    .padding(vertical = 4.dp)
                            )
                            if (transcriptState.finalTranscript.isNotBlank()) {
                                StatusPill("Transkrip Siap", fg = LockInColors.Good, bg = LockInColors.GoodBg)
                            }
                        }

                        AnimatedVisibility(
                            visible = showAsrPanel,
                            enter = fadeIn(tween(180, easing = EmilEaseOut)) + expandVertically(tween(200, easing = EmilEaseOut)),
                            exit = fadeOut(tween(120, easing = EmilEaseOut)) + shrinkVertically(tween(140, easing = EmilEaseOut))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LockInColors.Bg)
                                    .border(1.dp, LockInColors.Hairline, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Rekam ucapan singkat untuk menangkap teks bahasa Inggris (en-US), atau ketik/edit teks ucapanmu agar audit isi, transisi, dan filler verbal ('um/uh/like') ikut dinilai.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LockInColors.Muted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    LiquidGlassButton(
                                        onClick = {
                                            if (transcriptState.isListening) {
                                                vm.stopEnglishTranscript()
                                            } else {
                                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                                if (granted) vm.startEnglishTranscript() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        enabled = !isRecording,
                                        compact = true,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (transcriptState.isListening) "Stop ASR" else "Tangkap Ucapan (en-US)",
                                            color = LockInColors.Ink,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (transcriptState.finalTranscript.isNotBlank()) {
                                        LiquidGlassButton(
                                            onClick = { vm.clearEnglishTranscript() },
                                            compact = true
                                        ) {
                                            Text("Bersihkan", color = LockInColors.Muted)
                                        }
                                    }
                                }
                                if (transcriptState.statusNote.isNotBlank()) {
                                    Text(transcriptState.statusNote, style = MaterialTheme.typography.labelSmall, color = LockInColors.ShortBreak)
                                }
                                if (transcriptState.livePartialText.isNotBlank()) {
                                    Text("Live: ${transcriptState.livePartialText}", style = MaterialTheme.typography.bodyMedium, color = LockInColors.AccentHi)
                                }
                                OutlinedTextField(
                                    value = transcriptState.finalTranscript,
                                    onValueChange = { vm.updateManualTranscript(it) },
                                    label = { Text("Transkrip ucapan Inggris (opsional)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 2,
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }

                        LiquidGlassPrimaryButton(
                            onClick = {
                                if (!isRecording) {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        vm.startOralRecording()
                                    } else {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                } else {
                                    val type = when (oralMode) {
                                        0 -> "ORAL_MATH"
                                        1 -> "IELTS_SPEAKING"
                                        else -> "INTERVIEW"
                                    }
                                    vm.stopAndSaveOralRecording(
                                        promptTitle = activePromptText,
                                        promptType = type,
                                        notes = activeSubLabel,
                                        transcript = transcriptState.finalTranscript
                                    )
                                }
                            },
                            destructive = isRecording,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            val labelInk = if (isRecording) LockInColors.Surface else LockInColors.OnAccent
                            PhosphorIcon(if (isRecording) R.drawable.ic_stop else R.drawable.ic_mic, tint = labelInk, size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isRecording) "Selesai Rekam" else "Mulai Rekam", color = labelInk, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Full 8-Factor Speaking Audit Card (Parity with 8-Factor Academic Writing Audit)
            lastSpeakingAudit?.let { audit ->
                item {
                    BentoTile {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("AUDIT 8 SUB-SKILL SPEAKING", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                StatusPill(
                                    text = "Band ~${audit.estimatedBand} · ${audit.overallScore}/100",
                                    fg = if (audit.overallScore >= 72) LockInColors.Good else LockInColors.AccentHi,
                                    bg = if (audit.overallScore >= 72) LockInColors.GoodBg else LockInColors.AccentBg
                                )
                            }
                            Text(audit.summaryAdvice, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                            audit.subSkills.forEach { sub ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(LockInColors.Bg)
                                        .border(1.dp, LockInColors.Hairline, RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(sub.title, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        Spacer(Modifier.width(6.dp))
                                        StatusPill(
                                            text = "${sub.status} · ${sub.metricLabel}",
                                            fg = when (sub.status) {
                                                "KUAT" -> LockInColors.Good
                                                "KURANG" -> LockInColors.Urgent
                                                else -> LockInColors.AccentHi
                                            },
                                            bg = when (sub.status) {
                                                "KUAT" -> LockInColors.GoodBg
                                                "KURANG" -> LockInColors.UrgentBg
                                                else -> LockInColors.AccentBg
                                            }
                                        )
                                    }
                                    Text(sub.diagnosis, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                                    if (sub.status != "KUAT") {
                                        Text("Cara perbaiki: ${sub.howToFix}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.weaknessReport.totalOralCount > 0) {
                item {
                    BentoTile {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ANALISIS SUARA", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                            state.weaknessReport.oralDimensions.forEach { d ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${d.label} (${d.score}/100)", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                                    Text(d.status, style = MaterialTheme.typography.labelSmall, color = if (d.score >= 70) LockInColors.Good else LockInColors.AccentHi)
                                }
                                Text(d.finding, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                            }
                        }
                    }
                }
            }

            if (state.oralRecordings.isNotEmpty()) {
                item {
                    Text("Rekaman (${state.oralRecordings.size})", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                }
                items(state.oralRecordings, key = { it.id }) { rec ->
                    BentoTile {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.promptTitle, style = MaterialTheme.typography.bodyLarge, color = LockInColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        StatusPill(
                                            rec.selfRating,
                                            fg = if (rec.selfRating == "SMOOTH") LockInColors.Good else LockInColors.AccentHi,
                                            bg = if (rec.selfRating == "SMOOTH") LockInColors.GoodBg else LockInColors.AccentBg
                                        )
                                        Text(
                                            "${rec.durationSeconds}d | Struk ${rec.structureScore} | F0 ${rec.pitchVarianceHz.toInt()}Hz",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LockInColors.Muted
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (rec.filePath.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(LockInColors.AccentBg)
                                                .clickable {
                                                    if (playingId == rec.id) {
                                                        vm.stopOralPlayback()
                                                        playingId = null
                                                    } else {
                                                        playingId = rec.id
                                                        vm.playOralRecording(rec.filePath) { playingId = null }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            PhosphorIcon(
                                                if (playingId == rec.id) R.drawable.ic_stop else R.drawable.ic_play,
                                                contentDescription = "Putar",
                                                tint = LockInColors.AccentHi,
                                                size = 15.dp
                                            )
                                        }
                                    } else {
                                        StatusPill("Kalibrasi", fg = LockInColors.Muted, bg = LockInColors.SurfaceAlt)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(LockInColors.SurfaceAlt)
                                            .clickable {
                                                if (playingId == rec.id) playingId = null
                                                vm.deleteOralRecording(rec)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PhosphorIcon(R.drawable.ic_trash, contentDescription = "Hapus", tint = LockInColors.Muted, size = 15.dp)
                                    }
                                }
                            }
                            if (rec.weaknessTags.isNotBlank()) {
                                Text("Catatan: ${rec.weaknessTags}", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi)
                            }
                            if (rec.coachingAdvice.isNotBlank()) {
                                Text(rec.coachingAdvice, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                            }
                        }
                    }
                }
            }
        } else if (selectedTab == 2) {
            // TAB 2: LATIHAN SOAL (Math + Physics & Control + 3-Level Progressive Hint Ladder + Speaking Bridge)
            item {
                val practiceNodes = state.masteryNodes.filter { it.pillar == "MATH" || it.pillar == "PHYSICS" }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val adaptiveActive = quizNodeId == "ADAPTIVE"
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (adaptiveActive) LockInColors.AccentBg else LockInColors.Surface)
                            .border(1.dp, if (adaptiveActive) LockInColors.Accent.copy(alpha = 0.45f) else LockInColors.Hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                quizNodeId = "ADAPTIVE"
                                currentQuiz = PracticeAndPromptGenerator.generateAdaptiveProblem(state.weaknessReport, null)
                                quizAnswerInput = ""
                                showSolution = false
                                lastAnswerCorrect = null
                                hintLevel = 0
                                lastCanvasResult = null
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Adaptif",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (adaptiveActive) LockInColors.AccentHi else LockInColors.Muted,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    practiceNodes.forEach { n ->
                        val active = quizNodeId == n.id
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) LockInColors.AccentBg else LockInColors.Surface)
                                .border(1.dp, if (active) LockInColors.Accent.copy(alpha = 0.45f) else LockInColors.Hairline, RoundedCornerShape(10.dp))
                                .clickable {
                                    quizNodeId = n.id
                                    currentQuiz = PracticeAndPromptGenerator.generateAdaptiveProblem(state.weaknessReport, n.id)
                                    quizAnswerInput = ""
                                    showSolution = false
                                    lastAnswerCorrect = null
                                    hintLevel = 0
                                    lastCanvasResult = null
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = n.title.substringBefore(":"),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) LockInColors.AccentHi else LockInColors.Muted
                            )
                        }
                    }
                }
            }

            item {
                val stageText = when (state.weaknessReport.recommendedDifficulty) {
                    "ZERO_START" -> "Pondasi Nol"
                    "FOUNDATION" -> "Pondasi"
                    "OLYMPIC_SPEED" -> "Speed Drill"
                    else -> "Standar"
                }
                BentoTile(modifier = Modifier.animateContentSize()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                SubjectDotLabel(label = currentQuiz.topicLabel, dotColor = LockInColors.Accent, modifier = Modifier.weight(1f, fill = false))
                                StatusPill("${elapsedQuizSec}d", fg = LockInColors.Muted, bg = LockInColors.SurfaceAlt)
                            }
                            Spacer(Modifier.width(6.dp))
                            PromptHeaderActionRow(
                                hasCanvasResult = lastCanvasResult != null,
                                onOpenCanvas = {
                                    vm.openScratchpad(currentQuiz.question) { res ->
                                        lastCanvasResult = res
                                    }
                                },
                                onRefresh = {
                                    val target = if (quizNodeId == "ADAPTIVE") null else quizNodeId
                                    currentQuiz = PracticeAndPromptGenerator.generateAdaptiveProblem(state.weaknessReport, target)
                                    quizAnswerInput = ""
                                    showSolution = false
                                    lastAnswerCorrect = null
                                    hintLevel = 0
                                    lastCanvasResult = null
                                }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill("Tahap: $stageText", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                            if (currentQuiz.hints.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(LockInColors.SurfaceAlt)
                                        .border(1.dp, LockInColors.Hairline, RoundedCornerShape(8.dp))
                                        .clickable {
                                            hintLevel = (hintLevel + 1).coerceAtMost(currentQuiz.hints.size)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    val nextLabel = when (hintLevel) {
                                        0 -> "Hint 1: Konsep"
                                        1 -> "Hint 2: Langkah Awal"
                                        2 -> "Hint 3: Versi Inggris"
                                        else -> "Semua Hint Terbuka"
                                    }
                                    Text(nextLabel, style = MaterialTheme.typography.labelSmall, color = LockInColors.Ink)
                                }
                            }
                        }

                        Text(currentQuiz.question, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)

                        if (currentQuiz.adaptiveTip.isNotBlank()) {
                            Text("Adaptif: ${currentQuiz.adaptiveTip}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        }

                        // Progressive 3-Level Hint Ladder
                        AnimatedVisibility(
                            visible = hintLevel > 0 && currentQuiz.hints.isNotEmpty(),
                            enter = fadeIn(tween(180, easing = EmilEaseOut)) + expandVertically(tween(200, easing = EmilEaseOut)),
                            exit = fadeOut(tween(120, easing = EmilEaseOut)) + shrinkVertically(tween(140, easing = EmilEaseOut))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LockInColors.Bg)
                                    .border(1.dp, LockInColors.Hairline, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("BANTUAN BERTAHAP ($hintLevel/${currentQuiz.hints.size})", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                currentQuiz.hints.take(hintLevel).forEachIndexed { i, h ->
                                    Text("${i + 1}. $h", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                                }
                            }
                        }

                        lastCanvasResult?.let { cv ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Canvas: ${cv.detectedStepsCount} baris · ${cv.efficiencyRating} · ${cv.workflowFeedback}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LockInColors.Muted
                                )
                                if (!cv.candidateAnswer.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(LockInColors.AccentBg)
                                            .border(1.dp, LockInColors.Accent.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                                            .clickable { quizAnswerInput = cv.candidateAnswer }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "Pakai jawaban Canvas: ${cv.candidateAnswer}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LockInColors.AccentHi,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = quizAnswerInput,
                            onValueChange = { quizAnswerInput = it },
                            label = { Text("Jawaban (angka, pecahan 3/2, atau ekspresi)") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidGlassPrimaryButton(
                                onClick = {
                                    val dur = elapsedQuizSec.coerceAtLeast(1)
                                    val ok = vm.submitPracticeAnswer(currentQuiz, quizAnswerInput, dur, lastCanvasResult)
                                    lastAnswerCorrect = ok
                                    showSolution = true
                                    if (ok) quizAnswerInput = ""
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Periksa", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                            }
                            LiquidGlassButton(
                                onClick = { showSolution = !showSolution },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (showSolution) "Tutup" else "Langkah", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (showSolution) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LockInColors.Bg)
                                    .border(1.dp, LockInColors.Hairline, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                currentQuiz.solutionSteps.forEach { step ->
                                    Text("* $step", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                                }
                                Spacer(Modifier.height(4.dp))
                                // Cross-Skill Bridge: Practice explaining this exact problem in English Speaking Lab
                                LiquidGlassButton(
                                    onClick = {
                                        currentOralMath = currentQuiz
                                        oralMode = 0
                                        showOralHints = true
                                        selectedTab = 1
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    PhosphorIcon(R.drawable.ic_mic, tint = LockInColors.AccentHi, size = 15.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Jelaskan Soal Ini di Speaking", color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    if (lastAnswerCorrect == false) {
                                        LiquidGlassButton(
                                            onClick = {
                                                // Drill same concept immediately to fix mistake pattern
                                                currentQuiz = PracticeAndPromptGenerator.generateAdaptiveProblem(state.weaknessReport, currentQuiz.nodeId)
                                                quizAnswerInput = ""
                                                showSolution = false
                                                lastAnswerCorrect = null
                                                hintLevel = if (isBeginnerStage) 1 else 0
                                                lastCanvasResult = null
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Ulang Pola Serupa", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                    }
                                    LiquidGlassPrimaryButton(
                                        onClick = {
                                            val target = if (quizNodeId == "ADAPTIVE") null else quizNodeId
                                            currentQuiz = PracticeAndPromptGenerator.generateAdaptiveProblem(state.weaknessReport, target)
                                            quizAnswerInput = ""
                                            showSolution = false
                                            lastAnswerCorrect = null
                                            hintLevel = 0
                                            lastCanvasResult = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Soal Berikutnya", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // TAB 3: ACADEMIC WRITING LAB (IELTS Task 2, IELTS Task 1, Research & Scholarship Writing)
            item {
                SegmentedPillBar(
                    options = listOf("IELTS T2", "IELTS T1", "Riset"),
                    selectedIndex = writingTrackIdx,
                    onSelect = { writingTrackIdx = it }
                )
            }

            item {
                val isZero = state.weaknessReport.recommendedDifficulty == "ZERO_START"
                val goalWords = if (isZero) activeWritingPrompt.starterWords else activeWritingPrompt.targetWords
                val liveWords = remember(writingDraft) {
                    Regex("[a-zA-Z0-9']+").findAll(writingDraft.trim()).count()
                }

                BentoTile(modifier = Modifier.animateContentSize()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectDotLabel(label = activeWritingPrompt.label, dotColor = LockInColors.ShortBreak, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(LockInColors.SurfaceAlt)
                                    .border(1.dp, LockInColors.Hairline, RoundedCornerShape(10.dp))
                                    .clickable {
                                        writingPromptIdx = (writingPromptIdx + 1) % trackPrompts.size
                                        writingDraft = ""
                                        lastWritingEval = null
                                        writingStartedAtMs = System.currentTimeMillis()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PhosphorIcon(R.drawable.ic_refresh, tint = LockInColors.Accent, size = 13.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("Topik Lain", style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
                            }
                        }

                        Text(activeWritingPrompt.prompt, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showWritingScaffold) "Sembunyikan Kerangka" else "Buka Kerangka & Frasa",
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.Accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { showWritingScaffold = !showWritingScaffold }
                                    .padding(vertical = 4.dp)
                            )
                            StatusPill(
                                text = "$liveWords / $goalWords kata" + if (isZero) " (Starter)" else "",
                                fg = if (liveWords >= goalWords) LockInColors.Good else LockInColors.Muted,
                                bg = if (liveWords >= goalWords) LockInColors.GoodBg else LockInColors.SurfaceAlt
                            )
                        }

                        AnimatedVisibility(
                            visible = showWritingScaffold,
                            enter = fadeIn(tween(180, easing = EmilEaseOut)) + expandVertically(tween(200, easing = EmilEaseOut)),
                            exit = fadeOut(tween(120, easing = EmilEaseOut)) + shrinkVertically(tween(140, easing = EmilEaseOut))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LockInColors.Bg)
                                    .border(1.dp, LockInColors.Hairline, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("STRUKTUR PARAGRAF", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                activeWritingPrompt.structureSlots.forEach { slot ->
                                    Text(slot, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text("Frasa Akademik (ketuk untuk sisipkan)", style = MaterialTheme.typography.labelSmall, color = LockInColors.ShortBreak)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    activeWritingPrompt.phraseBank.forEach { phrase ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(LockInColors.SurfaceAlt)
                                                .border(1.dp, LockInColors.Hairline, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    val sep = if (writingDraft.isBlank() || writingDraft.endsWith(" ") || writingDraft.endsWith("\n")) "" else " "
                                                    writingDraft += sep + phrase.removeSuffix("...") + " "
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(phrase, style = MaterialTheme.typography.labelSmall, color = LockInColors.Ink)
                                        }
                                    }
                                }
                                Text(
                                    text = "Contoh pembuka: ${activeWritingPrompt.modelOpening}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LockInColors.Muted
                                )
                            }
                        }

                        OutlinedTextField(
                            value = writingDraft,
                            onValueChange = { writingDraft = it },
                            label = { Text("Tulis paragraf / esai akademik (Bahasa Inggris)") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 6,
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidGlassButton(
                                onClick = {
                                    writingDraft = ""
                                    lastWritingEval = null
                                },
                                modifier = Modifier.weight(0.35f)
                            ) {
                                Text("Reset", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                            }
                            LiquidGlassPrimaryButton(
                                onClick = {
                                    val dur = ((System.currentTimeMillis() - writingStartedAtMs) / 1000L).toInt().coerceAtLeast(10)
                                    lastWritingEval = vm.submitAcademicWriting(activeWritingPrompt, writingDraft, dur)
                                },
                                enabled = writingDraft.isNotBlank(),
                                modifier = Modifier.weight(0.65f)
                            ) {
                                Text("Periksa Tulisan", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            lastWritingEval?.let { ev ->
                item {
                    BentoTile {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("DIAGNOSA ACADEMIC WRITING", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                StatusPill(
                                    text = "Band ~${ev.estimatedBand} · ${ev.overallScore}/100",
                                    fg = if (ev.passedTarget) LockInColors.Good else LockInColors.AccentHi,
                                    bg = if (ev.passedTarget) LockInColors.GoodBg else LockInColors.AccentBg
                                )
                            }
                            Text(
                                "${ev.wordCount} kata · ${ev.sentenceCount} kalimat · ${ev.paragraphCount} paragraf",
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.Muted
                            )

                            listOf(
                                "Task Response" to ev.taskScore,
                                "Coherence & Cohesion" to ev.cohesionScore,
                                "Lexical & Academic Tone" to ev.lexicalScore,
                                "Grammar Range" to ev.grammarScore
                            ).forEach { (label, score) ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(label, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                                        Text("$score/100", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                                    }
                                    LinearProgressIndicator(
                                        progress = { score / 100f },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                        color = LockInColors.Accent,
                                        trackColor = LockInColors.SurfaceAlt
                                    )
                                }
                            }

                            if (ev.subSkills.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text("AUDIT 8 SUB-SKILL PENULISAN", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                ev.subSkills.forEach { sub ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(LockInColors.Bg)
                                            .border(1.dp, LockInColors.Hairline, RoundedCornerShape(10.dp))
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(sub.title, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            Spacer(Modifier.width(6.dp))
                                            StatusPill(
                                                text = "${sub.status} · ${sub.metricLabel}",
                                                fg = when (sub.status) {
                                                    "KUAT" -> LockInColors.Good
                                                    "KURANG" -> LockInColors.Urgent
                                                    else -> LockInColors.AccentHi
                                                },
                                                bg = when (sub.status) {
                                                    "KUAT" -> LockInColors.GoodBg
                                                    "KURANG" -> LockInColors.UrgentBg
                                                    else -> LockInColors.AccentBg
                                                }
                                            )
                                        }
                                        Text(sub.diagnosis, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                                        if (sub.status != "KUAT") {
                                            Text("Cara perbaiki: ${sub.howToFix}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showTargetPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTargetPickerSheet = false },
            containerColor = LockInColors.Surface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Pilih Target Sesi", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                SegmentedPillBar(
                    options = listOf("MATH", "PHYSICS", "ENGLISH", "PROJECT", "CONTROL_ROBOTICS", "PERCEPTION_CV"),
                    selectedIndex = listOf("MATH", "PHYSICS", "ENGLISH", "PROJECT", "CONTROL_ROBOTICS", "PERCEPTION_CV").indexOf(selectedCategory).coerceAtLeast(0),
                    onSelect = { idx ->
                        selectedCategory = listOf("MATH", "PHYSICS", "ENGLISH", "PROJECT", "CONTROL_ROBOTICS", "PERCEPTION_CV")[idx]
                    }
                )
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedCategory == "PROJECT") {
                        items(state.projects, key = { it.id }) { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LockInColors.SurfaceAlt)
                                    .clickable {
                                        selectedTargetId = p.id
                                        selectedTargetTitle = p.title
                                        showTargetPickerSheet = false
                                    }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(p.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
                                Text("${p.loggedMinutes}m", style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
                            }
                        }
                    } else {
                        val list = state.masteryNodes.filter { it.pillar == selectedCategory }
                        items(list, key = { it.id }) { n ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LockInColors.SurfaceAlt)
                                    .clickable {
                                        selectedTargetId = n.id
                                        selectedTargetTitle = n.title
                                        showTargetPickerSheet = false
                                    }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(n.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
                                Text("${n.completedProblems}/${n.targetProblems}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PromptHeaderActionRow(
    hasCanvasResult: Boolean = false,
    onOpenCanvas: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (hasCanvasResult) LockInColors.AccentBg else LockInColors.SurfaceAlt)
                .border(
                    1.dp,
                    if (hasCanvasResult) LockInColors.Accent.copy(alpha = 0.45f) else LockInColors.Hairline,
                    RoundedCornerShape(10.dp)
                )
                .clickable { onOpenCanvas() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhosphorIcon(
                R.drawable.ic_pencil,
                tint = if (hasCanvasResult) LockInColors.AccentHi else LockInColors.Ink,
                size = 13.dp
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "Canvas",
                style = MaterialTheme.typography.labelMedium,
                color = if (hasCanvasResult) LockInColors.AccentHi else LockInColors.Ink
            )
        }
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LockInColors.SurfaceAlt)
                .border(1.dp, LockInColors.Hairline, RoundedCornerShape(10.dp))
                .clickable { onRefresh() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhosphorIcon(R.drawable.ic_refresh, tint = LockInColors.Accent, size = 13.dp)
            Spacer(Modifier.width(4.dp))
            Text("Acak", style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
        }
    }
}
