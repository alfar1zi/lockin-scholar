package com.lockin.app.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.lockin.app.ui.components.CircularMetricRing
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalFocusOrb
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.ScratchpadCanvasDialog
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.SubjectDotLabel
import com.lockin.app.ui.components.dayOfWeekLabel
import com.lockin.app.ui.components.formatMinuteOfDay
import com.lockin.app.ui.theme.LockInColors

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
    val todayDow = WibTimeConverter.toWibDate(nowEpoch).dayOfWeek.value
    val todaySchedules = state.recommendedTodaySchedule
    val ieltsDays = ((1806278400000L - nowEpoch) / 86_400_000L).coerceAtLeast(0)
    val eligibleList = state.evaluatedScholarships.filter { it.isEligibleNow }
    val nearest = eligibleList.firstOrNull() ?: state.evaluatedScholarships.firstOrNull()
    val shieldActive = state.settings.focusShieldManualOn || state.timer.isRunning
    val streak = vm.computeStreakDays(state.sessions)
    val updateState by vm.appUpdateState.collectAsState()

    var selectedTimelineBlock by remember { mutableStateOf<StudyScheduleBlockEntity?>(null) }

    val timerProgress = if (state.timer.isRunning && state.timer.totalSeconds > 0) {
        (state.timer.totalSeconds - state.timer.remainingSeconds).toFloat() / state.timer.totalSeconds.toFloat()
    } else if (shieldActive) 1f else 0.20f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LockInColors.Bg)
            .padding(horizontal = 18.dp),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("PERCEPTION & AUTONOMY", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                    Text("Lock-In", style = MaterialTheme.typography.headlineMedium, color = LockInColors.Ink)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(LockInColors.Surface)
                            .border(1.dp, LockInColors.Hairline, RoundedCornerShape(50))
                            .clickable { vm.setDarkModeEnabled(!state.settings.darkModeEnabled) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.settings.darkModeEnabled) "Malam" else "Siang",
                            style = MaterialTheme.typography.labelMedium,
                            color = LockInColors.Muted,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(LockInColors.Surface)
                            .border(1.dp, LockInColors.Hairline, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhosphorIcon(R.drawable.ic_fire, tint = LockInColors.Amber, size = 15.dp)
                        Spacer(Modifier.width(4.dp))
                        Text("${streak}d", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (shieldActive) LockInColors.AccentBg else LockInColors.Surface)
                            .border(1.dp, if (shieldActive) LockInColors.Accent.copy(alpha = 0.40f) else LockInColors.Hairline, RoundedCornerShape(50))
                            .clickable { onNavigateToBlocker() }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhosphorIcon(
                            resId = if (shieldActive) R.drawable.ic_shield_check else R.drawable.ic_shield,
                            tint = if (shieldActive) LockInColors.AccentHi else LockInColors.Muted,
                            size = 15.dp
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (shieldActive) "On" else if (state.permissions.allGranted) "Shield" else "Setup",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (shieldActive) LockInColors.AccentHi else LockInColors.Ink
                        )
                    }
                }
            }
        }

        // Optional Calm Auto-Update Banner (only shown when a newer GitHub Release exists)
        updateState.availableUpdate?.let { upd ->
            item {
                val sessionActive = state.timer.isRunning || state.oralMeter.isRecording
                BentoTile(accentGlow = LockInColors.Accent) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectDotLabel("UPDATE TERSEDIA · ${upd.tagName}", dotColor = LockInColors.Accent)
                            StatusPill("Data Aman", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                        }
                        Text(
                            text = "Versi ${upd.tagName} siap dipasang tanpa menghapus progres BKT atau rekaman.",
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInColors.Ink
                        )
                        if (upd.releaseNotes.isNotBlank()) {
                            Text(
                                text = upd.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = LockInColors.Muted,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (updateState.downloading) {
                            LinearProgressIndicator(
                                progress = { (updateState.downloadProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                color = LockInColors.Accent,
                                trackColor = LockInColors.SurfaceAlt
                            )
                            Text(
                                text = "Mengunduh & verifikasi SHA-256 (${updateState.downloadProgress}%)...",
                                style = MaterialTheme.typography.labelSmall,
                                color = LockInColors.Muted
                            )
                        } else {
                            if (sessionActive) {
                                Text(
                                    text = "Jeda sesi fokus atau rekaman dulu sebelum memasang update.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LockInColors.Amber
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidGlassPrimaryButton(
                                    onClick = { vm.downloadAndInstallUpdate() },
                                    modifier = Modifier.weight(1f),
                                    enabled = !sessionActive
                                ) {
                                    Text(
                                        text = when {
                                            updateState.needsInstallPermission -> "Izinkan & Pasang"
                                            updateState.verifiedApkPath != null -> "Pasang Sekarang"
                                            else -> "Update Aman"
                                        },
                                        color = LockInColors.OnAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Calm First-Time Diagnostic Placement Card OR Live BKT Guidance Card
        item {
            if (!state.settings.diagnosticCompleted) {
                BentoTile {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectDotLabel("PEMETAAN AWAL · 6 MENIT", dotColor = LockInColors.Accent)
                            StatusPill("Wajib Awal", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                        }
                        Text(
                            "Ukur titik mulaimu di seluruh section",
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInColors.Ink
                        )
                        Text(
                            "6 langkah ringan (Aljabar, Kalkulus, Fisika, Logika, Writing, Speaking) agar mesin adaptif BKT tahu persis harus menuntunmu dari mana.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LockInColors.Muted
                        )
                        LiquidGlassPrimaryButton(
                            onClick = { vm.openDiagnostic() },
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text("Mulai Pemetaan Awal", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                BentoTile {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectDotLabel("JALUR ADAPTIF BKT", dotColor = LockInColors.Accent)
                            StatusPill("Kesiapan ${state.adaptivePlan.overallReadinessPercent}%", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                        }
                        Text(
                            state.adaptivePlan.headlineGuidance,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LockInColors.Ink
                        )
                    }
                }
            }
        }

        // Calm Hero Centerpiece (Warm Sage & Linen Paper Card)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(LockInColors.Surface)
                    .border(width = 1.dp, color = LockInColors.Hairline, shape = RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OpalFocusOrb(
                        isActive = shieldActive,
                        progress = timerProgress,
                        phaseMode = state.timer.mode,
                        centerLabel = if (state.timer.isRunning) {
                            String.format("%02d:%02d", state.timer.remainingSeconds / 60, state.timer.remainingSeconds % 60)
                        } else if (shieldActive) "LOCKED" else "${state.nextAction?.suggestedMinutes ?: 45}m",
                        centerSub = when {
                            state.timer.mode == "SHORT_BREAK" -> "ISTIRAHAT PENDEK"
                            state.timer.mode == "LONG_BREAK" -> "ISTIRAHAT PANJANG"
                            shieldActive -> "SHIELD ACTIVE"
                            else -> "SESI BERIKUTNYA"
                        },
                        size = 184.dp,
                        onClick = { vm.toggleManualShield(!state.settings.focusShieldManualOn) }
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = state.nextAction?.title ?: "Deep Work Session",
                        style = MaterialTheme.typography.titleMedium,
                        color = LockInColors.Ink,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.nextAction?.urgencyTag ?: "LOCK IN",
                        style = MaterialTheme.typography.labelSmall,
                        color = LockInColors.Muted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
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
                        PhosphorIcon(R.drawable.ic_zap, tint = LockInColors.OnAccent, size = 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.timer.isRunning) "Buka Timer" else "Mulai Fokus",
                            color = LockInColors.OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    AnimatedVisibility(visible = shieldActive && !state.permissions.allGranted) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Aktifkan izin Setup Shield agar app sosmed terkunci.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LockInColors.AccentHi,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.clickable { onNavigateToBlocker() }
                            )
                        }
                    }
                }
            }
        }

        // 2-Column Bento Telemetry Grid (Aligned Equal Height)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    accentGlow = LockInColors.Accent,
                    onClick = onNavigateToScholarships
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("DEADLINE", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                            Column {
                                Text(
                                    text = if (nearest != null && nearest.daysRemaining >= 0) "${nearest.daysRemaining}d" else "-",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = LockInColors.Ink
                                )
                                Text(
                                    text = nearest?.scholarship?.name
                                        ?.removePrefix("SH: ")
                                        ?.removePrefix("University of ")
                                        ?: "Beasiswa",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LockInColors.Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        CircularMetricRing(
                            progress = (nearest?.readinessPercent ?: 0) / 100f,
                            color = LockInColors.AccentHi,
                            size = 44.dp,
                            centerText = "${nearest?.readinessPercent ?: 0}%"
                        )
                    }
                }

                BentoTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    accentGlow = LockInColors.Accent,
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
                            Text("VAULT", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                            StatusPill("${ieltsDays}d IELTS", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                        }
                        Column {
                            Text(
                                text = "${state.dynamicProfile.verifiedDocsCount}/${state.dynamicProfile.totalDocsCount}",
                                style = MaterialTheme.typography.displaySmall,
                                color = LockInColors.Ink
                            )
                            Text(
                                text = "Berkas",
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.Muted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Daily Recommended Schedule Header + Push Notification Reminder Test
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Jadwal ${dayOfWeekLabel(todayDow)}", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    Text("WIB · ketuk blok untuk detail", style = MaterialTheme.typography.labelSmall, color = LockInColors.Muted)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(LockInColors.Surface)
                        .border(0.75.dp, LockInColors.Hairline, RoundedCornerShape(50))
                        .clickable { vm.triggerPushReminderTest() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("Ingatkan", style = MaterialTheme.typography.labelSmall, color = LockInColors.AccentHi)
                }
            }
        }

        // Structured Time-Block Timeline with Background Bands as Time Dividers
        itemsIndexed(todaySchedules, key = { _, b -> b.id }) { idx, block ->
            val partLabel = when {
                block.startMinuteOfDay < 720 -> "PAGI"
                block.startMinuteOfDay < 1080 -> "SORE"
                else -> "MALAM"
            }
            val prevPart = if (idx > 0) {
                when {
                    todaySchedules[idx - 1].startMinuteOfDay < 720 -> "PAGI"
                    todaySchedules[idx - 1].startMinuteOfDay < 1080 -> "SORE"
                    else -> "MALAM"
                }
            } else null

            val isStudyMode = block.category !in setOf("PROJECT", "ADMIN")
            val modeLabel = if (isStudyMode) "BELAJAR" else "NGERJAIN"
            val bandBg = if (idx % 2 == 0) LockInColors.SurfaceBand else LockInColors.Surface
            val startClock = formatMinuteOfDay(block.startMinuteOfDay)
            val endClock = formatMinuteOfDay(block.startMinuteOfDay + block.durationMinutes)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(bandBg)
                    .border(0.75.dp, LockInColors.Hairline, RoundedCornerShape(20.dp))
                    .animateContentSize()
            ) {
                if (partLabel != prevPart) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LockInColors.SurfaceAlt.copy(alpha = 0.65f))
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = partLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = LockInColors.Accent
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedTimelineBlock = block }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Time column (WIB)
                    Column(modifier = Modifier.width(74.dp)) {
                        Text(
                            text = "$startClock",
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInColors.Ink,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "s.d. $endClock",
                            style = MaterialTheme.typography.labelSmall,
                            color = LockInColors.Muted
                        )
                        Text(
                            text = "${block.durationMinutes}m · WIB",
                            style = MaterialTheme.typography.labelSmall,
                            color = LockInColors.Accent
                        )
                    }

                    // Minimalist vertical divider bar
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(42.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(LockInColors.Accent.copy(alpha = 0.45f))
                    )
                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SubjectDotLabel(
                                label = "${block.category} · $modeLabel",
                                dotColor = if (isStudyMode) LockInColors.Accent else LockInColors.ShortBreak
                            )
                            if (block.autoBlockApps) {
                                PhosphorIcon(R.drawable.ic_lock, tint = LockInColors.Subtle, size = 11.dp)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInColors.Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(LockInColors.AccentBg),
                        contentAlignment = Alignment.Center
                    ) {
                        PhosphorIcon(R.drawable.ic_play, tint = LockInColors.AccentHi, size = 14.dp)
                    }
                }
            }
        }
    }

    // Pop-Up Detail ModalBottomSheet when user taps any Timeline Block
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
        ModalBottomSheet(
            onDismissRequest = { selectedTimelineBlock = null },
            containerColor = LockInColors.Surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(detail.modeType, fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                        StatusPill(detail.timeWindowWib, fg = LockInColors.Ink, bg = LockInColors.SurfaceAlt)
                    }
                    StatusPill(detail.linkedMasteryStage, fg = LockInColors.Muted, bg = LockInColors.SurfaceAlt)
                }

                Text(block.title, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LockInColors.SurfaceAlt)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Penguasaan / Progres", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        Text(detail.linkedProgressText, style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi)
                    }
                    LinearProgressIndicator(
                        progress = { detail.linkedProgressRatio },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = LockInColors.Accent,
                        trackColor = LockInColors.Bg
                    )
                }

                Text(detail.actionTitle, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                detail.actionSteps.forEachIndexed { i, step ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(step, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                    }
                }

                BentoTile(containerColor = LockInColors.Bg) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("CATATAN", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                        Text(detail.weaknessTip, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                        Text(detail.scholarshipImpact, style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (block.category in setOf("MATH", "PHYSICS")) {
                        LiquidGlassButton(
                            onClick = {
                                val p = block.title
                                selectedTimelineBlock = null
                                vm.openScratchpad(p) {}
                            },
                            modifier = Modifier.weight(0.45f)
                        ) {
                            PhosphorIcon(R.drawable.ic_pencil, tint = LockInColors.Ink, size = 15.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Canvas", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                        }
                    } else if (block.category in setOf("ADMIN", "PROJECT")) {
                        LiquidGlassButton(
                            onClick = {
                                selectedTimelineBlock = null
                                onNavigateToScholarships()
                            },
                            modifier = Modifier.weight(0.45f)
                        ) {
                            Text("Cek Vault", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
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
                        modifier = Modifier.weight(0.55f)
                    ) {
                        PhosphorIcon(R.drawable.ic_zap, tint = LockInColors.OnAccent, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Mulai Fokus", color = LockInColors.OnAccent, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
