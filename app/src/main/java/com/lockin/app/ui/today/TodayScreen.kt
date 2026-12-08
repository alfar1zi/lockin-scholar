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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockin.app.R
import com.lockin.app.data.local.StudyScheduleBlockEntity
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
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.dayOfWeekLabel
import com.lockin.app.ui.components.formatMinuteOfDay
import com.lockin.app.ui.theme.LockInColors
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
    val wibDate = remember(nowEpoch / 60_000L) { WibTimeConverter.toWibDate(nowEpoch) }
    val todayDow = wibDate.dayOfWeek.value
    val dateSubtitle = remember(wibDate) {
        val monthShort = wibDate.format(DateTimeFormatter.ofPattern("d MMM", Locale("id", "ID")))
        "${dayOfWeekLabel(todayDow)}, $monthShort"
    }
    val todaySchedules = state.recommendedTodaySchedule
    val eligibleList = state.evaluatedScholarships.filter { it.isEligibleNow }
    val nearest = eligibleList.firstOrNull() ?: state.evaluatedScholarships.firstOrNull()
    val shieldActive = state.settings.focusShieldManualOn || state.timer.isRunning
    val streak = vm.computeStreakDays(state.sessions)
    val updateState by vm.appUpdateState.collectAsState()

    var selectedTimelineBlock by remember { mutableStateOf<StudyScheduleBlockEntity?>(null) }
    var showBktSheet by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }

    val timerProgress = if (state.timer.isRunning && state.timer.totalSeconds > 0) {
        (state.timer.totalSeconds - state.timer.remainingSeconds).toFloat() / state.timer.totalSeconds.toFloat()
    } else if (shieldActive) 1f else 0.16f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LockInColors.Bg)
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

        // Minimal Hero Focus Card (one focal point, generous breathing room)
        item {
            BentoTile {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OpalFocusOrb(
                        isActive = shieldActive,
                        progress = timerProgress,
                        phaseMode = state.timer.mode,
                        centerLabel = if (state.timer.isRunning) {
                            String.format("%02d:%02d", state.timer.remainingSeconds / 60, state.timer.remainingSeconds % 60)
                        } else if (shieldActive) "Aktif" else "${state.nextAction?.suggestedMinutes ?: 45}m",
                        centerSub = when {
                            state.timer.mode == "SHORT_BREAK" -> "Istirahat"
                            state.timer.mode == "LONG_BREAK" -> "Istirahat Panjang"
                            shieldActive -> "Fokus Terkunci"
                            else -> "Sesi Berikutnya"
                        },
                        size = 188.dp,
                        onClick = { vm.toggleManualShield(!state.settings.focusShieldManualOn) }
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
                            if (rec != null) {
                                vm.startFocusSession(
                                    title = rec.title,
                                    category = rec.category,
                                    linkedId = rec.linkedId,
                                    mode = if (rec.category == "ENGLISH") "ORAL_MATH" else "DEEP_WORK",
                                    minutes = rec.suggestedMinutes
                                )
                            }
                            onNavigateToFocus()
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        PhosphorIcon(R.drawable.ic_play, tint = LockInColors.OnAccent, size = 15.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.timer.isRunning) "Buka Timer" else "Mulai Fokus",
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
                            text = state.adaptivePlan.topFocusNode?.title ?: "Model BKT",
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

        // Minimal InsetGrouped Schedule List (tap any row for full detail sheet)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IosSectionLabel(
                    title = "Jadwal Hari Ini",
                    actionLabel = "Ingatkan",
                    onAction = { vm.triggerPushReminderTest() }
                )

                IosInsetGroup {
                    todaySchedules.forEachIndexed { idx, block ->
                        val isStudyMode = block.category !in setOf("PROJECT", "ADMIN")
                        val dotColor = if (isStudyMode) LockInColors.Accent else LockInColors.ShortBreak
                        val startClock = formatMinuteOfDay(block.startMinuteOfDay)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTimelineBlock = block }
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
                            vm.startFocusSession(
                                title = block.title,
                                category = block.category,
                                linkedId = block.linkedId,
                                mode = if (block.category == "ENGLISH") "ORAL_MATH" else "DEEP_WORK",
                                minutes = block.durationMinutes
                            )
                            selectedTimelineBlock = null
                            onNavigateToFocus()
                        },
                        modifier = Modifier.weight(0.58f)
                    ) {
                        PhosphorIcon(R.drawable.ic_zap, tint = LockInColors.OnAccent, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Mulai Blok", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(20.dp))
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

                plan.skillStates.take(6).forEach { sk ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(sk.title, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (sk.attemptsCount == 0) "Belum diukur" else "${sk.effectiveMasteryPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sk.status == "PERLU PONDASI") LockInColors.Urgent else LockInColors.Muted
                            )
                        }
                        CalmProgressBar(
                            progress = if (sk.attemptsCount == 0) 0f else sk.effectiveMasteryPercent / 100f,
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
}
