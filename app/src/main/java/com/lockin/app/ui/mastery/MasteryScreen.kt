package com.lockin.app.ui.mastery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockin.app.R
import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.local.PortfolioProjectEntity
import com.lockin.app.data.model.LearningResource
import com.lockin.app.data.model.ProjectMilestone
import com.lockin.app.domain.MasteryLevel
import com.lockin.app.ui.FocusNavigationRequest
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.warmSageSwitchColors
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
import com.lockin.app.ui.components.SegmentedPillBar
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.dayOfWeekLabel
import com.lockin.app.ui.components.formatMinuteOfDay
import com.lockin.app.ui.components.openUrlInChrome
import com.lockin.app.ui.theme.LockInColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasteryScreen(
    state: MainUiState,
    vm: MainViewModel,
    onNavigateToFocus: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var inspectedNode by remember { mutableStateOf<MasteryNodeEntity?>(null) }
    var inspectedProject by remember { mutableStateOf<PortfolioProjectEntity?>(null) }
    var showGitHubSheet by remember { mutableStateOf(false) }
    var showAddProjectDialog by remember { mutableStateOf(false) }
    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var selectedScheduleDay by rememberSaveable { mutableIntStateOf(1) }
    var ghUserInput by remember(state.settings.githubUsername) { mutableStateOf(state.settings.githubUsername) }
    var ghTokenInput by remember(state.settings.githubToken) { mutableStateOf(state.settings.githubToken) }

    val bktById = state.adaptivePlan.skillStates.associateBy { it.nodeId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { IosLargeHeader(title = "Mastery") }

        item {
            SegmentedPillBar(
                options = listOf("Silabus", "Evergreen", "Proyek", "Jadwal"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it }
            )
        }

        if (activeTab == 0 || activeTab == 1) {
            val nodes = state.masteryNodes.filter {
                if (activeTab == 0) {
                    it.trackType == "SCHOLARSHIP" && (state.settings.mextTrackEnabled || it.pillar != "JAPANESE")
                } else {
                    it.trackType == "EVERGREEN_MASTERY"
                }
            }
            val provenCount = nodes.count { it.stage == "PROVEN" }
            val avgPct = if (nodes.isEmpty()) 0 else nodes.map { n ->
                if (n.targetProblems > 0) (n.completedProblems.toDouble() / n.targetProblems).coerceIn(0.0, 1.0) else 0.0
            }.average().let { (it * 100).roundToInt() }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IosSectionLabel(
                        title = if (activeTab == 0) "Silabus Beasiswa · $provenCount/${nodes.size} ($avgPct%)" else "Evergreen · $provenCount/${nodes.size} ($avgPct%)"
                    )
                    IosInsetGroup {
                        nodes.forEachIndexed { idx, node ->
                            val bkt = bktById[node.id]
                            val isLockedPrereq = bkt != null && !bkt.prerequisitesMet
                            val cleanTitle = node.title.substringBefore(" (").trim()
                            val dotColor = when {
                                isLockedPrereq -> LockInColors.Subtle
                                bkt?.remedialModeActive == true -> LockInColors.Amber
                                bkt?.needsSpacedReview == true -> LockInColors.ShortBreak
                                bkt?.status == "PERLU PONDASI" -> LockInColors.Urgent
                                node.stage == "PROVEN" || bkt?.status == "KUAT" -> LockInColors.Good
                                node.stage == "PRACTICED" || node.stage == "LEARNED" -> LockInColors.Accent
                                else -> LockInColors.Accent.copy(alpha = 0.45f)
                            }
                            val rightVal = when {
                                isLockedPrereq -> "Terkunci"
                                bkt != null && bkt.attemptsCount > 0 -> "Lv ${bkt.unlockedLevel} · ${bkt.effectiveMasteryPercent}%"
                                bkt != null -> "Lv ${bkt.unlockedLevel}/4"
                                else -> "${node.completedProblems}/${node.targetProblems}"
                            }
                            val subText = when {
                                isLockedPrereq -> bkt?.nextLevelRequirementText
                                bkt?.remedialModeActive == true -> "Mode Remedial · ${node.loggedMinutes} mnt"
                                bkt != null -> "${MasteryLevel.fromLevel(bkt.unlockedLevel).fullLabel} · ${node.loggedMinutes} mnt"
                                else -> "${node.loggedMinutes} mnt"
                            }

                            IosDisclosureRow(
                                title = cleanTitle,
                                subtitle = subText,
                                value = rightVal,
                                valueColor = dotColor,
                                leadingDotColor = if (isLockedPrereq) null else dotColor,
                                leadingIconRes = if (isLockedPrereq) R.drawable.ic_lock else null,
                                muted = isLockedPrereq,
                                onClick = { inspectedNode = node }
                            )
                            if (idx < nodes.lastIndex) {
                                IosGroupDivider(startIndent = 62.dp)
                            }
                        }
                    }
                }
            }

            if (activeTab == 0) {
                item {
                    IosInsetGroup {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Jalur MEXT (Bahasa Jepang)", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            Switch(
                                checked = state.settings.mextTrackEnabled,
                                onCheckedChange = { vm.setMextEnabled(it) },
                                colors = warmSageSwitchColors()
                            )
                        }
                    }
                }
            }
        } else if (activeTab == 2) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IosSectionLabel(
                        title = "Proyek Portofolio",
                        actionLabel = "Tambah",
                        onAction = { showAddProjectDialog = true }
                    )
                    IosInsetGroup {
                        state.projects.forEachIndexed { idx, proj ->
                            val milestones = remember(proj.milestonesJson) {
                                runCatching { vm.json.decodeFromString<List<ProjectMilestone>>(proj.milestonesJson) }.getOrDefault(emptyList())
                            }
                            val doneCount = milestones.count { it.done }
                            IosDisclosureRow(
                                title = proj.title,
                                subtitle = "${proj.domain} · ${proj.loggedMinutes} mnt",
                                value = "$doneCount/${milestones.size}",
                                valueColor = LockInColors.AccentHi,
                                leadingDotColor = LockInColors.Accent,
                                onClick = { inspectedProject = proj }
                            )
                            if (idx < state.projects.lastIndex) {
                                IosGroupDivider(startIndent = 37.dp)
                            }
                        }
                    }
                }
            }

            item {
                IosInsetGroup {
                    IosDisclosureRow(
                        title = "Sinkron GitHub",
                        subtitle = state.settings.githubSummary.ifBlank { "Hubungkan portofolio kode" },
                        value = if (state.settings.githubTechRepoCount > 0) "${state.settings.githubTechRepoCount} repo" else "Setup",
                        valueColor = LockInColors.Accent,
                        leadingIconRes = R.drawable.ic_brand_github,
                        onClick = { showGitHubSheet = true }
                    )
                }
            }
        } else {
            item {
                SegmentedPillBar(
                    options = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"),
                    selectedIndex = selectedScheduleDay - 1,
                    onSelect = { selectedScheduleDay = it + 1 }
                )
            }
            item {
                val dayBlocks = state.schedules.filter { it.dayOfWeek == selectedScheduleDay }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IosSectionLabel(
                        title = "Jadwal ${dayOfWeekLabel(selectedScheduleDay)}",
                        actionLabel = "Tambah",
                        onAction = { showAddScheduleDialog = true }
                    )
                    if (dayBlocks.isEmpty()) {
                        IosInsetGroup {
                            Text(
                                text = "Belum ada blok jadwal untuk hari ini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LockInColors.Muted,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    } else {
                        IosInsetGroup {
                            dayBlocks.forEachIndexed { idx, block ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(block.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${formatMinuteOfDay(block.startMinuteOfDay)} · ${block.durationMinutes} mnt", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                                    }
                                    Switch(
                                        checked = block.isEnabled,
                                        onCheckedChange = { vm.toggleScheduleBlock(block) },
                                        colors = warmSageSwitchColors()
                                    )
                                    IconButton(onClick = { vm.deleteScheduleBlock(block.id) }) {
                                        PhosphorIcon(R.drawable.ic_trash, contentDescription = "Hapus", tint = LockInColors.Subtle, size = 16.dp)
                                    }
                                }
                                if (idx < dayBlocks.lastIndex) IosGroupDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    // SHEET 1: Topic / Mastery Detail
    inspectedNode?.let { node ->
        val bkt = bktById[node.id]
        val resources = remember(node.resourcesJson) {
            runCatching { vm.json.decodeFromString<List<LearningResource>>(node.resourcesJson) }.getOrDefault(emptyList())
        }
        CalmBottomSheet(
            onDismissRequest = { inspectedNode = null }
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
                    StatusPill(node.pillar)
                    StatusPill(bkt?.status ?: node.stage, fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                }
                Text(node.title, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                Text(node.description, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                Text(
                    "Progres: ${node.completedProblems}/${node.targetProblems} soal · ${node.loggedMinutes}/${node.targetMinutes} menit",
                    style = MaterialTheme.typography.labelMedium,
                    color = LockInColors.AccentHi
                )

                if (resources.isNotEmpty()) {
                    IosSectionLabel("Materi Rujukan")
                    IosInsetGroup {
                        resources.forEachIndexed { idx, res ->
                            IosDisclosureRow(
                                title = res.title,
                                leadingIconRes = R.drawable.ic_external,
                                onClick = {
                                    if (res.url.isNotBlank()) openUrlInChrome(context, res.url)
                                    else {
                                        inspectedNode = null
                                        onNavigateToFocus()
                                    }
                                }
                            )
                            if (idx < resources.lastIndex) IosGroupDivider(startIndent = 62.dp)
                        }
                    }
                }

                if (bkt != null) {
                    val isLocked = !bkt.prerequisitesMet
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LockInColors.Bg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isLocked) "Blok Terkunci" else "Tangga Level (Lv ${bkt.unlockedLevel}/4)",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isLocked) LockInColors.Amber else LockInColors.Ink,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (bkt.remedialModeActive) {
                                StatusPill("Mode Remedial", fg = LockInColors.Amber, bg = LockInColors.SurfaceAlt)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MasteryLevel.entries.forEach { lvl ->
                                val unlocked = !isLocked && lvl.level <= bkt.unlockedLevel
                                val active = !isLocked && lvl.level == bkt.unlockedLevel
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) LockInColors.AccentBg else if (unlocked) LockInColors.GoodBg else LockInColors.SurfaceAlt)
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!unlocked) {
                                        PhosphorIcon(R.drawable.ic_lock, tint = LockInColors.Subtle, size = 11.dp)
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = lvl.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) LockInColors.AccentHi else if (unlocked) LockInColors.Good else LockInColors.Subtle,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (!isLocked) {
                            CalmProgressBar(
                                progress = if (bkt.levelTargetCorrect > 0) (bkt.levelProgressCorrect.toFloat() / bkt.levelTargetCorrect.toFloat()).coerceIn(0f, 1f) else 1f,
                                color = LockInColors.Accent
                            )
                        }
                        Text(
                            text = bkt.nextLevelRequirementText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isLocked) LockInColors.Amber else LockInColors.Muted
                        )
                    }
                }
                val isNodeLocked = bkt != null && !bkt.prerequisitesMet
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (isNodeLocked && !bkt?.missingPrerequisiteId.isNullOrBlank()) {
                        val prereqNode = state.masteryNodes.firstOrNull { it.id == bkt?.missingPrerequisiteId }
                        LiquidGlassPrimaryButton(
                            onClick = {
                                val targetId = prereqNode?.id ?: bkt?.missingPrerequisiteId ?: "math_b1_algebra"
                                val targetTitle = prereqNode?.title ?: bkt?.missingPrerequisiteTitle ?: "Blok 1: Aljabar & Persamaan"
                                val targetPillar = prereqNode?.pillar ?: "MATH"
                                vm.requestFocusNavigation(
                                    FocusNavigationRequest(
                                        subTab = 2,
                                        nodeId = targetId,
                                        targetTitle = targetTitle,
                                        category = targetPillar
                                    )
                                )
                                inspectedNode = null
                                onNavigateToFocus()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PhosphorIcon(R.drawable.ic_lock, tint = LockInColors.OnAccent, size = 14.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Latih Prasyarat: ${bkt?.missingPrerequisiteTitle ?: "Blok Sebelumnya"}",
                                color = LockInColors.OnAccent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        LiquidGlassButton(
                            onClick = {
                                vm.cycleMasteryStage(node)
                                inspectedNode = null
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Ubah Tahap", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold) }
                        LiquidGlassPrimaryButton(
                            onClick = {
                                val reqTab = when {
                                    node.id == "eng_academic_writing" -> 3
                                    node.pillar == "ENGLISH" -> 1
                                    else -> 2
                                }
                                vm.requestFocusNavigation(
                                    FocusNavigationRequest(
                                        subTab = reqTab,
                                        oralMode = if (node.id == "eng_interview_academic") 2 else 0,
                                        nodeId = node.id,
                                        targetTitle = node.title,
                                        category = node.pillar
                                    )
                                )
                                inspectedNode = null
                                onNavigateToFocus()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Latihan", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold) }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 2: Project Milestones Detail
    inspectedProject?.let { proj ->
        val liveProj = state.projects.firstOrNull { it.id == proj.id } ?: proj
        val milestones = remember(liveProj.milestonesJson) {
            runCatching { vm.json.decodeFromString<List<ProjectMilestone>>(liveProj.milestonesJson) }.getOrDefault(emptyList())
        }
        val doneCount = milestones.count { it.done }
        CalmBottomSheet(
            onDismissRequest = { inspectedProject = null }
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
                    StatusPill(liveProj.domain)
                    Text("$doneCount/${milestones.size} milestone · ${liveProj.loggedMinutes}m", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                }
                Text(liveProj.title, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                CalmProgressBar(
                    progress = if (milestones.isEmpty()) 0f else doneCount.toFloat() / milestones.size.toFloat(),
                    color = LockInColors.Accent
                )
                milestones.forEachIndexed { idx, m ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { vm.toggleProjectMilestone(liveProj, idx) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhosphorIcon(
                            resId = if (m.done) R.drawable.ic_check_circle else R.drawable.ic_circle,
                            tint = if (m.done) LockInColors.Good else LockInColors.Subtle,
                            size = 18.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(m.title, style = MaterialTheme.typography.bodyMedium, color = if (m.done) LockInColors.Muted else LockInColors.Ink)
                    }
                }
                LiquidGlassPrimaryButton(
                    onClick = {
                        vm.startFocusSession(liveProj.title, "PROJECT", liveProj.id, "DEEP_WORK", 90)
                        inspectedProject = null
                        onNavigateToFocus()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Mulai Sesi · 90m", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // SHEET 3: GitHub Portfolio Sync
    if (showGitHubSheet) {
        CalmBottomSheet(
            onDismissRequest = { showGitHubSheet = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Sinkron GitHub", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                OutlinedTextField(
                    value = ghUserInput,
                    onValueChange = { ghUserInput = it },
                    label = { Text("Username GitHub") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = ghTokenInput,
                    onValueChange = { ghTokenInput = it },
                    label = { Text("Token (opsional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                LiquidGlassPrimaryButton(
                    onClick = {
                        vm.syncGitHub(ghUserInput, ghTokenInput)
                        showGitHubSheet = false
                    },
                    enabled = !state.isBusySyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.isBusySyncing) "Menyinkronkan..." else "Sinkron Sekarang", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showAddProjectDialog) {
        var title by remember { mutableStateOf("") }
        var domain by remember { mutableStateOf("CV") }
        var hook by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddProjectDialog = false },
            title = { Text("Proyek Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama Proyek") })
                    OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Domain (CV / CONTROL / ROBOTICS)") })
                    OutlinedTextField(value = hook, onValueChange = { hook = it }, label = { Text("Hook esai / portofolio") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank()) vm.addPortfolioProject(title, domain, hook)
                    showAddProjectDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddProjectDialog = false }) { Text("Batal") } }
        )
    }

    if (showAddScheduleDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("MATH") }
        var hour by remember { mutableStateOf("19") }
        var dur by remember { mutableStateOf("60") }
        AlertDialog(
            onDismissRequest = { showAddScheduleDialog = false },
            title = { Text("Jadwal ${dayOfWeekLabel(selectedScheduleDay)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul") })
                    SegmentedPillBar(
                        options = listOf("MATH", "ENGLISH", "PHYSICS", "PROJECT"),
                        selectedIndex = listOf("MATH", "ENGLISH", "PHYSICS", "PROJECT").indexOf(category).coerceAtLeast(0),
                        onSelect = { idx -> category = listOf("MATH", "ENGLISH", "PHYSICS", "PROJECT")[idx] }
                    )
                    OutlinedTextField(value = hour, onValueChange = { hour = it }, label = { Text("Jam Mulai (0..23)") })
                    OutlinedTextField(value = dur, onValueChange = { dur = it }, label = { Text("Durasi (menit)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank()) {
                        vm.addScheduleBlock(
                            dayOfWeek = selectedScheduleDay,
                            hour = (hour.toIntOrNull() ?: 19).coerceIn(0, 23),
                            minute = 0,
                            durationMinutes = (dur.toIntOrNull() ?: 60).coerceIn(15, 240),
                            category = category.uppercase(),
                            title = title,
                            autoBlock = true
                        )
                    }
                    showAddScheduleDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddScheduleDialog = false }) { Text("Batal") } }
        )
    }
}
