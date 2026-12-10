package com.lockin.app.ui

import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockin.app.data.local.AchievementEntity
import com.lockin.app.data.local.AppDatabase
import com.lockin.app.data.local.BlockedAppRuleEntity
import com.lockin.app.data.local.BlockedAttemptLogEntity
import com.lockin.app.data.local.FocusSessionEntity
import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.OralDrillRecordingEntity
import com.lockin.app.data.local.PortfolioProjectEntity
import com.lockin.app.data.local.PracticeAttemptEntity
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.local.ScholarshipEntity
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.data.model.ProjectMilestone
import com.lockin.app.data.model.ScholarshipStage
import com.lockin.app.data.preferences.LockInPreferences
import com.lockin.app.data.preferences.LockInSettings
import com.lockin.app.domain.AcademicWritingEvaluation
import com.lockin.app.domain.AcademicWritingEvaluator
import com.lockin.app.domain.AdaptiveLearningEngine
import com.lockin.app.domain.AdaptiveLearningPlan
import com.lockin.app.domain.AnswerEvaluator
import com.lockin.app.domain.DiagnosticResultSummary
import com.lockin.app.domain.WritingPrompt
import com.lockin.app.domain.AppBlockerRuleEvaluator
import com.lockin.app.domain.DailySchedulePlanner
import com.lockin.app.domain.DynamicApplicantProfile
import com.lockin.app.domain.DynamicProfileEvaluator
import com.lockin.app.domain.EvaluatedScholarship
import com.lockin.app.domain.LearnerConfidence
import com.lockin.app.domain.MasteryLevel
import com.lockin.app.domain.NextActionRecommendation
import com.lockin.app.domain.PracticeProblem
import com.lockin.app.domain.RecommendationEngine
import com.lockin.app.domain.SpeakingEvaluationEngine
import com.lockin.app.domain.SpeakingFullAudit
import com.lockin.app.domain.UploadVerificationEngine
import com.lockin.app.domain.WeaknessAndAdaptiveEngine
import com.lockin.app.domain.WeaknessReport
import com.lockin.app.domain.WibTimeConverter
import java.time.ZonedDateTime
import com.lockin.app.ui.components.ScratchpadAnalysisResult
import com.lockin.app.ui.components.ScratchpadDraftStore
import com.lockin.app.service.AiCoachUiState
import com.lockin.app.service.AppBlockerAccessibilityService
import com.lockin.app.service.AppUpdateManager
import com.lockin.app.service.AppUpdateState
import com.lockin.app.service.CloudAccountBackupManager
import com.lockin.app.service.EnglishSpeechTranscriber
import com.lockin.app.service.FocusTimerForegroundService
import com.lockin.app.service.FocusTimerStateHolder
import com.lockin.app.service.FocusTimerUiState
import com.lockin.app.service.GeminiAiCoach
import com.lockin.app.service.GitHubSyncManager
import com.lockin.app.service.InstalledAppInfo
import com.lockin.app.service.OralAudioRecorder
import com.lockin.app.service.OralMeterState
import com.lockin.app.service.PdfAndDocumentManager
import com.lockin.app.service.ScheduleAlarmScheduler
import com.lockin.app.service.ScholarshipFeedUpdater
import com.lockin.app.service.SpeechTranscriptState
import com.lockin.app.service.UsageStatsQuotaTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.lockin.app.domain.AnswerEvaluation
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class BlockerPermissionStatus(
    val usageAccess: Boolean = false,
    val accessibility: Boolean = false,
    val overlay: Boolean = false
) {
    val allGranted: Boolean get() = usageAccess && accessibility && overlay
}

data class FocusNavigationRequest(
    val subTab: Int = 0, // 0=Timer, 1=Speaking, 2=Soal, 3=Writing
    val oralMode: Int? = null, // 0=Oral STEM, 1=IELTS, 2=Interview
    val nodeId: String? = null,
    val targetTitle: String? = null,
    val category: String? = null,
    val nonce: Long = System.nanoTime()
)

data class LevelUpEvent(
    val title: String,
    val detail: String,
    val unlockedNodeId: String? = null,
    val unlockedLevel: Int? = null,
    val nonce: Long = System.nanoTime()
)

data class ScratchpadRequest(
    val problemKey: String,
    val prompt: String,
    val expectedAnswer: String? = null,
    val solutionSteps: List<String> = emptyList(),
    val onComplete: (ScratchpadAnalysisResult) -> Unit
)

data class MainUiState(
    val settings: LockInSettings = LockInSettings(),
    val timer: FocusTimerUiState = FocusTimerUiState(),
    val oralMeter: OralMeterState = OralMeterState(),
    val dynamicProfile: DynamicApplicantProfile = DynamicApplicantProfile(0.0, 0, 0, null, false, 0, 0, 0, 0),
    val scholarships: List<ScholarshipEntity> = emptyList(),
    val evaluatedScholarships: List<EvaluatedScholarship> = emptyList(),
    val documents: List<ScholarshipDocumentEntity> = emptyList(),
    val achievements: List<AchievementEntity> = emptyList(),
    val masteryNodes: List<MasteryNodeEntity> = emptyList(),
    val recommendedMaterials: List<MasteryNodeEntity> = emptyList(),
    val projects: List<PortfolioProjectEntity> = emptyList(),
    val schedules: List<StudyScheduleBlockEntity> = emptyList(),
    val sessions: List<FocusSessionEntity> = emptyList(),
    val oralRecordings: List<OralDrillRecordingEntity> = emptyList(),
    val practiceAttempts: List<PracticeAttemptEntity> = emptyList(),
    val blockerRules: List<BlockedAppRuleEntity> = emptyList(),
    val blockedAttempts: List<BlockedAttemptLogEntity> = emptyList(),
    val nextAction: NextActionRecommendation? = null,
    val weaknessReport: WeaknessReport = WeaknessAndAdaptiveEngine.analyze(emptyList(), emptyList(), emptyList()),
    val adaptivePlan: AdaptiveLearningPlan = AdaptiveLearningEngine.computePlan(0L, emptyList(), emptyList(), emptyList()),
    val recommendedTodaySchedule: List<StudyScheduleBlockEntity> = emptyList(),
    val recommendedTomorrowSchedule: List<StudyScheduleBlockEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val permissions: BlockerPermissionStatus = BlockerPermissionStatus(),
    val isBusySyncing: Boolean = false,
    val statusMessage: String? = null
)

private data class CoreBundle(
    val settings: LockInSettings,
    val timer: FocusTimerUiState,
    val oralMeter: OralMeterState,
    val scholarships: List<ScholarshipEntity>,
    val documents: List<ScholarshipDocumentEntity>,
    val achievements: List<AchievementEntity>,
    val mastery: List<MasteryNodeEntity>
)

private data class SecondaryBundle(
    val projects: List<PortfolioProjectEntity>,
    val schedules: List<StudyScheduleBlockEntity>,
    val sessions: List<FocusSessionEntity>,
    val recordings: List<OralDrillRecordingEntity>,
    val attempts: List<PracticeAttemptEntity>,
    val rules: List<BlockedAppRuleEntity>,
    val blockedLogs: List<BlockedAttemptLogEntity>
)

