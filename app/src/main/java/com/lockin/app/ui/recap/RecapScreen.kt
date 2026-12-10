package com.lockin.app.ui.recap

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockin.app.BuildConfig
import com.lockin.app.R
import com.lockin.app.domain.WibTimeConverter
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.CalmBottomSheet
import com.lockin.app.ui.components.CalmProgressBar
import com.lockin.app.ui.components.IosDisclosureRow
import com.lockin.app.ui.components.IosGroupDivider
import com.lockin.app.ui.components.IosInsetGroup
import com.lockin.app.ui.components.IosLargeHeader
import com.lockin.app.ui.components.IosSectionLabel
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.dayOfWeekLabel
import com.lockin.app.ui.theme.LockInColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecapScreen(
    state: MainUiState,
    vm: MainViewModel,
    onOpenBlocker: (() -> Unit)? = null
) {
    var showBlockerSettings by rememberSaveable { mutableStateOf(false) }
    var periodIdx by rememberSaveable { mutableIntStateOf(0) }
    var showBktWeaknessSheet by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var showAiCoachSheet by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showEmailLinkDialog by remember { mutableStateOf(false) }
    var manualEmail by remember(state.settings.googleEmail) { mutableStateOf(state.settings.googleEmail) }
    var apiKeyDraft by remember(state.settings.geminiApiKey) { mutableStateOf(state.settings.geminiApiKey) }
    val periodDays = if (periodIdx == 0) 7 else 30
    val updateState by vm.appUpdateState.collectAsState()
    val aiCoachState by vm.aiCoachState.collectAsState()

    val accountPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val email = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
            if (email.isNotBlank()) {
                vm.signInWithGoogleAccount(email, email.substringBefore("@"), "Google Account")
            } else {
                showEmailLinkDialog = true
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportBackupToUri(uri)
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.restoreBackupFromUri(uri)
    }

    if (showBlockerSettings) {
        BlockerSettingsScreen(state = state, vm = vm, onBack = { showBlockerSettings = false })
        return
    }

    val now = System.currentTimeMillis()
    val startWindow = now - periodDays * 86_400_000L
    val periodSessions = state.sessions.filter { it.startedAtEpoch >= startWindow }
    val totalMinutes = periodSessions.sumOf { it.durationSeconds } / 60
    val blockedCount = state.blockedAttempts.count { it.timestampEpoch >= startWindow && !it.bypassed }
    val streakDays = vm.computeStreakDays(state.sessions)

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val chartBuckets = if (periodDays == 7) {
        (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val hrs = (periodSessions
                .filter { Instant.ofEpochMilli(it.startedAtEpoch).atZone(zone).toLocalDate() == d }
                .sumOf { it.durationSeconds } / 3600f)
            dayOfWeekLabel(d.dayOfWeek.value) to hrs
        }
    } else {
        // 6 clean 5-day buckets for 30-day overview
        (5 downTo 0).map { bucketIdx ->
            val endDay = today.minusDays((bucketIdx * 5).toLong())
            val startDay = endDay.minusDays(4)
            val hrs = periodSessions.filter {
                val ld = Instant.ofEpochMilli(it.startedAtEpoch).atZone(zone).toLocalDate()
                !ld.isBefore(startDay) && !ld.isAfter(endDay)
            }.sumOf { it.durationSeconds } / 3600f
            "${endDay.dayOfMonth}/${endDay.monthValue}" to hrs
        }
    }

    val isSignedIn = state.settings.googleEmail.isNotBlank()
    val availUpdate = updateState.availableUpdate
    val readinessPct = state.adaptivePlan.overallReadinessPercent

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            IosLargeHeader(
                title = "Recap",
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(LockInColors.SurfaceAlt)
                            .border(0.75.dp, LockInColors.Hairline, RoundedCornerShape(50))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf("7 Hari", "30 Hari").forEachIndexed { idx, label ->
                            val selected = idx == periodIdx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) LockInColors.SurfacePure else LockInColors.SurfaceAlt)
                                    .clickable { periodIdx = idx }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) LockInColors.Ink else LockInColors.Muted,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            )
        }

        // Apple Health-Style Clean 2x2 Metric Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                ) {
                    BentoTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxHeight()) {
                            Text("Fokus", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            Spacer(Modifier.height(10.dp))
                            Text("${totalMinutes / 60}j ${totalMinutes % 60}m", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                            Text("${periodSessions.size} sesi", style = MaterialTheme.typography.labelMedium, color = LockInColors.Subtle)
                        }
                    }
                    BentoTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxHeight()) {
                            Text("Streak", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            Spacer(Modifier.height(10.dp))
                            Text("$streakDays hari", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                            Text("Konsistensi", style = MaterialTheme.typography.labelMedium, color = LockInColors.Subtle)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                ) {
                    BentoTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxHeight()) {
                            Text("Ditahan", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            Spacer(Modifier.height(10.dp))
                            Text("${blockedCount}x", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                            Text("Distraksi", style = MaterialTheme.typography.labelMedium, color = LockInColors.Subtle)
                        }
                    }
                    BentoTile(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onClick = { showBktWeaknessSheet = true }
                    ) {
                        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxHeight()) {
                            Text("Kesiapan", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "$readinessPct%",
                                style = MaterialTheme.typography.displaySmall,
                                color = if (readinessPct > 0) LockInColors.AccentHi else LockInColors.Ink
                            )
                            Text("Model BKT", style = MaterialTheme.typography.labelMedium, color = LockInColors.Subtle)
                        }
                    }
                }
            }
        }

        // Apple Health-Style Clean Focus Bar Chart (clean integer Y ticks, weekday X labels, horizontal hairlines only)
        item {
            BentoTile {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (periodDays == 7) "Jam Fokus 7 Hari" else "Jam Fokus 30 Hari",
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInColors.Ink
                        )
                        Text("Target 17-22j/mgg", style = MaterialTheme.typography.labelMedium, color = LockInColors.Subtle)
                    }
                    CalmFocusBarChart(buckets = chartBuckets, isEmpty = totalMinutes == 0)
                }
            }
        }

        // Minimal iOS InsetGroupedList: All dense panels open cleanly in sheets on tap
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IosSectionLabel("Detail & Sistem")
                IosInsetGroup {
                    IosDisclosureRow(
                        title = "Peta BKT & Kelemahan",
                        subtitle = if (state.practiceAttempts.isEmpty() && state.oralRecordings.isEmpty()) {
                            "Mulai pemetaan awal untuk kalibrasi"
                        } else {
                            state.weaknessReport.rootBottleneck
                        },
                        value = "$readinessPct%",
                        valueColor = if (readinessPct > 0) LockInColors.AccentHi else LockInColors.Muted,
                        leadingIconRes = R.drawable.ic_chart,
                        onClick = { showBktWeaknessSheet = true }
                    )
                    IosGroupDivider(startIndent = 62.dp)
                    IosDisclosureRow(
                        title = "Akun & Cadangan Drive",
                        subtitle = if (isSignedIn) state.settings.googleEmail else "Cadangan lokal & ekspor JSON",
                        value = if (isSignedIn) "Aktif" else "Lokal",
                        valueColor = if (isSignedIn) LockInColors.Good else LockInColors.Muted,
                        leadingIconRes = R.drawable.ic_upload,
                        onClick = { showBackupSheet = true }
                    )
                    IosGroupDivider(startIndent = 62.dp)
                    IosDisclosureRow(
                        title = "App Blocker",
                        subtitle = "${state.blockerRules.count { it.isBlocked }} aplikasi diawasi",
                        value = if (state.permissions.allGranted) "Aktif" else "Setup",
                        valueColor = if (state.permissions.allGranted) LockInColors.Good else LockInColors.Amber,
                        leadingIconRes = R.drawable.ic_shield,
                        onClick = { onOpenBlocker?.invoke() ?: run { showBlockerSettings = true } }
                    )
                    IosGroupDivider(startIndent = 62.dp)
                    IosDisclosureRow(
                        title = "AI Coach (Gemini 2.5 Flash)",
                        subtitle = if (state.settings.geminiApiKey.isNotBlank()) {
                            "Bedah Vision Canvas & Writing aktif"
                        } else {
                            "Opsional: kunci gratis Google AI Studio"
                        },
                        value = if (state.settings.geminiApiKey.isNotBlank()) "Aktif" else "Offline",
                        valueColor = if (state.settings.geminiApiKey.isNotBlank()) LockInColors.Good else LockInColors.Muted,
                        leadingIconRes = R.drawable.ic_sparkles,
                        onClick = { showAiCoachSheet = true }
                    )
                    IosGroupDivider(startIndent = 62.dp)
                    IosDisclosureRow(
                        title = "Versi & Auto-Update",
                        subtitle = BuildConfig.GITHUB_UPDATE_REPO,
                        value = availUpdate?.tagName ?: "v${BuildConfig.VERSION_NAME}",
                        valueColor = if (availUpdate != null) LockInColors.AccentHi else LockInColors.Muted,
                        leadingIconRes = R.drawable.ic_download,
                        onClick = { showUpdateSheet = true }
                    )
                }
            }
        }
    }

    // SHEET 1: BKT Mastery Map + Weakness Diagnosis + Coaching
    if (showBktWeaknessSheet) {
        val plan = state.adaptivePlan
        val w = state.weaknessReport
        CalmBottomSheet(
            onDismissRequest = { showBktWeaknessSheet = false }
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
                    Text("Peta BKT & Kelemahan", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill("${plan.overallReadinessPercent}% Siap")
                }
                Text(plan.headlineGuidance, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)

                plan.skillStates.take(8).forEach { sk ->
                    val isLocked = !sk.prerequisitesMet
                    val isUnmeasured = !sk.hasRealPractice && sk.attemptsCount == 0
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = sk.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isLocked) LockInColors.Subtle else LockInColors.Ink,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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

                IosSectionLabel("Bottleneck Utama")
                Text(w.rootBottleneck, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                if (w.microInsights.isNotEmpty()) {
                    IosSectionLabel("Cross-Check Detail (Pede, Hint, Miskonsepsi & Lisan)")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.Bg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        w.microInsights.forEach { insight ->
                            Text("• $insight", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                        }
                    }
                }
                w.recurringPatterns.forEach { pat ->
                    Text("• $pat", style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                }
                w.coachingRules.forEach { rule ->
                    Text("-> $rule", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                }
                if (w.crossSkillInsight.isNotBlank()) {
                    Text(w.crossSkillInsight, style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                }
                if (w.targetScoreRoadmaps.isNotEmpty()) {
                    IosSectionLabel("Roadmap Target Nilai Beasiswa")
                    w.targetScoreRoadmaps.forEach { rm ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(LockInColors.AccentBg.copy(alpha = 0.65f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(rm.targetName, style = MaterialTheme.typography.labelLarge, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(rm.currentEstimate, style = MaterialTheme.typography.labelSmall, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                            }
                            Text("• ${rm.nextMilestone}", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                            Text("• ${rm.topTierPrescription}", style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                        }
                    }
                }

                LiquidGlassButton(
                    onClick = {
                        showBktWeaknessSheet = false
                        vm.openDiagnostic()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (state.settings.diagnosticCompleted) "Ulang Pemetaan Awal" else "Mulai Pemetaan Awal (6 mnt)",
                        color = LockInColors.Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LiquidGlassButton(
                    onClick = { showResetConfirmDialog = true },
                    tint = LockInColors.Urgent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Reset Progress & Mulai Ulang (0%)",
                        color = LockInColors.Urgent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // SHEET 2: Google Account & Portable Drive Backup
    if (showBackupSheet) {
        CalmBottomSheet(
            onDismissRequest = { showBackupSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Akun & Cadangan", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill(if (isSignedIn) "Terhubung" else "Lokal")
                }
                Text(
                    text = if (isSignedIn) state.settings.googleEmail else "Belum terhubung akun Google",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LockInColors.Ink
                )
                Text(
                    text = buildString {
                        append("Auto Backup Android aktif")
                        if (state.settings.lastBackupNote.isNotBlank()) append(" · ${state.settings.lastBackupNote}")
                        if (state.settings.lastBackupEpoch > 0L) append(" (${WibTimeConverter.formatEpochWib(state.settings.lastBackupEpoch)})")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LockInColors.Muted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidGlassPrimaryButton(
                        onClick = {
                            val intent = AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)
                            runCatching { accountPickerLauncher.launch(intent) }.onFailure { showEmailLinkDialog = true }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isSignedIn) "Ganti Akun" else "Masuk Google", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                    if (isSignedIn) {
                        LiquidGlassButton(onClick = { vm.signOutGoogleAccount() }, modifier = Modifier.weight(0.5f)) {
                            Text("Keluar", color = LockInColors.Muted, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidGlassButton(
                        onClick = { exportBackupLauncher.launch("scholarin-backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        PhosphorIcon(R.drawable.ic_download, tint = LockInColors.AccentHi, size = 14.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan Drive", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                    }
                    LiquidGlassButton(
                        onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        PhosphorIcon(R.drawable.ic_upload, tint = LockInColors.AccentHi, size = 14.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Pulihkan", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // SHEET 3: App Version & Zero-Data-Loss GitHub Auto-Update
    if (showUpdateSheet) {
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
                    Text("Scholarin v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill("Build ${BuildConfig.VERSION_CODE}")
                }
                Text(
                    text = "Repo ${BuildConfig.GITHUB_UPDATE_REPO}. Update selalu memverifikasi SHA-256 dan mencadangkan data BKT sebelum dipasang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LockInColors.Muted
                )
                updateState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink)
                }
                if (updateState.downloading) {
                    CalmProgressBar(progress = (updateState.downloadProgress / 100f).coerceIn(0f, 1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidGlassButton(
                        onClick = { vm.checkForAppUpdate(silent = false) },
                        enabled = !updateState.checking && !updateState.downloading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (updateState.checking) "Mengecek..." else "Cek Update", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                    }
                    if (availUpdate != null) {
                        LiquidGlassPrimaryButton(
                            onClick = { vm.downloadAndInstallUpdate() },
                            enabled = !updateState.downloading && !sessionActive,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = when {
                                    updateState.downloading -> "${updateState.downloadProgress}%"
                                    updateState.needsInstallPermission -> "Izinkan Pasang"
                                    updateState.verifiedApkPath != null -> "Pasang APK"
                                    else -> "Unduh & Pasang"
                                },
                                color = LockInColors.OnAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // SHEET 4: Optional Hybrid AI Coach (Gemini 2.5 Flash BYOK)
    if (showAiCoachSheet) {
        val hasKey = state.settings.geminiApiKey.isNotBlank()
        CalmBottomSheet(
            onDismissRequest = { showAiCoachSheet = false }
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
                    Text("AI Coach Hybrid", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    StatusPill(
                        text = if (hasKey) "Gemini Aktif" else "Tier-1 Offline",
                        fg = if (hasKey) LockInColors.Good else LockInColors.Muted,
                        bg = if (hasKey) LockInColors.GoodBg else LockInColors.SurfaceAlt
                    )
                }
                Text(
                    text = "Mesin Tier-1 (BKT/FSRS, parser matematika, deteksi jebakan, DSP audio, Writing NLP) berjalan 100% offline. Tambahkan API Key gratis Google AI Studio (aistudio.google.com/apikey) untuk membuka Tier-2 Gemini 2.5 Flash: baca coretan Canvas Vision baris demi baris, bedah kalimat Writing + rewrite Band 7.5+, dan tutor Sokratik.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LockInColors.Muted
                )
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("Gemini API Key (disimpan lokal di HP)") },
                    placeholder = { Text("AIza...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (aiCoachState.activeContext == "TEST") {
                    when {
                        aiCoachState.isLoading -> Text("Menguji koneksi ke Gemini 2.5 Flash...", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi)
                        !aiCoachState.responseText.isNullOrBlank() -> Text(aiCoachState.responseText!!, style = MaterialTheme.typography.bodySmall, color = LockInColors.Good)
                        !aiCoachState.errorMessage.isNullOrBlank() -> Text(aiCoachState.errorMessage!!, style = MaterialTheme.typography.bodySmall, color = LockInColors.Urgent)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidGlassPrimaryButton(
                        onClick = { vm.setGeminiApiKey(apiKeyDraft, testAfterSave = true) },
                        enabled = !aiCoachState.isLoading && apiKeyDraft.trim().isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (aiCoachState.isLoading) "Menguji..." else "Simpan & Tes", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                    if (hasKey) {
                        LiquidGlassButton(
                            onClick = {
                                apiKeyDraft = ""
                                vm.setGeminiApiKey("")
                            },
                            modifier = Modifier.weight(0.42f)
                        ) {
                            Text("Hapus", color = LockInColors.Urgent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Text(
                    text = "Kunci API tidak pernah masuk ke berkas cadangan JSON maupun repositori.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LockInColors.Subtle
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text("Reset Progress Belajar?") },
            text = {
                Text("Seluruh riwayat soal, rekaman Speaking, dan nilai pemetaan BKT akan direset ke 0% agar kamu bisa mulai ulang dari awal. Data Beasiswa, Dokumen, Portofolio, dan App Blocker tetap aman.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmDialog = false
                        showBktWeaknessSheet = false
                        vm.resetAllLearningProgress {
                            vm.openDiagnostic()
                        }
                    }
                ) { Text("Reset & Mulai Ulang", color = LockInColors.Urgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showEmailLinkDialog) {
        AlertDialog(
            onDismissRequest = { showEmailLinkDialog = false },
            title = { Text("Tautkan Akun Google") },
            text = {
                OutlinedTextField(
                    value = manualEmail,
                    onValueChange = { manualEmail = it },
                    label = { Text("Email Google") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.signInWithGoogleAccount(manualEmail, manualEmail.substringBefore("@"), "Google Email")
                        showEmailLinkDialog = false
                    }
                ) { Text("Hubungkan") }
            },
            dismissButton = {
                TextButton(onClick = { showEmailLinkDialog = false }) { Text("Batal") }
            }
        )
    }
}

/**
 * Apple Health-inspired clean focus bar chart:
 * - Integer Y-axis scale (0j..maxJ) with subtle horizontal hairlines only
 * - Weekday / date X labels (no raw 0..6 indices)
 * - Calm centered empty caption when zero hours logged
 */
@Composable
private fun CalmFocusBarChart(
    buckets: List<Pair<String, Float>>,
    isEmpty: Boolean
) {
    val maxVal = buckets.maxOfOrNull { it.second } ?: 0f
    val rawMax = maxOf(3, ceil(maxVal.toDouble()).toInt())
    // Round yMax up to a multiple of 3 so Y-axis gridlines [yMax, 2*yMax/3, yMax/3, 0] are strictly linear
    val yMax = ((rawMax + 2) / 3) * 3
    val ticks = listOf(yMax, (yMax * 2) / 3, yMax / 3, 0)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            // Subtle horizontal reference gridlines + integer Y labels
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                ticks.forEach { t ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${t}j",
                            style = MaterialTheme.typography.labelSmall,
                            color = LockInColors.Subtle,
                            modifier = Modifier.width(24.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(0.65.dp)
                                .background(LockInColors.Hairline)
                        )
                    }
                }
            }

            if (isEmpty) {
                Text(
                    text = "Belum ada sesi fokus pada periode ini",
                    style = MaterialTheme.typography.labelMedium,
                    color = LockInColors.Subtle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(start = 24.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 30.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    buckets.forEach { (_, hrs) ->
                        val frac = (hrs / yMax.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (frac > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(frac.coerceAtLeast(0.06f))
                                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                        .background(LockInColors.Accent)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 30.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            buckets.forEach { (label, _) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = LockInColors.Subtle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }
    }
}
