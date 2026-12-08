package com.lockin.app.ui.scholarships

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockin.app.R
import com.lockin.app.data.local.ScholarshipDocumentEntity
import com.lockin.app.data.model.ScholarshipStage
import com.lockin.app.domain.EvaluatedScholarship
import com.lockin.app.domain.WibTimeConverter
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.CircularMetricRing
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalMineralBadge
import com.lockin.app.ui.components.PdfViewerDialog
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.SegmentedPillBar
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.openUrlInChrome
import com.lockin.app.ui.theme.LockInColors
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class ScholarshipCalendarEvent(
    val date: LocalDate,
    val title: String,
    val type: String,
    val detail: String
)

private fun universityLogoRes(id: String): Int? = when (id) {
    "sh_debrecen" -> R.drawable.logo_debrecen
    "sh_miskolc" -> R.drawable.logo_miskolc
    "sh_nyiregyhaza" -> R.drawable.logo_nyiregyhaza
    "turkiye_burslari" -> R.drawable.logo_ytb
    "romania_gov" -> R.drawable.logo_romania
    "mext_kosen" -> R.drawable.logo_mext
    "gks_uic_ajou" -> R.drawable.logo_ajou
    "gks_embassy" -> R.drawable.logo_gks
    "kaist_regular" -> R.drawable.logo_kaist
    "asean_sg" -> R.drawable.logo_nus
    "mit_eecs" -> R.drawable.logo_mit
    "icl_eee_ai" -> R.drawable.logo_imperial
    "tu_delft_cse" -> R.drawable.logo_tudelft
    "eth_zurich_cs" -> R.drawable.logo_eth
    else -> null
}

private fun uniMonogramFallback(id: String): String = when {
    id.contains("ntu") -> "NTU"
    id.contains("mit") -> "MIT"
    id.contains("icl") -> "ICL"
    else -> "S1"
}

