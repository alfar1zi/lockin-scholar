package com.lockin.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lockin.app.ui.FocusNavigationRequest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockin.app.R
import com.lockin.app.data.local.StudyScheduleBlockEntity
import com.lockin.app.domain.AppBlockerRuleEvaluator
import com.lockin.app.domain.DailySchedulePlanner
import com.lockin.app.domain.WibTimeConverter
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.CalmBottomSheet
import com.lockin.app.ui.components.CalmProgressBar
import com.lockin.app.ui.components.IosGroupDivider
import com.lockin.app.ui.components.IosInsetGroup
import com.lockin.app.ui.components.IosLargeHeader
import com.lockin.app.ui.components.IosSectionLabel
import com.lockin.app.ui.components.IosSlimBanner
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalFocusOrb
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.QuietSubTabRow
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.dayOfWeekLabel
import com.lockin.app.ui.components.formatMinuteOfDay
import com.lockin.app.ui.theme.LockInColors
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: MainUiState,
    vm: MainViewModel,
    onNavigateToFocus: () -> Unit,
    onNavigateToBlocker: () -> Unit,
    onNavigateToScholarships: () -> Unit
) {
    val nowEpoch = System.currentTimeMillis()
    val wibNow = remember(nowEpoch / 60_000L) { ZonedDateTime.now(WibTimeConverter.WIB_ZONE) }
    val wibDate = wibNow.toLocalDate()
    val todayDow = wibDate.dayOfWeek.value
    val tomorrowDate = wibDate.plusDays(1)
    val tomorrowDow = tomorrowDate.dayOfWeek.value
    val tomorrowIso = tomorrowDate.toString()
    val needsEveningTomorrowPlan = wibNow.hour >= 19 && state.settings.lastPlannedDateWib != tomorrowIso
    val dateSubtitle = remember(wibDate) {
        val monthShort = wibDate.format(DateTimeFormatter.ofPattern("d MMM", Locale("id", "ID")))
        "${dayOfWeekLabel(todayDow)}, $monthShort"
    }
    val todaySchedules = state.recommendedTodaySchedule
    val eligibleList = state.evaluatedScholarships.filter { it.isEligibleNow }
    val nearest = eligibleList.firstOrNull() ?: state.evaluatedScholarships.firstOrNull()
    val activeScheduleNow = remember(state.schedules, nowEpoch / 60_000L) {
        AppBlockerRuleEvaluator.findActiveStudyBlock(state.schedules, wibNow)
    }
    val shieldActive = state.settings.focusShieldManualOn ||
        (state.settings.blockDuringSchedule && activeScheduleNow != null) ||
        (state.timer.isRunning && state.timer.blockApps)
    val streak = vm.computeStreakDays(state.sessions)
    val updateState by vm.appUpdateState.collectAsState()

    var selectedTimelineBlock by remember { mutableStateOf<StudyScheduleBlockEntity?>(null) }
    var showBktSheet by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var showSchedulePlannerSheet by remember { mutableStateOf(false) }
    var plannerDayTab by remember { mutableIntStateOf(1) } // 0 = Hari Ini, 1 = Besok

    val timerProgress = if (state.timer.isRunning && state.timer.totalSeconds > 0) {
        (state.timer.totalSeconds - state.timer.remainingSeconds).toFloat() / state.timer.totalSeconds.toFloat()
    } else if (shieldActive) 1f else 0.16f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            IosLargeHeader(
                title = "Today",
                subtitle = dateSubtitle,
                trailing = {
                    // Single calm unified status pill (Streak + Shield)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (shieldActive) LockInColors.AccentBg else LockInColors.Surface)
                            .border(
                                0.75.dp,
                                if (shieldActive) LockInColors.Accent.copy(alpha = 0.28f) else LockInColors.Hairline,
                                RoundedCornerShape(50)
                            )
                            .clickable { onNavigateToBlocker() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            PhosphorIcon(R.drawable.ic_fire, tint = LockInColors.Amber, size = 14.dp)
                            Text(
                                text = "${streak} hari",
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.Ink,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(12.dp)
                                .background(LockInColors.Hairline)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            PhosphorIcon(
                                resId = if (shieldActive) R.drawable.ic_shield_check else R.drawable.ic_shield,
                                tint = if (shieldActive) LockInColors.AccentHi else LockInColors.Muted,
                                size = 14.dp
                            )
                            Text(
                                text = if (shieldActive) "On" else "Shield",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (shieldActive) LockInColors.AccentHi else LockInColors.Muted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            )
        }

        // Ultra-slim 1-line contextual banner ONLY when update or initial placement is pending
        updateState.availableUpdate?.let { upd ->
            item {
                IosSlimBanner(
                    title = "Update ${upd.tagName} tersedia",
                    badge = if (updateState.downloading) "${updateState.downloadProgress}%" else "Detail",
                    onClick = { showUpdateSheet = true }
                )
            }
        }

        if (!state.settings.diagnosticCompleted) {
            item {
                IosSlimBanner(
                    title = "Pemetaan Awal BKT",
                    badge = "6 mnt",
                    onClick = { vm.openDiagnostic() }
                )
            }
        }

        if (needsEveningTomorrowPlan) {
            item {
                IosSlimBanner(
                    title = "Atur jam belajar besok (${dayOfWeekLabel(tomorrowDow)})",
                    badge = "Pilih Jam",
                    onClick = {
                        plannerDayTab = 1
                        showSchedulePlannerSheet = true
                    }
                )
            }
        }

        // Minimal Hero Focus Card (one focal point, generous breathing room)
        item {
            val isDiagnosticHero = !state.timer.isRunning && state.nextAction?.category == "DIAGNOSTIC"
            BentoTile {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val effectivePhaseMode = if (state.timer.isRunning) state.timer.mode else "DEEP_WORK"
                    OpalFocusOrb(
                        isActive = shieldActive,
                        progress = timerProgress,
                        phaseMode = effectivePhaseMode,
                        centerLabel = if (state.timer.isRunning) {
                            String.format("%02d:%02d", state.timer.remainingSeconds / 60, state.timer.remainingSeconds % 60)
                        } else if (isDiagnosticHero) "6m"
                        else if (shieldActive) "Aktif" else "${state.nextAction?.suggestedMinutes ?: 45}m",
                        centerSub = when {
                            state.timer.isRunning && state.timer.mode == "SHORT_BREAK" -> "Istirahat"
                            state.timer.isRunning && state.timer.mode == "LONG_BREAK" -> "Istirahat Panjang"
                            isDiagnosticHero -> "Langkah 1"
                            state.timer.isRunning && !state.timer.blockApps -> "Belajar Tambahan"
                            shieldActive -> "Jam Belajar Terkunci"
                            else -> "Sesi Berikutnya"
                        },
                        size = 188.dp,
                        onClick = {
                            when {
                                state.timer.isRunning -> {
                                    vm.requestFocusNavigation(FocusNavigationRequest(subTab = 0))
                                    onNavigateToFocus()
                                }
                                isDiagnosticHero || !state.settings.diagnosticCompleted -> vm.openDiagnostic()
                                else -> {
                                    vm.requestFocusNavigation(FocusNavigationRequest(subTab = 0))
                                    onNavigateToFocus()
                                }
                            }
                        }
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = state.nextAction?.title ?: "Deep Work Session",
                        style = MaterialTheme.typography.titleMedium,
                        color = LockInColors.Ink,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(16.dp))

                    LiquidGlassPrimaryButton(
                        onClick = {
                            val rec = state.nextAction
                            if (state.timer.isRunning) {
                                vm.requestFocusNavigation(FocusNavigationRequest(subTab = 0))
                                onNavigateToFocus()
                                return@LiquidGlassPrimaryButton
                            }
                            if (rec?.category == "DIAGNOSTIC") {
                                vm.openDiagnostic()
                                return@LiquidGlassPrimaryButton
                            }
                            if (rec?.category == "ADMIN") {
                                vm.requestScholarshipTab(3)
                                onNavigateToScholarships()
                                return@LiquidGlassPrimaryButton
                            }
                            if (rec != null) {
                                when {
                                    rec.linkedId == "eng_academic_writing" -> {
                                        vm.requestFocusNavigation(FocusNavigationRequest(subTab = 3, nodeId = rec.linkedId))
                                    }
                                    rec.category == "ENGLISH" -> {
                                        val om = if (rec.linkedId == "eng_interview_academic") 2 else 0
                                        vm.requestFocusNavigation(FocusNavigationRequest(subTab = 1, oralMode = om, nodeId = rec.linkedId))
                                    }
                                    else -> {
                                        vm.startFocusSession(
                                            title = rec.title,
                                            category = rec.category,
                                            linkedId = rec.linkedId,
                                            mode = "DEEP_WORK",
                                            minutes = rec.suggestedMinutes
                                        )
                                        vm.requestFocusNavigation(
                                            FocusNavigationRequest(
                                                subTab = 0,
                                                nodeId = rec.linkedId,
                                                targetTitle = rec.title,
                                                category = rec.category
                                            )
                                        )
                                    }
                                }
                            }
                            onNavigateToFocus()
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        PhosphorIcon(R.drawable.ic_play, tint = LockInColors.OnAccent, size = 15.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                state.timer.isRunning -> "Buka Timer"
                                isDiagnosticHero -> "Mulai Tes Awal"
                                else -> "Mulai Fokus"
                            },
                            color = LockInColors.OnAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Minimal 2-Column Apple Health-style Metric Strip (tap either tile for details)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { showBktSheet = true }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Kesiapan", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            PhosphorIcon(R.drawable.ic_caret_right, tint = LockInColors.Subtle, size = 14.dp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "${state.adaptivePlan.overallReadinessPercent}%",
                            style = MaterialTheme.typography.displaySmall,
                            color = LockInColors.Ink
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = state.adaptivePlan.topFocusNode?.title?.substringAfter(": ")?.trim() ?: "Model BKT",
                            style = MaterialTheme.typography.labelMedium,
                            color = LockInColors.Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                BentoTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = onNavigateToScholarships
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Target", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            PhosphorIcon(R.drawable.ic_caret_right, tint = LockInColors.Subtle, size = 14.dp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (nearest != null && nearest.daysRemaining >= 0) "${nearest.daysRemaining} hari" else "${state.dynamicProfile.verifiedDocsCount}/${state.dynamicProfile.totalDocsCount}",
                            style = MaterialTheme.typography.displaySmall,
                            color = LockInColors.Ink
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = nearest?.scholarship?.name
                                ?.removePrefix("SH: ")
                                ?.removePrefix("University of ")
                                ?: "Berkas ${state.dynamicProfile.verifiedDocsCount}/${state.dynamicProfile.totalDocsCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = LockInColors.Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Minimal InsetGrouped Schedule List (tap row for details, "Atur Waktu" for flexible daily/tomorrow timing)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IosSectionLabel(
                    title = "Jadwal Hari Ini",
                    actionLabel = "Atur Waktu",
                    onAction = {
                        plannerDayTab = if (wibNow.hour >= 19) 1 else 0
                        showSchedulePlannerSheet = true
                    }
                )

                IosInsetGroup {
                    todaySchedules.forEachIndexed { idx, block ->
                        val isDiagnostic = block.category == "DIAGNOSTIC"
                        val isStudyMode = block.category !in setOf("PROJECT", "ADMIN")
                        val dotColor = when {
                            isDiagnostic -> LockInColors.Amber
                            isStudyMode -> LockInColors.Accent
                            else -> LockInColors.ShortBreak
                        }
                        val startClock = if (isDiagnostic) "Awal" else formatMinuteOfDay(block.startMinuteOfDay)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isDiagnostic) vm.openDiagnostic() else selectedTimelineBlock = block
                                }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = startClock,
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.Muted,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(46.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = block.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LockInColors.Ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${block.durationMinutes} mnt",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LockInColors.Subtle
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            PhosphorIcon(R.drawable.ic_caret_right, tint = LockInColors.Subtle, size = 15.dp)
                        }
                        if (idx < todaySchedules.lastIndex) {
                            IosGroupDivider(startIndent = 64.dp)
                        }
                    }
                }
            }
        }
    }

    // Progressive Disclosure Sheet 1: Schedule Block Details
    selectedTimelineBlock?.let { block ->
        val detail = remember(block.id, state.masteryNodes, state.projects, state.documents, state.weaknessReport) {
            DailySchedulePlanner.buildDetailForBlock(
                block = block,
                masteryNodes = state.masteryNodes,
                projects = state.projects,
                documents = state.documents,
                weaknessReport = state.weaknessReport
            )
        }
        CalmBottomSheet(
            onDismissRequest = { selectedTimelineBlock = null }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(detail.timeWindowWib, fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                    StatusPill(detail.modeType, fg = LockInColors.Muted, bg = LockInColors.SurfaceAlt)
                }

                Text(block.title, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(LockInColors.Bg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Progres", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        Text(detail.linkedProgressText, style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                    }
                    CalmProgressBar(
                        progress = detail.linkedProgressRatio,
                        color = LockInColors.Accent,
                        trackColor = LockInColors.SurfaceAlt
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(detail.actionTitle, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    detail.actionSteps.forEachIndexed { i, step ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Accent, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(8.dp))
                            Text(step, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                        }
                    }
                }

                if (detail.weaknessTip.isNotBlank()) {
                    Text(
                        text = detail.weaknessTip,
                        style = MaterialTheme.typography.bodySmall,
                        color = LockInColors.Muted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (block.category in setOf("MATH", "PHYSICS")) {
                        LiquidGlassButton(
                            onClick = {
                                val p = block.title
                                selectedTimelineBlock = null
                                vm.openScratchpad(p) {}
                            },
                            modifier = Modifier.weight(0.42f)
                        ) {
                            PhosphorIcon(R.drawable.ic_pencil, tint = LockInColors.Ink, size = 15.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Coretan", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    LiquidGlassPrimaryButton(
                        onClick = {
                            selectedTimelineBlock = null
                            when {
                                block.category == "ADMIN" -> {
                                    vm.requestScholarshipTab(3)
                                    onNavigateToScholarships()
                                }
                                block.linkedId == "eng_academic_writing" -> {
                                    vm.requestFocusNavigation(FocusNavigationRequest(subTab = 3, nodeId = block.linkedId))
                                    onNavigateToFocus()
                                }
                                block.category == "ENGLISH" -> {
                                    val om = if (block.linkedId == "eng_interview_academic") 2 else 0
                                    vm.requestFocusNavigation(FocusNavigationRequest(subTab = 1, oralMode = om, nodeId = block.linkedId))
                                    onNavigateToFocus()
                                }
                                else -> {
                                    if (!state.timer.isRunning) {
                                        vm.startFocusSession(
                                            title = block.title,
                                            category = block.category,
                                            linkedId = block.linkedId,
                                            mode = "DEEP_WORK",
                                            minutes = block.durationMinutes
                                        )
                                    }
                                    vm.requestFocusNavigation(
                                        FocusNavigationRequest(
                                            subTab = if (block.category in setOf("MATH", "PHYSICS")) 2 else 0,
                                            nodeId = block.linkedId.takeIf { it.isNotBlank() },
                                            targetTitle = block.title,
                                            category = block.category
                                        )
                                    )
                                    onNavigateToFocus()
                                }
                            }
                        },
                        modifier = Modifier.weight(0.58f)
                    ) {
                        PhosphorIcon(R.drawable.ic_zap, tint = LockInColors.OnAccent, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (block.category == "ADMIN") "Buka Vault" else "Mulai Blok",
                            color = LockInColors.OnAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Progressive Disclosure Sheet 2: BKT Adaptive Guidance
    if (showBktSheet) {
        val plan = state.adaptivePlan
        CalmBottomSheet(
            onDismissRequest = { showBktSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Panduan Adaptif BKT", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill("${plan.overallReadinessPercent}% Siap", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                }
                Text(plan.headlineGuidance, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)

                plan.skillStates.take(8).forEach { sk ->
                    val isLocked = !sk.prerequisitesMet
                    val isUnmeasured = !sk.hasRealPractice && sk.attemptsCount == 0
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(sk.title, style = MaterialTheme.typography.bodyMedium, color = if (isLocked) LockInColors.Subtle else LockInColors.Ink, fontWeight = FontWeight.Medium)
                            Text(
                                text = when {
                                    isLocked -> "Terkunci"
                                    isUnmeasured -> "Belum diukur"
                                    else -> "${sk.effectiveMasteryPercent}%"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    isLocked -> LockInColors.Subtle
                                    sk.status == "PERLU PONDASI" -> LockInColors.Urgent
                                    else -> LockInColors.Muted
                                }
                            )
                        }
                        CalmProgressBar(
                            progress = if (isLocked || isUnmeasured) 0f else sk.effectiveMasteryPercent / 100f,
                            color = if (sk.needsSpacedReview) LockInColors.ShortBreak else LockInColors.Accent
                        )
                    }
                }

                LiquidGlassPrimaryButton(
                    onClick = {
                        showBktSheet = false
                        if (!state.settings.diagnosticCompleted) vm.openDiagnostic() else onNavigateToFocus()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (!state.settings.diagnosticCompleted) "Mulai Pemetaan Awal" else "Lanjut Latihan",
                        color = LockInColors.OnAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Progressive Disclosure Sheet 3: Safe Auto-Update
    if (showUpdateSheet && updateState.availableUpdate != null) {
        val upd = updateState.availableUpdate!!
        val sessionActive = state.timer.isRunning || state.oralMeter.isRecording
        CalmBottomSheet(
            onDismissRequest = { showUpdateSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Update ${upd.tagName}", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill("Data Aman", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                }
                Text(
                    text = upd.releaseNotes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LockInColors.Muted
                )
                Text(
                    text = "SHA-256 diverifikasi otomatis dan data BKT dicadangkan sebelum pemasangan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LockInColors.Subtle
                )
                updateState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (msg.contains("gagal", true) || msg.contains("tidak cocok", true)) LockInColors.Urgent else LockInColors.AccentHi
                    )
                }
                if (updateState.downloading) {
                    CalmProgressBar(
                        progress = (updateState.downloadProgress / 100f).coerceIn(0f, 1f),
                        color = LockInColors.Accent
                    )
                    Text("Mengunduh ${updateState.downloadProgress}%...", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                } else {
                    if (sessionActive) {
                        Text("Jeda sesi fokus atau rekaman suara dulu sebelum memasang update.", style = MaterialTheme.typography.labelMedium, color = LockInColors.Amber)
                    }
                    LiquidGlassPrimaryButton(
                        onClick = { vm.downloadAndInstallUpdate() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !sessionActive
                    ) {
                        Text(
                            text = when {
                                updateState.needsInstallPermission -> "Izinkan & Pasang"
                                updateState.verifiedApkPath != null -> "Pasang Sekarang"
                                else -> "Update Aman"
                            },
                            color = LockInColors.OnAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Progressive Disclosure Sheet 4: Flexible Nightly & Daily Time Picker (Fixed System Duration, User Picks Clock Times)
    if (showSchedulePlannerSheet) {
        val draftByDow = remember { mutableStateMapOf<Int, List<StudyScheduleBlockEntity>>() }
        val targetDow = if (plannerDayTab == 0) todayDow else tomorrowDow
        val rawBase = if (plannerDayTab == 0) {
            state.schedules.filter { it.dayOfWeek == todayDow }.ifEmpty { state.recommendedTodaySchedule.filter { it.category != "DIAGNOSTIC" } }
        } else {
            state.schedules.filter { it.dayOfWeek == tomorrowDow }.ifEmpty { state.recommendedTomorrowSchedule }
        }
        val initialForDow = remember(targetDow, state.schedules) {
            DailySchedulePlanner.buildRecommendedDailyScheduleForDay(
                dayOfWeek = targetDow,
                existingForDay = rawBase.map { it.copy(isEnabled = true) },
                weaknessReport = state.weaknessReport,
                adaptivePlan = state.adaptivePlan,
                diagnosticCompleted = true
            ).map { rec ->
                val saved = rawBase.firstOrNull { it.id == rec.id }
                if (saved != null) rec.copy(isEnabled = saved.isEnabled) else rec
            }
        }
        val draftBlocks = draftByDow[targetDow] ?: initialForDow
        fun updateDraft(newList: List<StudyScheduleBlockEntity>) {
            draftByDow[targetDow] = newList
        }

        val enabledSorted = draftBlocks.filter { it.isEnabled }.sortedBy { it.startMinuteOfDay }
        val hasOverlap = enabledSorted.zipWithNext().any { (a, b) ->
            (a.startMinuteOfDay + a.durationMinutes) > b.startMinuteOfDay
        }

        CalmBottomSheet(
            onDismissRequest = { showSchedulePlannerSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Atur Jam Belajar", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                Text(
                    "Materi dan durasi sudah disusun sistem. Pilih jam mulai di sela kuliah atau kegiatanmu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LockInColors.Muted
                )

                QuietSubTabRow(
                    options = listOf("Hari Ini (${dayOfWeekLabel(todayDow)})", "Besok (${dayOfWeekLabel(tomorrowDow)})"),
                    selectedIndex = plannerDayTab,
                    onSelect = { plannerDayTab = it }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    draftBlocks.forEachIndexed { idx, block ->
                        val endMin = (block.startMinuteOfDay + block.durationMinutes).coerceAtMost(23 * 60 + 55)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(LockInColors.Bg)
                                .border(0.75.dp, LockInColors.Hairline, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = block.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (block.isEnabled) LockInColors.Ink else LockInColors.Subtle,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Durasi tetap: ${block.durationMinutes} mnt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LockInColors.Accent
                                    )
                                }
                                Switch(
                                    checked = block.isEnabled,
                                    onCheckedChange = { on ->
                                        updateDraft(draftBlocks.mapIndexed { i, b ->
                                            if (i == idx) b.copy(isEnabled = on) else b
                                        })
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = LockInColors.SurfacePure,
                                        checkedTrackColor = LockInColors.Accent,
                                        uncheckedThumbColor = LockInColors.SurfacePure,
                                        uncheckedTrackColor = LockInColors.SurfaceAlt,
                                        uncheckedBorderColor = LockInColors.Border
                                    )
                                )
                            }

                            if (block.isEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(LockInColors.SurfaceAlt)
                                            .clickable {
                                                updateDraft(draftBlocks.mapIndexed { i, b ->
                                                    if (i == idx) b.copy(startMinuteOfDay = (b.startMinuteOfDay - 15).coerceAtLeast(300)) else b
                                                })
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text("-15m", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                                    }

                                    Text(
                                        text = "${formatMinuteOfDay(block.startMinuteOfDay)} - ${formatMinuteOfDay(endMin)} WIB",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        color = LockInColors.Ink,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(LockInColors.SurfaceAlt)
                                            .clickable {
                                                updateDraft(draftBlocks.mapIndexed { i, b ->
                                                    if (i == idx) b.copy(startMinuteOfDay = (b.startMinuteOfDay + 15).coerceAtMost(23 * 60)) else b
                                                })
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text("+15m", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("07:00" to 420, "13:00" to 780, "16:30" to 990, "19:30" to 1170, "21:00" to 1260).forEach { (lbl, mins) ->
                                        val chosen = block.startMinuteOfDay == mins
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (chosen) LockInColors.AccentBg else LockInColors.SurfacePure)
                                                .border(0.75.dp, if (chosen) LockInColors.Accent else LockInColors.Hairline, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    updateDraft(draftBlocks.mapIndexed { i, b ->
                                                        if (i == idx) b.copy(startMinuteOfDay = mins) else b
                                                    })
                                                }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (chosen) LockInColors.AccentHi else LockInColors.Muted,
                                                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = LockInColors.Hairline, thickness = 0.75.dp)

                if (hasOverlap) {
                    Text(
                        text = "Ada dua blok aktif yang waktunya bertabrakan. Geser salah satu jam sebelum menyimpan.",
                        style = MaterialTheme.typography.labelMedium,
                        color = LockInColors.Urgent
                    )
                }

                LiquidGlassPrimaryButton(
                    onClick = {
                        vm.saveScheduleTimesForDay(
                            dayOfWeek = targetDow,
                            updatedBlocks = draftBlocks,
                            markPlannedDateIso = if (plannerDayTab == 1) tomorrowIso else null
                        )
                        showSchedulePlannerSheet = false
                    },
                    enabled = !hasOverlap,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("Simpan Jadwal", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
