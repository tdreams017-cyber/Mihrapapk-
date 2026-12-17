package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.LocalStudioText
import com.example.data.local.AudioTakeEntity
import com.example.data.local.TakeType
import com.example.dsp.AudioAnalysisMetrics
import com.example.dsp.DspConfig
import com.example.dsp.MasteringPresets
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.AsyncOperationState
import com.example.viewmodel.MihrabStudioViewModel
import java.io.File

@Composable
fun DspLabScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val takes by vm.allTakes.collectAsState()
    val activeTakeId by vm.activeTakeId.collectAsState()
    val config by vm.dspConfig.collectAsState()
    val dspState by vm.dspState.collectAsState()
    val playback by vm.player.state.collectAsState()

    val selectedTake = takes.firstOrNull { it.id == activeTakeId } ?: takes.firstOrNull()
    val originalTake = takes.firstOrNull {
        it.projectId == selectedTake?.projectId && it.takeType == TakeType.ORIGINAL.name
    } ?: selectedTake

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            TakeSelectorCard(
                takes = takes,
                selectedTake = selectedTake,
                onSelect = { vm.selectTake(it.id) }
            )
        }

        if (selectedTake == null) {
            item {
                StudioEmptyState(
                    icon = Icons.Default.Tune,
                    title = t.pick("لا توجد تسجيلات للمعالجة", "No Takes to Process"),
                    subtitle = t.pick("سجّل مقطعاً أولاً في غرفة التسجيل لفتحه في مختبر DSP.", "Record a take first to process it non-destructively.")
                )
            }
            return@LazyColumn
        }

        // A/B Audition Bar
        item {
            LuxuryStudioCard(highlightGold = true) {
                Text(t.pick("معاينة غير إتلافية (قبل / بعد)", "Non-Destructive A/B Preview"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            originalTake?.let { vm.player.switchAbSource(File(it.filePath), "A: الأصل") }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(t.pick("أصل (A)", "Original (A)"))
                    }
                    Button(
                        onClick = { vm.player.switchAbSource(File(selectedTake.filePath), "B: المعالج") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(t.pick("الحالي (B)", "Current (B)"))
                    }
                    IconButton(onClick = { vm.player.stop() }) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = CrimsonAlert)
                    }
                }
                if (playback.isPlaying) {
                    Text(
                        text = "${playback.abModeLabel} • ${formatDurationMs(playback.positionMs)} / ${formatDurationMs(playback.durationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldBright
                    )
                }
            }
        }

        // A. Noise Reduction & Cleanup
        item {
            LuxuryStudioCard {
                Text(t.pick("1. إزالة الضوضاء والتنقية", "1. Noise Reduction & Cleanup"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                Text("${t.pick("شدة تنقية المكيف والمروحة", "NR Strength")}: ${(config.noiseReductionStrength * 100).toInt()}%")
                Slider(
                    value = config.noiseReductionStrength,
                    onValueChange = { vm.updateDspConfig(config.copy(noiseReductionStrength = it)) },
                    valueRange = 0f..1f
                )
                Text("${t.pick("De-Esser تقليل الحدة الصوتية", "De-Esser")}: ${(config.deEsserStrength * 100).toInt()}%")
                Slider(
                    value = config.deEsserStrength,
                    onValueChange = { vm.updateDspConfig(config.copy(deEsserStrength = it)) },
                    valueRange = 0f..1f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = config.deClickEnabled,
                        onClick = { vm.updateDspConfig(config.copy(deClickEnabled = !config.deClickEnabled)) },
                        label = { Text(t.pick("إزالة الطقطقة", "De-Click")) }
                    )
                    FilterChip(
                        selected = config.popFilterEnabled,
                        onClick = { vm.updateDspConfig(config.copy(popFilterEnabled = !config.popFilterEnabled)) },
                        label = { Text(t.pick("عزل الانفجاريات 80Hz", "Pop HPF")) }
                    )
                    FilterChip(
                        selected = config.convertToMono,
                        onClick = { vm.updateDspConfig(config.copy(convertToMono = !config.convertToMono)) },
                        label = { Text("Mono") }
                    )
                }
            }
        }

        // B. 6-Band Parametric EQ
        item {
            LuxuryStudioCard {
                Text(t.pick("2. المعادل الترددي (6-Band Parametric EQ)", "2. 6-Band Parametric EQ"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                config.eqBands.forEachIndexed { idx, band ->
                    Text(
                        text = "${band.freqHz.toInt()} Hz : ${String.format("%+.1f dB", band.gainDb)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = band.gainDb,
                        onValueChange = { newGain ->
                            val updated = config.eqBands.toMutableList()
                            updated[idx] = band.copy(gainDb = newGain)
                            vm.updateDspConfig(config.copy(eqBands = updated))
                        },
                        valueRange = -12f..12f
                    )
                }
            }
        }

        // C & D. Compressor + Limiter + Optional Reverb
        item {
            LuxuryStudioCard {
                Text(t.pick("3. الضاغط والمحدد والصدى الاختياري", "3. Compressor, Limiter & Optional Reverb"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Compressor")
                    Switch(
                        checked = config.compEnabled,
                        onCheckedChange = { vm.updateDspConfig(config.copy(compEnabled = it)) }
                    )
                }
                if (config.compEnabled) {
                    Text("Threshold: ${String.format("%.1f dB", config.compThresholdDb)} | Ratio: ${String.format("%.1f:1", config.compRatio)}")
                    Slider(
                        value = config.compThresholdDb,
                        onValueChange = { vm.updateDspConfig(config.copy(compThresholdDb = it)) },
                        valueRange = -40f..-6f
                    )
                    Slider(
                        value = config.compRatio,
                        onValueChange = { vm.updateDspConfig(config.copy(compRatio = it)) },
                        valueRange = 1f..8f
                    )
                    Text("Attack: ${config.compAttackMs.toInt()} ms | Release: ${config.compReleaseMs.toInt()} ms | Makeup: ${String.format("+%.1f dB", config.compMakeupDb)}")
                    Slider(
                        value = config.compMakeupDb,
                        onValueChange = { vm.updateDspConfig(config.copy(compMakeupDb = it)) },
                        valueRange = 0f..12f
                    )
                }
                GoldHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("Limiter Output Ceiling: ${String.format("%.1f dBTP", config.limiterCeilingDb)}")
                Slider(
                    value = config.limiterCeilingDb,
                    onValueChange = { vm.updateDspConfig(config.copy(limiterCeilingDb = it)) },
                    valueRange = -3.0f..-0.1f
                )
                Text(
                    text = t.pick(
                        "الصدى الاختياري (معطّل افتراضياً حفاظاً على نقاء التلاوة): ${(config.reverbWet * 100).toInt()}%",
                        "Optional Reverb (0% default): ${(config.reverbWet * 100).toInt()}%"
                    ),
                    color = SageMuted
                )
                Slider(
                    value = config.reverbWet,
                    onValueChange = { vm.updateDspConfig(config.copy(reverbWet = it)) },
                    valueRange = 0f..0.4f
                )
                Text("Target Loudness: ${config.targetLufs ?: -16f} LUFS | Fade In ${config.fadeInMs}ms / Fade Out ${config.fadeOutMs}ms")
                Slider(
                    value = config.targetLufs ?: -16f,
                    onValueChange = { vm.updateDspConfig(config.copy(targetLufs = it)) },
                    valueRange = -23f..-12f
                )
            }
        }

        // Apply Button + Result Status
        item {
            Button(
                onClick = { vm.applyDspNonDestructive(selectedTake, asMaster = false) },
                enabled = dspState !is AsyncOperationState.Running,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("apply_dsp_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = GoldAntique, contentColor = ObsidianBlack)
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(t.pick("تطبيق المعالجة وحفظ نسخة جديدة", "Apply Non-Destructive DSP"))
            }

            when (val st = dspState) {
                is AsyncOperationState.Running -> {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                }
                is AsyncOperationState.Success -> {
                    Spacer(Modifier.height(8.dp))
                    AudioMetricsSummaryCard(st.data)
                }
                is AsyncOperationState.Error -> {
                    Spacer(Modifier.height(8.dp))
                    Text(st.message, color = CrimsonAlert)
                }
                AsyncOperationState.Idle -> {}
            }
        }
    }
}

@Composable
fun MasteringLabScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val takes by vm.allTakes.collectAsState()
    val activeTakeId by vm.activeTakeId.collectAsState()
    val analysisState by vm.masterAnalysisState.collectAsState()
    val dspState by vm.dspState.collectAsState()
    val playback by vm.player.state.collectAsState()

    val selectedTake = takes.firstOrNull { it.id == activeTakeId } ?: takes.firstOrNull()
    val originalTake = takes.firstOrNull {
        it.projectId == selectedTake?.projectId && it.takeType == TakeType.ORIGINAL.name
    } ?: selectedTake

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            TakeSelectorCard(
                takes = takes,
                selectedTake = selectedTake,
                onSelect = {
                    vm.selectTake(it.id)
                    vm.analyzeTakeForMastering(it)
                }
            )
        }

        if (selectedTake != null) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { vm.analyzeTakeForMastering(selectedTake) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("run_master_analysis_btn")
                    ) {
                        Text(t.pick("فحص الماسترينغ", "Analyze Audio"))
                    }
                    OutlinedButton(
                        onClick = {
                            if (playback.abModeLabel.startsWith("A")) {
                                vm.player.switchAbSource(File(selectedTake.filePath), "B: Master")
                            } else {
                                originalTake?.let { vm.player.switchAbSource(File(it.filePath), "A: Original") }
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ab_compare_btn")
                    ) {
                        Text(t.pick("مقارنة A/B", "A/B Compare"))
                    }
                }
            }

            when (val st = analysisState) {
                is AsyncOperationState.Running -> item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                is AsyncOperationState.Success -> item { AudioMetricsSummaryCard(st.data) }
                is AsyncOperationState.Error -> item { Text(st.message, color = CrimsonAlert) }
                AsyncOperationState.Idle -> {}
            }

            item {
                Text(t.pick("قوالب الماسترينغ القرآنية المعتمدة", "Conservative Quran Mastering Templates"), style = MaterialTheme.typography.titleLarge)
            }
            MasteringPresets.templates.forEach { template ->
                item {
                    LuxuryStudioCard(highlightGold = template.id == "archive_master") {
                        Text(t.pick(template.nameAr, template.nameEn), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        Spacer(Modifier.height(4.dp))
                        Text(t.pick(template.descriptionAr, template.descriptionEn), style = MaterialTheme.typography.bodyMedium, color = SageMuted)
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                vm.updateDspConfig(template.config)
                                vm.applyDspNonDestructive(selectedTake, asMaster = true)
                            },
                            enabled = dspState !is AsyncOperationState.Running,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(t.pick("إنتاج نسخة ماستر بهذا القالب", "Render Master With Template"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TakeSelectorCard(
    takes: List<AudioTakeEntity>,
    selectedTake: AudioTakeEntity?,
    onSelect: (AudioTakeEntity) -> Unit
) {
    val t = LocalStudioText.current
    var expanded by remember { mutableStateOf(false) }

    LuxuryStudioCard {
        Text(t.pick("المقطع الصوتي النشط", "Active Audio Take"), style = MaterialTheme.typography.labelLarge, color = GoldAntique)
        Spacer(Modifier.height(6.dp))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(selectedTake?.title ?: t.pick("اختر تسجيلاً...", "Select Take..."))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                takes.forEach { tk ->
                    DropdownMenuItem(
                        text = { Text("${tk.title} (${formatDurationMs(tk.durationMs)})") },
                        onClick = {
                            onSelect(tk)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AudioMetricsSummaryCard(m: AudioAnalysisMetrics) {
    val t = LocalStudioText.current
    LuxuryStudioCard(highlightGold = true) {
        Text(t.pick("تقرير القياسات الهندسية (LUFS / True Peak / DR)", "Mastering Engineering Telemetry"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StudioMetricBadge("Integrated", String.format("%.1f LUFS", m.integratedLufs), modifier = Modifier.weight(1f))
                StudioMetricBadge("True Peak", String.format("%.2f dBTP", m.truePeakDb), accentColor = if (m.truePeakDb > -0.3f) CrimsonAlert else EmeraldBright, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StudioMetricBadge("RMS", String.format("%.1f dBFS", m.rmsDb), modifier = Modifier.weight(1f))
                StudioMetricBadge("Dynamic Range", String.format("%.1f dB", m.dynamicRangeDb), modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StudioMetricBadge("Noise Floor", String.format("%.1f dBFS", m.noiseFloorDb), modifier = Modifier.weight(1f))
                StudioMetricBadge("Clips / Silences", "${m.clippingSamples} / ${m.silenceRegionsCount}", accentColor = if (m.clippingSamples > 0) CrimsonAlert else GoldBright, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = String.format("Low: %.1fdB | Mid: %.1fdB | High: %.1fdB | Stereo Corr: %.2f", m.lowBandDb, m.midBandDb, m.highBandDb, m.stereoCorrelation),
            style = MaterialTheme.typography.labelMedium,
            color = SageMuted
        )
    }
}