class MainViewModel(
    private val context: Context,
    private val db: AppDatabase,
    private val prefs: LockInPreferences,
    val pdfManager: PdfAndDocumentManager,
    private val audioRecorder: OralAudioRecorder,
    private val speechTranscriber: EnglishSpeechTranscriber,
    private val githubSync: GitHubSyncManager,
    private val feedUpdater: ScholarshipFeedUpdater,
    private val backupManager: CloudAccountBackupManager,
    private val appUpdateManager: AppUpdateManager,
    private val aiCoach: GeminiAiCoach,
    val json: Json
) : ViewModel() {

    val speechTranscript: StateFlow<SpeechTranscriptState> = speechTranscriber.state
    val oralMeterFlow: StateFlow<OralMeterState> = audioRecorder.meter

    private val _lastSpeakingAudit = MutableStateFlow<SpeakingFullAudit?>(null)
    val lastSpeakingAudit: StateFlow<SpeakingFullAudit?> = _lastSpeakingAudit

    private val _lastPracticeEval = MutableStateFlow<AnswerEvaluation?>(null)
    val lastPracticeEval: StateFlow<AnswerEvaluation?> = _lastPracticeEval

    private val _lastLevelUpEvent = MutableStateFlow<LevelUpEvent?>(null)
    val lastLevelUpEvent: StateFlow<LevelUpEvent?> = _lastLevelUpEvent

    private val _aiCoachState = MutableStateFlow(AiCoachUiState())
    val aiCoachState: StateFlow<AiCoachUiState> = _aiCoachState

    private val _focusNavRequest = MutableStateFlow<FocusNavigationRequest?>(null)
    val focusNavRequest: StateFlow<FocusNavigationRequest?> = _focusNavRequest

    private val _scholarshipTabRequest = MutableStateFlow<Int?>(null)
    val scholarshipTabRequest: StateFlow<Int?> = _scholarshipTabRequest

    private val _appUpdateState = MutableStateFlow(AppUpdateState())
    val appUpdateState: StateFlow<AppUpdateState> = _appUpdateState

    fun requestFocusNavigation(req: FocusNavigationRequest) { _focusNavRequest.value = req }
    fun clearFocusNavigation() { _focusNavRequest.value = null }
    fun requestScholarshipTab(tab: Int) { _scholarshipTabRequest.value = tab }
    fun clearScholarshipTab() { _scholarshipTabRequest.value = null }
    fun consumeFinishedTimerPhase() { FocusTimerStateHolder.consumeFinishedPhase() }

    private val installedAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val permissionsFlow = MutableStateFlow(BlockerPermissionStatus())
    private val busySyncFlow = MutableStateFlow(false)
    private val statusMsgFlow = MutableStateFlow<String?>(null)

    private val _scratchpadRequest = MutableStateFlow<ScratchpadRequest?>(null)
    val scratchpadRequest: StateFlow<ScratchpadRequest?> = _scratchpadRequest

    private val _showDiagnostic = MutableStateFlow(false)
    val showDiagnostic: StateFlow<Boolean> = _showDiagnostic

    fun openDiagnostic() { _showDiagnostic.value = true }
    fun closeDiagnostic() { _showDiagnostic.value = false }

    fun clearAiCoach() { _aiCoachState.value = AiCoachUiState() }

    fun setGeminiApiKey(rawKey: String, testAfterSave: Boolean = false) {
        val clean = rawKey.trim()
        viewModelScope.launch {
            prefs.setGeminiApiKey(clean)
            if (clean.isBlank()) {
                _aiCoachState.value = AiCoachUiState()
                statusMsgFlow.value = "API Key Gemini dihapus. Mode offline Tier-1 tetap aktif 100%."
                return@launch
            }
            if (testAfterSave) {
                _aiCoachState.value = AiCoachUiState(isLoading = true, activeContext = "TEST")
                aiCoach.testConnection(clean)
                    .onSuccess { msg ->
                        _aiCoachState.value = AiCoachUiState(activeContext = "TEST", responseText = msg)
                        statusMsgFlow.value = "Gemini 2.5 Flash terhubung dan siap dipakai."
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Gagal menghubungi Gemini."
                        _aiCoachState.value = AiCoachUiState(activeContext = "TEST", errorMessage = msg)
                        statusMsgFlow.value = msg
                    }
            } else {
                statusMsgFlow.value = "API Key Gemini disimpan lokal di perangkat ini."
            }
        }
    }

    fun runAiCanvasAudit(
        problemPrompt: String,
        expectedAnswer: String?,
        solutionSteps: List<String>,
        userAnswer: String,
        ocrText: String,
        pngBytes: ByteArray?
    ) {
        val apiKey = uiState.value.settings.geminiApiKey
        viewModelScope.launch {
            _aiCoachState.value = AiCoachUiState(isLoading = true, activeContext = "CANVAS")
            aiCoach.auditCanvasHandwriting(
                apiKey = apiKey,
                problemPrompt = problemPrompt,
                expectedAnswer = expectedAnswer,
                solutionSteps = solutionSteps,
                userAnswer = userAnswer,
                ocrText = ocrText,
                pngBytes = pngBytes
            ).onSuccess { text ->
                _aiCoachState.value = AiCoachUiState(activeContext = "CANVAS", responseText = text)
            }.onFailure { err ->
                _aiCoachState.value = AiCoachUiState(activeContext = "CANVAS", errorMessage = err.message ?: "Gagal analisis Canvas.")
            }
        }
    }

    fun runAiWritingCritique(prompt: WritingPrompt, essay: String, eval: AcademicWritingEvaluation) {
        val apiKey = uiState.value.settings.geminiApiKey
        viewModelScope.launch {
            _aiCoachState.value = AiCoachUiState(isLoading = true, activeContext = "WRITING")
            aiCoach.critiqueWritingDeep(
                apiKey = apiKey,
                promptTitle = "${prompt.track} - ${prompt.label}",
                promptTask = prompt.prompt,
                essay = essay,
                localBand = eval.estimatedBand,
                localWeaknesses = eval.weakTagCodes
            ).onSuccess { text ->
                _aiCoachState.value = AiCoachUiState(activeContext = "WRITING", responseText = text)
            }.onFailure { err ->
                _aiCoachState.value = AiCoachUiState(activeContext = "WRITING", errorMessage = err.message ?: "Gagal bedah Writing.")
            }
        }
    }

    fun runAiSpeakingCritique(promptTitle: String, transcript: String, audit: SpeakingFullAudit) {
        val apiKey = uiState.value.settings.geminiApiKey
        val weakList = audit.subSkills.filter { it.status == "KURANG" }.joinToString(", ") { "${it.title} (${it.metricLabel})" }
        val dspSummary = "Band ~${audit.estimatedBand}, skor ${audit.overallScore}/100, sinyal ${audit.signalQuality}, kata transkrip ${audit.transcriptWordCount}, filler ${audit.detectedSpokenFillers.joinToString()}, kelemahan: ${weakList.ifBlank { audit.primaryWeaknessTag }}"
        viewModelScope.launch {
            _aiCoachState.value = AiCoachUiState(isLoading = true, activeContext = "SPEAKING")
            aiCoach.critiqueSpeakingDeep(
                apiKey = apiKey,
                promptTitle = promptTitle,
                transcript = transcript,
                dspSummary = dspSummary
            ).onSuccess { text ->
                _aiCoachState.value = AiCoachUiState(activeContext = "SPEAKING", responseText = text)
            }.onFailure { err ->
                _aiCoachState.value = AiCoachUiState(activeContext = "SPEAKING", errorMessage = err.message ?: "Gagal bedah Speaking.")
            }
        }
    }

    fun runAiSocraticHint(problem: PracticeProblem, userDraft: String, ocrText: String) {
        val apiKey = uiState.value.settings.geminiApiKey
        val levelLabel = MasteryLevel.fromLevel(problem.level).fullLabel
        viewModelScope.launch {
            _aiCoachState.value = AiCoachUiState(isLoading = true, activeContext = "HINT")
            aiCoach.explainSocraticHint(
                apiKey = apiKey,
                problemPrompt = problem.question,
                levelLabel = levelLabel,
                userDraft = userDraft,
                ocrText = ocrText
            ).onSuccess { text ->
                _aiCoachState.value = AiCoachUiState(activeContext = "HINT", responseText = text)
            }.onFailure { err ->
                _aiCoachState.value = AiCoachUiState(activeContext = "HINT", errorMessage = err.message ?: "Gagal meminta panduan Sokratik.")
            }
        }
    }

    fun completeDiagnosticPlacement(summary: DiagnosticResultSummary, onSaved: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            // Replace prior diagnostic seeds cleanly on retake.
            // Never mutate MasteryNodeEntity on diagnostic probes so locked blocks (e.g. Blok 4) remain strictly 0% until unlocked & practiced.
            db.practiceAttemptDao().deleteDiagnosticSeeds()
            db.oralRecordingDao().deleteDiagnosticSeeds()
            summary.practiceSeeds.forEach { db.practiceAttemptDao().insert(it) }
            db.oralRecordingDao().insert(summary.oralSeed)
            ScratchpadDraftStore.clearAll()
            prefs.setDiagnosticCompleted(true)
            statusMsgFlow.value = "Peta awal BKT tersimpan: ${summary.startingFocusTitle}"
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onSaved?.invoke()
            }
        }
    }

    fun resetAllLearningProgress(onDone: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            db.practiceAttemptDao().deleteAll()
            db.oralRecordingDao().deleteAll()
            db.masteryDao().resetAllProgress()
            prefs.setDiagnosticCompleted(false)
            ScratchpadDraftStore.clearAll()
            _lastPracticeEval.value = null
            _lastSpeakingAudit.value = null
            _lastLevelUpEvent.value = null
            _aiCoachState.value = AiCoachUiState()
            statusMsgFlow.value = "Seluruh progress belajar & pemetaan BKT direset ke 0%. Kamu bisa mulai ulang dari awal."
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onDone?.invoke()
            }
        }
    }

    fun openScratchpad(
        prompt: String,
        problemKey: String = prompt,
        expectedAnswer: String? = null,
        solutionSteps: List<String> = emptyList(),
        onComplete: (ScratchpadAnalysisResult) -> Unit
    ) {
        _scratchpadRequest.value = ScratchpadRequest(
            problemKey = problemKey,
            prompt = prompt,
            expectedAnswer = expectedAnswer,
            solutionSteps = solutionSteps,
            onComplete = onComplete
        )
    }

    fun closeScratchpad() {
        _scratchpadRequest.value = null
    }

    // Only pass low-frequency isRecording boolean into coreFlow so 30Hz PCM waveform ticks
    // never recompute BKT, schedules, or scholarships every frame!
    private val recordingStateOnlyFlow = audioRecorder.meter
        .map { OralMeterState(isRecording = it.isRecording) }
        .distinctUntilChanged()

    private val coreFlow = combine(
        prefs.settingsFlow,
        FocusTimerStateHolder.state,
        recordingStateOnlyFlow,
        db.scholarshipDao().observeAll(),
        db.documentDao().observeAll(),
        db.achievementDao().observeAll(),
        db.masteryDao().observeAll()
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        CoreBundle(
            settings = arr[0] as LockInSettings,
            timer = arr[1] as FocusTimerUiState,
            oralMeter = arr[2] as OralMeterState,
            scholarships = arr[3] as List<ScholarshipEntity>,
            documents = arr[4] as List<ScholarshipDocumentEntity>,
            achievements = arr[5] as List<AchievementEntity>,
            mastery = arr[6] as List<MasteryNodeEntity>
        )
    }

    private val secondaryFlow = combine(
        db.portfolioDao().observeAll(),
        db.scheduleDao().observeAll(),
        db.focusSessionDao().observeAll(),
        db.oralRecordingDao().observeAll(),
        db.practiceAttemptDao().observeAll(),
        db.blockerDao().observeRules(),
        db.blockerDao().observeAttempts()
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        SecondaryBundle(
            projects = arr[0] as List<PortfolioProjectEntity>,
            schedules = arr[1] as List<StudyScheduleBlockEntity>,
            sessions = arr[2] as List<FocusSessionEntity>,
            recordings = arr[3] as List<OralDrillRecordingEntity>,
            attempts = arr[4] as List<PracticeAttemptEntity>,
            rules = arr[5] as List<BlockedAppRuleEntity>,
            blockedLogs = arr[6] as List<BlockedAttemptLogEntity>
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        coreFlow,
        secondaryFlow,
        installedAppsFlow,
        permissionsFlow,
        busySyncFlow,
        statusMsgFlow
    ) { arr ->
        val core = arr[0] as CoreBundle
        val sec = arr[1] as SecondaryBundle
        @Suppress("UNCHECKED_CAST")
        val apps = arr[2] as List<InstalledAppInfo>
        val perms = arr[3] as BlockerPermissionStatus
        val syncing = arr[4] as Boolean
        val msg = arr[5] as String?

        val now = System.currentTimeMillis()
        val weakness = WeaknessAndAdaptiveEngine.analyze(sec.recordings, sec.attempts, core.mastery)
        val adaptivePlan = AdaptiveLearningEngine.computePlan(
            nowEpoch = now,
            masteryNodes = core.mastery,
            practiceAttempts = sec.attempts,
            oralRecordings = sec.recordings,
            mextEnabled = core.settings.mextTrackEnabled
        )
        val wibTodayDate = WibTimeConverter.toWibDate(now)
        val wibTodayDow = wibTodayDate.dayOfWeek.value
        val wibTomorrowDow = wibTodayDate.plusDays(1).dayOfWeek.value
        val todayExisting = sec.schedules.filter { it.dayOfWeek == wibTodayDow }
        val tomorrowExisting = sec.schedules.filter { it.dayOfWeek == wibTomorrowDow }
        val recommendedToday = DailySchedulePlanner.buildRecommendedDailyScheduleForDay(
            dayOfWeek = wibTodayDow,
            existingForDay = todayExisting,
            weaknessReport = weakness,
            adaptivePlan = adaptivePlan,
            diagnosticCompleted = core.settings.diagnosticCompleted
        )
        val recommendedTomorrow = DailySchedulePlanner.buildRecommendedDailyScheduleForDay(
            dayOfWeek = wibTomorrowDow,
            existingForDay = tomorrowExisting,
            weaknessReport = weakness,
            adaptivePlan = adaptivePlan,
            diagnosticCompleted = true
        )
        MainUiState(
            settings = core.settings,
            timer = core.timer,
            oralMeter = core.oralMeter,
            dynamicProfile = DynamicProfileEvaluator.buildProfile(core.documents, core.achievements, core.settings),
            scholarships = core.scholarships,
            evaluatedScholarships = DynamicProfileEvaluator.evaluateAll(
                nowEpoch = now,
                scholarships = core.scholarships,
                documents = core.documents,
                achievements = core.achievements,
                masteryNodes = core.mastery,
                settings = core.settings,
                adaptiveReadinessPercent = adaptivePlan.overallReadinessPercent
            ),
            documents = core.documents,
            achievements = core.achievements,
            masteryNodes = core.mastery,
            recommendedMaterials = RecommendationEngine.recommendMaterials(core.mastery, core.settings.mextTrackEnabled, adaptivePlan),
            projects = sec.projects,
            schedules = sec.schedules,
            sessions = sec.sessions,
            oralRecordings = sec.recordings,
            practiceAttempts = sec.attempts,
            blockerRules = sec.rules,
            blockedAttempts = sec.blockedLogs,
            nextAction = RecommendationEngine.recommendNextAction(
                nowEpoch = now,
                scholarships = core.scholarships,
                documents = core.documents,
                masteryNodes = core.mastery,
                projects = sec.projects,
                mextEnabled = core.settings.mextTrackEnabled,
                adaptivePlan = adaptivePlan,
                diagnosticCompleted = core.settings.diagnosticCompleted
            ),
            weaknessReport = weakness,
            adaptivePlan = adaptivePlan,
            recommendedTodaySchedule = recommendedToday,
            recommendedTomorrowSchedule = recommendedTomorrow,
            installedApps = apps,
            permissions = perms,
            isBusySyncing = syncing,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

    init {
        refreshPermissionsAndApps()
        checkForAppUpdate(silent = true)
    }

    fun onAppResumed() {
        refreshPermissionsAndApps()
        val cur = _appUpdateState.value
        // Auto-resume APK installer cleanly if user just returned from granting "Allow unknown app sources"
        if (cur.needsInstallPermission && cur.verifiedApkPath != null && appUpdateManager.canRequestPackageInstalls()) {
            val file = File(cur.verifiedApkPath)
            val info = cur.availableUpdate
            val expectedName = info?.apkName?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            if (file.exists() && (expectedName == null || file.name == expectedName)) {
                _appUpdateState.value = cur.copy(
                    needsInstallPermission = false,
                    statusMessage = "Izin pemasangan aktif. Membuka pemasang Android..."
                )
                appUpdateManager.launchApkInstaller(file).onFailure { err ->
                    statusMsgFlow.value = err.message ?: "Gagal membuka pemasang APK."
                }
            }
        } else if (!cur.checking && !cur.downloading) {
            // Re-check GitHub Releases silently if > 6 hours since last check (catches any newly pushed tag!)
            val now = System.currentTimeMillis()
            if (now - cur.lastCheckedEpoch > 6L * 3600_000L) {
                checkForAppUpdate(silent = true)
            }
        }
    }

    fun checkForAppUpdate(silent: Boolean = false) {
        if (_appUpdateState.value.checking || _appUpdateState.value.downloading) return
        viewModelScope.launch {
            _appUpdateState.value = _appUpdateState.value.copy(
                checking = true,
                statusMessage = if (silent) _appUpdateState.value.statusMessage else "Mengecek rilis terbaru di GitHub..."
            )
            val now = System.currentTimeMillis()
            appUpdateManager.checkLatestRelease()
                .onSuccess { info ->
                    if (info != null) {
                        val settings = runCatching { prefs.getCurrentSettings() }.getOrNull()
                        val persistedApk = appUpdateManager.findVerifiedPendingApk(
                            info = info,
                            persistedTag = settings?.pendingUpdateTag.orEmpty(),
                            persistedPath = settings?.pendingUpdateApkPath.orEmpty()
                        )
                        val prevTag = _appUpdateState.value.availableUpdate?.tagName
                        val tagChanged = prevTag != null && !prevTag.equals(info.tagName, ignoreCase = true)
                        val safeName = info.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        val existingPath = _appUpdateState.value.verifiedApkPath?.takeIf { p ->
                            !tagChanged && File(p).let { it.exists() && it.name == safeName && it.length() >= 1_000_000L }
                        } ?: persistedApk?.absolutePath
                        _appUpdateState.value = _appUpdateState.value.copy(
                            checking = false,
                            availableUpdate = info,
                            verifiedApkPath = existingPath,
                            needsInstallPermission = existingPath != null && !appUpdateManager.canRequestPackageInstalls(),
                            lastCheckedEpoch = now,
                            statusMessage = "Versi baru ${info.tagName} tersedia."
                        )
                        if (!silent) {
                            statusMsgFlow.value = "Update ${info.tagName} tersedia. Data dan progres BKT aman."
                        }
                    } else {
                        appUpdateManager.cleanupStaleCachedUpdates()
                        _appUpdateState.value = _appUpdateState.value.copy(
                            checking = false,
                            availableUpdate = null,
                            verifiedApkPath = null,
                            needsInstallPermission = false,
                            lastCheckedEpoch = now,
                            statusMessage = "Aplikasi sudah versi terbaru (v${com.lockin.app.BuildConfig.VERSION_NAME})."
                        )
                        if (!silent) {
                            statusMsgFlow.value = "Scholarin sudah versi terbaru (v${com.lockin.app.BuildConfig.VERSION_NAME})."
                        }
                    }
                }
                .onFailure { err ->
                    _appUpdateState.value = _appUpdateState.value.copy(
                        checking = false,
                        lastCheckedEpoch = now,
                        statusMessage = if (silent) _appUpdateState.value.statusMessage else (err.message ?: "Gagal mengecek update.")
                    )
                    if (!silent) {
                        statusMsgFlow.value = err.message ?: "Gagal mengecek update GitHub."
                    }
                }
        }
    }

    fun downloadAndInstallUpdate() {
        val currentState = _appUpdateState.value
        val info = currentState.availableUpdate ?: return
        if (currentState.downloading) return

        // Safety guard: never disrupt an active Pomodoro session or Speaking recording
        val live = uiState.value
        if (live.timer.isRunning || oralMeterFlow.value.isRecording) {
            val guardMsg = "Selesaikan atau jeda sesi fokus / rekaman suara dulu sebelum update agar progres tidak terganggu."
            _appUpdateState.value = currentState.copy(statusMessage = guardMsg)
            statusMsgFlow.value = guardMsg
            return
        }

        // Reuse already downloaded & SHA-256 verified APK ONLY if filename matches current target tag!
        val expectedSafeName = info.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val cachedFile = currentState.verifiedApkPath?.let { File(it) }
        if (cachedFile != null && cachedFile.exists() && cachedFile.name == expectedSafeName && cachedFile.length() >= 1_000_000L) {
            if (!appUpdateManager.canRequestPackageInstalls()) {
                _appUpdateState.value = currentState.copy(
                    needsInstallPermission = true,
                    statusMessage = "Aktifkan izin pasang aplikasi untuk Scholarin, lalu kembali ke aplikasi."
                )
                appUpdateManager.openInstallPermissionSettings()
                return
            }
            _appUpdateState.value = currentState.copy(
                needsInstallPermission = false,
                statusMessage = "Membuka pemasang sistem Android (data & progres aman)..."
            )
            appUpdateManager.launchApkInstaller(cachedFile).onFailure { err ->
                statusMsgFlow.value = err.message ?: "Gagal membuka pemasang APK."
            }
            return
        }

        viewModelScope.launch {
            _appUpdateState.value = currentState.copy(
                downloading = true,
                downloadProgress = 0,
                verifiedApkPath = null,
                needsInstallPermission = false,
                statusMessage = "Mengunduh ${info.tagName}, memverifikasi SHA-256 & mencadangkan data..."
            )
            appUpdateManager.downloadVerifyAndPrepareInstall(info) { pct ->
                _appUpdateState.value = _appUpdateState.value.copy(downloadProgress = pct)
            }.onSuccess { apkFile ->
                // Re-check active session guard before launching Android installer after download finishes
                if (FocusTimerStateHolder.state.value.isRunning || oralMeterFlow.value.isRecording) {
                    _appUpdateState.value = _appUpdateState.value.copy(
                        downloading = false,
                        downloadProgress = 100,
                        verifiedApkPath = apkFile.absolutePath,
                        needsInstallPermission = !appUpdateManager.canRequestPackageInstalls(),
                        statusMessage = "APK siap dipasang setelah sesi fokus/rekaman selesai."
                    )
                    return@onSuccess
                }
                if (!appUpdateManager.canRequestPackageInstalls()) {
                    _appUpdateState.value = _appUpdateState.value.copy(
                        downloading = false,
                        downloadProgress = 100,
                        verifiedApkPath = apkFile.absolutePath,
                        needsInstallPermission = true,
                        statusMessage = "APK terverifikasi & backup pra-update tersimpan. Izinkan pemasangan lalu kembali ke aplikasi."
                    )
                    statusMsgFlow.value = "Izinkan Scholarin memasang update, lalu kembali ke aplikasi."
                    appUpdateManager.openInstallPermissionSettings()
                } else {
                    _appUpdateState.value = _appUpdateState.value.copy(
                        downloading = false,
                        downloadProgress = 100,
                        verifiedApkPath = apkFile.absolutePath,
                        needsInstallPermission = false,
                        statusMessage = "SHA-256 cocok & backup aman. Membuka pemasang Android..."
                    )
                    appUpdateManager.launchApkInstaller(apkFile).onFailure { err ->
                        statusMsgFlow.value = err.message ?: "Gagal membuka pemasang APK."
                    }
                }
            }.onFailure { err ->
                val msg = err.message ?: "Unduhan update gagal."
                _appUpdateState.value = _appUpdateState.value.copy(
                    downloading = false,
                    downloadProgress = 0,
                    statusMessage = msg
                )
                statusMsgFlow.value = msg
            }
        }
    }

    fun openInstallPermissionSettings() {
        appUpdateManager.openInstallPermissionSettings()
    }

    fun clearStatusMessage() {
        statusMsgFlow.value = null
    }

    fun refreshPermissionsAndApps() {
        permissionsFlow.value = BlockerPermissionStatus(
            usageAccess = UsageStatsQuotaTracker.hasUsageStatsPermission(context),
            accessibility = AppBlockerAccessibilityService.isAccessibilityEnabled(context),
            overlay = Settings.canDrawOverlays(context)
        )
        viewModelScope.launch(Dispatchers.IO) {
            installedAppsFlow.value = UsageStatsQuotaTracker.getLaunchableInstalledApps(context)
        }
    }

    fun startFocusSession(
        title: String,
        category: String,
        linkedId: String,
        mode: String,
        minutes: Int,
        blockApps: Boolean? = null
    ) {
        val isBreak = mode == "SHORT_BREAK" || mode == "LONG_BREAK"
        val curState = uiState.value
        val inStudySchedule = curState.settings.blockDuringSchedule &&
            AppBlockerRuleEvaluator.findActiveStudyBlock(
                curState.schedules,
                ZonedDateTime.now(WibTimeConverter.WIB_ZONE)
            ) != null
        // Never auto-latch ACTIVE_BLOCK_APPS just because timer started inside a schedule:
        // SCHEDULE_ACTIVE already locks during the schedule window and automatically unlocks when the schedule ends.
        val effectiveBlockApps = if (isBreak) false else (blockApps ?: false)

        FocusTimerForegroundService.start(context, title, category, linkedId, mode, minutes, effectiveBlockApps)
        refreshPermissionsAndApps()
        val perms = permissionsFlow.value
        statusMsgFlow.value = when {
            isBreak -> "Timer istirahat dimulai ($minutes menit). Aplikasi tidak diblokir."
            effectiveBlockApps && perms.accessibility && perms.overlay ->
                "Sesi fokus terkunci ($minutes menit): sosmed & game dikunci selama sesi ini."
            inStudySchedule && perms.accessibility && perms.overlay ->
                "Jam Belajar aktif ($minutes menit): sosmed terkunci selama jadwal belajar dan otomatis terbuka saat jam belajar selesai."
            !effectiveBlockApps && !inStudySchedule ->
                "Belajar Tambahan berjalan ($minutes menit). Di luar jam belajar, aplikasi tetap bebas."
            else ->
                "Timer Fokus berjalan. Aktifkan Izin Aksesibilitas & Overlay di App Blocker agar blokir jadwal berjalan."
        }
    }

    fun pauseOrResumeTimer() {
        val action = if (uiState.value.timer.isPaused) {
            FocusTimerForegroundService.ACTION_RESUME
        } else {
            FocusTimerForegroundService.ACTION_PAUSE
        }
        FocusTimerForegroundService.sendAction(context, action)
    }

    fun stopTimer() {
        FocusTimerForegroundService.sendAction(context, FocusTimerForegroundService.ACTION_STOP)
        viewModelScope.launch {
            prefs.setActiveTimerState(running = false)
        }
    }

    fun toggleManualShield(enabled: Boolean) {
        refreshPermissionsAndApps()
        viewModelScope.launch {
            prefs.setManualShield(enabled)
            val perms = permissionsFlow.value
            statusMsgFlow.value = when {
                !enabled -> "Focus Shield dimatikan."
                !perms.accessibility -> "Shield aktif, tetapi izin Aksesibilitas belum nyala. Aktifkan di App Blocker agar sosmed langsung terblokir."
                else -> "Focus Shield aktif: sosmed terblokir (WhatsApp, Gemini, ChatGPT, Chrome & YouTube tetap bisa dibuka)."
            }
        }
    }

    fun setStrictMode(enabled: Boolean) {
        viewModelScope.launch { prefs.setStrictMode(enabled) }
    }

    fun setBlockDuringSchedule(enabled: Boolean) {
        viewModelScope.launch { prefs.setBlockDuringSchedule(enabled) }
    }

    fun setEnforceDailyQuota(enabled: Boolean) {
        viewModelScope.launch { prefs.setEnforceDailyQuota(enabled) }
    }

    fun setMextEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setMextEnabled(enabled) }
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setDarkModeEnabled(enabled) }
    }

    fun toggleDocumentStatus(doc: ScholarshipDocumentEntity) {
        if (doc.localFileUri.isNullOrBlank()) {
            statusMsgFlow.value = "Unggah & verifikasi berkas asli dulu sebelum menandai siap/submitted."
            return
        }
        val next = if (doc.status == "READY") "SUBMITTED" else "READY"
        viewModelScope.launch(Dispatchers.IO) {
            db.documentDao().updateStatus(doc.id, next)
        }
    }

    fun verifyAndAttachDocument(doc: ScholarshipDocumentEntity, uri: Uri) {
        viewModelScope.launch {
            busySyncFlow.value = true
            val tempRes = pdfManager.copyUriToTempFile(doc.id, uri)
            if (tempRes.isFailure) {
                busySyncFlow.value = false
                statusMsgFlow.value = tempRes.exceptionOrNull()?.message ?: "Gagal membaca berkas."
                return@launch
            }
            val tmpFile = tempRes.getOrThrow()
            val v = UploadVerificationEngine.verifyFileOnDevice(context, tmpFile, doc.category, doc.title)
            if (!v.accepted) {
                tmpFile.delete()
                busySyncFlow.value = false
                statusMsgFlow.value = "Ditolak: ${v.reason}"
                return@launch
            }
            val existingDup = db.documentDao().findByHash(v.sha256)
            if (existingDup != null && existingDup.id != doc.id) {
                tmpFile.delete()
                busySyncFlow.value = false
                statusMsgFlow.value = "Ditolak: File duplikat dengan '${existingDup.title}'."
                return@launch
            }

            val saved = pdfManager.promoteTempToVault(tmpFile, doc.id)
            db.documentDao().upsert(
                doc.copy(
                    localFileUri = saved.absolutePath,
                    fileHashSha256 = v.sha256,
                    status = "READY",
                    verificationNote = v.reason,
                    extractedScore = v.extractedScore
                )
            )
            busySyncFlow.value = false
            statusMsgFlow.value = "Terverifikasi & tersimpan: ${v.reason}"
        }
    }

    fun verifyAndUploadAchievement(category: String, title: String, uri: Uri) {
        viewModelScope.launch {
            busySyncFlow.value = true
            val id = "ach_${UUID.randomUUID().toString().take(8)}"
            val tempRes = pdfManager.copyUriToTempFile(id, uri)
            if (tempRes.isFailure) {
                busySyncFlow.value = false
                statusMsgFlow.value = tempRes.exceptionOrNull()?.message ?: "Gagal membaca berkas."
                return@launch
            }
            val tmpFile = tempRes.getOrThrow()
            val v = UploadVerificationEngine.verifyFileOnDevice(context, tmpFile, category, title)
            if (!v.accepted) {
                tmpFile.delete()
                busySyncFlow.value = false
                statusMsgFlow.value = "Sertifikat ditolak: ${v.reason}"
                return@launch
            }
            val dup = db.achievementDao().findByHash(v.sha256)
            if (dup != null) {
                tmpFile.delete()
                busySyncFlow.value = false
                statusMsgFlow.value = "Ditolak: Sertifikat yang sama sudah pernah diunggah ('${dup.title}')."
                return@launch
            }

            val saved = pdfManager.promoteTempToVault(tmpFile, id)
            db.achievementDao().insert(
                AchievementEntity(
                    id = id,
                    category = category,
                    title = title.trim().ifBlank { category },
                    extractedScore = v.extractedScore ?: 0.0,
                    verifiedPoints = v.verifiedPoints,
                    fileUri = saved.absolutePath,
                    fileHashSha256 = v.sha256,
                    verificationSummary = v.reason,
                    createdAtEpoch = System.currentTimeMillis()
                )
            )
            busySyncFlow.value = false
            statusMsgFlow.value = "${v.reason} Kriteria beasiswa diperbarui otomatis."
        }
    }

    fun deleteAchievement(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = db.achievementDao().getById(id)
            db.achievementDao().deleteById(id)
            if (existing != null && existing.fileUri.isNotBlank()) {
                runCatching { File(existing.fileUri).delete() }
            }
        }
    }

    fun syncGitHub(username: String, token: String) {
        viewModelScope.launch {
            busySyncFlow.value = true
            val res = githubSync.syncUserRepos(username, token)
            res.onSuccess { r ->
                prefs.saveGitHubSync(
                    username = r.username,
                    token = token,
                    techRepoCount = r.verifiedTechRepoCount,
                    totalStars = r.totalStars,
                    summary = r.summary,
                    syncEpoch = System.currentTimeMillis()
                )
                statusMsgFlow.value = "GitHub tersinkron: ${r.summary}"
            }.onFailure { err ->
                statusMsgFlow.value = err.message ?: "Gagal sinkron GitHub"
            }
            busySyncFlow.value = false
        }
    }

    fun syncScholarshipFeed(feedUrl: String) {
        viewModelScope.launch {
            busySyncFlow.value = true
            val current = db.scholarshipDao().getAllOnce()
            val (res, upserts) = feedUpdater.syncFeedAndPortals(current, feedUrl)
            if (upserts.isNotEmpty()) {
                db.scholarshipDao().upsertAll(upserts)
            }
            prefs.saveFeedSync(feedUrl, res.statusText, System.currentTimeMillis())
            busySyncFlow.value = false
            statusMsgFlow.value = res.statusText
        }
    }

    fun downloadScholarshipGuideline(scholarship: ScholarshipEntity) {
        if (scholarship.guidelinePdfUrl.isBlank()) {
            statusMsgFlow.value = "Link PDF langsung belum tersedia; gunakan tombol Portal Resmi."
            return
        }
        viewModelScope.launch {
            statusMsgFlow.value = "Mengunduh dokumen resmi..."
            pdfManager.downloadGuidelinePdf(scholarship.id, scholarship.guidelinePdfUrl)
                .onSuccess { path ->
                    db.scholarshipDao().updateGuidelinePath(scholarship.id, path)
                    statusMsgFlow.value = "PDF resmi tersimpan offline."
                }
                .onFailure {
                    statusMsgFlow.value = it.message ?: "Gagal unduh PDF"
                }
        }
    }

    fun toggleScholarshipStage(scholarship: ScholarshipEntity, stageOrder: Int) {
        val stages = runCatching {
            json.decodeFromString<List<ScholarshipStage>>(scholarship.stagesJson)
        }.getOrDefault(emptyList())
        val updated = stages.map {
            if (it.order == stageOrder) it.copy(completed = !it.completed) else it
        }
        viewModelScope.launch(Dispatchers.IO) {
            db.scholarshipDao().updateStages(scholarship.id, json.encodeToString(updated))
        }
    }

    fun clearLevelUpEvent() {
        _lastLevelUpEvent.value = null
    }

    fun notifyMessage(message: String) {
        statusMsgFlow.value = message
    }

    fun submitPracticeAnswer(
        problem: PracticeProblem,
        userAnswer: String,
        durationSeconds: Int = 30,
        canvasAnalysis: ScratchpadAnalysisResult? = null,
        confidence: LearnerConfidence = LearnerConfidence.CONFIDENT,
        hintsUsed: Int = 0
    ): Boolean {
        val eval = AnswerEvaluator.evaluate(
            problem = problem,
            userAnswer = userAnswer,
            durationSeconds = durationSeconds,
            canvasErases = canvasAnalysis?.erasesCount ?: 0,
            confidence = confidence,
            hintsUsed = hintsUsed
        )
        _lastPracticeEval.value = eval
        _lastLevelUpEvent.value = null
        val correct = eval.isCorrect
        val errTag = eval.errorTag
        val tip = if (!correct) {
            eval.diagnosticFeedback
        } else {
            canvasAnalysis?.workflowFeedback?.takeIf { it.isNotBlank() } ?: eval.diagnosticFeedback
        }

        val snapshotState = uiState.value
        val prevPlan = snapshotState.adaptivePlan
        val prevSkill = prevPlan.skillStates.firstOrNull { it.nodeId == problem.nodeId }
        val prevUnlockedBlocks = prevPlan.skillStates.filter { it.prerequisitesMet }.map { it.nodeId }.toSet()
        val nowEpoch = System.currentTimeMillis()
        val metaNote = buildList {
            canvasAnalysis?.recognizedText?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (eval.confidenceQuad.isNotBlank()) add("QUAD:${eval.confidenceQuad}")
            if (hintsUsed > 0) add("HINTS:$hintsUsed")
        }.joinToString(" | ")
        val newAttempt = PracticeAttemptEntity(
            id = "att_${UUID.randomUUID().toString().take(8)}",
            nodeId = problem.nodeId,
            topicLabel = problem.topicLabel,
            difficulty = MasteryLevel.fromLevel(problem.level).code,
            isCorrect = correct,
            durationSeconds = durationSeconds.coerceAtLeast(1),
            errorTag = errTag,
            scratchpadStrokes = canvasAnalysis?.strokesCount ?: 0,
            scratchpadErases = canvasAnalysis?.erasesCount ?: 0,
            detectedStepsCount = canvasAnalysis?.detectedStepsCount ?: 0,
            recognizedWorkflowNote = metaNote,
            coachingTip = tip,
            createdAtEpoch = nowEpoch
        )

        viewModelScope.launch(Dispatchers.IO) {
            db.practiceAttemptDao().insert(newAttempt)
            var updatedNodes = snapshotState.masteryNodes
            if (correct) {
                val node = db.masteryDao().getById(problem.nodeId)
                if (node != null) {
                    val nextCount = node.completedProblems + 1
                    val nextStage = when {
                        node.stage == "PROVEN" -> "PROVEN"
                        nextCount >= node.targetProblems -> "PRACTICED"
                        else -> "LEARNED"
                    }
                    val updatedNode = node.copy(completedProblems = nextCount, stage = nextStage)
                    db.masteryDao().update(updatedNode)
                    updatedNodes = updatedNodes.map { if (it.id == updatedNode.id) updatedNode else it }
                }
            }

            // Detect deterministic level-up or new curriculum block unlock right after attempt
            val nextPlan = AdaptiveLearningEngine.computePlan(
                nowEpoch = nowEpoch,
                masteryNodes = updatedNodes,
                practiceAttempts = snapshotState.practiceAttempts + newAttempt,
                oralRecordings = snapshotState.oralRecordings,
                mextEnabled = snapshotState.settings.mextTrackEnabled
            )
            val nextSkill = nextPlan.skillStates.firstOrNull { it.nodeId == problem.nodeId }
            val newlyUnlockedBlock = nextPlan.skillStates.firstOrNull {
                it.prerequisitesMet && it.nodeId !in prevUnlockedBlocks
            }

            when {
                newlyUnlockedBlock != null -> {
                    val msg = "Naik Blok! ${newlyUnlockedBlock.title} resmi terbuka."
                    _lastLevelUpEvent.value = LevelUpEvent(
                        title = "Blok Baru Terbuka!",
                        detail = "${newlyUnlockedBlock.title} kini siap dilatih mulai dari Lv 1 (Fondasi). Kamu juga sudah membuka Lv ${nextSkill?.unlockedLevel ?: 3} di blok ini.",
                        unlockedNodeId = newlyUnlockedBlock.nodeId,
                        unlockedLevel = nextSkill?.unlockedLevel
                    )
                    statusMsgFlow.value = msg
                }
                prevSkill != null && nextSkill != null && nextSkill.unlockedLevel > prevSkill.unlockedLevel -> {
                    val newLvl = MasteryLevel.fromLevel(nextSkill.unlockedLevel)
                    val msg = "Naik Level! ${newLvl.fullLabel} terbuka untuk ${nextSkill.title}."
                    _lastLevelUpEvent.value = LevelUpEvent(
                        title = "Naik ke ${newLvl.fullLabel}!",
                        detail = "Kamu menuntaskan level sebelumnya dengan konsisten. Soal ${newLvl.fullLabel} kini aktif di ${nextSkill.title}.",
                        unlockedNodeId = nextSkill.nodeId,
                        unlockedLevel = newLvl.level
                    )
                    statusMsgFlow.value = msg
                }
                nextSkill?.remedialModeActive == true && !correct -> {
                    statusMsgFlow.value = "Mode Remedial aktif: kuatkan 2 soal pondasi dulu sebelum lanjut ke Lv ${nextSkill.unlockedLevel}."
                }
            }
        }
        statusMsgFlow.value = if (correct) {
            "Benar (${durationSeconds}d): ${eval.diagnosticFeedback}"
        } else {
            eval.diagnosticFeedback
        }
        return correct
    }

    fun submitAcademicWriting(
        prompt: WritingPrompt,
        rawText: String,
        durationSeconds: Int
    ): AcademicWritingEvaluation {
        val isZeroStart = uiState.value.weaknessReport.recommendedDifficulty == "ZERO_START"
        val eval = AcademicWritingEvaluator.evaluate(prompt, rawText, isZeroStart)
        if (eval.wordCount > 0) {
            viewModelScope.launch(Dispatchers.IO) {
                db.practiceAttemptDao().insert(
                    PracticeAttemptEntity(
                        id = "wr_${UUID.randomUUID().toString().take(8)}",
                        nodeId = "eng_academic_writing",
                        topicLabel = prompt.label,
                        difficulty = prompt.track,
                        isCorrect = eval.passedTarget,
                        durationSeconds = durationSeconds.coerceAtLeast(10),
                        errorTag = eval.primaryWeaknessTag.ifBlank { "BAND_${eval.estimatedBand}" },
                        scratchpadStrokes = eval.overallScore,
                        scratchpadErases = eval.informalFlags.size,
                        detectedStepsCount = eval.paragraphCount,
                        recognizedWorkflowNote = "${eval.wordCount} kata | Band ~${eval.estimatedBand} | ${eval.weakTagCodes.joinToString(",")}",
                        coachingTip = eval.revisionActions.firstOrNull().orEmpty(),
                        createdAtEpoch = System.currentTimeMillis()
                    )
                )
                val mins = (durationSeconds / 60).coerceAtLeast(1)
                db.masteryDao().addMinutes("eng_academic_writing", mins)
                if (eval.passedTarget) {
                    db.masteryDao().addProblems("eng_academic_writing", 1)
                }
            }
            statusMsgFlow.value = "Writing dievaluasi: ~Band ${eval.estimatedBand} (${eval.wordCount} kata · skor ${eval.overallScore}/100)."
        } else {
            statusMsgFlow.value = "Tulis minimal beberapa kalimat dulu sebelum memeriksa."
        }
        return eval
    }

    fun triggerPushReminderTest() {
        val nextBlock = uiState.value.recommendedTodaySchedule.firstOrNull()
        val nearest = uiState.value.evaluatedScholarships.firstOrNull()
        val intent = android.content.Intent(context, com.lockin.app.service.ScheduleReminderReceiver::class.java).apply {
            putExtra("title", nextBlock?.title ?: nearest?.scholarship?.name ?: "Scholarin Focus")
            putExtra("category", nextBlock?.category ?: "WIB")
            putExtra("duration", nextBlock?.durationMinutes ?: 45)
            putExtra("reqCode", 4099)
        }
        context.sendBroadcast(intent)
        statusMsgFlow.value = "Notifikasi pengingat jadwal WIB dikirim."
    }

    fun cycleMasteryStage(node: MasteryNodeEntity, proofNote: String = node.proofNote) {
        val skill = uiState.value.adaptivePlan.skillStates.firstOrNull { it.nodeId == node.id }
        if (skill != null && !skill.prerequisitesMet) {
            statusMsgFlow.value = "Blok masih terkunci. ${skill.nextLevelRequirementText}."
            return
        }
        val canMarkProven = skill == null || skill.unlockedLevel >= 3
        val next = when (node.stage) {
            "UNSTARTED" -> "LEARNED"
            "LEARNED" -> "PRACTICED"
            "PRACTICED" -> if (canMarkProven) "PROVEN" else "UNSTARTED"
            else -> "UNSTARTED"
        }
        if (node.stage == "PRACTICED" && !canMarkProven) {
            statusMsgFlow.value = "Status PROVEN terbuka otomatis setelah kamu menuntaskan Lv 1 dan Lv 2 di blok ini."
        }
        viewModelScope.launch(Dispatchers.IO) {
            db.masteryDao().update(node.copy(stage = next, proofNote = proofNote))
        }
    }

    fun toggleProjectMilestone(project: PortfolioProjectEntity, index: Int) {
        val milestones = runCatching {
            json.decodeFromString<List<ProjectMilestone>>(project.milestonesJson)
        }.getOrDefault(emptyList())
        val updated = milestones.mapIndexed { i, m -> if (i == index) m.copy(done = !m.done) else m }
        val status = when {
            updated.isNotEmpty() && updated.all { it.done } -> "SHIPPED"
            updated.any { it.done } -> "ACTIVE"
            else -> project.status
        }
        viewModelScope.launch(Dispatchers.IO) {
            db.portfolioDao().upsert(project.copy(milestonesJson = json.encodeToString(updated), status = status))
        }
    }

    fun addPortfolioProject(title: String, domain: String, hookNote: String) {
        val milestones = listOf(
            ProjectMilestone("Desain arsitektur & setup repository GitHub", false),
            ProjectMilestone("Implementasi inti & uji metrik", false),
            ProjectMilestone("Dokumentasi README + demo video 60 detik", false)
        )
        viewModelScope.launch(Dispatchers.IO) {
            db.portfolioDao().upsert(
                PortfolioProjectEntity(
                    id = "proj_${UUID.randomUUID().toString().take(8)}",
                    title = title.trim(),
                    domain = domain,
                    status = "ACTIVE",
                    repoUrl = "",
                    milestonesJson = json.encodeToString(milestones),
                    essayHookNote = hookNote.trim()
                )
            )
        }
    }

    fun toggleScheduleBlock(block: StudyScheduleBlockEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.scheduleDao().upsert(block.copy(isEnabled = !block.isEnabled))
            ScheduleAlarmScheduler.scheduleAll(context, db.scheduleDao().getAllOnce())
        }
    }

    fun addScheduleBlock(
        dayOfWeek: Int,
        hour: Int,
        minute: Int,
        durationMinutes: Int,
        category: String,
        title: String,
        autoBlock: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            db.scheduleDao().upsert(
                StudyScheduleBlockEntity(
                    id = "sch_${UUID.randomUUID().toString().take(8)}",
                    dayOfWeek = dayOfWeek,
                    startMinuteOfDay = hour * 60 + minute,
                    durationMinutes = durationMinutes,
                    category = category,
                    linkedId = "",
                    title = title.trim(),
                    autoBlockApps = autoBlock,
                    reminderMinutesBefore = 10,
                    isEnabled = true
                )
            )
            ScheduleAlarmScheduler.scheduleAll(context, db.scheduleDao().getAllOnce())
        }
    }

    fun deleteScheduleBlock(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            ScheduleAlarmScheduler.cancelAlarmForBlock(context, id)
            db.scheduleDao().deleteById(id)
            ScheduleAlarmScheduler.scheduleAll(context, db.scheduleDao().getAllOnce())
        }
    }

    fun saveScheduleTimesForDay(
        dayOfWeek: Int,
        updatedBlocks: List<StudyScheduleBlockEntity>,
        markPlannedDateIso: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val persistable = updatedBlocks
                .filter { it.category != "DIAGNOSTIC" }
                .map { it.copy(dayOfWeek = dayOfWeek, autoBlockApps = it.isEnabled) }
            if (persistable.isNotEmpty()) {
                db.scheduleDao().upsertAll(persistable)
            }
            if (!markPlannedDateIso.isNullOrBlank()) {
                prefs.setLastPlannedDateWib(markPlannedDateIso)
            }
            ScheduleAlarmScheduler.scheduleAll(context, db.scheduleDao().getAllOnce())
            statusMsgFlow.value = "Jam belajar tersimpan & alarm WIB diperbarui."
        }
    }

    fun toggleBlockedApp(packageName: String, label: String, currentlyBlocked: Boolean, limitMinutes: Int = 15) {
        if (packageName in AppBlockerRuleEvaluator.PERMANENT_WHITELIST) return
        viewModelScope.launch(Dispatchers.IO) {
            db.blockerDao().upsertRule(
                BlockedAppRuleEntity(
                    packageName = packageName,
                    appLabel = label,
                    category = "SOCIAL",
                    isBlocked = !currentlyBlocked,
                    dailyLimitMinutes = limitMinutes,
                    isWhitelistedLocked = false
                )
            )
        }
    }

    fun updateAppDailyLimit(rule: BlockedAppRuleEntity, limitMinutes: Int) {
        if (rule.isWhitelistedLocked) return
        viewModelScope.launch(Dispatchers.IO) {
            db.blockerDao().upsertRule(rule.copy(dailyLimitMinutes = limitMinutes))
        }
    }

    fun blockAllDetectedSocialAndGames() {
        val detected = installedAppsFlow.value
        viewModelScope.launch(Dispatchers.IO) {
            for (app in detected) {
                if (app.packageName in AppBlockerRuleEvaluator.PERMANENT_WHITELIST) continue
                if (app.isLikelySocialOrGame) {
                    db.blockerDao().upsertRule(
                        BlockedAppRuleEntity(
                            packageName = app.packageName,
                            appLabel = app.label,
                            category = "SOCIAL",
                            isBlocked = true,
                            dailyLimitMinutes = 15,
                            isWhitelistedLocked = false
                        )
                    )
                }
            }
            statusMsgFlow.value = "Semua aplikasi sosmed & game terdeteksi telah diblokir."
        }
    }

    fun startEnglishTranscript() {
        speechTranscriber.startListening()
    }

    fun stopEnglishTranscript() {
        speechTranscriber.stopListening()
    }

    fun updateManualTranscript(text: String) {
        speechTranscriber.setManualTranscript(text)
    }

    fun clearEnglishTranscript() {
        speechTranscriber.clear()
    }

    fun startOralRecording(): String? {
        speechTranscriber.stopListening()
        return runCatching { audioRecorder.startRecording() }
            .onFailure { statusMsgFlow.value = it.message ?: "Izin mikrofon diperlukan untuk Speaking Lab." }
            .getOrNull()
    }

    fun discardOralRecording() {
        audioRecorder.discardRecording()
    }

    fun stopAndSaveOralRecording(
        promptTitle: String,
        promptType: String,
        notes: String,
        transcript: String = speechTranscriber.state.value.finalTranscript,
        expectedNumericAnswer: Double? = null,
        solutionSteps: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            busySyncFlow.value = true
            val res = audioRecorder.stopRecording()
            if (res == null) {
                busySyncFlow.value = false
                return@launch
            }
            if (!res.speechDetected) {
                File(res.filePath).delete()
                busySyncFlow.value = false
                statusMsgFlow.value = "Suara tidak terdeteksi (${res.avgRmsDb.toInt()} dB). Dekatkan mikrofon lalu rekam ulang."
                return@launch
            }
            val audit = SpeakingEvaluationEngine.evaluate(
                dsp = res.dspMetrics,
                promptText = promptTitle,
                transcript = transcript,
                durationSeconds = res.durationSeconds,
                expectedNumericAnswer = expectedNumericAnswer,
                solutionSteps = solutionSteps
            )
            _lastSpeakingAudit.value = audit
            val effectiveRating = if (res.suggestedRating == "SMOOTH" && audit.overallScore < 68) "NEEDS_POLISH" else res.suggestedRating
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                db.oralRecordingDao().insert(
                    OralDrillRecordingEntity(
                        id = UUID.randomUUID().toString(),
                        promptTitle = promptTitle,
                        promptType = promptType,
                        filePath = res.filePath,
                        durationSeconds = res.durationSeconds,
                        pausesOver5Sec = res.pausesOver5Sec,
                        longestPauseSec = res.longestPauseSec,
                        avgRmsDb = res.avgRmsDb,
                        voicedRatio = res.voicedRatio,
                        speechRateSps = res.speechRateSps,
                        pitchVarianceHz = res.pitchVarianceHz,
                        structureScore = res.structureScore,
                        weaknessTags = res.weaknessTags,
                        coachingAdvice = audit.summaryAdvice,
                        selfRating = effectiveRating,
                        createdAtEpoch = System.currentTimeMillis(),
                        notes = notes,
                        overallScore = audit.overallScore,
                        estimatedBand = audit.estimatedBand.toString(),
                        fillerStretchCount = res.dspMetrics.fillerStretchCount,
                        stumbleCount = res.dspMetrics.stumbleCount,
                        transcript = transcript.trim(),
                        primaryWeaknessTag = audit.primaryWeaknessTag
                    )
                )
                val targetId = if (promptType == "ORAL_MATH") "eng_oral_math" else "eng_interview_academic"
                db.masteryDao().addMinutes(targetId, (res.durationSeconds / 60).coerceAtLeast(1))
                if (audit.overallScore >= 68 && res.pausesOver5Sec == 0) {
                    db.masteryDao().addProblems(targetId, 1)
                }
            }
            // Clear transcript after saving so it never leaks into the next prompt
            speechTranscriber.clear()
            busySyncFlow.value = false
            statusMsgFlow.value = "Speaking diaudit (~Band ${audit.estimatedBand} | ${audit.overallScore}/100): ${audit.summaryAdvice}"
        }
    }

    fun playOralRecording(path: String, onDone: () -> Unit) {
        if (path.isBlank() || !File(path).exists()) {
            statusMsgFlow.value = "Berkas audio rekaman tidak ditemukan di perangkat ini."
            onDone()
            return
        }
        audioRecorder.play(path, onDone)
    }

    fun stopOralPlayback() {
        audioRecorder.stopPlayback()
    }

    fun deleteOralRecording(rec: OralDrillRecordingEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            audioRecorder.stopPlayback()
            db.oralRecordingDao().deleteById(rec.id)
            runCatching { File(rec.filePath).delete() }
        }
    }

    fun exportBackupJson() {
        viewModelScope.launch(Dispatchers.IO) {
            val outDir = File(context.filesDir, "docs").apply { mkdirs() }
            val outFile = File(outDir, "lockin_backup.json")
            val snapshot = backupManager.buildSnapshot()
            outFile.writeText(json.encodeToString(snapshot))
            prefs.saveBackupStatus(snapshot.exportedAtEpoch, "Cadangan lokal (${backupManager.countRecords(snapshot)} item)")
            pdfManager.openFileExternally(outFile.absolutePath)
        }
    }

    fun signInWithGoogleAccount(email: String, displayName: String, provider: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            statusMsgFlow.value = "Email Google tidak valid."
            return
        }
        viewModelScope.launch {
            prefs.saveGoogleAccount(
                email = cleanEmail,
                displayName = displayName.trim().ifBlank { cleanEmail.substringBefore("@") },
                provider = provider
            )
            statusMsgFlow.value = "Akun Google terhubung: $cleanEmail"
        }
    }

    fun signOutGoogleAccount() {
        viewModelScope.launch {
            prefs.clearGoogleAccount()
            statusMsgFlow.value = "Akun Google dilepas."
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            busySyncFlow.value = true
            backupManager.exportFullSnapshotToUri(uri)
                .onSuccess { res ->
                    statusMsgFlow.value = "${res.summary}."
                }
                .onFailure { err ->
                    statusMsgFlow.value = err.message ?: "Gagal menyimpan cadangan."
                }
            busySyncFlow.value = false
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            busySyncFlow.value = true
            backupManager.restoreFullSnapshotFromUri(uri)
                .onSuccess { res ->
                    ScheduleAlarmScheduler.scheduleAll(context, db.scheduleDao().getAllOnce())
                    statusMsgFlow.value = "${res.summary}."
                }
                .onFailure { err ->
                    statusMsgFlow.value = err.message ?: "File cadangan tidak valid."
                }
            busySyncFlow.value = false
        }
    }

    fun computeStreakDays(sessions: List<FocusSessionEntity>): Int {
        if (sessions.isEmpty()) return 0
        val zone = ZoneId.systemDefault()
        val activeDays = sessions
            .map { Instant.ofEpochMilli(it.startedAtEpoch).atZone(zone).toLocalDate() }
            .toSet()
        var streak = 0
        var cursor = LocalDate.now(zone)
        if (!activeDays.contains(cursor)) {
            cursor = cursor.minusDays(1)
        }
        while (activeDays.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}
