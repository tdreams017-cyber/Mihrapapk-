package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.audio.WavAudioCodec
import com.example.core.LocalStudioText
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.AsyncOperationState
import com.example.viewmodel.MihrabStudioViewModel
import java.io.File

@Composable
fun DawEditorScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val snapshot by vm.dawSnapshot.collectAsState()
    val selectedRegionId by vm.selectedDawRegionId.collectAsState()
    val playback by vm.player.state.collectAsState()

    var zoomPxPerSec by remember { mutableStateOf(48f) }
    var playheadMs by remember { mutableStateOf(0L) }
    var newTrackName by remember { mutableStateOf("") }

    val totalTimelineMs = remember(snapshot) {
        (snapshot.regions.maxOfOrNull { it.startMs + it.durationMs } ?: 10_000L).coerceAtLeast(10_000L)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        // Transport + Undo/Redo + Zoom
        item {
            LuxuryStudioCard(highlightGold = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = t.pick("محرر المسارات المتعددة (DAW)", "Multitrack Timeline Studio"),
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldBright
                    )
                    Row {
                        IconButton(
                            onClick = { vm.dawUndo() },
                            enabled = vm.dawCanUndo(),
                            modifier = Modifier.testTag("daw_undo_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                        IconButton(
                            onClick = { vm.dawRedo() },
                            enabled = vm.dawCanRedo(),
                            modifier = Modifier.testTag("daw_redo_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("${t.pick("موضع المؤشر (Playhead)", "Playhead")}: ${formatDurationMs(playheadMs)} / ${formatDurationMs(totalTimelineMs)}")
                Slider(
                    value = playheadMs.toFloat(),
                    onValueChange = { playheadMs = it.toLong() },
                    valueRange = 0f..totalTimelineMs.toFloat()
                )
                Text("${t.pick("التكبير (Zoom)", "Zoom")}: ${zoomPxPerSec.toInt()} px/s")
                Slider(
                    value = zoomPxPerSec,
                    onValueChange = { zoomPxPerSec = it },
                    valueRange = 20f..140f
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val region = snapshot.regions.firstOrNull { it.id == selectedRegionId }
                                ?: snapshot.regions.firstOrNull()
                            if (region != null) {
                                vm.player.play(File(region.filePath))
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(t.pick("تشغيل", "Play"))
                    }
                    OutlinedButton(
                        onClick = { vm.player.stop() },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop")
                    }
                    Button(
                        onClick = { vm.dawRenderMixdown() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("daw_mixdown_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(t.pick("دمج نهائي", "Mixdown"))
                    }
                }
                if (playback.isPlaying) {
                    Text(
                        text = "${t.pick("جاري التشغيل", "Playing")}: ${formatDurationMs(playback.positionMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldBright
                    )
                }
            }
        }

        // Region Editing Toolbar
        item {
            LuxuryStudioCard {
                Text(t.pick("أدوات تحرير المقاطع غير الإتلافية", "Non-Destructive Region Editing"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    OutlinedButton(
                        onClick = { vm.dawSplitSelected(playheadMs) },
                        enabled = selectedRegionId != null,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("daw_split_btn")
                    ) { Text(t.pick("تقسيم (Split)", "Split")) }
                    OutlinedButton(
                        onClick = { vm.dawTrimSelected(200L, 200L) },
                        enabled = selectedRegionId != null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(t.pick("قص الأطراف (Trim)", "Trim")) }
                    OutlinedButton(
                        onClick = { vm.dawMoveSelected(-500L) },
                        enabled = selectedRegionId != null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("-0.5s") }
                    OutlinedButton(
                        onClick = { vm.dawMoveSelected(500L) },
                        enabled = selectedRegionId != null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("+0.5s") }
                    OutlinedButton(
                        onClick = { vm.dawDuplicateSelected() },
                        enabled = selectedRegionId != null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(t.pick("نسخ", "Copy")) }
                    OutlinedButton(
                        onClick = { vm.dawArrangeSequentially() },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(t.pick("ترتيب الآيات", "Arrange Sequential")) }
                    OutlinedButton(
                        onClick = { vm.dawDeleteSelected() },
                        enabled = selectedRegionId != null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(t.pick("حذف", "Delete"), color = CrimsonAlert) }
                }
            }
        }

        // Multitrack Lanes
        items(snapshot.tracks, key = { it.id }) { track ->
            val trackRegions = snapshot.regions.filter { it.trackId == track.id }
            LuxuryStudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(track.name, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = track.isMuted,
                            onClick = { vm.dawToggleTrackMute(track.id) },
                            label = { Text("M") }
                        )
                        FilterChip(
                            selected = track.isSolo,
                            onClick = { vm.dawToggleTrackSolo(track.id) },
                            label = { Text("S") }
                        )
                    }
                }
                Text("Gain: ${String.format("%+.1f dB", track.gainDb)}", style = MaterialTheme.typography.labelMedium, color = SageMuted)
                Slider(
                    value = track.gainDb,
                    onValueChange = { vm.dawSetTrackGain(track.id, it) },
                    valueRange = -24f..12f
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (trackRegions.isEmpty()) {
                        Text(
                            text = t.pick("مسار فارغ", "Empty track lane"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SageMuted
                        )
                    } else {
                        trackRegions.forEach { reg ->
                            val isSel = reg.id == selectedRegionId
                            val widthDp = ((reg.durationMs / 1000f) * zoomPxPerSec).coerceIn(120f, 520f).dp
                            Surface(
                                modifier = Modifier
                                    .width(widthDp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { vm.selectDawRegion(reg.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) EmeraldDeep else StudioSurfaceElevated,
                                border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) GoldBright else StudioBorder)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = reg.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSel) GoldBright else IvoryText,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${formatDurationMs(reg.startMs)} • ${formatDurationMs(reg.durationMs)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SageMuted
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    LiveWaveformCanvas(
                                        amplitudes = reg.cachedWaveform.ifEmpty { buildSyntheticPreviewWave(reg.id.toInt(), 28) },
                                        isActive = false,
                                        modifier = Modifier.height(42.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Add Track & Markers
        item {
            LuxuryStudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newTrackName,
                        onValueChange = { newTrackName = it },
                        label = { Text(t.pick("اسم مسار جديد", "New Track Name")) },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val name = newTrackName.ifBlank { "مسار إضافي ${snapshot.tracks.size + 1}" }
                            vm.dawAddTrack(name)
                            newTrackName = ""
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(t.pick("إضافة مسار", "Add Track"))
                    }
                }
                if (snapshot.markers.isNotEmpty()) {
                    GoldHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(t.pick("العلامات الزمنية", "Timeline Markers"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    snapshot.markers.forEach { mk ->
                        Text(
                            text = "• [${formatDurationMs(mk.timestampMs)}] ${mk.label}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpectrumAnalyzerScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val takes by vm.allTakes.collectAsState()
    val activeTakeId by vm.activeTakeId.collectAsState()
    val spectrumState by vm.spectrumState.collectAsState()
    val recMetrics by vm.recorder.metrics.collectAsState()

    val selectedTake = takes.firstOrNull { it.id == activeTakeId } ?: takes.firstOrNull()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            LuxuryStudioCard(highlightGold = true) {
                Text(t.pick("الطيف الترددي المباشر (Real-Time FFT)", "Real-Time Input Spectrum"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(8.dp))
                FrequencySpectrumCanvas(
                    magnitudesDb = recMetrics.spectrumDb,
                    modifier = Modifier.height(140.dp)
                )
            }
        }

        item {
            TakeSelectorCard(
                takes = takes,
                selectedTake = selectedTake,
                onSelect = {
                    vm.selectTake(it.id)
                    vm.analyzeTakeSpectrum(it)
                }
            )
        }

        if (selectedTake != null) {
            item {
                Button(
                    onClick = { vm.analyzeTakeSpectrum(selectedTake) },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("run_spectrum_btn")
                ) {
                    Text(t.pick("تحليل الطيف والمخطط الحراري (Spectrogram)", "Analyze Frequency Spectrum & Spectrogram"))
                }
            }
        }

        when (val st = spectrumState) {
            is AsyncOperationState.Running -> item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            is AsyncOperationState.Error -> item { Text(st.message, color = CrimsonAlert) }
            is AsyncOperationState.Success -> {
                val res = st.data
                item {
                    LuxuryStudioCard(highlightGold = true) {
                        Text(t.pick("منحنى الترددات (Frequency Spectrum)", "Frequency Spectrum"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        Spacer(Modifier.height(8.dp))
                        FrequencySpectrumCanvas(res.spectrumBandsDb, modifier = Modifier.height(160.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(t.pick("المخطط الطيفي الزمني (Spectrogram)", "Time-Frequency Spectrogram"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        Spacer(Modifier.height(8.dp))
                        SpectrogramCanvas(res.spectrogramColumns, modifier = Modifier.height(150.dp))
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioMetricBadge("Peak Freq", "${res.peakFrequencyHz.toInt()} Hz", modifier = Modifier.weight(1f))
                            StudioMetricBadge("2nd Harmonic", "${res.dominantHarmonicHz.toInt()} Hz", modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (res.clippingZoneSeconds.isEmpty())
                                t.pick("لا توجد مناطق تشويه (Clipping Zones).", "Zero clipping zones detected.")
                            else
                                t.pick("مناطق تشويه عند الثواني: ${res.clippingZoneSeconds.joinToString { String.format("%.1fs", it) }}",
                                    "Clipping detected at: ${res.clippingZoneSeconds.joinToString { String.format("%.1fs", it) }}"),
                            color = if (res.clippingZoneSeconds.isEmpty()) EmeraldBright else CrimsonAlert
                        )
                    }
                }
                if (selectedTake != null) {
                    val peaks = WavAudioCodec.extractWaveformPeaks(File(selectedTake.filePath), 64)
                    item {
                        LuxuryStudioCard {
                            Text(t.pick("مقارنة الموجة الصوتية الكاملة", "Waveform Overview"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                            Spacer(Modifier.height(8.dp))
                            LiveWaveformCanvas(peaks, isActive = false, modifier = Modifier.height(95.dp))
                        }
                    }
                }
            }
            AsyncOperationState.Idle -> {}
        }
    }
}

@Composable
fun RoomAnalyzerScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val state by vm.roomReportState.collectAsState()
    val history by vm.roomChecks.collectAsState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            LuxuryStudioCard(highlightGold = true) {
                Text("AI ROOM ANALYZER", style = MaterialTheme.typography.titleLarge, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = t.pick(
                        "يسجل عينة صامتة قصيرة (3 ثوانٍ) من الغرفة لقياس الضوضاء المحيطة، والطنين الكهربائي، والاهتزازات، والصدى التقريبي قبل بدء التلاوة.",
                        "Captures a 3-second room sample to inspect ambient noise floor, AC/fan hum, stand rumble, and approximate decay before recording."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SageMuted
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { vm.captureAndAnalyzeRoom() },
                    enabled = state !is AsyncOperationState.Running,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("run_room_analyzer_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAntique, contentColor = ObsidianBlack)
                ) {
                    Icon(Icons.Default.SpatialAudioOff, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(t.pick("بدء اختبار الغرفة (3 ثوانٍ)", "Run 3s Room Test"))
                }
            }
        }

        when (val st = state) {
            is AsyncOperationState.Running -> {
                item {
                    LuxuryStudioCard {
                        Text(st.label, color = GoldBright)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            is AsyncOperationState.Error -> item { Text(st.message, color = CrimsonAlert) }
            is AsyncOperationState.Success -> {
                val r = st.data
                item {
                    LuxuryStudioCard(highlightGold = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(t.pick(r.ratingLabelAr, r.ratingLabelEn), style = MaterialTheme.typography.titleLarge, color = GoldBright)
                            StudioStatusPill("${r.qualityScore}/100", if (r.qualityScore >= 70) EmeraldBright else AmberMeter)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StudioMetricBadge("Noise Floor", String.format("%.1f dBFS", r.noiseFloorDb), modifier = Modifier.weight(1f))
                            StudioMetricBadge(
                                "Hum / Decay",
                                "${r.peakHumHz?.toInt()?.let { "${it}Hz" } ?: "Clean"} / ${r.approximateDecaySec?.let { String.format("%.2fs", it) } ?: "N/A"}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val issues = t.pick(r.issuesAr.joinToString("\n• "), r.issuesEn.joinToString("\n• "))
                        if (issues.isNotBlank()) {
                            Text(t.pick("المؤشرات المرصودة:", "Detected Indicators:"), style = MaterialTheme.typography.labelLarge, color = AmberMeter)
                            Text("• $issues", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(t.pick("التوصيات العملية:", "Practical Recommendations:"), style = MaterialTheme.typography.labelLarge, color = EmeraldBright)
                        Text("• ${t.pick(r.recommendationsAr.joinToString("\n• "), r.recommendationsEn.joinToString("\n• "))}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = t.pick(r.measurementHonestyNoteAr, r.measurementHonestyNoteEn),
                            style = MaterialTheme.typography.labelSmall,
                            color = SageMuted
                        )
                    }
                }
            }
            AsyncOperationState.Idle -> {}
        }

        if (history.isNotEmpty()) {
            item { Text(t.pick("سجل اختبارات الغرفة السابقة", "Previous Room Tests"), style = MaterialTheme.typography.titleMedium) }
            items(history, key = { it.id }) { h ->
                LuxuryStudioCard {
                    Text("${h.ratingLabel} (${h.qualityScore}/100) • ${String.format("%.1f dBFS", h.noiseFloorDb)}", color = GoldBright)
                    Text(h.recommendationsSummary, style = MaterialTheme.typography.bodyMedium, color = SageMuted)
                }
            }
        }
    }
}
