package com.lockin.app.ui.recap

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockin.app.BuildConfig
import com.lockin.app.R
import com.lockin.app.domain.WibTimeConverter
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalMineralBadge
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.SegmentedPillBar
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.theme.LockInColors
import com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis
import com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis
import com.patrykandpatrick.vico.compose.chart.Chart
import com.patrykandpatrick.vico.compose.chart.column.columnChart
import com.patrykandpatrick.vico.compose.m3.style.m3ChartStyle
import com.patrykandpatrick.vico.compose.style.ProvideChartStyle
import com.patrykandpatrick.vico.core.entry.FloatEntry
import com.patrykandpatrick.vico.core.entry.entryModelOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun RecapScreen(state: MainUiState, vm: MainViewModel) {
    var showBlockerSettings by rememberSaveable { mutableStateOf(false) }
    var periodIdx by rememberSaveable { mutableIntStateOf(0) }
    var showEmailLinkDialog by remember { mutableStateOf(false) }
    var manualEmail by remember(state.settings.googleEmail) { mutableStateOf(state.settings.googleEmail) }
    val periodDays = if (periodIdx == 0) 7 else 30
    val updateState by vm.appUpdateState.collectAsState()

    val accountPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val email = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
            if (email.isNotBlank()) {
                vm.signInWithGoogleAccount(
                    email = email,
                    displayName = email.substringBefore("@"),
                    provider = "Google Account"
                )
            } else {
                showEmailLinkDialog = true
            }
        } else {
            showEmailLinkDialog = true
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
    val sinceEpoch = now - periodDays.toLong() * 86_400_000L
    val periodSessions = state.sessions.filter { it.startedAtEpoch >= sinceEpoch }
    val totalMinutes = periodSessions.sumOf { it.durationSeconds } / 60
    val blockedCount = state.blockedAttempts.count { it.timestampEpoch >= sinceEpoch && !it.bypassed }
    val byCategory = periodSessions.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.durationSeconds } / 60 }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val chartEntries = (0 until (if (periodDays == 7) 7 else 6)).map { idx ->
        val dayOffset = if (periodDays == 7) (6 - idx).toLong() else ((5 - idx) * 5).toLong()
        val windowStart = today.minusDays(dayOffset)
        val windowEnd = if (periodDays == 7) windowStart else windowStart.plusDays(4)
        val mins = periodSessions.filter { s ->
            val d = Instant.ofEpochMilli(s.startedAtEpoch).atZone(zone).toLocalDate()
            !d.isBefore(windowStart) && !d.isAfter(windowEnd)
        }.sumOf { it.durationSeconds } / 60f
        FloatEntry(idx.toFloat(), (mins / 60f))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LockInColors.Bg)
            .padding(horizontal = 18.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        item {
            Text("Recap", style = MaterialTheme.typography.headlineMedium, color = LockInColors.Ink)
        }

        item {
            SegmentedPillBar(
                options = listOf("7 Hari", "30 Hari"),
                selectedIndex = periodIdx,
                onSelect = { periodIdx = it }
            )
        }

        // 2x2 Bento Grid (Aligned Equal Height)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                ) {
                    BentoTile(modifier = Modifier.weight(1f).fillMaxHeight(), accentGlow = LockInColors.Accent) {
                        Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                            Text("DEEP WORK", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                            Column {
                                Text("${totalMinutes / 60}j ${totalMinutes % 60}m", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                                Text("${periodSessions.size} sesi", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            }
                        }
                    }
                    BentoTile(modifier = Modifier.weight(1f).fillMaxHeight(), accentGlow = LockInColors.Accent) {
                        Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("DITAHAN", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                PhosphorIcon(R.drawable.ic_shield_check, tint = LockInColors.AccentHi, size = 18.dp)
                            }
                            Column {
                                Text("${blockedCount}x", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                                Text("Terblokir", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            }
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                ) {
                    BentoTile(modifier = Modifier.weight(1f).fillMaxHeight(), accentGlow = LockInColors.Amber) {
                        Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("STREAK", style = MaterialTheme.typography.labelSmall, color = LockInColors.Amber)
                                PhosphorIcon(R.drawable.ic_fire, tint = LockInColors.Amber, size = 18.dp)
                            }
                            Column {
                                Text("${vm.computeStreakDays(state.sessions)}d", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                                Text("Streak harian", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            }
                        }
                    }
                    BentoTile(modifier = Modifier.weight(1f).fillMaxHeight(), accentGlow = LockInColors.Accent) {
                        Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                            Text("HOLISTIK", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                            Column {
                                Text("+${state.dynamicProfile.achievementBonusPoints}", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                                Text("${state.achievements.size} sertifikat · ${state.dynamicProfile.githubTechRepos} repo", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        item {
            BentoTile {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (periodDays == 7) "Jam Fokus 7 Hari" else "Jam Fokus 30 Hari",
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInColors.Ink
                        )
                        StatusPill("Target 17-22j/mgg")
                    }
                    Spacer(Modifier.height(10.dp))
                    ProvideChartStyle(m3ChartStyle(entityColors = listOf(LockInColors.Accent))) {
                        Chart(
                            chart = columnChart(),
                            model = entryModelOf(chartEntries),
                            startAxis = rememberStartAxis(),
                            bottomAxis = rememberBottomAxis(),
                            modifier = Modifier.fillMaxWidth().height(175.dp)
                        )
                    }
                }
            }
        }

        // BKT Cognitive Mastery Map & Spaced-Review Queue
        item {
            val plan = state.adaptivePlan
            BentoTile(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("MODEL ADAPTIF BKT & RETENSI", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                        StatusPill("${plan.overallReadinessPercent}% Siap", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                    }
                    Text(plan.headlineGuidance, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)

                    plan.skillStates.take(8).forEach { sk ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(sk.title, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = if (sk.attemptsCount == 0) "Belum diukur" else "${sk.effectiveMasteryPercent}% · ${sk.status}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sk.status == "PERLU PONDASI" || sk.status == "PERLU REVIEW") LockInColors.Urgent else LockInColors.Muted
                                )
                            }
                            LinearProgressIndicator(
                                progress = { if (sk.attemptsCount == 0) 0.03f else sk.effectiveMasteryPercent / 100f },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),
                                color = if (sk.needsSpacedReview) LockInColors.ShortBreak else LockInColors.Accent,
                                trackColor = LockInColors.SurfaceAlt
                            )
                        }
                    }

                    LiquidGlassButton(
                        onClick = { vm.openDiagnostic() },
                        modifier = Modifier.fillMaxWidth(),
                        compact = true
                    ) {
                        Text(
                            text = if (state.settings.diagnosticCompleted) "Ulang Tes Pemetaan Awal" else "Mulai Tes Pemetaan Awal (6 Menit)",
                            color = LockInColors.Ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Deep Weakness Diagnosis & Recurring Pattern Analyzer Card
        item {
            val w = state.weaknessReport
            BentoTile(modifier = Modifier.fillMaxWidth(), accentGlow = LockInColors.Accent) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("ANALISIS KELEMAHAN", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                        StatusPill(w.recommendedDifficulty, fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                    }
                    Text(w.rootBottleneck, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)

                    if (w.writtenDimensions.isNotEmpty() || w.oralDimensions.isNotEmpty()) {
                        Text("Skor", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                        (w.writtenDimensions + w.oralDimensions).forEach { dim ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(dim.label, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                                Text("${dim.score}/100", style = MaterialTheme.typography.labelMedium, color = if (dim.score >= 70) LockInColors.Good else LockInColors.AccentHi)
                            }
                        }
                    }

                    Text("Pola Berulang", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                    w.recurringPatterns.forEach { pat ->
                        Text("* $pat", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                    }

                    Text("Saran", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                    w.coachingRules.forEach { rule ->
                        Text("-> $rule", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                    }
                    if (w.crossSkillInsight.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text("Sinergi Lintas Skill", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                        Text(w.crossSkillInsight, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                    }
                }
            }
        }

        item {
            BentoTile(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Distribusi Subjek", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    if (byCategory.isEmpty()) {
                        Text("Belum ada sesi fokus pada periode ini.", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                    } else {
                        val maxMins = (byCategory.values.maxOrNull() ?: 1).coerceAtLeast(1)
                        byCategory.entries.sortedByDescending { it.value }.forEach { (cat, mins) ->
                            Column {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(cat, style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                                    Text("${mins / 60}j ${mins % 60}m", style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
                                }
                                Spacer(Modifier.height(3.dp))
                                LinearProgressIndicator(
                                    progress = { mins.toFloat() / maxMins.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                    color = LockInColors.Accent,
                                    trackColor = LockInColors.SurfaceAlt
                                )
                            }
                        }
                    }
                }
            }
        }

        // App Version & GitHub Releases Auto-Update Card
        item {
            val avail = updateState.availableUpdate
            val sessionActive = state.timer.isRunning || state.oralMeter.isRecording
            BentoTile(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = if (avail != null) LockInColors.Accent else null
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("VERSI & AUTO-UPDATE", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                            Text(
                                text = "Lock-In OS v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                color = LockInColors.Ink
                            )
                        }
                        StatusPill(
                            text = if (avail != null) avail.tagName else "v${BuildConfig.VERSION_NAME}",
                            fg = if (avail != null) LockInColors.AccentHi else LockInColors.Good,
                            bg = if (avail != null) LockInColors.AccentBg else LockInColors.GoodBg
                        )
                    }

                    Text(
                        text = "Build ${BuildConfig.VERSION_CODE} · Repo ${BuildConfig.GITHUB_UPDATE_REPO}. Update selalu mencadangkan data & mengecek SHA-256 sebelum dipasang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LockInColors.Muted
                    )

                    updateState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = LockInColors.Ink
                        )
                    }

                    if (updateState.downloading) {
                        LinearProgressIndicator(
                            progress = { (updateState.downloadProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            color = LockInColors.Accent,
                            trackColor = LockInColors.SurfaceAlt
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassButton(
                            onClick = { vm.checkForAppUpdate(silent = false) },
                            modifier = Modifier.weight(1f),
                            enabled = !updateState.checking && !updateState.downloading
                        ) {
                            Text(
                                text = if (updateState.checking) "Mengecek..." else "Cek Update",
                                color = LockInColors.Ink,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        if (avail != null) {
                            LiquidGlassPrimaryButton(
                                onClick = { vm.downloadAndInstallUpdate() },
                                modifier = Modifier.weight(1f),
                                enabled = !updateState.downloading && !sessionActive
                            ) {
                                Text(
                                    text = when {
                                        updateState.downloading -> "${updateState.downloadProgress}%"
                                        updateState.needsInstallPermission -> "Izinkan Pasang"
                                        updateState.verifiedApkPath != null -> "Pasang APK"
                                        else -> "Unduh & Pasang"
                                    },
                                    color = LockInColors.OnAccent,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Theme Appearance Toggle (Warm Sage Light vs Deep Moss Night)
        item {
            BentoTile(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TAMPILAN BELAJAR", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                        Text(
                            text = if (state.settings.darkModeEnabled) "Deep Moss (Mode Malam)" else "Warm Sage & Linen (Siang)",
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInColors.Ink
                        )
                        Text(
                            text = if (state.settings.darkModeEnabled) "Redup anti-silau untuk belajar malam" else "Kertas hangat minim ketegangan mata",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LockInColors.Muted
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    LiquidGlassButton(
                        onClick = { vm.setDarkModeEnabled(!state.settings.darkModeEnabled) },
                        compact = true
                    ) {
                        Text(
                            text = if (state.settings.darkModeEnabled) "Siang" else "Malam",
                            color = LockInColors.Ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Google Account & Portable Drive Backup Card
        item {
            val isSignedIn = state.settings.googleEmail.isNotBlank()
            BentoTile(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = if (isSignedIn) LockInColors.Good else LockInColors.Accent
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            OpalMineralBadge(
                                iconRes = R.drawable.ic_brand_chrome,
                                accent = if (isSignedIn) LockInColors.Good else LockInColors.AccentHi,
                                size = 38.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("AKUN GOOGLE & BACKUP", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                Text(
                                    text = if (isSignedIn) state.settings.googleEmail else "Belum terhubung",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LockInColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        StatusPill(
                            text = if (isSignedIn) "Terhubung" else "Lokal",
                            fg = if (isSignedIn) LockInColors.Good else LockInColors.Muted,
                            bg = if (isSignedIn) LockInColors.GoodBg else LockInColors.SurfaceAlt
                        )
                    }

                    Text(
                        text = buildString {
                            append("Auto Backup Android aktif")
                            if (state.settings.lastBackupNote.isNotBlank()) {
                                append(" · ${state.settings.lastBackupNote}")
                            }
                            if (state.settings.lastBackupEpoch > 0L) {
                                append(" (${WibTimeConverter.formatEpochWib(state.settings.lastBackupEpoch)})")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = LockInColors.Muted
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassPrimaryButton(
                            onClick = {
                                val intent = AccountManager.newChooseAccountIntent(
                                    null, null, arrayOf("com.google"), null, null, null, null
                                )
                                runCatching { accountPickerLauncher.launch(intent) }
                                    .onFailure { showEmailLinkDialog = true }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isSignedIn) "Ganti Akun" else "Masuk Google",
                                color = LockInColors.OnAccent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        if (isSignedIn) {
                            LiquidGlassButton(
                                onClick = { vm.signOutGoogleAccount() },
                                modifier = Modifier.weight(0.55f)
                            ) {
                                Text("Keluar", color = LockInColors.Muted, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        LiquidGlassButton(
                            onClick = { exportBackupLauncher.launch("lockin-backup.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            PhosphorIcon(R.drawable.ic_download, tint = LockInColors.AccentHi, size = 14.dp)
                            Spacer(Modifier.width(5.dp))
                            Text("Simpan ke Drive", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        LiquidGlassButton(
                            onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            PhosphorIcon(R.drawable.ic_upload, tint = LockInColors.AccentHi, size = 14.dp)
                            Spacer(Modifier.width(5.dp))
                            Text("Pulihkan Data", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }

        item {
            LiquidGlassButton(
                onClick = { showBlockerSettings = true },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                tint = LockInColors.Accent
            ) {
                PhosphorIcon(R.drawable.ic_shield, tint = LockInColors.AccentHi, size = 17.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.permissions.allGranted) {
                        "App Blocker · ${state.blockerRules.count { it.isBlocked }} app"
                    } else {
                        "Setup App Blocker"
                    },
                    color = LockInColors.Ink,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (state.blockedAttempts.isNotEmpty()) {
            item { Text("Log Blokir Terbaru", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink) }
            items(state.blockedAttempts.take(8), key = { it.id }) { log ->
                BentoTile {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(log.appLabel, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            Text(log.reason, style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        }
                        StatusPill(
                            text = if (log.bypassed) "BYPASSED" else "BLOCKED",
                            fg = if (log.bypassed) LockInColors.Amber else LockInColors.Good,
                            bg = if (log.bypassed) LockInColors.AmberBg else LockInColors.GoodBg
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(92.dp)) }
    }

    if (showEmailLinkDialog) {
        AlertDialog(
            onDismissRequest = { showEmailLinkDialog = false },
            title = { Text("Tautkan Akun Google") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Masukkan email Google perangkat untuk menandai cadangan & transfer antar perangkat.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = manualEmail,
                        onValueChange = { manualEmail = it },
                        label = { Text("Email Google") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.signInWithGoogleAccount(
                            email = manualEmail,
                            displayName = manualEmail.substringBefore("@"),
                            provider = "Google Email"
                        )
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
