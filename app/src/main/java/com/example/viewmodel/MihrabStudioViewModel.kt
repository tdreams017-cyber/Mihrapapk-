package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MihrabAiService
import com.example.ai.QuranAiReviewResult
import com.example.ai.StudioAssistantAction
import com.example.audio.*
import com.example.core.AppLanguage
import com.example.data.local.*
import com.example.data.quran.QuranRepository
import com.example.data.quran.QuranSurah
import com.example.data.repository.MushafIntegrityReport
import com.example.data.repository.StudioRepository
import com.example.daw.*
import com.example.dsp.*
import com.example.export.AudioExportEngine
import com.example.export.ExportFormat
import com.example.export.ExportSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface AsyncOperationState<out T> {
    data object Idle : AsyncOperationState<Nothing>
    data class Running(val progress: Float = 0f, val label: String = "") : AsyncOperationState<Nothing>
    data class Success<T>(val data: T) : AsyncOperationState<T>
    data class Error(val message: String) : AsyncOperationState<Nothing>
}

class MihrabStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication<Application>()
    private val db = MihrabDatabase.getInstance(context)
    private val repository = StudioRepository(context, db.mihrabDao())
    private val prefs = StudioPreferencesDataStore(context)
    private val quranRepo = QuranRepository(context)
    private val aiService = MihrabAiService()
    private val dawEngine = MultitrackDawEngine()

    val recorder = AudioRecorderEngine(context)
    val player = AudioPlayerEngine()

    val settings: StateFlow<StudioSettingsState> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, StudioSettingsState())

    val reciters = repository.reciters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val engineers = repository.engineers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val projects = repository.projects.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allTakes = repository.allTakes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val dspPresets = repository.dspPresets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val revisionLogs = repository.allLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val aiReports = repository.aiReports.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val mushafs = repository.mushafs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val roomChecks = repository.roomChecks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val exports = repository.exports.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val bookmarks = repository.bookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _surahs = MutableStateFlow<List<QuranSurah>>(emptyList())
    val surahs: StateFlow<List<QuranSurah>> = _surahs.asStateFlow()

    private val _inputDevices = MutableStateFlow<List<AudioInputDeviceOption>>(emptyList())
    val inputDevices: StateFlow<List<AudioInputDeviceOption>> = _inputDevices.asStateFlow()

    private val _selectedDeviceId = MutableStateFlow(-1)
    val selectedDeviceId: StateFlow<Int> = _selectedDeviceId.asStateFlow()

    private val _outputMonitorStatus = MutableStateFlow(AudioOutputStatus(false, "Speaker"))
    val outputMonitorStatus: StateFlow<AudioOutputStatus> = _outputMonitorStatus.asStateFlow()

    private val _activeProjectId = MutableStateFlow(1L)
    val activeProjectId: StateFlow<Long> = _activeProjectId.asStateFlow()

    private val _activeTakeId = MutableStateFlow<Long?>(null)
    val activeTakeId: StateFlow<Long?> = _activeTakeId.asStateFlow()

    private val _activeMushafId = MutableStateFlow<Long?>(null)
    val activeMushafId: StateFlow<Long?> = _activeMushafId.asStateFlow()

    val activeMushafItems: StateFlow<List<MushafSurahItemEntity>> = _activeMushafId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMushafItems(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _dspConfig = MutableStateFlow(DspConfig())
    val dspConfig: StateFlow<DspConfig> = _dspConfig.asStateFlow()

    private val _dspState = MutableStateFlow<AsyncOperationState<AudioAnalysisMetrics>>(AsyncOperationState.Idle)
    val dspState: StateFlow<AsyncOperationState<AudioAnalysisMetrics>> = _dspState.asStateFlow()

    private val _masterAnalysisState = MutableStateFlow<AsyncOperationState<AudioAnalysisMetrics>>(AsyncOperationState.Idle)
    val masterAnalysisState: StateFlow<AsyncOperationState<AudioAnalysisMetrics>> = _masterAnalysisState.asStateFlow()

    private val _spectrumState = MutableStateFlow<AsyncOperationState<SpectrumAnalysisResult>>(AsyncOperationState.Idle)
    val spectrumState: StateFlow<AsyncOperationState<SpectrumAnalysisResult>> = _spectrumState.asStateFlow()

    private val _roomReportState = MutableStateFlow<AsyncOperationState<RoomEnvironmentReport>>(AsyncOperationState.Idle)
    val roomReportState: StateFlow<AsyncOperationState<RoomEnvironmentReport>> = _roomReportState.asStateFlow()

    private val _aiReviewState = MutableStateFlow<AsyncOperationState<QuranAiReviewResult>>(AsyncOperationState.Idle)
    val aiReviewState: StateFlow<AsyncOperationState<QuranAiReviewResult>> = _aiReviewState.asStateFlow()

    private val _assistantReply = MutableStateFlow<StudioAssistantAction?>(null)
    val assistantReply: StateFlow<StudioAssistantAction?> = _assistantReply.asStateFlow()

    private val _exportState = MutableStateFlow<AsyncOperationState<ExportHistoryEntity>>(AsyncOperationState.Idle)
    val exportState: StateFlow<AsyncOperationState<ExportHistoryEntity>> = _exportState.asStateFlow()

    private val _dawSnapshot = MutableStateFlow(DawTimelineSnapshot(emptyList(), emptyList(), emptyList()))
    val dawSnapshot: StateFlow<DawTimelineSnapshot> = _dawSnapshot.asStateFlow()

    private val _selectedDawRegionId = MutableStateFlow<Long?>(null)
    val selectedDawRegionId: StateFlow<Long?> = _selectedDawRegionId.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var activeRecordingProjectId: Long = 1L
    private var activeRecordingSurah: Int = 1
    private var activeRecordingAyahFrom: Int = 1
    private var activeRecordingAyahTo: Int = 7
    private var activeRecordingTitle: String = ""

    init {
        refreshHardwareDevices()
        viewModelScope.launch {
            _surahs.value = quranRepo.loadAllSurahs()
        }
        viewModelScope.launch {
            _activeProjectId.collectLatest { pid ->
                loadDawForProject(pid)
            }
        }
        viewModelScope.launch {
            allTakes.collectLatest { takes ->
                if (_activeTakeId.value == null && takes.isNotEmpty()) {
                    _activeTakeId.value = takes.first().id
                }
            }
        }
        viewModelScope.launch {
            mushafs.collectLatest { list ->
                if (_activeMushafId.value == null && list.isNotEmpty()) {
                    _activeMushafId.value = list.first().id
                }
            }
        }
    }

    fun clearToast() { _toastMessage.value = null }
    fun showMessage(msg: String) { _toastMessage.value = msg }

    fun refreshHardwareDevices() {
        val devs = AudioDeviceInspector.inspectInputDevices(context)
        _inputDevices.value = devs
        if (devs.none { it.id == _selectedDeviceId.value }) {
            _selectedDeviceId.value = devs.firstOrNull()?.id ?: -1
        }
        _outputMonitorStatus.value = AudioDeviceInspector.inspectOutputMonitoringStatus(context)
    }

    fun selectInputDevice(id: Int) { _selectedDeviceId.value = id }
    fun selectProject(projectId: Long) { _activeProjectId.value = projectId }
    fun selectTake(takeId: Long) { _activeTakeId.value = takeId }
    fun selectMushaf(mushafId: Long) { _activeMushafId.value = mushafId }

    // Settings
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { prefs.setLanguage(lang) }
    fun setDarkTheme(dark: Boolean) = viewModelScope.launch { prefs.setDarkTheme(dark) }
    fun setTeamMode(enabled: Boolean) = viewModelScope.launch { prefs.setTeamMode(enabled) }
    fun setActiveRole(role: StudioRole) = viewModelScope.launch { prefs.setActiveRole(role) }
    fun setActiveReciter(id: Long) = viewModelScope.launch { prefs.setActiveReciter(id) }
    fun setAudioDefaults(sr: Int, bd: Int, ch: Int) = viewModelScope.launch { prefs.setAudioDefaults(sr, bd, ch) }
    fun setCloudAiConsent(granted: Boolean) = viewModelScope.launch { prefs.setCloudAiConsent(granted) }
    fun toggleMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setHeadphoneMonitoring(enabled)
            recorder.setMonitoringEnabled(enabled)
        }
    }

    // Reciters & Engineers
    fun addReciter(name: String, bio: String, riwayah: String, avatarUri: String?) {
        viewModelScope.launch {
            val id = repository.addReciter(ReciterEntity(name = name, bio = bio, riwayah = riwayah, avatarUri = avatarUri))
            prefs.setActiveReciter(id)
            showMessage("تمت إضافة القارئ: $name")
        }
    }

    fun addEngineer(name: String, specialty: String, role: StudioRole) {
        viewModelScope.launch {
            repository.addEngineer(EngineerEntity(name = name, specialty = specialty, role = role.name))
            showMessage("تمت إضافة عضو الفريق: $name")
        }
    }

    // Projects
    fun createNewProject(
        title: String,
        surahNumber: Int,
        ayahFrom: Int,
        ayahTo: Int,
        notes: String = "",
        tags: String = ""
    ) {
        viewModelScope.launch {
            val s = settings.value
            val id = repository.createProject(
                StudioProjectEntity(
                    title = title,
                    reciterId = s.activeReciterId,
                    engineerId = s.activeEngineerId,
                    surahNumber = surahNumber,
                    ayahFrom = ayahFrom,
                    ayahTo = ayahTo,
                    tags = tags,
                    notes = notes
                ),
                actorName = activeActorName(),
                role = s.activeRole
            )
            _activeProjectId.value = id
            showMessage("تم إنشاء المشروع: $title")
        }
    }

    fun toggleProjectFavorite(project: StudioProjectEntity) {
        viewModelScope.launch {
            repository.updateProject(
                project.copy(isFavorite = !project.isFavorite),
                activeActorName(),
                settings.value.activeRole,
                "تحديث المفضلة"
            )
        }
    }

    fun toggleProjectArchive(project: StudioProjectEntity) {
        viewModelScope.launch {
            repository.updateProject(
                project.copy(isArchived = !project.isArchived),
                activeActorName(),
                settings.value.activeRole,
                if (!project.isArchived) "أرشفة المشروع" else "استعادة من الأرشيف"
            )
        }
    }

    fun updateProjectStatus(project: StudioProjectEntity, status: ProjectStatus) {
        val role = settings.value.activeRole
        if (status == ProjectStatus.APPROVED && !role.canApproveFinal) {
            showMessage("صلاحية الاعتماد النهائي محصورة لمدير الاستوديو أو المراجع القرآني.")
            return
        }
        viewModelScope.launch {
            repository.updateProject(
                project.copy(status = status.name),
                activeActorName(),
                role,
                "تغيير حالة المشروع إلى ${status.labelAr}"
            )
        }
    }

    // Recording & Crash Recovery
    fun startMicTest() {
        val dev = _inputDevices.value.firstOrNull { it.id == _selectedDeviceId.value }
        val s = settings.value
        recorder.startMicCheck(s.defaultSampleRate, s.defaultBitDepth, s.defaultChannels, dev?.deviceInfo)
    }

    fun stopMicTest() = recorder.stopMicCheck()

    fun startRecordingSession(
        projectId: Long,
        surahNumber: Int,
        ayahFrom: Int,
        ayahTo: Int,
        title: String,
        enableBackgroundService: Boolean = true
    ) {
        val role = settings.value.activeRole
        if (settings.value.multiUserTeamMode && !role.canRecord) {
            showMessage("الدور الحالي (${role.labelAr}) لا يملك صلاحية التسجيل.")
            return
        }
        val dev = _inputDevices.value.firstOrNull { it.id == _selectedDeviceId.value }
        val s = settings.value
        val file = File(repository.getStudioAudioDir(), "rec_${projectId}_s${surahNumber}_${System.currentTimeMillis()}.wav")
        activeRecordingProjectId = projectId
        activeRecordingSurah = surahNumber
        activeRecordingAyahFrom = ayahFrom
        activeRecordingAyahTo = ayahTo
        activeRecordingTitle = title.ifBlank { "تسجيل سورة $surahNumber" }

        viewModelScope.launch {
            prefs.setPendingRecovery(file.absolutePath, projectId)
        }
        if (enableBackgroundService) {
            try { RecordingForegroundService.start(context) } catch (_: Exception) {}
        }
        recorder.setMonitoringEnabled(s.headphoneMonitoring)
        recorder.startRecording(file, s.defaultSampleRate, s.defaultBitDepth, s.defaultChannels, dev?.deviceInfo)
    }

    fun pauseRecording() = recorder.pauseRecording()
    fun resumeRecording() = recorder.resumeRecording()

    fun stopAndSaveRecording(notes: String = "") {
        try { RecordingForegroundService.stop(context) } catch (_: Exception) {}
        val result = recorder.stopAndFinalize()
        viewModelScope.launch {
            prefs.setPendingRecovery(null, 0L)
            if (result != null) {
                val lufs = withContext(Dispatchers.IO) {
                    AudioDspEngine.analyzeAudio(result.file)?.integratedLufs ?: -18f
                }
                val takeId = repository.saveTake(
                    AudioTakeEntity(
                        projectId = activeRecordingProjectId,
                        surahNumber = activeRecordingSurah,
                        ayahFrom = activeRecordingAyahFrom,
                        ayahTo = activeRecordingAyahTo,
                        takeType = TakeType.ORIGINAL.name,
                        title = activeRecordingTitle,
                        filePath = result.file.absolutePath,
                        sampleRate = result.sampleRate,
                        bitDepth = result.bitDepth,
                        channels = result.channels,
                        durationMs = result.durationMs,
                        peakDb = result.peakDb,
                        lufs = lufs,
                        clipCount = result.clipCount,
                        isOriginalLocked = true,
                        notes = notes
                    ),
                    actorName = activeActorName(),
                    role = settings.value.activeRole
                )
                _activeTakeId.value = takeId
                loadDawForProject(activeRecordingProjectId)
                showMessage("تم حفظ التسجيل الأصلي بأمان (${formatDurationText(result.durationMs)})")
            }
        }
    }

    fun recoverCrashedRecording() {
        val path = settings.value.pendingCrashRecoveryPath ?: return
        val projId = settings.value.pendingCrashRecoveryProjectId
        val file = File(path)
        viewModelScope.launch {
            if (file.exists() && file.length() > 44L) {
                val meta = WavAudioCodec.parseMetadata(file)
                if (meta != null && meta.durationMs > 0L) {
                    val takeId = repository.saveTake(
                        AudioTakeEntity(
                            projectId = projId.coerceAtLeast(1L),
                            surahNumber = 1,
                            ayahFrom = 1,
                            ayahTo = 7,
                            takeType = TakeType.ORIGINAL.name,
                            title = "تسجيل مسترجع تلقائياً",
                            filePath = file.absolutePath,
                            sampleRate = meta.sampleRate,
                            bitDepth = meta.bitDepth,
                            channels = meta.channels,
                            durationMs = meta.durationMs,
                            isOriginalLocked = true
                        ),
                        actorName = activeActorName(),
                        role = settings.value.activeRole
                    )
                    _activeTakeId.value = takeId
                    showMessage("تم استرجاع التسجيل بنجاح!")
                }
            }
            prefs.setPendingRecovery(null, 0L)
        }
    }

    fun dismissRecovery() = viewModelScope.launch { prefs.setPendingRecovery(null, 0L) }

    fun addRecordingTimestampMarker(label: String, ms: Long) {
        viewModelScope.launch {
            repository.addDawMarker(
                DawMarkerEntity(
                    projectId = activeRecordingProjectId,
                    label = label,
                    timestampMs = ms,
                    markerType = "AYAH"
                )
            )
            showMessage("تمت إضافة علامة زمنية: $label")
        }
    }

    fun deleteTake(take: AudioTakeEntity, explicitOriginalDeleteApproved: Boolean) {
        viewModelScope.launch {
            val ok = repository.deleteTakeWithExplicitConsent(
                take = take,
                explicitOriginalDeleteApproved = explicitOriginalDeleteApproved,
                actorName = activeActorName(),
                role = settings.value.activeRole
            )
            if (!ok) {
                showMessage("التسجيل الأصلي محمي ولا يمكن حذفه دون موافقة صريحة.")
            } else {
                showMessage("تم حذف النسخة.")
            }
        }
    }

    // Room Analyzer
    fun captureAndAnalyzeRoom() {
        viewModelScope.launch {
            _roomReportState.value = AsyncOperationState.Running(0.2f, "جاري تسجيل عينة صوتية للغرفة (3 ثوانٍ)...")
            val dev = _inputDevices.value.firstOrNull { it.id == _selectedDeviceId.value }
            val sampleFile = File(context.cacheDir, "room_probe_${System.currentTimeMillis()}.wav")
            recorder.startRecording(sampleFile, 48000, 16, 1, dev?.deviceInfo)
            kotlinx.coroutines.delay(3000L)
            recorder.stopAndFinalize()

            _roomReportState.value = AsyncOperationState.Running(0.7f, "جاري تحليل الضوضاء والطنين والاستجابة...")
            val report = withContext(Dispatchers.Default) {
                SpectrumAndRoomAnalyzer.analyzeRoomSample(sampleFile)
            }
            if (report == null) {
                _roomReportState.value = AsyncOperationState.Error("تعذر التقاط عينة صالحة من الميكروفون.")
                return@launch
            }
            repository.saveRoomCheck(
                RoomCheckReportEntity(
                    noiseFloorDb = report.noiseFloorDb,
                    peakHumHz = report.peakHumHz,
                    decayEstimateSec = report.approximateDecaySec,
                    qualityScore = report.qualityScore,
                    ratingLabel = report.ratingLabelAr,
                    recommendationsSummary = report.recommendationsAr.joinToString(" | ")
                )
            )
            _roomReportState.value = AsyncOperationState.Success(report)
        }
    }

    // DSP Processing
    fun updateDspConfig(newConfig: DspConfig) { _dspConfig.value = newConfig }

    fun applyDspNonDestructive(sourceTake: AudioTakeEntity, asMaster: Boolean = false) {
        val role = settings.value.activeRole
        if (settings.value.multiUserTeamMode && !role.canEditAudio) {
            showMessage("الدور الحالي لا يملك صلاحية معالجة الصوت.")
            return
        }
        viewModelScope.launch {
            _dspState.value = AsyncOperationState.Running(0.1f, "جاري المعالجة غير الإتلافية...")
            val srcFile = File(sourceTake.filePath)
            if (!srcFile.exists()) {
                _dspState.value = AsyncOperationState.Error("ملف الصوت المصدر غير موجود.")
                return@launch
            }
            val type = if (asMaster) TakeType.MASTER else TakeType.PROCESSED
            val destFile = File(
                repository.getStudioAudioDir(),
                "${if (asMaster) "master" else "dsp"}_${sourceTake.projectId}_${System.currentTimeMillis()}.wav"
            )
            val metrics = withContext(Dispatchers.IO) {
                AudioDspEngine.processNonDestructive(srcFile, destFile, _dspConfig.value) { p ->
                    _dspState.value = AsyncOperationState.Running(p, "معالجة الصوت...")
                }
            }
            if (metrics == null) {
                _dspState.value = AsyncOperationState.Error("فشلت معالجة الصوت.")
                return@launch
            }
            val newId = repository.saveTake(
                AudioTakeEntity(
                    projectId = sourceTake.projectId,
                    surahNumber = sourceTake.surahNumber,
                    ayahFrom = sourceTake.ayahFrom,
                    ayahTo = sourceTake.ayahTo,
                    takeType = type.name,
                    title = "${sourceTake.title} (${type.labelAr})",
                    filePath = destFile.absolutePath,
                    sampleRate = sourceTake.sampleRate,
                    bitDepth = sourceTake.bitDepth,
                    channels = if (_dspConfig.value.convertToMono) 1 else sourceTake.channels,
                    durationMs = metrics.durationMs,
                    peakDb = metrics.peakDb,
                    lufs = metrics.integratedLufs,
                    clipCount = metrics.clippingSamples,
                    isOriginalLocked = false
                ),
                actorName = activeActorName(),
                role = role
            )
            _activeTakeId.value = newId
            _dspState.value = AsyncOperationState.Success(metrics)
            showMessage("تم حفظ النسخة ${type.labelAr} مع الحفاظ على التسجيل الأصلي.")
        }
    }

    fun analyzeTakeForMastering(take: AudioTakeEntity) {
        viewModelScope.launch {
            _masterAnalysisState.value = AsyncOperationState.Running(0.4f)
            val metrics = withContext(Dispatchers.IO) {
                AudioDspEngine.analyzeAudio(File(take.filePath))
            }
            if (metrics != null) {
                _masterAnalysisState.value = AsyncOperationState.Success(metrics)
            } else {
                _masterAnalysisState.value = AsyncOperationState.Error("تعذر تحليل الملف الصوتي.")
            }
        }
    }

    fun analyzeTakeSpectrum(take: AudioTakeEntity) {
        viewModelScope.launch {
            _spectrumState.value = AsyncOperationState.Running(0.3f)
            val result = withContext(Dispatchers.Default) {
                SpectrumAndRoomAnalyzer.analyzeFileSpectrum(File(take.filePath))
            }
            if (result != null) {
                _spectrumState.value = AsyncOperationState.Success(result)
            } else {
                _spectrumState.value = AsyncOperationState.Error("تعذر تحليل الطيف الترددي.")
            }
        }
    }

    // DAW Operations
    private fun loadDawForProject(projectId: Long) {
        viewModelScope.launch {
            val tracks = repository.observeTracksForProject(projectId).first().map {
                DawTrackState(it.id, it.name, it.gainDb, it.isMuted, it.isSolo)
            }
            val regions = repository.observeRegionsForProject(projectId).first().map { r ->
                val peaks = withContext(Dispatchers.IO) {
                    val f = File(r.filePath)
                    if (f.exists()) WavAudioCodec.extractWaveformPeaks(f, 36) else emptyList()
                }
                DawRegionState(
                    id = r.id,
                    trackId = r.trackId,
                    takeId = r.takeId,
                    title = r.title,
                    filePath = r.filePath,
                    startMs = r.startMs,
                    sourceOffsetMs = r.sourceOffsetMs,
                    durationMs = r.durationMs,
                    fadeInMs = r.fadeInMs,
                    fadeOutMs = r.fadeOutMs,
                    cachedWaveform = peaks
                )
            }
            val markers = repository.observeMarkersForProject(projectId).first().map {
                DawMarkerState(it.id, it.label, it.timestampMs, it.markerType)
            }
            _dawSnapshot.value = DawTimelineSnapshot(tracks, regions, markers)
        }
    }

    fun selectDawRegion(id: Long?) { _selectedDawRegionId.value = id }

    fun dawSplitSelected(splitAtMs: Long) {
        val rid = _selectedDawRegionId.value ?: return
        _dawSnapshot.value = dawEngine.splitRegion(_dawSnapshot.value, rid, splitAtMs)
        persistDaw()
    }

    fun dawTrimSelected(trimStartMs: Long, trimEndMs: Long) {
        val rid = _selectedDawRegionId.value ?: return
        _dawSnapshot.value = dawEngine.trimRegion(_dawSnapshot.value, rid, trimStartMs, trimEndMs)
        persistDaw()
    }

    fun dawDuplicateSelected() {
        val rid = _selectedDawRegionId.value ?: return
        _dawSnapshot.value = dawEngine.duplicateRegion(_dawSnapshot.value, rid)
        persistDaw()
    }

    fun dawDeleteSelected() {
        val rid = _selectedDawRegionId.value ?: return
        _dawSnapshot.value = dawEngine.deleteRegion(_dawSnapshot.value, rid)
        _selectedDawRegionId.value = null
        persistDaw()
    }

    fun dawMoveSelected(deltaMs: Long) {
        val rid = _selectedDawRegionId.value ?: return
        val current = _dawSnapshot.value.regions.firstOrNull { it.id == rid } ?: return
        _dawSnapshot.value = dawEngine.moveRegion(_dawSnapshot.value, rid, (current.startMs + deltaMs).coerceAtLeast(0L))
        persistDaw()
    }

    fun dawArrangeSequentially() {
        _dawSnapshot.value = dawEngine.arrangeRegionsSequentially(_dawSnapshot.value)
        persistDaw()
    }

    fun dawUndo() {
        dawEngine.undo(_dawSnapshot.value)?.let {
            _dawSnapshot.value = it
            persistDaw()
        }
    }

    fun dawRedo() {
        dawEngine.redo(_dawSnapshot.value)?.let {
            _dawSnapshot.value = it
            persistDaw()
        }
    }

    fun dawCanUndo() = dawEngine.canUndo()
    fun dawCanRedo() = dawEngine.canRedo()

    fun dawToggleTrackMute(trackId: Long) {
        _dawSnapshot.value = _dawSnapshot.value.copy(
            tracks = _dawSnapshot.value.tracks.map {
                if (it.id == trackId) it.copy(isMuted = !it.isMuted) else it
            }
        )
        persistDaw()
    }

    fun dawToggleTrackSolo(trackId: Long) {
        _dawSnapshot.value = _dawSnapshot.value.copy(
            tracks = _dawSnapshot.value.tracks.map {
                if (it.id == trackId) it.copy(isSolo = !it.isSolo) else it
            }
        )
        persistDaw()
    }

    fun dawSetTrackGain(trackId: Long, gainDb: Float) {
        _dawSnapshot.value = _dawSnapshot.value.copy(
            tracks = _dawSnapshot.value.tracks.map {
                if (it.id == trackId) it.copy(gainDb = gainDb) else it
            }
        )
        persistDaw()
    }

    fun dawAddTrack(name: String) {
        viewModelScope.launch {
            val pid = _activeProjectId.value
            val order = _dawSnapshot.value.tracks.size
            val newId = db.mihrabDao().insertTrack(DawTrackEntity(projectId = pid, name = name, trackOrder = order))
            _dawSnapshot.value = _dawSnapshot.value.copy(
                tracks = _dawSnapshot.value.tracks + DawTrackState(newId, name, 0f, false, false)
            )
        }
    }

    fun dawRenderMixdown() {
        viewModelScope.launch {
            val pid = _activeProjectId.value
            val outFile = File(repository.getStudioAudioDir(), "mixdown_${pid}_${System.currentTimeMillis()}.wav")
            val ok = withContext(Dispatchers.IO) {
                dawEngine.renderMixdownWav(_dawSnapshot.value, outFile)
            }
            if (!ok) {
                showMessage("لا توجد مقاطع نشطة للدمج.")
                return@launch
            }
            val meta = WavAudioCodec.parseMetadata(outFile)
            val lufs = withContext(Dispatchers.IO) {
                AudioDspEngine.analyzeAudio(outFile)?.integratedLufs ?: -16f
            }
            val proj = db.mihrabDao().getProjectById(pid)
            val takeId = repository.saveTake(
                AudioTakeEntity(
                    projectId = pid,
                    surahNumber = proj?.surahNumber ?: 1,
                    ayahFrom = proj?.ayahFrom ?: 1,
                    ayahTo = proj?.ayahTo ?: 7,
                    takeType = TakeType.PROCESSED.name,
                    title = "دمج المسارات (Mixdown)",
                    filePath = outFile.absolutePath,
                    sampleRate = meta?.sampleRate ?: 48000,
                    bitDepth = meta?.bitDepth ?: 16,
                    channels = meta?.channels ?: 1,
                    durationMs = meta?.durationMs ?: 0L,
                    lufs = lufs,
                    isOriginalLocked = false
                ),
                actorName = activeActorName(),
                role = settings.value.activeRole
            )
            _activeTakeId.value = takeId
            showMessage("تم دمج المسارات وحفظ الناتج غير إتلافياً.")
        }
    }

    private fun persistDaw() {
        val pid = _activeProjectId.value
        val snap = _dawSnapshot.value
        viewModelScope.launch {
            repository.saveDawSnapshot(
                projectId = pid,
                tracks = snap.tracks.mapIndexed { idx, t ->
                    DawTrackEntity(t.id, pid, t.name, idx, t.gainDb, t.isMuted, t.isSolo)
                },
                regions = snap.regions.map { r ->
                    DawRegionEntity(r.id, pid, r.trackId, r.takeId, r.title, r.filePath, r.startMs, r.sourceOffsetMs, r.durationMs, r.fadeInMs, r.fadeOutMs)
                }
            )
        }
    }

    // AI Quran Review & Studio Assistant
    fun runQuranAiReview(take: AudioTakeEntity) {
        viewModelScope.launch {
            _aiReviewState.value = AsyncOperationState.Running(0.2f, "جاري تحليل التلاوة...")
            try {
                val surah = quranRepo.getSurah(take.surahNumber)
                    ?: throw IllegalStateException("تعذر العثور على بيانات السورة")
                val refText = quranRepo.getAyahRangeText(take.surahNumber, take.ayahFrom, take.ayahTo)
                val result = aiService.reviewRecitation(
                    audioFile = File(take.filePath),
                    expectedSurah = surah,
                    ayahFrom = take.ayahFrom,
                    ayahTo = take.ayahTo,
                    uthmaniReferenceText = refText,
                    cloudConsentGranted = settings.value.cloudAiConsentGranted
                )
                repository.saveAiReport(
                    AiReviewReportEntity(
                        projectId = take.projectId,
                        takeId = take.id,
                        detectedSurah = result.detectedSurah,
                        detectedAyahRange = result.detectedAyahRange,
                        wordMatchSummary = result.wordMatchSummary,
                        tajweedNotes = result.tajweedFeedback,
                        acousticQualityNotes = result.acousticNotes,
                        certaintyClassification = result.certaintyClassification
                    )
                )
                _aiReviewState.value = AsyncOperationState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e("MihrabVM", "AI Review timeout", e)
                _aiReviewState.value = AsyncOperationState.Error("انتهت مهلة تحليل الذكاء الاصطناعي. يرجى المحاولة مرة أخرى.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MihrabVM", "AI Review failed", e)
                _aiReviewState.value = AsyncOperationState.Error(e.localizedMessage ?: "فشل التحليل الذكي.")
            }
        }
    }

    fun sendAssistantCommand(command: String) {
        viewModelScope.launch {
            try {
                val action = aiService.interpretStudioCommand(
                    command = command,
                    surahs = _surahs.value,
                    cloudConsentGranted = settings.value.cloudAiConsentGranted
                )
                _assistantReply.value = action
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MihrabVM", "Assistant failed", e)
                _assistantReply.value = StudioAssistantAction.TextResponseOnly(
                    e.localizedMessage ?: "تعذر تنفيذ الأمر عبر المساعد السحابي."
                )
            }
        }
    }

    // Mushaf Production
    fun createMushaf(title: String, riwayah: String, targetLufs: Float) {
        viewModelScope.launch {
            val id = repository.createMushafProject(
                MushafProjectEntity(
                    title = title,
                    reciterId = settings.value.activeReciterId,
                    riwayah = riwayah,
                    targetLufs = targetLufs
                )
            )
            _activeMushafId.value = id
            showMessage("تم إنشاء مشروع المصحف الصوتي (114 سورة).")
        }
    }

    fun linkTakeToMushafSurah(item: MushafSurahItemEntity, take: AudioTakeEntity, status: String) {
        viewModelScope.launch {
            val valid = repository.updateMushafItemWithValidation(
                item.copy(
                    projectId = take.projectId,
                    masterTakeId = take.id,
                    status = status,
                    durationMs = take.durationMs,
                    lufs = take.lufs
                ),
                take.filePath
            )
            if (!valid) {
                showMessage("تحذير: الملف الصوتي غير صالح، تم تعليق الاعتماد.")
            } else {
                showMessage("تم ربط السورة رقم ${item.surahNumber} بالحالة: $status")
            }
        }
    }

    fun checkActiveMushafIntegrity(): MushafIntegrityReport {
        val takesMap = allTakes.value.associateBy { it.id }
        return repository.inspectMushafIntegrity(activeMushafItems.value, takesMap)
    }

    // Export & Share
    fun exportTake(take: AudioTakeEntity, exportSettings: ExportSettings) {
        viewModelScope.launch {
            _exportState.value = AsyncOperationState.Running(0.2f, "جاري التصدير بصيغة ${exportSettings.format.ext.uppercase()}...")
            try {
                val outFile = File(
                    repository.getStudioExportsDir(),
                    "mihrab_s${take.surahNumber}_${System.currentTimeMillis()}.${exportSettings.format.ext}"
                )
                val result = withContext(Dispatchers.IO) {
                    AudioExportEngine.exportAudio(File(take.filePath), outFile, exportSettings)
                }
                val entry = ExportHistoryEntity(
                    projectId = take.projectId,
                    mushafId = null,
                    format = exportSettings.format.name,
                    filePath = result.outputFile.absolutePath,
                    sampleRate = exportSettings.sampleRate,
                    bitDepth = exportSettings.bitDepth,
                    bitrateKbps = exportSettings.bitrateKbps,
                    fileSizeBytes = result.fileSizeBytes
                )
                repository.saveExportHistory(entry)
                _exportState.value = AsyncOperationState.Success(entry)
                showMessage("تم التصدير بنجاح: ${result.outputFile.name}")
            } catch (e: Exception) {
                Log.e("MihrabVM", "Export error", e)
                _exportState.value = AsyncOperationState.Error(e.localizedMessage ?: "فشل التصدير.")
            }
        }
    }

    fun exportStudioBackupZip() {
        viewModelScope.launch {
            _exportState.value = AsyncOperationState.Running(0.3f, "جاري إنشاء الحزمة الأرشيفية ZIP...")
            try {
                val audioFiles = allTakes.value.map { File(it.filePath) }
                val reportText = buildProductionReportText()
                val zipFile = File(repository.getStudioExportsDir(), "mihrab_archive_${System.currentTimeMillis()}.zip")
                withContext(Dispatchers.IO) {
                    AudioExportEngine.packageArchiveZip(audioFiles, reportText, zipFile)
                }
                val entry = ExportHistoryEntity(
                    projectId = _activeProjectId.value,
                    mushafId = _activeMushafId.value,
                    format = "ARCHIVE_ZIP",
                    filePath = zipFile.absolutePath,
                    sampleRate = 0,
                    bitDepth = 0,
                    bitrateKbps = 0,
                    fileSizeBytes = zipFile.length()
                )
                repository.saveExportHistory(entry)
                _exportState.value = AsyncOperationState.Success(entry)
                showMessage("تم إنشاء النسخة الاحتياطية والأرشيف: ${zipFile.name}")
            } catch (e: Exception) {
                _exportState.value = AsyncOperationState.Error(e.localizedMessage ?: "فشل إنشاء الأرشيف.")
            }
        }
    }

    fun shareFileUri(file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun copyExportToSafUri(sourceFile: File, destUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    sourceFile.inputStream().use { it.copyTo(out) }
                }
                showMessage("تم حفظ الملف في الوجهة المختارة.")
            } catch (e: Exception) {
                showMessage("تعذر الحفظ: ${e.localizedMessage}")
            }
        }
    }

    fun addQuranBookmark(surahNumber: Int, ayahNumber: Int, tagType: String, note: String = "") {
        viewModelScope.launch {
            repository.addBookmark(QuranBookmarkEntity(surahNumber = surahNumber, ayahNumber = ayahNumber, tagType = tagType, note = note))
            showMessage("تم حفظ علامة الآية $surahNumber:$ayahNumber")
        }
    }

    fun deleteQuranBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    fun buildProductionReportText(): String {
        val sb = StringBuilder()
        sb.appendLine("=== MIHRAB STUDIO PRODUCTION REPORT ===")
        sb.appendLine("Projects: ${projects.value.size} | Takes: ${allTakes.value.size} | Reciters: ${reciters.value.size}")
        sb.appendLine()
        projects.value.forEach { p ->
            sb.appendLine("- Project #${p.id}: ${p.title} | Surah ${p.surahNumber} (${p.ayahFrom}-${p.ayahTo}) | Status: ${p.status}")
        }
        sb.appendLine()
        sb.appendLine("=== AI REVIEW REPORTS ===")
        aiReports.value.forEach { r ->
            sb.appendLine("- ${r.detectedSurah} (${r.detectedAyahRange}) [${r.certaintyClassification}]: ${r.wordMatchSummary}")
        }
        return sb.toString()
    }

    private fun activeActorName(): String {
        val s = settings.value
        return reciters.value.firstOrNull { it.id == s.activeReciterId }?.name ?: "Studio Director"
    }

    private fun formatDurationText(ms: Long): String {
        val sec = ms / 1000L
        return String.format("%02d:%02d", sec / 60L, sec % 60L)
    }

    override fun onCleared() {
        recorder.release()
        player.stop()
        super.onCleared()
    }
}
