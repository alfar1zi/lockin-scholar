package com.lockin.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockin.app.R
import com.lockin.app.domain.DiagnosticAssessmentEngine
import com.lockin.app.domain.DiagnosticResultSummary
import com.lockin.app.domain.LearnerConfidence
import com.lockin.app.ui.theme.LockInColors

@Composable
fun DiagnosticPlacementDialog(
    onDismiss: () -> Unit,
    onCompleted: (DiagnosticResultSummary) -> Unit
) {
    // Steps 0..3 = 4 STEM probes, 4 = Academic Writing, 5 = Speaking Calibration, 6 = Blueprint Summary
    var step by rememberSaveable { mutableIntStateOf(0) }
    val stemAnswers = remember { mutableStateMapOf<String, String>() }
    val stemConfidences = remember { mutableStateMapOf<String, LearnerConfidence>() }
    val stemDurationsSec = remember { mutableStateMapOf<String, Int>() }
    var stepEnteredMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var writingDraft by rememberSaveable { mutableStateOf("") }
    var speakingLevelIdx by rememberSaveable { mutableIntStateOf(1) }
    var summary by remember { mutableStateOf<DiagnosticResultSummary?>(null) }
    var showExitConfirm by remember { mutableStateOf(false) }

    fun requestCloseDiagnostic() {
        val hasProgress = step in 0..5 && (stemAnswers.isNotEmpty() || writingDraft.isNotBlank() || step > 0)
        if (hasProgress) showExitConfirm = true else onDismiss()
    }

    LaunchedEffect(step) {
        stepEnteredMs = System.currentTimeMillis()
    }

    fun recordCurrentStemDuration() {
        if (step in 0..3) {
            val pId = DiagnosticAssessmentEngine.stemProbes.getOrNull(step)?.id ?: return
            val delta = ((System.currentTimeMillis() - stepEnteredMs) / 1000L).toInt().coerceAtLeast(1)
            stemDurationsSec[pId] = (stemDurationsSec[pId] ?: 0) + delta
        }
    }

    BackHandler {
        if (step in 1..5) step -= 1 else requestCloseDiagnostic()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(LockInColors.Bg),
        containerColor = LockInColors.Bg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LockInColors.Surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(LockInColors.SurfaceAlt)
                                .clickable { requestCloseDiagnostic() },
                            contentAlignment = Alignment.Center
                        ) {
                            PhosphorIcon(R.drawable.ic_close, contentDescription = "Tutup", tint = LockInColors.Ink, size = 18.dp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Tes Pemetaan Awal", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            Text(
                                text = if (step < 6) "Langkah ${step + 1} dari 6 · Tanpa batas waktu" else "Peta Awal & Rekomendasi BKT",
                                style = MaterialTheme.typography.labelSmall,
                                color = LockInColors.Muted
                            )
                        }
                    }
                    StatusPill(
                        text = if (step < 6) "${((step + 1) * 100) / 6}%" else "Selesai",
                        fg = LockInColors.AccentHi,
                        bg = LockInColors.AccentBg
                    )
                }
                CalmProgressBar(
                    progress = ((step + 1).coerceAtMost(6)) / 6f,
                    color = LockInColors.Accent,
                    trackColor = LockInColors.SurfaceAlt,
                    height = 5.dp
                )
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LockInColors.Surface)
                    .border(1.dp, LockInColors.Hairline)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step in 1..5) {
                    LiquidGlassButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.weight(0.36f)
                    ) {
                        Text("Kembali", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (step < 5) {
                    LiquidGlassButton(
                        onClick = {
                            recordCurrentStemDuration()
                            if (step in 0..3) {
                                val pId = DiagnosticAssessmentEngine.stemProbes.getOrNull(step)?.id
                                if (pId != null) {
                                    stemAnswers.remove(pId)
                                    stemConfidences[pId] = LearnerConfidence.NO_CLUE
                                }
                            } else if (step == 4) {
                                writingDraft = ""
                            }
                            step += 1
                        },
                        modifier = Modifier.weight(0.42f)
                    ) {
                        Text("No Clue / Lewati", color = LockInColors.Muted, fontWeight = FontWeight.Medium)
                    }
                    LiquidGlassPrimaryButton(
                        onClick = {
                            recordCurrentStemDuration()
                            if (step in 0..3) {
                                val pId = DiagnosticAssessmentEngine.stemProbes.getOrNull(step)?.id
                                if (pId != null && stemConfidences[pId] == null) {
                                    stemConfidences[pId] = if (stemAnswers[pId].isNullOrBlank()) LearnerConfidence.SKIPPED else LearnerConfidence.CONFIDENT
                                }
                            }
                            step += 1
                        },
                        modifier = Modifier.weight(0.42f)
                    ) {
                        Text("Lanjut", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                } else if (step == 5) {
                    LiquidGlassPrimaryButton(
                        onClick = {
                            val res = DiagnosticAssessmentEngine.evaluateDiagnostic(
                                stemAnswers = stemAnswers.toMap(),
                                writingDraft = writingDraft,
                                speakingLevelIndex = speakingLevelIdx,
                                stemConfidences = stemConfidences.toMap(),
                                stemDurationsSec = stemDurationsSec.toMap()
                            )
                            summary = res
                            step = 6
                        },
                        modifier = Modifier.weight(0.64f)
                    ) {
                        Text("Hitung Peta Belajarku", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    LiquidGlassPrimaryButton(
                        onClick = {
                            summary?.let(onCompleted)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Terapkan Jalur Belajar Adaptif", color = LockInColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when {
                step in 0..3 -> {
                    val probe = DiagnosticAssessmentEngine.stemProbes[step]
                    BentoTile {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SubjectDotLabel(label = probe.sectionTitle, dotColor = LockInColors.Accent)
                            Text(probe.problem.question, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            Text(
                                "Kalau belum tahu atau lupa rumusnya, tekan Lewati dengan santai. Justru itu membantu sistem memetakan titik mulaimu dengan akurat.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LockInColors.Muted
                            )
                            OutlinedTextField(
                                value = stemAnswers[probe.id].orEmpty(),
                                onValueChange = {
                                    stemAnswers[probe.id] = it
                                    if (it.isNotBlank() && stemConfidences[probe.id] == LearnerConfidence.NO_CLUE) {
                                        stemConfidences[probe.id] = LearnerConfidence.UNSURE
                                    }
                                },
                                label = { Text("Jawabanmu (angka, pecahan, atau kalimat)") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Seberapa yakin kamu dengan materi ini? (penting agar sistem bedakan lupa, ragu, atau belum pernah belajar)",
                                style = MaterialTheme.typography.labelSmall,
                                color = LockInColors.Muted
                            )
                            val pickedConf = stemConfidences[probe.id] ?: LearnerConfidence.CONFIDENT
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    LearnerConfidence.CONFIDENT to "Yakin",
                                    LearnerConfidence.UNSURE to "Ragu / Ga Pede",
                                    LearnerConfidence.NO_CLUE to "Belum Pernah"
                                ).forEach { (c, lbl) ->
                                    val sel = pickedConf == c
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (sel) LockInColors.AccentBg else LockInColors.Bg)
                                            .border(1.dp, if (sel) LockInColors.Accent else LockInColors.Hairline, RoundedCornerShape(10.dp))
                                            .clickable {
                                                stemConfidences[probe.id] = c
                                                if (c == LearnerConfidence.NO_CLUE) stemAnswers.remove(probe.id)
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (sel) LockInColors.AccentHi else LockInColors.Muted,
                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                step == 4 -> {
                    val wp = DiagnosticAssessmentEngine.writingDiagnosticPrompt
                    val words = remember(writingDraft) {
                        Regex("[a-zA-Z0-9']+").findAll(writingDraft.trim()).count()
                    }
                    BentoTile {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SubjectDotLabel(label = wp.label, dotColor = LockInColors.ShortBreak, modifier = Modifier.weight(1f))
                                StatusPill("$words / ${wp.starterWords} kata", fg = LockInColors.Muted, bg = LockInColors.SurfaceAlt)
                            }
                            Text(wp.prompt, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                            Text(
                                "Tulis senatural mungkin dalam bahasa Inggris (tanpa perlu sempurna) agar sistem mendeteksi kekurangan seperti complex sentences, konektor kontras, atau register informal.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LockInColors.Muted
                            )
                            OutlinedTextField(
                                value = writingDraft,
                                onValueChange = { writingDraft = it },
                                label = { Text("Tulis 3-5 kalimat bahasa Inggris...") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 5,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                step == 5 -> {
                    BentoTile {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SubjectDotLabel(label = "6/6 · Kalibrasi Speaking & Oral English", dotColor = LockInColors.Accent)
                            Text(
                                "Sejujurnya, bagaimana kondisimu saat ini kalau diminta menjelaskan soal matematika / proyek teknik dalam bahasa Inggris?",
                                style = MaterialTheme.typography.titleMedium,
                                color = LockInColors.Ink
                            )
                            val choices = listOf(
                                Triple(0, "Belum pernah / No clue bicara akademik Inggris", "Sistem membuka Mode Terpandu Penuh: mulai baca lantang kerangka 3 baris pendek 15-20 detik dulu."),
                                Triple(1, "Tahu jawabannya, tapi grogi / ga pede & banyak 'hmm/eee'", "Sistem melatih refleks percaya diri: Silent Breath Reset + frasa jembatan anti-hmm."),
                                Triple(2, "Bisa pelan-pelan kalau ada kerangka", "Sistem mendorong kelancaran transisi & variasi intonasi F0 secara bertahap."),
                                Triple(3, "Sudah cukup lancar tanpa jeda panjang", "Sistem langsung mendorong ke simulasi IELTS Part 3 & wawancara teknis Band 7+.")
                            )
                            choices.forEach { (idx, title, desc) ->
                                val selected = speakingLevelIdx == idx
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) LockInColors.AccentBg else LockInColors.Bg)
                                        .border(
                                            1.dp,
                                            if (selected) LockInColors.Accent else LockInColors.Hairline,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { speakingLevelIdx = idx }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) LockInColors.AccentHi else LockInColors.Ink)
                                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                                }
                            }
                        }
                    }
                }

                else -> {
                    summary?.let { res ->
                        BentoTile {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill("PETA AWAL TERKALIBRASI", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                                Text(res.startingFocusTitle, style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                                Text(res.startingFocusNote, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                            }
                        }

                        BentoTile {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("HASIL PER SECTION", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                res.stemResults.forEach { (probe, eval) ->
                                    val pillLabel = when (eval.confidenceQuad) {
                                        "YAKIN_BENAR" -> "Yakin & Benar"
                                        "RAGU_TAPI_BENAR" -> "Tahu (Ga Pede)"
                                        "YAKIN_TAPI_SALAH" -> "Miskonsepsi"
                                        "BELUM_PERNAH" -> "Belum Pernah"
                                        "KOSONG" -> "Belum Dijawab"
                                        else -> if (eval.isCorrect) "Benar" else "Mulai Pondasi"
                                    }
                                    val pillFg = when (eval.confidenceQuad) {
                                        "YAKIN_BENAR" -> LockInColors.Good
                                        "RAGU_TAPI_BENAR" -> LockInColors.ShortBreak
                                        "YAKIN_TAPI_SALAH" -> LockInColors.Urgent
                                        else -> LockInColors.AccentHi
                                    }
                                    val pillBg = when (eval.confidenceQuad) {
                                        "YAKIN_BENAR" -> LockInColors.GoodBg
                                        "RAGU_TAPI_BENAR" -> LockInColors.ShortBreakBg
                                        "YAKIN_TAPI_SALAH" -> LockInColors.UrgentBg
                                        else -> LockInColors.AccentBg
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(probe.problem.topicLabel, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
                                        StatusPill(text = pillLabel, fg = pillFg, bg = pillBg)
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Speaking (${res.speakingLevelLabel})", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
                                    StatusPill("${res.speakingScore}/100", fg = LockInColors.AccentHi, bg = LockInColors.AccentBg)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Academic Writing (${res.writingEval.wordCount} kata)", style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        text = if (res.writingEval.wordCount > 0) "Band ~${res.writingEval.estimatedBand}" else "Belum diisi",
                                        fg = LockInColors.ShortBreak,
                                        bg = LockInColors.ShortBreakBg
                                    )
                                }
                            }
                        }

                        if (res.microFindings.isNotEmpty()) {
                            BentoTile {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("TEMUAN DETAIL & ADAPTASI AWAL", style = MaterialTheme.typography.labelSmall, color = LockInColors.Accent)
                                    res.microFindings.forEach { item ->
                                        Text("• $item", style = MaterialTheme.typography.bodySmall, color = LockInColors.Ink)
                                    }
                                }
                            }
                        }

                        if (res.targetGapAdvice.isNotEmpty()) {
                            BentoTile {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("ROADMAP TARGET NILAI", style = MaterialTheme.typography.labelSmall, color = LockInColors.ShortBreak)
                                    res.targetGapAdvice.forEach { line ->
                                        Text("-> $line", style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                                    }
                                }
                            }
                        }

                        val weakWriting = res.writingEval.subSkills.filter { it.status == "KURANG" }
                        if (weakWriting.isNotEmpty()) {
                            BentoTile {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("KEKURANGAN WRITING YANG TERDETEKSI", style = MaterialTheme.typography.labelSmall, color = LockInColors.ShortBreak)
                                    weakWriting.take(4).forEach { w ->
                                        Text("• ${w.title} (${w.metricLabel})", style = MaterialTheme.typography.labelMedium, color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                                        Text(w.howToFix, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Muted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("Keluar dari Tes Pemetaan?") },
            text = { Text("Jawaban pemetaan belum disimpan. Keluar sekarang akan membatalkan langkah yang sudah kamu isi.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        onDismiss()
                    }
                ) { Text("Keluar", color = LockInColors.Urgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) { Text("Lanjutkan Tes") }
            }
        )
    }
}