@Composable
private fun UniversityCrestBadge(scholarshipId: String) {
    val logoRes = universityLogoRes(scholarshipId)
    val shape = RoundedCornerShape(14.dp)
    if (logoRes != null) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(shape)
                .border(1.dp, LockInColors.Hairline, shape)
        ) {
            Image(
                painter = painterResource(logoRes),
                contentDescription = scholarshipId,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(shape)
                .background(LockInColors.SurfaceAlt)
                .border(0.85.dp, LockInColors.Hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                uniMonogramFallback(scholarshipId),
                style = MaterialTheme.typography.titleMedium,
                color = LockInColors.AccentHi,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ScholarshipsScreen(state: MainUiState, vm: MainViewModel) {
    var selectedScholarshipId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var showFeedDialog by remember { mutableStateOf(false) }
    var showAddAchievementDialog by remember { mutableStateOf(false) }

    val selectedEval = state.evaluatedScholarships.firstOrNull { it.scholarship.id == selectedScholarshipId }
    if (selectedEval != null) {
        ScholarshipDetailView(
            evaluated = selectedEval,
            docs = state.documents.filter { it.scholarshipId == null || it.scholarshipId == selectedEval.scholarship.id },
            vm = vm,
            onBack = { selectedScholarshipId = null }
        )
        return
    }

    val eligibleList = state.evaluatedScholarships.filter { it.isEligibleNow }
    val lockedList = state.evaluatedScholarships.filter { !it.isEligibleNow }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LockInColors.Bg)
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OpalMineralBadge(iconRes = R.drawable.ic_graduation, accent = LockInColors.Accent, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("PERCEPTION & AUTONOMY", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                        Text("Beasiswa", style = MaterialTheme.typography.headlineMedium, color = LockInColors.Ink)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(LockInColors.Surface)
                        .clickable { showFeedDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    PhosphorIcon(R.drawable.ic_refresh, contentDescription = "Sync Feed", tint = LockInColors.Accent, size = 17.dp)
                }
            }
        }

        if (state.settings.lastFeedStatus.isNotBlank()) {
            item {
                Text(state.settings.lastFeedStatus, style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
            }
        }

        item {
            SegmentedPillBar(
                options = listOf("Cocok (${state.evaluatedScholarships.size})", "Kalender", "Siap (${eligibleList.size})", "Vault"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it }
            )
        }

        when (activeTab) {
            0, 2 -> {
                val list = if (activeTab == 0) state.evaluatedScholarships else eligibleList
                items(list, key = { it.scholarship.id }) { ev ->
                    val sch = ev.scholarship
                    val ringColor = if (ev.isEligibleNow) LockInColors.AccentHi else LockInColors.Muted

                    BentoTile(
                        accentGlow = if (ev.daysRemaining in 0..55 || sch.targetTier == "DREAM_REACH") LockInColors.Accent else null,
                        onClick = { selectedScholarshipId = sch.id }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            UniversityCrestBadge(sch.id)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill("#${sch.priorityRank} | ${sch.country}")
                                    if (sch.acceptanceRatePct > 0.0) {
                                        StatusPill(
                                            "~${if (sch.acceptanceRatePct % 1.0 == 0.0) sch.acceptanceRatePct.toInt() else sch.acceptanceRatePct}%",
                                            fg = LockInColors.Ink,
                                            bg = LockInColors.SurfaceAlt
                                        )
                                    }
                                    if (ev.daysRemaining >= 0) {
                                        Text(
                                            text = "${ev.daysRemaining}d",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LockInColors.AccentHi,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(sch.name, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sch.program, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(3.dp))
                                val statusLine = when {
                                    ev.isEligibleNow -> "${ev.docsReadyCount}/${ev.docsTotalCount} · Siap"
                                    sch.targetTier == "DREAM_REACH" -> "Target · ${WibTimeConverter.convertWindowToWib(sch.deadlineApprox)}"
                                    else -> "${ev.docsReadyCount}/${ev.docsTotalCount} · Belum lengkap"
                                }
                                Text(
                                    text = statusLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (ev.isEligibleNow) LockInColors.Good else LockInColors.Accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            CircularMetricRing(
                                progress = ev.readinessPercent / 100f,
                                color = ringColor,
                                size = 46.dp,
                                centerText = "${ev.readinessPercent}%"
                            )
                        }
                    }
                }
            }
            1 -> item { ScholarshipCalendarView(state = state) }
            3 -> item {
                VaultAndAchievementsSection(
                    state = state,
                    vm = vm,
                    onAddAchievementClick = { showAddAchievementDialog = true }
                )
            }
        }

        item { Spacer(Modifier.height(92.dp)) }
    }

    if (showFeedDialog) {
        var url by remember(state.settings.scholarshipFeedUrl) { mutableStateOf(state.settings.scholarshipFeedUrl) }
        AlertDialog(
            onDismissRequest = { showFeedDialog = false },
            title = { Text("Perbarui Feed Beasiswa S1") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Memeriksa portal aktif dan menyaring feed agar hanya S1 Perception & Autonomy yang masuk.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL JSON Feed (opsional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.syncScholarshipFeed(url)
                    showFeedDialog = false
                }) { Text("Sinkron") }
            },
            dismissButton = { TextButton(onClick = { showFeedDialog = false }) { Text("Tutup") } }
        )
    }

    if (showAddAchievementDialog) {
        UploadAchievementDialog(vm = vm, onDismiss = { showAddAchievementDialog = false })
    }
}

@Composable
private fun ScholarshipCalendarView(state: MainUiState) {
    val zone = ZoneId.of("Asia/Jakarta")
    var currentMonth by remember { mutableStateOf(YearMonth.of(2027, 1)) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(LocalDate.of(2027, 1, 15)) }

    val events = remember(state.scholarships) {
        val list = mutableListOf<ScholarshipCalendarEvent>()
        for (s in state.scholarships) {
            if (s.openDateEpoch > 0L) {
                val d = WibTimeConverter.toWibDate(s.openDateEpoch)
                list.add(ScholarshipCalendarEvent(d, "Buka: ${s.name}", "OPEN", "${s.program} (${WibTimeConverter.formatEpochWib(s.openDateEpoch)})"))
            }
            if (s.deadlineEpoch > 0L) {
                val d = WibTimeConverter.toWibDate(s.deadlineEpoch)
                list.add(ScholarshipCalendarEvent(d, "Tutup: ${s.name}", "DEADLINE", WibTimeConverter.convertWindowToWib(s.deadlineApprox)))
            }
        }
        list.add(ScholarshipCalendarEvent(LocalDate.of(2027, 3, 29), "IELTS 5.5 Kedaluwarsa", "EXPIRY", "Batas berlaku sertifikat IELTS"))
        list.groupBy { it.date }
    }

    val firstDay = currentMonth.atDay(1)
    val daysInMonth = currentMonth.lengthOfMonth()
    val leadingBlanks = firstDay.dayOfWeek.value - 1

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BentoTile {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                        PhosphorIcon(R.drawable.ic_caret_left, contentDescription = "Prev", tint = LockInColors.Ink, size = 18.dp)
                    }
                    Text(
                        text = "${currentMonth.month.getDisplayName(TextStyle.FULL, Locale("id", "ID"))} ${currentMonth.year}",
                        style = MaterialTheme.typography.titleMedium,
                        color = LockInColors.Ink
                    )
                    IconButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                        PhosphorIcon(R.drawable.ic_caret_right, contentDescription = "Next", tint = LockInColors.Ink, size = 18.dp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").forEach { d ->
                        Text(d, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = LockInColors.Muted)
                    }
                }
                Spacer(Modifier.height(6.dp))

                val totalCells = leadingBlanks + daysInMonth
                val rows = (totalCells + 6) / 7
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0 until 7) {
                            val cellIdx = r * 7 + c
                            val dayNum = cellIdx - leadingBlanks + 1
                            if (dayNum in 1..daysInMonth) {
                                val date = currentMonth.atDay(dayNum)
                                val dayEvs = events[date].orEmpty()
                                val isSel = selectedDate == date
                                val dotColor = when {
                                    dayEvs.any { it.type == "DEADLINE" } -> LockInColors.Urgent
                                    dayEvs.any { it.type == "EXPIRY" } -> LockInColors.Amber
                                    dayEvs.isNotEmpty() -> LockInColors.Accent
                                    else -> Color.Transparent
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) LockInColors.Accent.copy(alpha = 0.22f) else Color.Transparent)
                                        .border(
                                            width = if (dayEvs.isNotEmpty() && !isSel) 0.75.dp else 0.dp,
                                            color = if (dayEvs.isNotEmpty() && !isSel) dotColor.copy(alpha = 0.5f) else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedDate = date },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text("$dayNum", style = MaterialTheme.typography.bodyMedium, color = if (isSel) LockInColors.Accent else LockInColors.Ink)
                                    if (dayEvs.isNotEmpty()) {
                                        Box(Modifier.size(5.dp).clip(CircleShape).background(dotColor))
                                    }
                                }
                            } else {
                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }
            }
        }

        val dayItems = selectedDate?.let { events[it] }.orEmpty()
        if (selectedDate != null && dayItems.isNotEmpty()) {
            Text("Agenda $selectedDate", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
            dayItems.forEach { ev ->
                BentoTile(accentGlow = if (ev.type == "DEADLINE") LockInColors.Urgent else LockInColors.Accent) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ev.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            Text(ev.detail, style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        }
                        StatusPill(ev.type, fg = if (ev.type == "DEADLINE") LockInColors.Urgent else LockInColors.Accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultAndAchievementsSection(
    state: MainUiState,
    vm: MainViewModel,
    onAddAchievementClick: () -> Unit
) {
    var pendingDoc by remember { mutableStateOf<ScholarshipDocumentEntity?>(null) }
    var activePdf by remember { mutableStateOf<Pair<String, String>?>(null) }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val d = pendingDoc
        if (uri != null && d != null) vm.verifyAndAttachDocument(d, uri)
        pendingDoc = null
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoTile(modifier = Modifier.weight(1f).fillMaxHeight(), accentGlow = LockInColors.Good) {
                Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("TERVERIFIKASI", style = MaterialTheme.typography.labelSmall, color = LockInColors.Good)
                    Column {
                        Text("${state.dynamicProfile.verifiedDocsCount}/${state.dynamicProfile.totalDocsCount}", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                        Text("Berkas", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                    }
                }
            }
            BentoTile(modifier = Modifier.weight(1f).fillMaxHeight(), accentGlow = LockInColors.Accent) {
                Column(modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("HOLISTIK", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                    Column {
                        Text("+${state.dynamicProfile.achievementBonusPoints}", style = MaterialTheme.typography.displaySmall, color = LockInColors.Ink)
                        Text("Bonus Poin", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                    }
                }
            }
        }

        LiquidGlassPrimaryButton(
            onClick = onAddAchievementClick,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            PhosphorIcon(R.drawable.ic_upload, tint = LockInColors.OnAccent, size = 16.dp)
            Spacer(Modifier.width(8.dp))
            Text("Unggah Sertifikat", color = LockInColors.OnAccent, fontWeight = FontWeight.Bold)
        }

        if (state.achievements.isNotEmpty()) {
            state.achievements.forEach { ach ->
                BentoTile {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(ach.category, fg = LockInColors.Good, bg = LockInColors.GoodBg)
                                StatusPill("+${ach.verifiedPoints} pts")
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(ach.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                        }
                        IconButton(onClick = { vm.deleteAchievement(ach.id) }) {
                            PhosphorIcon(R.drawable.ic_trash, contentDescription = "Hapus", tint = LockInColors.Muted, size = 17.dp)
                        }
                    }
                }
            }
        }

        Text("Berkas Wajib (${state.dynamicProfile.verifiedDocsCount}/${state.documents.size})", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
        state.documents.forEach { doc ->
            val hasFile = !doc.localFileUri.isNullOrBlank() && File(doc.localFileUri).exists()
            val isVerified = hasFile || doc.status == "READY" || doc.status == "SUBMITTED"
            val noteText = when {
                !hasFile && isVerified -> "Terverifikasi (backup) · unggah ulang untuk pratinjau"
                doc.verificationNote.isNotBlank() -> doc.verificationNote
                else -> doc.status
            }
            BentoTile {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = noteText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isVerified) LockInColors.Good else LockInColors.Urgent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (hasFile) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(LockInColors.GoodBg)
                                    .clickable {
                                        val p = doc.localFileUri!!
                                        if (p.endsWith(".pdf", true)) activePdf = doc.title to p
                                        else vm.pdfManager.openFileExternally(p)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                PhosphorIcon(R.drawable.ic_file_text, contentDescription = "Buka", tint = LockInColors.Good, size = 16.dp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(LockInColors.SurfaceAlt)
                                .clickable {
                                    pendingDoc = doc
                                    docPicker.launch(arrayOf("application/pdf", "image/*"))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            PhosphorIcon(R.drawable.ic_paperclip, contentDescription = "Unggah", tint = LockInColors.Accent, size = 16.dp)
                        }
                    }
                }
            }
        }
    }

    activePdf?.let { (t, p) ->
        PdfViewerDialog(title = t, pdfPath = p, pdfManager = vm.pdfManager, onDismiss = { activePdf = null })
    }
}

@Composable
private fun UploadAchievementDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var category by remember { mutableStateOf("LANGUAGE_IELTS") }
    var title by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vm.verifyAndUploadAchievement(category, title, uri)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unggah Sertifikat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Unggah PDF/gambar sertifikat resmi.", style = MaterialTheme.typography.bodyMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "LANGUAGE_IELTS" to "IELTS",
                        "LANGUAGE_TOEIC" to "TOEIC",
                        "COMPETITION" to "Lomba",
                        "VOLUNTEERING" to "Volunteer",
                        "COURSE" to "Kursus",
                        "STANDARDIZED_TEST" to "SAT/UTBK"
                    ).forEach { (id, lbl) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (category == id) LockInColors.AccentBg else LockInColors.SurfaceAlt)
                                .clickable { category = id }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = if (category == id) LockInColors.Accent else LockInColors.Muted)
                        }
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama Sertifikat") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }) { Text("Pilih File") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun ScholarshipDetailView(
    evaluated: EvaluatedScholarship,
    docs: List<ScholarshipDocumentEntity>,
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val scholarship = evaluated.scholarship
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    val stages = remember(scholarship.stagesJson) {
        runCatching { vm.json.decodeFromString<List<ScholarshipStage>>(scholarship.stagesJson) }.getOrDefault(emptyList())
    }
    var activePdfToView by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingDoc by remember { mutableStateOf<ScholarshipDocumentEntity?>(null) }

    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val d = pendingDoc
        if (uri != null && d != null) vm.verifyAndAttachDocument(d, uri)
        pendingDoc = null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LockInColors.Bg)
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    PhosphorIcon(R.drawable.ic_arrow_left, contentDescription = "Kembali", tint = LockInColors.Ink, size = 20.dp)
                }
                UniversityCrestBadge(scholarship.id)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(scholarship.name, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    Text(scholarship.program, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                }
            }
        }

        item {
            BentoTile(accentGlow = LockInColors.Accent) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tenggat: ${WibTimeConverter.convertWindowToWib(scholarship.deadlineApprox)}", style = MaterialTheme.typography.titleMedium, color = LockInColors.AccentHi)
                    if (scholarship.acceptanceRateText.isNotBlank()) {
                        Text("Penerimaan: ${scholarship.acceptanceRateText}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                    }
                    if (scholarship.interviewWindowWib.isNotBlank()) {
                        Text("Interview: ${WibTimeConverter.convertWindowToWib(scholarship.interviewWindowWib)}", style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
                    }
                    Text("Biaya: ${scholarship.feeText}", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink)
                    Text(evaluated.dynamicGateMessage, style = MaterialTheme.typography.bodyMedium, color = if (evaluated.isEligibleNow) LockInColors.Good else LockInColors.AccentHi)
                    Text(scholarship.fitSummary, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (scholarship.portalUrl.isNotBlank()) {
                    LiquidGlassPrimaryButton(
                        onClick = { openUrlInChrome(context, scholarship.portalUrl) },
                        modifier = Modifier.weight(1f)
                    ) {
                        PhosphorIcon(R.drawable.ic_external, tint = LockInColors.OnAccent, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Portal", color = LockInColors.OnAccent, fontWeight = FontWeight.Bold)
                    }
                }
                val hasLocalPdf = !scholarship.localGuidelinePath.isNullOrBlank() && File(scholarship.localGuidelinePath).exists()
                if (hasLocalPdf) {
                    LiquidGlassButton(
                        onClick = { activePdfToView = scholarship.name to scholarship.localGuidelinePath!! },
                        modifier = Modifier.weight(1f)
                    ) { Text("Baca PDF", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold) }
                } else if (scholarship.guidelinePdfUrl.isNotBlank()) {
                    LiquidGlassButton(
                        onClick = { vm.downloadScholarshipGuideline(scholarship) },
                        modifier = Modifier.weight(1f)
                    ) {
                        PhosphorIcon(R.drawable.ic_download, tint = LockInColors.AccentHi, size = 15.dp)
                        Spacer(Modifier.width(4.dp))
                        Text("Unduh PDF", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (stages.isNotEmpty()) {
            item { Text("Tahapan Seleksi", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink) }
            items(stages, key = { it.order }) { st ->
                BentoTile(onClick = { vm.toggleScholarshipStage(scholarship, st.order) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhosphorIcon(
                            resId = if (st.completed) R.drawable.ic_check_circle else R.drawable.ic_circle,
                            tint = if (st.completed) LockInColors.Good else LockInColors.Muted,
                            size = 18.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${st.order}. ${st.title}", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            Text(WibTimeConverter.convertWindowToWib(st.date), style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
                        }
                    }
                }
            }
        }

        item { Text("Dokumen Wajib (${evaluated.docsReadyCount}/${evaluated.docsTotalCount})", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink) }
        items(docs, key = { it.id }) { doc ->
            val hasFile = !doc.localFileUri.isNullOrBlank() && File(doc.localFileUri).exists()
            val isVerified = hasFile || doc.status == "READY" || doc.status == "SUBMITTED"
            val noteText = when {
                !hasFile && isVerified -> "Terverifikasi (backup) · unggah ulang untuk pratinjau"
                doc.verificationNote.isNotBlank() -> doc.verificationNote
                else -> doc.status
            }
            BentoTile {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(doc.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(noteText, style = MaterialTheme.typography.labelMedium, color = if (isVerified) LockInColors.Good else LockInColors.Urgent)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (hasFile) {
                            LiquidGlassButton(onClick = {
                                val p = doc.localFileUri!!
                                if (p.endsWith(".pdf", true)) activePdfToView = doc.title to p
                                else vm.pdfManager.openFileExternally(p)
                            }, compact = true) { Text("Buka", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink) }
                        }
                        LiquidGlassButton(onClick = {
                            pendingDoc = doc
                            attachLauncher.launch(arrayOf("application/pdf", "image/*"))
                        }, compact = true, tint = LockInColors.AccentHi) {
                            Text(if (hasFile) "Ganti" else "Unggah", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(92.dp)) }
    }

    activePdfToView?.let { (pdfTitle, pdfPath) ->
        PdfViewerDialog(title = pdfTitle, pdfPath = pdfPath, pdfManager = vm.pdfManager, onDismiss = { activePdfToView = null })
    }
}
