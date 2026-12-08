package com.lockin.app.ui.mastery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockin.app.R
import com.lockin.app.data.local.MasteryNodeEntity
import com.lockin.app.data.model.LearningResource
import com.lockin.app.data.model.ProjectMilestone
import com.lockin.app.ui.MainUiState
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.CircularMetricRing
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalMineralBadge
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
    var showAddProjectDialog by remember { mutableStateOf(false) }
    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var selectedScheduleDay by rememberSaveable { mutableIntStateOf(1) }
    var ghUserInput by remember(state.settings.githubUsername) { mutableStateOf(state.settings.githubUsername) }
    var ghTokenInput by remember(state.settings.githubToken) { mutableStateOf(state.settings.githubToken) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LockInColors.Bg)
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        item {
            Text("Mastery", style = MaterialTheme.typography.headlineMedium, color = LockInColors.Ink)
        }

        item {
            SegmentedPillBar(
                options = listOf("Silabus", "Evergreen", "Portofolio", "Jadwal"),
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
                BentoTile(accentGlow = LockInColors.Accent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            OpalMineralBadge(
                                iconRes = R.drawable.ic_atom,
                                accent = LockInColors.AccentHi,
                                size = 44.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (activeTab == 0) "Silabus Ujian Beasiswa" else "Perception & Autonomy",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LockInColors.Ink
                                )
                                Text(
                                    text = "$provenCount/${nodes.size} selesai",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LockInColors.Muted
                                )
                            }
                        }
                        CircularMetricRing(
                            progress = avgPct / 100f,
                            color = LockInColors.AccentHi,
                            size = 48.dp,
                            centerText = "$avgPct%"
                        )
                    }
                }
            }

            if (activeTab == 0) {
                item {
                    BentoTile {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Jalur MEXT (Bahasa Jepang)", style = MaterialTheme.typography.bodyLarge, color = LockInColors.Ink)
                            Switch(checked = state.settings.mextTrackEnabled, onCheckedChange = { vm.setMextEnabled(it) })
                        }
                    }
                }
            }

            val bktById = state.adaptivePlan.skillStates.associateBy { it.nodeId }
            items(nodes, key = { it.id }) { node ->
                val bkt = bktById[node.id]
                val ratio = if (bkt != null && bkt.attemptsCount > 0) {
                    (bkt.effectiveMasteryPercent / 100f).coerceIn(0f, 1f)
                } else if (node.targetProblems > 0) {
                    (node.completedProblems.toFloat() / node.targetProblems.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val stageColor = when {
                    bkt?.needsSpacedReview == true -> LockInColors.ShortBreak
                    bkt?.status == "PERLU PONDASI" -> LockInColors.Urgent
                    node.stage == "PROVEN" || bkt?.status == "KUAT" -> LockInColors.Good
                    node.stage == "PRACTICED" || node.stage == "LEARNED" -> LockInColors.Accent
                    else -> LockInColors.Muted
                }
                val pillText = when {
                    bkt != null && bkt.attemptsCount > 0 -> bkt.status
                    bkt != null && !bkt.prerequisitesMet -> "PRASYARAT"
                    else -> node.stage
                }

                BentoTile(onClick = { inspectedNode = node }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CircularMetricRing(
                            progress = ratio,
                            color = stageColor,
                            size = 46.dp,
                            centerText = if (bkt != null && bkt.attemptsCount > 0) "${bkt.effectiveMasteryPercent}%" else "${node.completedProblems}/${node.targetProblems}"
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = node.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = LockInColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (bkt != null && !bkt.prerequisitesMet && !bkt.missingPrerequisiteTitle.isNullOrBlank()) {
                                    "Kuasai dulu: ${bkt.missingPrerequisiteTitle}"
                                } else {
                                    "${node.pillar} · ${node.loggedMinutes}/${node.targetMinutes}m"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = LockInColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            text = pillText,
                            fg = stageColor,
                            bg = when {
                                bkt?.needsSpacedReview == true -> LockInColors.ShortBreakBg
                                bkt?.status == "PERLU PONDASI" -> LockInColors.UrgentBg
                                node.stage == "PROVEN" || bkt?.status == "KUAT" -> LockInColors.GoodBg
                                else -> LockInColors.SurfaceAlt
                            }
                        )
                    }
                }
            }
        } else if (activeTab == 2) {
            item {
                BentoTile(accentGlow = LockInColors.Accent) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PhosphorIcon(R.drawable.ic_brand_github, tint = LockInColors.Ink, size = 18.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("GitHub Portofolio Sync", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            }
                            if (state.settings.githubTechRepoCount > 0) {
                                StatusPill("${state.settings.githubTechRepoCount} Tech Repos", fg = LockInColors.Good, bg = LockInColors.GoodBg)
                            }
                        }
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
                            onClick = { vm.syncGitHub(ghUserInput, ghTokenInput) },
                            enabled = !state.isBusySyncing,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PhosphorIcon(R.drawable.ic_refresh, tint = LockInColors.OnAccent, size = 16.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isBusySyncing) "Menyinkronkan..." else "Sinkron GitHub", color = LockInColors.OnAccent, fontWeight = FontWeight.Bold)
                        }
                        if (state.settings.githubSummary.isNotBlank()) {
                            Text(state.settings.githubSummary, style = MaterialTheme.typography.labelMedium, color = LockInColors.Good)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Proyek Aktif", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(LockInColors.SurfaceAlt)
                            .clickable { showAddProjectDialog = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhosphorIcon(R.drawable.ic_plus, tint = LockInColors.Accent, size = 14.dp)
                        Spacer(Modifier.width(4.dp))
                        Text("Proyek Baru", style = MaterialTheme.typography.labelMedium, color = LockInColors.Accent)
                    }
                }
            }

            items(state.projects, key = { it.id }) { proj ->
                val milestones = remember(proj.milestonesJson) {
                    runCatching { vm.json.decodeFromString<List<ProjectMilestone>>(proj.milestonesJson) }.getOrDefault(emptyList())
                }
                val doneCount = milestones.count { it.done }
                BentoTile {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(proj.domain, fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                            Text("$doneCount/${milestones.size} milestone | ${proj.loggedMinutes}m", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        }
                        Text(proj.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                        LinearProgressIndicator(
                            progress = { if (milestones.isEmpty()) 0f else doneCount.toFloat() / milestones.size.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            color = LockInColors.Accent,
                            trackColor = LockInColors.SurfaceAlt
                        )
                        milestones.forEachIndexed { idx, m ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { vm.toggleProjectMilestone(proj, idx) }.padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PhosphorIcon(
                                    resId = if (m.done) R.drawable.ic_check_circle else R.drawable.ic_circle,
                                    tint = if (m.done) LockInColors.Good else LockInColors.Subtle,
                                    size = 16.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(m.title, style = MaterialTheme.typography.bodyMedium, color = if (m.done) LockInColors.Muted else LockInColors.Ink)
                            }
                        }
                        LiquidGlassButton(
                            onClick = {
                                vm.startFocusSession(proj.title, "PROJECT", proj.id, "DEEP_WORK", 90)
                                onNavigateToFocus()
                            },
                            tint = LockInColors.Accent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Mulai · 90m", color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
                        }
                    }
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
                LiquidGlassPrimaryButton(
                    onClick = { showAddScheduleDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PhosphorIcon(R.drawable.ic_plus, tint = LockInColors.OnAccent, size = 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah Jadwal (${dayOfWeekLabel(selectedScheduleDay)})", color = LockInColors.OnAccent, fontWeight = FontWeight.Bold)
                }
            }
            val dayBlocks = state.schedules.filter { it.dayOfWeek == selectedScheduleDay }
            items(dayBlocks, key = { it.id }) { block ->
                BentoTile {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(block.category)
                                Text("${formatMinuteOfDay(block.startMinuteOfDay)} (${block.durationMinutes}m)", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(block.title, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                        }
                        Switch(checked = block.isEnabled, onCheckedChange = { vm.toggleScheduleBlock(block) })
                        IconButton(onClick = { vm.deleteScheduleBlock(block.id) }) {
                            PhosphorIcon(R.drawable.ic_trash, contentDescription = "Hapus", tint = LockInColors.Muted, size = 17.dp)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(92.dp)) }
    }

    inspectedNode?.let { node ->
        val resources = remember(node.resourcesJson) {
            runCatching { vm.json.decodeFromString<List<LearningResource>>(node.resourcesJson) }.getOrDefault(emptyList())
        }
        ModalBottomSheet(
            onDismissRequest = { inspectedNode = null },
            containerColor = LockInColors.Surface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(node.pillar)
                    StatusPill(node.stage, fg = LockInColors.Good, bg = LockInColors.GoodBg)
                }
                Text(node.title, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                Text(node.description, style = MaterialTheme.typography.bodyLarge, color = LockInColors.Muted)
                Text(
                    "Progres: ${node.completedProblems}/${node.targetProblems} soal | ${node.loggedMinutes}/${node.targetMinutes} menit",
                    style = MaterialTheme.typography.labelMedium,
                    color = LockInColors.Accent
                )

                if (resources.isNotEmpty()) {
                    Text("Materi Rujukan", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    resources.forEach { res ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LockInColors.SurfaceAlt)
                                .clickable {
                                    if (res.url.isNotBlank()) openUrlInChrome(context, res.url)
                                    else {
                                        inspectedNode = null
                                        onNavigateToFocus()
                                    }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(res.title, style = MaterialTheme.typography.bodyLarge, color = LockInColors.Accent, modifier = Modifier.weight(1f))
                            PhosphorIcon(R.drawable.ic_external, tint = LockInColors.Accent, size = 16.dp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidGlassButton(
                        onClick = {
                            vm.cycleMasteryStage(node)
                            inspectedNode = null
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Ubah Tahap", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold) }
                    LiquidGlassPrimaryButton(
                        onClick = {
                            inspectedNode = null
                            onNavigateToFocus()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Latihan / Timer", color = LockInColors.OnAccent, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    if (showAddProjectDialog) {
        var title by remember { mutableStateOf("") }
        var domain by remember { mutableStateOf("CV") }
        var hook by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddProjectDialog = false },
            title = { Text("Proyek Portofolio Baru") },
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
                        options = listOf("MATH", "ENGLISH", "PHYSICS", "PROJECT", "ADMIN"),
                        selectedIndex = listOf("MATH", "ENGLISH", "PHYSICS", "PROJECT", "ADMIN").indexOf(category).coerceAtLeast(0),
                        onSelect = { idx -> category = listOf("MATH", "ENGLISH", "PHYSICS", "PROJECT", "ADMIN")[idx] }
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
