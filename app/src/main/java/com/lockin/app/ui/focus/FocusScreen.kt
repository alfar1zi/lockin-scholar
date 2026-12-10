package com.lockin.app.ui.focus

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.domain.AcademicWritingEvaluation
import com.lockin.app.domain.AcademicWritingEvaluator
import com.lockin.app.domain.AppBlockerRuleEvaluator
import com.lockin.app.domain.LearnerConfidence
import com.lockin.app.domain.MasteryLevel
import com.lockin.app.domain.PracticeAndPromptGenerator
import com.lockin.app.domain.PracticeProblem
import com.lockin.app.domain.WibTimeConverter
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.CalmBottomSheet
import com.lockin.app.ui.components.CalmProgressBar
import com.lockin.app.ui.components.EmilEaseOut
import com.lockin.app.ui.components.IosDisclosureRow
import com.lockin.app.ui.components.IosGroupDivider
import com.lockin.app.ui.components.IosInsetGroup
import com.lockin.app.ui.components.IosLargeHeader
import com.lockin.app.ui.components.IosSectionLabel
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalFocusOrb
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.QuietSubTabRow
import com.lockin.app.ui.components.ScratchpadAnalysisResult
import com.lockin.app.ui.components.SegmentedPillBar
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.SubjectDotLabel
import com.lockin.app.ui.components.warmSageSwitchColors
import com.lockin.app.ui.theme.LockInColors
import java.time.ZonedDateTime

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
    var pomodoroPhaseIdx by rememberSaveable { mutableIntStateOf(0) }
    var completedFocusCycles by rememberSaveable { mutableIntStateOf(0) }
    var selectedMinutes by rememberSaveable { mutableIntStateOf(50) }
    var selectedCategory by rememberSaveable { mutableStateOf("MATH") }
    var selectedTargetId by rememberSaveable { mutableStateOf("math_b1_algebra") }
    var selectedTargetTitle by rememberSaveable { mutableStateOf("Blok 1: Aljabar & Persamaan") }
    var showTargetPickerSheet by remember { mutableStateOf(false) }
    var lockSocialsExtraSession by rememberSaveable { mutableStateOf(false) }

    val focusNavReq by vm.focusNavRequest.collectAsState()
    val oralMeter by vm.oralMeterFlow.collectAsState()
    val lastPracticeEval by vm.lastPracticeEval.collectAsState()
    val lastLevelUpEvent by vm.lastLevelUpEvent.collectAsState()
    val aiCoachState by vm.aiCoachState.collectAsState()
    val hasAiKey = state.settings.geminiApiKey.isNotBlank()
    val bktById = remember(state.adaptivePlan.skillStates) {
        state.adaptivePlan.skillStates.associateBy { it.nodeId }
    }

    LaunchedEffect(state.timer.justFinishedPhase) {
        val finished = state.timer.justFinishedPhase ?: return@LaunchedEffect
        when (finished) {
            "DEEP_WORK", "ORAL_MATH" -> {
                completedFocusCycles += 1
                pomodoroPhaseIdx = if (completedFocusCycles % 3 == 0) 2 else 1
            }
            "SHORT_BREAK", "LONG_BREAK" -> {
                pomodoroPhaseIdx = 0
            }
        }
        vm.consumeFinishedTimerPhase()
    }

    // Speaking Lab state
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
    var showOralGuideSheet by remember { mutableStateOf(false) }
    var showAsrSheet by remember { mutableStateOf(false) }
    var showSpeakingAuditSheet by remember { mutableStateOf(false) }
    var inspectedRecording by remember { mutableStateOf<OralDrillRecordingEntity?>(null) }
    val transcriptState by vm.speechTranscript.collectAsState()
    val lastSpeakingAudit by vm.lastSpeakingAudit.collectAsState()
    val isRecording = oralMeter.isRecording
    var playingId by remember { mutableStateOf<String?>(null) }

    // Practice Quiz state (strictly gated by earned block & 4-level mastery ladder)
    var quizNodeId by rememberSaveable { mutableStateOf("ADAPTIVE") }
    var selectedQuizLevel by rememberSaveable { mutableIntStateOf(0) } // 0 = auto recommendedLevel
    var quizNonce by remember { mutableIntStateOf(0) }
    val resolvedQuizNodeId = remember(quizNodeId, state.adaptivePlan.skillStates) {
        val unlockedStem = state.adaptivePlan.skillStates.filter {
            it.prerequisitesMet && it.pillar in setOf("MATH", "PHYSICS")
        }
        if (quizNodeId != "ADAPTIVE" && unlockedStem.any { it.nodeId == quizNodeId }) {
            quizNodeId
        } else {
            val topStem = state.adaptivePlan.topFocusNode?.takeIf {
                it.prerequisitesMet && it.pillar in setOf("MATH", "PHYSICS")
            }
            topStem?.nodeId ?: unlockedStem.firstOrNull()?.nodeId ?: "math_b1_algebra"
        }
    }
    val activeQuizSkill = bktById[resolvedQuizNodeId]
    val maxUnlockedQuizLevel = (activeQuizSkill?.unlockedLevel ?: 1).coerceIn(1, 4)
    val effectiveQuizLevel = remember(selectedQuizLevel, maxUnlockedQuizLevel, activeQuizSkill?.recommendedLevel) {
        val rec = (activeQuizSkill?.recommendedLevel ?: 1).coerceIn(1, maxUnlockedQuizLevel)
        if (selectedQuizLevel in 1..maxUnlockedQuizLevel) selectedQuizLevel else rec
    }
    var currentQuiz by remember(resolvedQuizNodeId, effectiveQuizLevel, quizNonce) {
        mutableStateOf(
            PracticeAndPromptGenerator.generateAdaptiveProblem(
                report = state.weaknessReport,
                preferredNodeId = resolvedQuizNodeId,
                forcedLevel = effectiveQuizLevel
            )
        )
    }
    var quizStartedAtMs by remember(currentQuiz.id, quizNonce) { mutableLongStateOf(System.currentTimeMillis()) }
    var elapsedQuizSec by remember(currentQuiz.id, quizNonce) { mutableIntStateOf(0) }
    var quizAnswerInput by remember(currentQuiz.id, quizNonce) { mutableStateOf("") }
    var showSolutionSheet by remember { mutableStateOf(false) }
    var showHintSheet by remember { mutableStateOf(false) }
    var showQuizTopicSheet by remember { mutableStateOf(false) }
    var showWritingResetDialog by remember { mutableStateOf(false) }
    var reviewedQuiz by remember { mutableStateOf<PracticeProblem?>(null) }
    var hasSubmittedCurrentQuiz by remember(currentQuiz.id, quizNonce) { mutableStateOf(false) }
    var lastAnswerCorrect by remember(currentQuiz.id, quizNonce) { mutableStateOf<Boolean?>(null) }
    var quizConfidence by remember(currentQuiz.id, quizNonce) { mutableStateOf(LearnerConfidence.CONFIDENT) }
    // Hint counter ALWAYS starts cleanly at 0/3 for every new, reset, or changed problem!
    var hintLevel by remember(currentQuiz.id, quizNonce) { mutableIntStateOf(0) }
    var lastCanvasResult by remember(currentQuiz.id, quizNonce) { mutableStateOf<ScratchpadAnalysisResult?>(null) }
    var lastSubmittedSpeakingTx by remember { mutableStateOf("") }

    fun advanceToFreshQuiz(nextNodeId: String? = null, nextLevel: Int? = null) {
        if (nextNodeId != null) quizNodeId = nextNodeId
        if (nextLevel != null) selectedQuizLevel = nextLevel
        quizNonce++
        quizAnswerInput = ""
        lastAnswerCorrect = null
        hasSubmittedCurrentQuiz = false
        reviewedQuiz = null
        hintLevel = 0
        lastCanvasResult = null
        vm.clearLevelUpEvent()
        vm.clearAiCoach()
    }

    // Apply incoming deep-link navigation requests from Today or Mastery
    LaunchedEffect(focusNavReq?.nonce) {
        val req = focusNavReq ?: return@LaunchedEffect
        selectedTab = req.subTab.coerceIn(0, 3)
        req.oralMode?.let { oralMode = it.coerceIn(0, 2) }
        if (!req.nodeId.isNullOrBlank()) {
            selectedTargetId = req.nodeId
            if (req.subTab == 2) {
                val targetSkill = bktById[req.nodeId]
                if (targetSkill == null || targetSkill.prerequisitesMet) {
                    advanceToFreshQuiz(nextNodeId = req.nodeId, nextLevel = 0)
                } else {
                    vm.notifyMessage("Topik masih terkunci. ${targetSkill.nextLevelRequirementText}.")
                }
            }
        }
        if (!req.targetTitle.isNullOrBlank()) selectedTargetTitle = req.targetTitle
        if (!req.category.isNullOrBlank()) selectedCategory = req.category
        vm.clearFocusNavigation()
    }

    // Academic Writing Lab state
    var writingTrackIdx by rememberSaveable { mutableIntStateOf(0) }
    val writingTrackKey = listOf("IELTS_TASK2", "IELTS_TASK1", "RESEARCH")[writingTrackIdx]
    var writingPromptIdx by rememberSaveable(writingTrackIdx) { mutableIntStateOf(0) }
    val trackPrompts = remember(writingTrackKey) { AcademicWritingEvaluator.promptsForTrack(writingTrackKey) }
    val activeWritingPrompt = trackPrompts[writingPromptIdx % trackPrompts.size]
    var writingDraft by rememberSaveable(activeWritingPrompt.id) { mutableStateOf("") }
    var writingStartedAtMs by remember(activeWritingPrompt.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var showWritingGuideSheet by remember { mutableStateOf(false) }
    var showWritingAuditSheet by remember { mutableStateOf(false) }
    var lastWritingEval by remember(activeWritingPrompt.id) { mutableStateOf<AcademicWritingEvaluation?>(null) }

    val activeOralPromptText = when (oralMode) {
        0 -> currentOralMath.question
        1 -> currentIeltsSpeaking.prompt
        else -> currentInterview.prompt
    }
    val activeOralSubLabel = when (oralMode) {
        0 -> currentOralMath.topicLabel
        1 -> "${currentIeltsSpeaking.part} · ${currentIeltsSpeaking.topic}"
        else -> "Interview · ${currentInterview.category}"
    }
    val activeOralOutline = when (oralMode) {
        0 -> currentOralMath.speakingFrame
        1 -> currentIeltsSpeaking.prepOutline
        else -> currentInterview.speakingFrame
    }
    val activeOralBridges = when (oralMode) {
        1 -> currentIeltsSpeaking.bridgePhrases
        else -> ANTI_FILLER_BRIDGES
    }

    LaunchedEffect(selectedTab, currentQuiz.id, quizNonce) {
        if (selectedTab == 2) {
            quizStartedAtMs = System.currentTimeMillis() - (elapsedQuizSec * 1000L)
            while (true) {
                elapsedQuizSec = ((System.currentTimeMillis() - quizStartedAtMs) / 1000L).toInt().coerceAtLeast(0)
                kotlinx.coroutines.delay(1000L)
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 3) {
            writingStartedAtMs = System.currentTimeMillis()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            vm.stopOralPlayback()
            vm.stopEnglishTranscript()
            if (vm.oralMeterFlow.value.isRecording) {
                vm.discardOralRecording()
            }
        }
    }

    val recordMicPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.startOralRecording()
        } else {
            val appInfo = android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(appInfo) }
        }
    }

    val asrMicPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.startEnglishTranscript()
        } else {
            val appInfo = android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(appInfo) }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { IosLargeHeader(title = "Focus") }

        item {
            SegmentedPillBar(
                options = listOf("Timer", "Speaking", "Soal", "Writing"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }

        if (selectedTab == 0) {
            // TAB 0: ZEN MINIMALIST POMODORO TIMER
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

                val nowMinuteBucket = System.currentTimeMillis() / 60_000L
                val activeScheduleNow = remember(state.schedules, nowMinuteBucket) {
                    AppBlockerRuleEvaluator.findActiveStudyBlock(
                        state.schedules,
                        ZonedDateTime.now(WibTimeConverter.WIB_ZONE)
                    )
                }
                val inScheduledBlock = state.settings.blockDuringSchedule && activeScheduleNow != null
                val ringSubLabel = when {
                    activePhaseMode == "SHORT_BREAK" -> "Istirahat Pendek"
                    activePhaseMode == "LONG_BREAK" -> "Istirahat Panjang"
                    timer.isRunning && timer.isPaused -> "Dijeda"
                    timer.isRunning && !timer.blockApps -> "Belajar Tambahan"
                    timer.isRunning -> "Fokus Terkunci"
                    inScheduledBlock -> "Jam Belajar Aktif"
                    else -> "Belajar Bebas"
                }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    AnimatedVisibility(visible = !timer.isRunning) {
                        QuietSubTabRow(
                            options = listOf("Fokus", "Istirahat 5m", "Istirahat 15m"),
                            selectedIndex = pomodoroPhaseIdx,
                            onSelect = { pomodoroPhaseIdx = it }
                        )
                    }

                    BentoTile {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            OpalFocusOrb(
                                isActive = timer.isRunning,
                                progress = progress,
                                phaseMode = activePhaseMode,
                                centerLabel = String.format("%02d:%02d", displaySec / 60, displaySec % 60),
                                centerSub = ringSubLabel,
                                size = 226.dp
                            )
                            if (activePhaseMode != "SHORT_BREAK" && activePhaseMode != "LONG_BREAK") {
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(LockInColors.Bg)
                                        .border(0.75.dp, LockInColors.Hairline, RoundedCornerShape(50))
                                        .clickable(enabled = !timer.isRunning) { showTargetPickerSheet = true }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(LockInColors.Accent))
                                    Text(
                                        text = if (timer.isRunning) timer.title else selectedTargetTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LockInColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!timer.isRunning) {
                                        PhosphorIcon(R.drawable.ic_caret_right, tint = LockInColors.Subtle, size = 13.dp)
                                    }
                                }
                            }
                        }
                    }

                    if (!timer.isRunning) {
                        if (pomodoroPhaseIdx == 0) {
                            SegmentedPillBar(
                                options = listOf("15m", "25m", "50m", "90m"),
                                selectedIndex = listOf(15, 25, 50, 90).indexOf(selectedMinutes).coerceAtLeast(2),
                                onSelect = { idx -> selectedMinutes = listOf(15, 25, 50, 90)[idx] }
                            )
                            IosInsetGroup {
                                if (inScheduledBlock) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        PhosphorIcon(R.drawable.ic_shield_check, tint = LockInColors.AccentHi, size = 18.dp)
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "Jam Belajar Aktif (${activeScheduleNow?.title ?: "Jadwal"})",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = LockInColors.Ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "Sosmed diblokir otomatis selama jadwal berlangsung.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = LockInColors.Muted
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                                            Text(
                                                "Kunci Sosmed (Sesi Tambahan)",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = LockInColors.Ink
                                            )
                                            Text(
                                                if (lockSocialsExtraSession) "Sosmed dikunci selama sesi belajar tambahan ini."
                                                else "Di luar jam belajar, sosmed bebas saat belajar tambahan.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = LockInColors.Muted
                                            )
                                        }
                                        Switch(
                                            checked = lockSocialsExtraSession,
                                            onCheckedChange = { lockSocialsExtraSession = it },
                                            colors = warmSageSwitchColors()
                                        )
                                    }
                                }
                            }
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
                                // Only latch session-level block when user EXPLICITLY enabled extra-session lock outside a schedule.
                                // Inside a schedule, SCHEDULE_ACTIVE already locks and automatically releases when schedule ends.
                                val shouldLockApps = if (pomodoroPhaseIdx != 0) {
                                    false
                                } else {
                                    !inScheduledBlock && lockSocialsExtraSession
                                }
                                vm.startFocusSession(
                                    title = title,
                                    category = if (pomodoroPhaseIdx == 0) selectedCategory else "BREAK",
                                    linkedId = if (pomodoroPhaseIdx == 0) selectedTargetId else "",
                                    mode = mode,
                                    minutes = idleMinutes,
                                    blockApps = shouldLockApps
                                )
                                lockSocialsExtraSession = false
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            PhosphorIcon(R.drawable.ic_play, tint = LockInColors.OnAccent, size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    pomodoroPhaseIdx != 0 -> "Mulai Istirahat"
                                    inScheduledBlock || lockSocialsExtraSession -> "Mulai Fokus Terkunci"
                                    else -> "Mulai Belajar Tambahan"
                                },
                                color = LockInColors.OnAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidGlassButton(
                                onClick = { vm.pauseOrResumeTimer() },
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                PhosphorIcon(if (timer.isPaused) R.drawable.ic_play else R.drawable.ic_pause, tint = LockInColors.Ink, size = 16.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(if (timer.isPaused) "Lanjut" else "Jeda", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                            }
                            LiquidGlassButton(
                                onClick = {
                                    vm.stopTimer()
                                    lockSocialsExtraSession = false
                                },
                                modifier = Modifier.weight(1f).height(50.dp),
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
            // TAB 1: MINIMALIST SPEAKING STUDIO (Guides, ASR, and 8-Factor Audit open in clean sheets)
            item {
                QuietSubTabRow(
                    options = listOf("Oral STEM", "IELTS", "Interview"),
                    selectedIndex = oralMode,
                    onSelect = {
                        if (it != oralMode) {
                            vm.clearEnglishTranscript()
                            oralMode = it
                        }
                    }
                )
            }

            item {
                BentoTile(accentGlow = if (isRecording) LockInColors.Urgent else null) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SubjectDotLabel(label = activeOralSubLabel, dotColor = LockInColors.Accent)

                        Text(activeOralPromptText, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)

                        // Consistent labeled utility chips (clear disclosure chevron for sheets)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuietChip(
                                label = "Panduan",
                                active = false,
                                hasDisclosure = true,
                                onClick = { showOralGuideSheet = true }
                            )
                            QuietChip(
                                label = if (transcriptState.finalTranscript.isNotBlank()) "Transkrip ✓" else "Transkrip",
                                active = transcriptState.finalTranscript.isNotBlank(),
                                hasDisclosure = true,
                                onClick = { showAsrSheet = true }
                            )
                            QuietChip(
                                label = "Coretan",
                                active = false,
                                onClick = { vm.openScratchpad(activeOralPromptText) {} }
                            )
                            QuietChip(
                                label = "Acak",
                                active = false,
                                onClick = {
                                    vm.clearEnglishTranscript()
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

                        // Live Recording Waveform + Rotating Anti-Hmm Rescue Cue ONLY while recording
                        if (isRecording) {
                            AnimatedVisibility(
                                visible = oralMeter.isStallRescueActive || oralMeter.currentSilenceSec >= 2.0,
                                enter = fadeIn(tween(180, easing = EmilEaseOut)) + expandVertically(tween(200, easing = EmilEaseOut)),
                                exit = fadeOut(tween(120, easing = EmilEaseOut)) + shrinkVertically(tween(140, easing = EmilEaseOut))
                            ) {
                                val rescuePhrase = activeOralBridges[oralMeter.stallCueIndex % activeOralBridges.size]
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(LockInColors.ShortBreakBg)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = "Lanjutkan: \"$rescuePhrase\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LockInColors.Ink
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                oralMeter.waveformBars.forEach { bar ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height((bar * 34).dp.coerceAtLeast(3.dp))
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (oralMeter.currentSilenceSec >= 3.5) LockInColors.Urgent else LockInColors.Good)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${oralMeter.elapsedSec}d · ${oralMeter.currentRmsDb.toInt()} dB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LockInColors.Muted
                                )
                                StatusPill(
                                    text = oralMeter.liveSignalLabel,
                                    fg = if (oralMeter.liveSignalLabel == "TERDENGAR ✓") LockInColors.Good else LockInColors.Urgent,
                                    bg = if (oralMeter.liveSignalLabel == "TERDENGAR ✓") LockInColors.GoodBg else LockInColors.UrgentBg
                                )
                            }
                        }

                        LiquidGlassPrimaryButton(
                            onClick = {
                                if (!isRecording) {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) vm.startOralRecording() else recordMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    val type = when (oralMode) {
                                        0 -> "ORAL_MATH"
                                        1 -> "IELTS_SPEAKING"
                                        else -> "INTERVIEW"
                                    }
                                    lastSubmittedSpeakingTx = transcriptState.finalTranscript.trim()
                                    vm.clearAiCoach()
                                    vm.stopAndSaveOralRecording(
                                        promptTitle = activeOralPromptText,
                                        promptType = type,
                                        notes = activeOralSubLabel,
                                        transcript = transcriptState.finalTranscript,
                                        expectedNumericAnswer = if (oralMode == 0) currentOralMath.expectedNumericAnswer else null,
                                        solutionSteps = if (oralMode == 0) currentOralMath.solutionSteps else emptyList()
                                    )
                                }
                            },
                            destructive = isRecording,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            val labelInk = if (isRecording) LockInColors.Surface else LockInColors.OnAccent
                            PhosphorIcon(if (isRecording) R.drawable.ic_stop else R.drawable.ic_mic, tint = labelInk, size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isRecording) "Selesai Rekam" else "Mulai Rekam", color = labelInk, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Compact 1-Row Result Card -> taps open full 8-Factor Speaking Audit Sheet
            lastSpeakingAudit?.let { audit ->
                item {
                    IosInsetGroup {
                        IosDisclosureRow(
                            title = "Audit 8 Faktor Speaking",
                            subtitle = audit.summaryAdvice,
                            value = "Band ~${audit.estimatedBand}",
                            valueColor = LockInColors.AccentHi,
                            leadingIconRes = R.drawable.ic_mic,
                            onClick = { showSpeakingAuditSheet = true }
                        )
                    }
                }
            }

            // Compact Grouped History List (tap any recording for details/play/delete)
            if (state.oralRecordings.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IosSectionLabel("Riwayat Rekaman (${state.oralRecordings.size})")
                        IosInsetGroup {
                            state.oralRecordings.take(8).forEachIndexed { idx, rec ->
                                val ratingId = when (rec.selfRating) {
                                    "SMOOTH" -> "Lancar"
                                    "PAUSED_5S" -> "Jeda >5d"
                                    "NEEDS_POLISH" -> "Perlu Poles"
                                    else -> rec.selfRating
                                }
                                IosDisclosureRow(
                                    title = rec.promptTitle,
                                    subtitle = "${rec.durationSeconds}d · $ratingId",
                                    value = if (rec.filePath.isNotBlank()) "Putar" else "Kalibrasi",
                                    valueColor = LockInColors.Accent,
                                    leadingDotColor = if (rec.selfRating == "SMOOTH") LockInColors.Good else LockInColors.Amber,
                                    onClick = { inspectedRecording = rec }
                                )
                                if (idx < minOf(state.oralRecordings.size, 8) - 1) {
                                    IosGroupDivider(startIndent = 36.dp)
                                }
                            }
                        }
                    }
                }
            }
        } else if (selectedTab == 2) {
            // TAB 2: MINIMALIST PROBLEM STUDIO (Topic Picker, Hints & Step Solutions in clean sheets)
            item {
                val selectedTopicLabel = if (quizNodeId == "ADAPTIVE") {
                    "Adaptif"
                } else {
                    state.masteryNodes.firstOrNull { it.id == quizNodeId }?.title?.substringBefore(":") ?: "Adaptif"
                }
                BentoTile {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QuietChip(
                                label = "Topik: $selectedTopicLabel",
                                active = quizNodeId != "ADAPTIVE",
                                hasDisclosure = true,
                                onClick = { showQuizTopicSheet = true }
                            )
                            Text("${elapsedQuizSec} dtk", style = MaterialTheme.typography.labelMedium, color = LockInColors.Subtle)
                        }

                        // Progressive 4-Level Gated Difficulty Bar (Lv 1 -> Lv 2 -> Lv 3 Tricky -> Lv 4 Master)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MasteryLevel.entries.forEach { lvl ->
                                val isUnlocked = lvl.level <= maxUnlockedQuizLevel
                                val isSelected = lvl.level == effectiveQuizLevel
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                isSelected -> LockInColors.Accent
                                                isUnlocked -> LockInColors.AccentBg
                                                else -> LockInColors.SurfaceAlt
                                            }
                                        )
                                        .clickable {
                                            if (isUnlocked) {
                                                advanceToFreshQuiz(nextLevel = lvl.level)
                                            } else {
                                                vm.notifyMessage(
                                                    "Terkunci (${lvl.fullLabel}). ${activeQuizSkill?.nextLevelRequirementText ?: "Selesaikan level sebelumnya dulu."}"
                                                )
                                            }
                                        }
                                        .padding(vertical = 7.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isUnlocked) {
                                        PhosphorIcon(R.drawable.ic_lock, tint = LockInColors.Subtle, size = 11.dp)
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = lvl.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isSelected -> LockInColors.OnAccent
                                            isUnlocked -> LockInColors.AccentHi
                                            else -> LockInColors.Subtle
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        activeQuizSkill?.let { sk ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when {
                                            sk.needsConceptIntro -> "Mode Fondasi Nol (Belum Pernah) · Ketuk Hint kapan saja bila butuh panduan"
                                            sk.hasHiddenMisconception -> "Miskonsepsi terdeteksi · Cek tanda & rumus perlahan"
                                            sk.confidenceGapDetected -> "Confidence Gap · Latih 2 soal tanpa Hint biar makin pede"
                                            sk.remedialModeActive -> "Mode Remedial · Kuatkan pondasi dulu"
                                            else -> sk.nextLevelRequirementText
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (sk.remedialModeActive || sk.hasHiddenMisconception || sk.needsConceptIntro) LockInColors.Amber else LockInColors.Muted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (sk.unlockedLevel < 4) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${sk.levelProgressCorrect}/${sk.levelTargetCorrect}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LockInColors.AccentHi,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                CalmProgressBar(
                                    progress = if (sk.levelTargetCorrect > 0) (sk.levelProgressCorrect.toFloat() / sk.levelTargetCorrect.toFloat()).coerceIn(0f, 1f) else 1f,
                                    color = if (sk.remedialModeActive) LockInColors.Amber else LockInColors.Accent
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectDotLabel(label = currentQuiz.topicLabel, dotColor = LockInColors.Accent, modifier = Modifier.weight(1f))
                            StatusPill(text = currentQuiz.examTag.substringBefore(" · "), fg = LockInColors.Muted, bg = LockInColors.SurfaceAlt)
                        }

                        Text(currentQuiz.question, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuietChip(
                                label = if (lastCanvasResult != null) "Coretan ✓" else "Coretan",
                                active = lastCanvasResult != null,
                                onClick = {
                                    vm.openScratchpad(
                                        prompt = currentQuiz.question,
                                        problemKey = currentQuiz.id,
                                        expectedAnswer = currentQuiz.expectedNumericAnswer?.toString() ?: currentQuiz.acceptedTextAnswers.firstOrNull(),
                                        solutionSteps = currentQuiz.solutionSteps
                                    ) { res -> lastCanvasResult = res }
                                }
                            )
                            if (currentQuiz.hints.isNotEmpty()) {
                                QuietChip(
                                    label = "Hint $hintLevel/${currentQuiz.hints.size}",
                                    active = hintLevel > 0,
                                    hasDisclosure = true,
                                    onClick = {
                                        if (hintLevel == 0) hintLevel = 1
                                        showHintSheet = true
                                    }
                                )
                            }
                            QuietChip(
                                label = "Acak",
                                active = false,
                                onClick = { advanceToFreshQuiz() }
                            )
                        }

                        lastCanvasResult?.let { cr ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                cr.candidateAnswer?.takeIf { it.isNotBlank() }?.let { cand ->
                                    QuietChip(
                                        label = "Pakai hasil coretan: $cand",
                                        active = true,
                                        onClick = { quizAnswerInput = cand }
                                    )
                                }
                                if (cr.stepAuditSummary.isNotBlank()) {
                                    Text(
                                        text = "Coretan: ${cr.stepAuditSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LockInColors.AccentHi
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = quizAnswerInput,
                            onValueChange = {
                                quizAnswerInput = it
                                if (it.isNotBlank() && quizConfidence == LearnerConfidence.NO_CLUE) {
                                    quizConfidence = LearnerConfidence.UNSURE
                                }
                            },
                            label = { Text("Jawaban") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        // Quick Math & Logic Symbol Bar for clean mobile entry
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("-", "/", "^", "sqrt(", "~", "->", "<=").forEach { sym ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(LockInColors.SurfaceAlt)
                                        .border(0.75.dp, LockInColors.Hairline, RoundedCornerShape(8.dp))
                                        .clickable { quizAnswerInput += sym }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(sym, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // Calm 3-pill confidence / zero-clue selector so the engine detects "tahu tapi ga pede" & "no clue"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                LearnerConfidence.CONFIDENT to "Yakin",
                                LearnerConfidence.UNSURE to "Ragu / Ga Pede",
                                LearnerConfidence.NO_CLUE to "No Clue"
                            ).forEach { (conf, label) ->
                                val selected = quizConfidence == conf
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) LockInColors.AccentBg else LockInColors.Bg)
                                        .border(
                                            0.75.dp,
                                            if (selected) LockInColors.Accent else LockInColors.Hairline,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            quizConfidence = conf
                                            if (conf == LearnerConfidence.NO_CLUE) quizAnswerInput = ""
                                        }
                                        .padding(vertical = 7.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) LockInColors.AccentHi else LockInColors.Muted,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidGlassButton(
                                onClick = {
                                    if (hasSubmittedCurrentQuiz) {
                                        showSolutionSheet = true
                                    } else {
                                        if (hintLevel == 0) hintLevel = 1
                                        showHintSheet = true
                                    }
                                },
                                modifier = Modifier.weight(0.42f).height(48.dp)
                            ) {
                                Text(
                                    text = if (hasSubmittedCurrentQuiz) "Pembahasan" else "Konsep",
                                    color = LockInColors.Ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            LiquidGlassPrimaryButton(
                                onClick = {
                                    if (hasSubmittedCurrentQuiz) {
                                        advanceToFreshQuiz()
                                    } else {
                                        val dur = elapsedQuizSec.coerceAtLeast(1)
                                        // Snapshot currentQuiz BEFORE submitting so level-up/remedial never swaps Pembahasan underneath!
                                        reviewedQuiz = currentQuiz
                                        hasSubmittedCurrentQuiz = true
                                        vm.clearAiCoach()
                                        val ok = vm.submitPracticeAnswer(
                                            problem = currentQuiz,
                                            userAnswer = quizAnswerInput,
                                            durationSeconds = dur,
                                            canvasAnalysis = lastCanvasResult,
                                            confidence = quizConfidence,
                                            hintsUsed = hintLevel
                                        )
                                        lastAnswerCorrect = ok
                                        showSolutionSheet = true
                                    }
                                },
                                enabled = hasSubmittedCurrentQuiz || quizAnswerInput.isNotBlank() || quizConfidence == LearnerConfidence.NO_CLUE,
                                modifier = Modifier.weight(0.58f).height(48.dp)
                            ) {
                                Text(
                                    text = when {
                                        hasSubmittedCurrentQuiz -> "Soal Berikutnya"
                                        quizConfidence == LearnerConfidence.NO_CLUE && quizAnswerInput.isBlank() -> "Catat No Clue & Pelajari"
                                        else -> "Periksa"
                                    },
                                    color = LockInColors.OnAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // TAB 3: DISTRACTION-FREE ACADEMIC WRITING PAD (Scaffold & 8-Factor Audit in sheets)
            item {
                QuietSubTabRow(
                    options = listOf("IELTS T2", "IELTS T1", "Riset"),
                    selectedIndex = writingTrackIdx,
                    onSelect = { writingTrackIdx = it }
                )
            }

            item {
                val writingAttempts = remember(state.practiceAttempts) {
                    state.practiceAttempts.filter { it.nodeId in setOf("eng_academic_writing", "eng_writing_academic") }
                }
                val isZero = writingAttempts.isEmpty()
                val goalWords = if (isZero) activeWritingPrompt.starterWords else activeWritingPrompt.targetWords
                val liveWords = remember(writingDraft) {
                    Regex("[a-zA-Z0-9']+").findAll(writingDraft.trim()).count()
                }

                BentoTile {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectDotLabel(label = activeWritingPrompt.label, dotColor = LockInColors.ShortBreak, modifier = Modifier.weight(1f))
                            Text(
                                text = "$liveWords / $goalWords kata",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (liveWords >= goalWords) LockInColors.Good else LockInColors.Muted,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Text(activeWritingPrompt.prompt, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuietChip(
                                label = "Kerangka & Frasa",
                                active = false,
                                hasDisclosure = true,
                                onClick = { showWritingGuideSheet = true }
                            )
                            QuietChip(
                                label = "Acak",
                                active = false,
                                onClick = {
                                    writingPromptIdx = (writingPromptIdx + 1) % trackPrompts.size
                                    writingStartedAtMs = System.currentTimeMillis()
                                    vm.clearAiCoach()
                                }
                            )
                        }

                        OutlinedTextField(
                            value = writingDraft,
                            onValueChange = { writingDraft = it },
                            label = { Text("Tulis dalam Bahasa Inggris...") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 6,
                            shape = RoundedCornerShape(14.dp)
                        )

                        if (liveWords in 1..9) {
                            Text(
                                text = "Tulis minimal 10 kata dulu agar analisis 8 sub-skill akurat.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LockInColors.Muted
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidGlassButton(
                                onClick = {
                                    if (writingDraft.isNotBlank()) {
                                        showWritingResetDialog = true
                                    } else {
                                        lastWritingEval = null
                                    }
                                },
                                modifier = Modifier.weight(0.35f).height(48.dp)
                            ) {
                                Text("Reset", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                            }
                            LiquidGlassPrimaryButton(
                                onClick = {
                                    val dur = ((System.currentTimeMillis() - writingStartedAtMs) / 1000L).toInt().coerceAtLeast(10)
                                    vm.clearAiCoach()
                                    lastWritingEval = vm.submitAcademicWriting(activeWritingPrompt, writingDraft, dur)
                                    writingStartedAtMs = System.currentTimeMillis()
                                    showWritingAuditSheet = true
                                },
                                enabled = liveWords >= 10,
                                modifier = Modifier.weight(0.65f).height(48.dp)
                            ) {
                                Text("Periksa Tulisan", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Compact 1-Row Result Card -> taps open full 8-Factor Writing Audit Sheet
            lastWritingEval?.let { ev ->
                item {
                    IosInsetGroup {
                        IosDisclosureRow(
                            title = "Audit 8 Sub-Skill Writing",
                            subtitle = "${ev.wordCount} kata · ${ev.sentenceCount} kalimat · ${ev.overallScore}/100",
                            value = "Band ~${ev.estimatedBand}",
                            valueColor = LockInColors.AccentHi,
                            leadingIconRes = R.drawable.ic_file_text,
                            onClick = { showWritingAuditSheet = true }
                        )
                    }
                }
            }
        }
    }

    // SHEET 1: Timer Target Picker
    if (showTargetPickerSheet) {
        CalmBottomSheet(
            onDismissRequest = { showTargetPickerSheet = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Pilih Target Sesi", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                val cats = listOf("MATH", "PHYSICS", "ENGLISH", "PROJECT")
                var pickerCategory by remember { mutableStateOf(selectedCategory) }
                SegmentedPillBar(
                    options = listOf("Math", "Fisika", "Inggris", "Proyek"),
                    selectedIndex = cats.indexOf(pickerCategory).coerceAtLeast(0),
                    onSelect = { idx -> pickerCategory = cats[idx] }
                )
                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (pickerCategory == "PROJECT") {
                        items(state.projects, key = { it.id }) { p ->
                            IosDisclosureRow(
                                title = p.title,
                                value = "${p.loggedMinutes}m",
                                leadingDotColor = LockInColors.ShortBreak,
                                onClick = {
                                    selectedCategory = "PROJECT"
                                    selectedTargetId = p.id
                                    selectedTargetTitle = p.title
                                    showTargetPickerSheet = false
                                }
                            )
                        }
                    } else {
                        val list = state.masteryNodes.filter { it.pillar == pickerCategory }
                        items(list, key = { it.id }) { n ->
                            val sk = bktById[n.id]
                            val locked = sk != null && !sk.prerequisitesMet
                            IosDisclosureRow(
                                title = n.title.substringBefore(" ("),
                                subtitle = if (locked) sk?.nextLevelRequirementText else sk?.let { MasteryLevel.fromLevel(it.unlockedLevel).fullLabel },
                                value = if (locked) "Terkunci" else "${n.completedProblems}/${n.targetProblems}",
                                valueColor = if (locked) LockInColors.Subtle else LockInColors.AccentHi,
                                leadingDotColor = if (locked) null else LockInColors.Accent,
                                leadingIconRes = if (locked) R.drawable.ic_lock else null,
                                muted = locked,
                                onClick = {
                                    if (locked) {
                                        vm.notifyMessage("Blok terkunci. ${sk?.nextLevelRequirementText ?: "Selesaikan blok sebelumnya dulu."}")
                                    } else {
                                        selectedCategory = pickerCategory
                                        selectedTargetId = n.id
                                        selectedTargetTitle = n.title
                                        showTargetPickerSheet = false
                                    }
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // SHEET 2: Speaking Structure & Anti-Hmm Guide
    if (showOralGuideSheet) {
        CalmBottomSheet(
            onDismissRequest = { showOralGuideSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Kerangka Bicara", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                activeOralOutline.forEach { step ->
                    Text(step, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                }
                if (oralMode == 2 && currentInterview.keyPointsToHit.isNotEmpty()) {
                    IosSectionLabel("Poin Inti")
                    currentInterview.keyPointsToHit.forEach { pt ->
                        Text("• $pt", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                    }
                }
                IosSectionLabel("Frasa Jembatan (Pengganti 'hmm / eee')")
                activeOralBridges.forEach { phrase ->
                    Text("• \"$phrase\"", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 3: Optional English ASR Transcript
    if (showAsrSheet) {
        CalmBottomSheet(
            onDismissRequest = {
                vm.stopEnglishTranscript()
                showAsrSheet = false
            }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Transkrip Inggris (ASR)", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                Text(
                    "Opsional: tangkap atau ketik teks ucapan Bahasa Inggris agar audit isi, transisi, dan filler verbal ikut dinilai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LockInColors.Muted
                )
                if (transcriptState.statusNote.isNotBlank()) {
                    Text(
                        text = transcriptState.statusNote,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (transcriptState.isListening) LockInColors.AccentHi else LockInColors.Muted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidGlassPrimaryButton(
                        onClick = {
                            if (transcriptState.isListening) {
                                vm.stopEnglishTranscript()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) vm.startEnglishTranscript() else asrMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = !isRecording,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (transcriptState.isListening) "Stop ASR" else "Tangkap Ucapan",
                            color = LockInColors.OnAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (transcriptState.finalTranscript.isNotBlank()) {
                        LiquidGlassButton(onClick = { vm.clearEnglishTranscript() }) {
                            Text("Hapus", color = LockInColors.Muted)
                        }
                    }
                }
                if (transcriptState.livePartialText.isNotBlank()) {
                    Text(transcriptState.livePartialText, style = MaterialTheme.typography.bodyMedium, color = LockInColors.AccentHi)
                }
                OutlinedTextField(
                    value = transcriptState.finalTranscript,
                    onValueChange = { vm.updateManualTranscript(it) },
                    label = { Text("Teks ucapan Inggris") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 4: Full 8-Factor Speaking Audit
    if (showSpeakingAuditSheet && lastSpeakingAudit != null) {
        val audit = lastSpeakingAudit!!
        CalmBottomSheet(
            onDismissRequest = { showSpeakingAuditSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Audit 8 Faktor Speaking", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill("Band ~${audit.estimatedBand} · ${audit.overallScore}/100")
                }
                Text(audit.summaryAdvice, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                if (audit.microInefficiencies.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.SurfaceAlt)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Detail Halus (Bisa Lebih Efektif)", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                        audit.microInefficiencies.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                }
                if (audit.targetBandRoadmap.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.AccentBg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Target Band Roadmap", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                        audit.targetBandRoadmap.forEach { step ->
                            Text("-> $step", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                }
                audit.subSkills.forEach { sub ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.Bg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(sub.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
                            StatusPill(
                                text = sub.metricLabel,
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
                        Text(sub.diagnosis, style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                        if (sub.status != "KUAT") {
                            Text("Perbaikan: ${sub.howToFix}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                        }
                    }
                }
                LiquidGlassButton(
                    onClick = {
                        vm.runAiSpeakingCritique(
                            promptTitle = activeOralPromptText,
                            transcript = lastSubmittedSpeakingTx.ifBlank { transcriptState.finalTranscript },
                            audit = audit
                        )
                    },
                    enabled = !aiCoachState.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PhosphorIcon(R.drawable.ic_sparkles, tint = LockInColors.AccentHi, size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            aiCoachState.isLoading && aiCoachState.activeContext == "SPEAKING" -> "Membedah Speaking (Gemini 2.5 Flash)..."
                            hasAiKey -> "Bedah Diksi & Rewrite Band 7.5+ (AI Coach)"
                            else -> "Aktifkan AI Coach di Recap untuk Bedah Diksi"
                        },
                        color = LockInColors.Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (aiCoachState.activeContext == "SPEAKING") {
                    aiCoachState.responseText?.takeIf { it.isNotBlank() }?.let { aiText ->
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LockInColors.AccentBg).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Bedah AI Coach (Gemini 2.5 Flash)", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.Bold)
                            Text(aiText, style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                    aiCoachState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = LockInColors.Urgent)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 5: Inspected Recording Detail
    inspectedRecording?.let { rec ->
        val ratingLabel = when (rec.selfRating) {
            "SMOOTH" -> "Lancar"
            "PAUSED_5S" -> "Jeda >5d"
            "NEEDS_POLISH" -> "Perlu Poles"
            else -> rec.selfRating
        }
        CalmBottomSheet(
            onDismissRequest = {
                vm.stopOralPlayback()
                playingId = null
                inspectedRecording = null
            }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(ratingLabel)
                    Text("${rec.durationSeconds}d · Struk ${rec.structureScore} · F0 ${rec.pitchVarianceHz.toInt()}Hz", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                }
                Text(rec.promptTitle, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                if (rec.weaknessTags.isNotBlank()) {
                    Text(rec.weaknessTags, style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi)
                }
                if (rec.coachingAdvice.isNotBlank()) {
                    Text(rec.coachingAdvice, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (rec.filePath.isNotBlank()) {
                        LiquidGlassPrimaryButton(
                            onClick = {
                                if (playingId == rec.id) {
                                    vm.stopOralPlayback()
                                    playingId = null
                                } else {
                                    playingId = rec.id
                                    vm.playOralRecording(rec.filePath) { playingId = null }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (playingId == rec.id) "Stop" else "Putar", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    LiquidGlassButton(
                        onClick = {
                            if (playingId == rec.id) playingId = null
                            vm.deleteOralRecording(rec)
                            inspectedRecording = null
                        },
                        tint = LockInColors.Urgent,
                        modifier = Modifier.weight(0.5f)
                    ) {
                        Text("Hapus", color = LockInColors.Urgent, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 6: Progressive 3-Level Hint Ladder (Level-aware, zero answer leak, zero Oral English leak!)
    if (showHintSheet && currentQuiz.hints.isNotEmpty()) {
        CalmBottomSheet(
            onDismissRequest = { showHintSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Panduan & Hint (${currentQuiz.levelLabel.substringBefore(" · ")})", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill("$hintLevel / ${currentQuiz.hints.size}")
                }
                currentQuiz.hints.take(hintLevel.coerceAtLeast(1)).forEachIndexed { i, h ->
                    val tierTitle = when (i) {
                        0 -> "Hint 1 · Konsep & Rumus"
                        1 -> "Hint 2 · Setup Langkah Pertama"
                        else -> "Hint 3 · Cek Jebakan & Verifikasi"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.Bg)
                            .padding(12.dp)
                    ) {
                        Text(tierTitle, style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(h, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                    }
                }
                if (hintLevel < currentQuiz.hints.size) {
                    LiquidGlassPrimaryButton(
                        onClick = { hintLevel = (hintLevel + 1).coerceAtMost(currentQuiz.hints.size) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Buka Hint ${hintLevel + 1} / ${currentQuiz.hints.size}", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
                LiquidGlassButton(
                    onClick = {
                        vm.runAiSocraticHint(
                            problem = currentQuiz,
                            userDraft = quizAnswerInput,
                            ocrText = lastCanvasResult?.recognizedText.orEmpty()
                        )
                    },
                    enabled = !aiCoachState.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PhosphorIcon(R.drawable.ic_sparkles, tint = LockInColors.AccentHi, size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            aiCoachState.isLoading && aiCoachState.activeContext == "HINT" -> "Menyiapkan panduan Sokratik..."
                            hasAiKey -> "Panduan Sokratik Personal (AI Coach)"
                            else -> "Aktifkan AI Coach di Recap untuk Tutor Sokratik"
                        },
                        color = LockInColors.Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (aiCoachState.activeContext == "HINT") {
                    aiCoachState.responseText?.takeIf { it.isNotBlank() }?.let { aiText ->
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LockInColors.AccentBg).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Tutor Sokratik (Tanpa Bocor Jawaban)", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.Bold)
                            Text(aiText, style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                    aiCoachState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = LockInColors.Urgent)
                    }
                }
                if (!hasSubmittedCurrentQuiz) {
                    LiquidGlassButton(
                        onClick = {
                            val dur = elapsedQuizSec.coerceAtLeast(1)
                            reviewedQuiz = currentQuiz
                            hasSubmittedCurrentQuiz = true
                            val ok = vm.submitPracticeAnswer(
                                problem = currentQuiz,
                                userAnswer = "",
                                durationSeconds = dur,
                                canvasAnalysis = lastCanvasResult,
                                confidence = LearnerConfidence.NO_CLUE,
                                hintsUsed = hintLevel
                            )
                            lastAnswerCorrect = ok
                            showHintSheet = false
                            showSolutionSheet = true
                        },
                        tint = LockInColors.Muted,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Menyerah & Buka Pembahasan Penuh", color = LockInColors.Muted, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 7: Quiz Solution & Next Drill (pinned to reviewedQuiz snapshot so level-up NEVER swaps pembahasan mid-read!)
    if (showSolutionSheet) {
        val displayQuiz = reviewedQuiz ?: currentQuiz
        CalmBottomSheet(
            onDismissRequest = { showSolutionSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pembahasan", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    lastAnswerCorrect?.let { ok ->
                        val quadLabel = when (lastPracticeEval?.confidenceQuad) {
                            "RAGU_TAPI_BENAR" -> "Benar (Kurang Pede)"
                            "YAKIN_TAPI_SALAH" -> "Miskonsepsi"
                            "BELUM_PERNAH" -> "Fondasi Nol"
                            "KOSONG" -> "Belum Dijawab"
                            else -> if (ok) "Benar" else "Perlu Ulang"
                        }
                        StatusPill(
                            text = quadLabel,
                            fg = if (ok) LockInColors.Good else LockInColors.Urgent,
                            bg = if (ok) LockInColors.GoodBg else LockInColors.UrgentBg
                        )
                    }
                }
                Text(displayQuiz.question, style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                lastLevelUpEvent?.let { evUp ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.AccentBg)
                            .border(1.dp, LockInColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(evUp.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.Bold)
                        Text(evUp.detail, style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        if (!evUp.unlockedNodeId.isNullOrBlank()) {
                            LiquidGlassPrimaryButton(
                                onClick = {
                                    val nextLvl = if (evUp.unlockedNodeId == resolvedQuizNodeId) (evUp.unlockedLevel ?: 0) else 1
                                    advanceToFreshQuiz(nextNodeId = evUp.unlockedNodeId, nextLevel = nextLvl)
                                    showSolutionSheet = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (evUp.unlockedNodeId == resolvedQuizNodeId) "Lanjut ke Lv ${evUp.unlockedLevel ?: maxUnlockedQuizLevel}" else "Mulai Blok Baru (Lv 1)",
                                    color = LockInColors.OnAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                lastPracticeEval?.takeIf { lastAnswerCorrect != null }?.let { ev ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (ev.isCorrect) LockInColors.GoodBg else LockInColors.UrgentBg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (ev.errorTag.isNotBlank()) {
                            Text(
                                text = "Diagnosis: ${ev.errorTag.replace('_', ' ')}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (ev.isCorrect) LockInColors.Good else LockInColors.Urgent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(ev.diagnosticFeedback, style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        if (ev.processInefficiencies.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Catatan Detail Proses:",
                                style = MaterialTheme.typography.labelSmall,
                                color = LockInColors.AccentHi,
                                fontWeight = FontWeight.SemiBold
                            )
                            ev.processInefficiencies.forEach { pNote ->
                                Text("• $pNote", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                            }
                        }
                        if (ev.nextTargetPrescription.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Aksi Berikutnya: ${ev.nextTargetPrescription}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LockInColors.Muted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                displayQuiz.solutionSteps.forEachIndexed { idx, step ->
                    Text("${idx + 1}. $step", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                }
                lastCanvasResult?.let { cr ->
                    LiquidGlassButton(
                        onClick = {
                            vm.runAiCanvasAudit(
                                problemPrompt = displayQuiz.question,
                                expectedAnswer = displayQuiz.expectedNumericAnswer?.toString() ?: displayQuiz.acceptedTextAnswers.firstOrNull(),
                                solutionSteps = displayQuiz.solutionSteps,
                                userAnswer = quizAnswerInput.ifBlank { cr.candidateAnswer.orEmpty() },
                                ocrText = cr.recognizedText,
                                pngBytes = cr.renderedPngBytes
                            )
                        },
                        enabled = !aiCoachState.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PhosphorIcon(R.drawable.ic_sparkles, tint = LockInColors.AccentHi, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                aiCoachState.isLoading && aiCoachState.activeContext == "CANVAS" -> "Membedah coretan (AI Vision)..."
                                hasAiKey -> "Bedah Coretan Canvas Baris demi Baris (AI Vision)"
                                else -> "Aktifkan AI Vision di Recap untuk Bedah Coretan"
                            },
                            color = LockInColors.Ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (aiCoachState.activeContext == "CANVAS") {
                        aiCoachState.responseText?.takeIf { it.isNotBlank() }?.let { aiText ->
                            Column(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LockInColors.AccentBg).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Audit Coretan AI Vision", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.Bold)
                                Text(aiText, style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                            }
                        }
                        aiCoachState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = LockInColors.Urgent)
                        }
                    }
                }
                LiquidGlassButton(
                    onClick = {
                        currentOralMath = displayQuiz
                        oralMode = 0
                        showSolutionSheet = false
                        selectedTab = 1
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PhosphorIcon(R.drawable.ic_mic, tint = LockInColors.AccentHi, size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Jelaskan di Speaking", color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (lastAnswerCorrect == false) {
                        LiquidGlassButton(
                            onClick = {
                                advanceToFreshQuiz(nextNodeId = displayQuiz.nodeId)
                                showSolutionSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ulang Pola", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    LiquidGlassPrimaryButton(
                        onClick = {
                            advanceToFreshQuiz()
                            showSolutionSheet = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Soal Berikutnya", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 8: Writing Structure & Phrasebank
    if (showWritingGuideSheet) {
        CalmBottomSheet(
            onDismissRequest = { showWritingGuideSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Kerangka & Frasa Akademik", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                activeWritingPrompt.structureSlots.forEach { slot ->
                    Text(slot, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                }
                IosSectionLabel("Ketuk Frasa untuk Sisipkan")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeWritingPrompt.phraseBank.forEach { phrase ->
                        QuietChip(
                            label = phrase,
                            active = false,
                            onClick = {
                                val sep = if (writingDraft.isBlank() || writingDraft.endsWith(" ") || writingDraft.endsWith("\n")) "" else " "
                                writingDraft += sep + phrase.removeSuffix("...") + " "
                                showWritingGuideSheet = false
                            }
                        )
                    }
                }
                Text("Contoh pembuka: ${activeWritingPrompt.modelOpening}", style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 9: Full 8-Factor Academic Writing Audit
    if (showWritingAuditSheet && lastWritingEval != null) {
        val ev = lastWritingEval!!
        CalmBottomSheet(
            onDismissRequest = { showWritingAuditSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Audit 8 Sub-Skill Writing", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill("Band ~${ev.estimatedBand} · ${ev.overallScore}/100")
                }
                Text("${ev.wordCount} kata · ${ev.sentenceCount} kalimat · ${ev.paragraphCount} paragraf", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)

                listOf(
                    "Task Response" to ev.taskScore,
                    "Coherence & Cohesion" to ev.cohesionScore,
                    "Lexical & Tone" to ev.lexicalScore,
                    "Grammar Range" to ev.grammarScore
                ).forEach { (label, score) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                            Text("$score/100", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        }
                        CalmProgressBar(progress = score / 100f)
                    }
                }

                if (ev.microInefficiencies.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.SurfaceAlt)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Detail Halus (Bisa Lebih Efektif)", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                        ev.microInefficiencies.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                }
                if (ev.targetBandRoadmap.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.AccentBg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Target Band Roadmap", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                        ev.targetBandRoadmap.forEach { step ->
                            Text("-> $step", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                }
                ev.subSkills.forEach { sub ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.Bg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(sub.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
                            StatusPill(
                                text = sub.metricLabel,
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
                        Text(sub.diagnosis, style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                        if (sub.status != "KUAT") {
                            Text("Perbaikan: ${sub.howToFix}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                        }
                    }
                }
                LiquidGlassButton(
                    onClick = {
                        vm.runAiWritingCritique(activeWritingPrompt, writingDraft, ev)
                    },
                    enabled = !aiCoachState.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PhosphorIcon(R.drawable.ic_sparkles, tint = LockInColors.AccentHi, size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            aiCoachState.isLoading && aiCoachState.activeContext == "WRITING" -> "Membedah kalimat (Gemini 2.5 Flash)..."
                            hasAiKey -> "Bedah Kalimat & Rewrite Band 7.5+ (AI Coach)"
                            else -> "Aktifkan AI Coach di Recap untuk Bedah Kalimat"
                        },
                        color = LockInColors.Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (aiCoachState.activeContext == "WRITING") {
                    aiCoachState.responseText?.takeIf { it.isNotBlank() }?.let { aiText ->
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LockInColors.AccentBg).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Bedah Kalimat AI Coach (Gemini 2.5 Flash)", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.Bold)
                            Text(aiText, style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                    aiCoachState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = LockInColors.Urgent)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showWritingResetDialog) {
        AlertDialog(
            onDismissRequest = { showWritingResetDialog = false },
            title = { Text("Hapus Draf Tulisan?") },
            text = { Text("Draf esai pada prompt ini akan dikosongkan. Pastikan kamu sudah menyalin atau memeriksanya dulu.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWritingResetDialog = false
                        writingDraft = ""
                        lastWritingEval = null
                        vm.clearAiCoach()
                    }
                ) { Text("Hapus Draf", color = LockInColors.Urgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showWritingResetDialog = false }) { Text("Batal") }
            }
        )
    }
    // SHEET 10: Quiz Topic Picker (zero horizontal chip clipping)
    if (showQuizTopicSheet) {
        val practiceNodes = state.masteryNodes.filter { it.pillar == "MATH" || it.pillar == "PHYSICS" }
        CalmBottomSheet(
            onDismissRequest = { showQuizTopicSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Pilih Topik Latihan", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        IosDisclosureRow(
                            title = "Adaptif (Rekomendasi BKT)",
                            subtitle = activeQuizSkill?.let { "${it.title} · ${MasteryLevel.fromLevel(it.recommendedLevel).fullLabel}" },
                            leadingDotColor = LockInColors.Accent,
                            value = if (quizNodeId == "ADAPTIVE") "Aktif" else null,
                            valueColor = LockInColors.AccentHi,
                            onClick = {
                                advanceToFreshQuiz(nextNodeId = "ADAPTIVE", nextLevel = 0)
                                showQuizTopicSheet = false
                            }
                        )
                    }
                    items(practiceNodes, key = { it.id }) { n ->
                        val sk = bktById[n.id]
                        val isLocked = sk != null && !sk.prerequisitesMet
                        IosDisclosureRow(
                            title = n.title.substringBefore(" ("),
                            subtitle = if (isLocked) sk?.nextLevelRequirementText else sk?.let { "${MasteryLevel.fromLevel(it.unlockedLevel).fullLabel} · BKT ${it.bktMasteryPercent}%" },
                            leadingDotColor = if (isLocked) null else if (n.pillar == "PHYSICS") LockInColors.ShortBreak else LockInColors.Accent,
                            leadingIconRes = if (isLocked) R.drawable.ic_lock else null,
                            value = when {
                                isLocked -> "Terkunci"
                                quizNodeId == n.id -> "Aktif"
                                sk != null -> "Lv ${sk.unlockedLevel}/4"
                                else -> null
                            },
                            valueColor = if (isLocked) LockInColors.Subtle else LockInColors.AccentHi,
                            muted = isLocked,
                            onClick = {
                                if (isLocked) {
                                    vm.notifyMessage("Terkunci. ${sk?.nextLevelRequirementText ?: "Selesaikan blok sebelumnya dulu."}")
                                } else {
                                    advanceToFreshQuiz(nextNodeId = n.id, nextLevel = 0)
                                    showQuizTopicSheet = false
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun QuietChip(
    label: String,
    active: Boolean,
    hasDisclosure: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 34.dp)
            .clip(shape)
            .background(if (active) LockInColors.AccentBg else LockInColors.SurfaceAlt)
            .border(
                0.75.dp,
                if (active) LockInColors.Accent.copy(alpha = 0.25f) else LockInColors.Hairline,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) LockInColors.AccentHi else LockInColors.Muted,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        if (hasDisclosure) {
            PhosphorIcon(
                resId = R.drawable.ic_caret_right,
                tint = if (active) LockInColors.AccentHi else LockInColors.Subtle,
                size = 12.dp
            )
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
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (hasCanvasResult) LockInColors.AccentBg else LockInColors.SurfaceAlt)
                .clickable(onClick = onOpenCanvas),
            contentAlignment = Alignment.Center
        ) {
            PhosphorIcon(R.drawable.ic_pencil, tint = if (hasCanvasResult) LockInColors.AccentHi else LockInColors.Ink, size = 15.dp)
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(LockInColors.SurfaceAlt)
                .clickable(onClick = onRefresh),
            contentAlignment = Alignment.Center
        ) {
            PhosphorIcon(R.drawable.ic_refresh, tint = LockInColors.Accent, size = 15.dp)
        }
    }
}
