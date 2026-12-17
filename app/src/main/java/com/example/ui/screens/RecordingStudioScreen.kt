package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.audio.RecorderStatus
import com.example.core.LocalStudioText
import com.example.ui.components.*
import com.example.ui.navigation.StudioRoute
import com.example.ui.theme.*
import com.example.viewmodel.MihrabStudioViewModel

@Composable
fun RecordingStudioScreen(
    vm: MihrabStudioViewModel,
    onNavigate: (StudioRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val context = LocalContext.current
    val metrics by vm.recorder.metrics.collectAsState()
    val settings by vm.settings.collectAsState()
    val devices by vm.inputDevices.collectAsState()
    val selectedDeviceId by vm.selectedDeviceId.collectAsState()
    val outputStatus by vm.outputMonitorStatus.collectAsState()
    val projects by vm.projects.collectAsState()
    val activeProjectId by vm.activeProjectId.collectAsState()
    val surahs by vm.surahs.collectAsState()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val activeProject = projects.firstOrNull { it.id == activeProjectId } ?: projects.firstOrNull()
    var selectedSurah by remember(activeProject) { mutableStateOf(activeProject?.surahNumber ?: 1) }
    var ayahFrom by remember(activeProject) { mutableStateOf(activeProject?.ayahFrom ?: 1) }
    var ayahTo by remember(activeProject) { mutableStateOf(activeProject?.ayahTo ?: 7) }
    var takeTitle by remember { mutableStateOf("") }
    var sessionNotes by remember { mutableStateOf("") }
    var markerLabel by remember { mutableStateOf("") }
    var inputGainDb by remember { mutableStateOf(0f) }

    val activeDevice = devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull()
    val currentSurahObj = surahs.firstOrNull { it.number == selectedSurah }
    val teleprompterText = remember(currentSurahObj, ayahFrom, ayahTo) {
        currentSurahObj?.ayahs
            ?.filter { it.numberInSurah in ayahFrom..ayahTo }
            ?.joinToString("  ") { "${it.uthmaniText} ﴿${it.numberInSurah}﴾" }
            ?: ""
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        if (!hasMicPermission) {
            item {
                LuxuryStudioCard(highlightGold = true) {
                    Text(
                        text = t.pick("إذن الميكروفون مطلوب للتسجيل", "Microphone Permission Required"),
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldBright
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = t.pick(
                            "يستخدم استوديو مِحْرَاب الميكروفون محلياً فقط لتسجيل التلاوة واختبار الغرفة.",
                            "Mihrab Studio uses the microphone locally to capture recitation and test room acoustics."
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.testTag("grant_mic_permission_btn")
                    ) {
                        Text(t.pick("منح إذن الميكروفون", "Grant Microphone Access"))
                    }
                }
            }
        }

        // Warnings (Device disconnect / Low storage)
        if (metrics.deviceDisconnectedWarning != null || metrics.lowStorageWarning) {
            item {
                LuxuryStudioCard {
                    metrics.deviceDisconnectedWarning?.let {
                        Text(it, color = CrimsonAlert, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (metrics.lowStorageWarning) {
                        Text(
                            t.pick("تنبيه: مساحة التخزين المتاحة أقل من 200 ميجابايت.", "Warning: Available storage below 200 MB."),
                            color = AmberMeter,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // Live Studio Waveform, Timer & VU Meters
        item {
            LuxuryStudioCard(highlightGold = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioStatusPill(
                        text = when (metrics.status) {
                            RecorderStatus.IDLE -> t.pick("جاهز للتسجيل", "STANDBY")
                            RecorderStatus.TESTING_MIC -> t.pick("اختبار الميكروفون", "MIC CHECK")
                            RecorderStatus.RECORDING -> t.pick("قيد التسجيل المباشر", "REC LIVE")
                            RecorderStatus.PAUSED -> t.pick("متوقف مؤقتاً", "PAUSED")
                        },
                        color = when (metrics.status) {
                            RecorderStatus.RECORDING -> CrimsonAlert
                            RecorderStatus.PAUSED -> AmberMeter
                            RecorderStatus.TESTING_MIC -> GoldBright
                            RecorderStatus.IDLE -> EmeraldBright
                        }
                    )
                    Text(
                        text = formatDurationMs(metrics.elapsedMs),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = GoldBright
                    )
                }

                Spacer(Modifier.height(10.dp))
                LiveWaveformCanvas(
                    amplitudes = metrics.waveformBars,
                    isActive = metrics.status == RecorderStatus.RECORDING || metrics.status == RecorderStatus.TESTING_MIC,
                    modifier = Modifier.height(110.dp)
                )

                Spacer(Modifier.height(10.dp))
                StereoVuMeterBar(
                    rmsDb = metrics.rmsDb,
                    peakDb = metrics.peakDb,
                    isClipping = metrics.isClipping,
                    label = "${metrics.activeSampleRate / 1000} kHz • ${metrics.activeBitDepth}-bit WAV • Clips: ${metrics.clipCount}"
                )

                Spacer(Modifier.height(10.dp))
                // Transport Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pre-recording Mic Check
                    OutlinedButton(
                        onClick = {
                            if (!hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                return@OutlinedButton
                            }
                            if (metrics.status == RecorderStatus.TESTING_MIC) vm.stopMicTest()
                            else vm.startMicTest()
                        },
                        enabled = metrics.status == RecorderStatus.IDLE || metrics.status == RecorderStatus.TESTING_MIC,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("mic_test_btn")
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (metrics.status == RecorderStatus.TESTING_MIC) t.pick("إيقاف الفحص", "Stop Test")
                            else t.pick("فحص المايك", "Mic Check")
                        )
                    }

                    // Primary Record / Pause / Resume Button
                    FilledIconButton(
                        onClick = {
                            if (!hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                return@FilledIconButton
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            when (metrics.status) {
                                RecorderStatus.IDLE, RecorderStatus.TESTING_MIC -> {
                                    vm.startRecordingSession(
                                        projectId = activeProject?.id ?: 1L,
                                        surahNumber = selectedSurah,
                                        ayahFrom = ayahFrom,
                                        ayahTo = ayahTo,
                                        title = takeTitle
                                    )
                                }
                                RecorderStatus.RECORDING -> vm.pauseRecording()
                                RecorderStatus.PAUSED -> vm.resumeRecording()
                            }
                        },
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("record_primary_btn"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (metrics.status == RecorderStatus.RECORDING) AmberMeter else CrimsonAlert,
                            contentColor = IvoryText
                        )
                    ) {
                        Icon(
                            imageVector = when (metrics.status) {
                                RecorderStatus.RECORDING -> Icons.Default.Pause
                                RecorderStatus.PAUSED -> Icons.Default.PlayArrow
                                else -> Icons.Default.FiberManualRecord
                            },
                            contentDescription = "Record/Pause",
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // Stop & Save
                    Button(
                        onClick = { vm.stopAndSaveRecording(sessionNotes) },
                        enabled = metrics.status == RecorderStatus.RECORDING || metrics.status == RecorderStatus.PAUSED,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("stop_save_record_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = IvoryText
                        )
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(t.pick("حفظ", "Save"))
                    }
                }
            }
        }

        // Uthmani Quran Teleprompter inside the Booth
        if (teleprompterText.isNotBlank()) {
            item {
                LuxuryStudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentSurahObj?.arabicName ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldBright
                        )
                        Text(
                            text = "${t.pick("الآيات", "Ayahs")} $ayahFrom–$ayahTo",
                            style = MaterialTheme.typography.labelMedium,
                            color = SageMuted
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = teleprompterText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = AmiriFontFamily,
                            lineHeight = 36.sp
                        ),
                        color = IvoryText
                    )
                }
            }
        }

        // Hardware Input Source, Format & Room Test
        item {
            LuxuryStudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t.pick("إعدادات الالتقاط والمراقبة", "Hardware Input & Calibration"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    TextButton(onClick = { vm.refreshHardwareDevices() }) {
                        Text(t.pick("تحديث الأجهزة", "Refresh"))
                    }
                }
                Spacer(Modifier.height(6.dp))
                devices.forEach { dev ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = dev.id == selectedDeviceId,
                            onClick = { vm.selectInputDevice(dev.id) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "${t.pick(dev.typeLabelAr, dev.typeLabelEn)} • ${dev.supportedSampleRates.joinToString("/")} Hz • ${dev.supportedBitDepths.joinToString("/")}-bit",
                                style = MaterialTheme.typography.labelSmall,
                                color = SageMuted
                            )
                        }
                    }
                }

                GoldHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = t.pick("كسب الإدخال (Input Gain): ${String.format("%+.1f dB", inputGainDb)}", "Input Gain: ${String.format("%+.1f dB", inputGainDb)}"),
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = inputGainDb,
                    onValueChange = {
                        inputGainDb = it
                        vm.recorder.setInputGainDb(it)
                    },
                    valueRange = -12f..12f
                )

                // Sample Rate, Bit Depth & Channel Chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val supportedRates = activeDevice?.supportedSampleRates ?: listOf(48000, 44100)
                    supportedRates.forEach { sr ->
                        FilterChip(
                            selected = settings.defaultSampleRate == sr,
                            onClick = { vm.setAudioDefaults(sr, settings.defaultBitDepth, settings.defaultChannels) },
                            label = { Text("${sr / 1000.0}kHz") }
                        )
                    }
                    val supportedDepths = activeDevice?.supportedBitDepths ?: listOf(16)
                    supportedDepths.forEach { bd ->
                        FilterChip(
                            selected = settings.defaultBitDepth == bd,
                            onClick = { vm.setAudioDefaults(settings.defaultSampleRate, bd, settings.defaultChannels) },
                            label = { Text("${bd}-bit") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.defaultChannels == 1,
                        onClick = { vm.setAudioDefaults(settings.defaultSampleRate, settings.defaultBitDepth, 1) },
                        label = { Text("Mono") }
                    )
                    if (activeDevice?.supportsStereo == true) {
                        FilterChip(
                            selected = settings.defaultChannels == 2,
                            onClick = { vm.setAudioDefaults(settings.defaultSampleRate, settings.defaultBitDepth, 2) },
                            label = { Text("Stereo") }
                        )
                    }
                }

                // Headphone Monitoring Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.pick("مراقبة الصوت بالسماعات", "Headphone Live Monitoring"), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (outputStatus.hasHeadphonesOrExternalOut) outputStatus.outputName
                            else t.pick("يرجى توصيل سماعة لتفادي الصدى الارتجاعي", "Connect headphones to enable monitoring safely"),
                            style = MaterialTheme.typography.labelSmall,
                            color = SageMuted
                        )
                    }
                    Switch(
                        checked = settings.headphoneMonitoring && outputStatus.hasHeadphonesOrExternalOut,
                        onCheckedChange = { vm.toggleMonitoring(it) },
                        enabled = outputStatus.hasHeadphonesOrExternalOut
                    )
                }

                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onNavigate(StudioRoute.RoomAnalyzer) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.SpatialAudioOff, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(t.pick("اختبار ضوضاء الغرفة قبل التسجيل (AI Room Analyzer)", "Run Pre-Recording AI Room Analyzer"))
                }
            }
        }

        // Session Naming, Notes & Timestamp Markers
        item {
            LuxuryStudioCard {
                Text(t.pick("بيانات الجلسة والعلامات الزمنية", "Session Metadata & Timestamp Markers"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = takeTitle,
                    onValueChange = { takeTitle = it },
                    label = { Text(t.pick("تسمية التسجيل", "Take Name")) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = sessionNotes,
                    onValueChange = { sessionNotes = it },
                    label = { Text(t.pick("ملاحظات أثناء التسجيل", "Session Notes")) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = markerLabel,
                        onValueChange = { markerLabel = it },
                        label = { Text(t.pick("علامة زمنية (مثلاً: آية 5)", "Marker Label")) },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val lbl = markerLabel.ifBlank { "علامة عند ${formatDurationMs(metrics.elapsedMs)}" }
                            vm.addRecordingTimestampMarker(lbl, metrics.elapsedMs)
                            markerLabel = ""
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(t.pick("إضافة علامة", "Mark"))
                    }
                }
            }
        }
    }
}
