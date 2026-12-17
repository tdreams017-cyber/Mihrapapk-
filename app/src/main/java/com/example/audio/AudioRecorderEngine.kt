package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class RecorderStatus {
    IDLE,
    TESTING_MIC,
    RECORDING,
    PAUSED
}

data class RecordingMetrics(
    val status: RecorderStatus = RecorderStatus.IDLE,
    val elapsedMs: Long = 0L,
    val rmsDb: Float = -60f,
    val peakDb: Float = -60f,
    val isClipping: Boolean = false,
    val clipCount: Int = 0,
    val waveformBars: List<Float> = List(64) { 0.02f },
    val spectrumDb: List<Float> = List(32) { -80f },
    val activeSampleRate: Int = 48000,
    val activeBitDepth: Int = 16,
    val activeChannels: Int = 1,
    val currentFilePath: String? = null,
    val deviceDisconnectedWarning: String? = null,
    val lowStorageWarning: Boolean = false
)

data class CompletedRecordingResult(
    val file: File,
    val durationMs: Long,
    val sampleRate: Int,
    val bitDepth: Int,
    val channels: Int,
    val peakDb: Float,
    val clipCount: Int
)

class AudioRecorderEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _metrics = MutableStateFlow(RecordingMetrics())
    val metrics: StateFlow<RecordingMetrics> = _metrics.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var monitorTrack: AudioTrack? = null
    private var outputFile: File? = null
    private var fileStream: FileOutputStream? = null

    @Volatile
    private var isPaused = false
    @Volatile
    private var monitorEnabled = false
    @Volatile
    private var inputGainMultiplier = 1.0f

    private var totalAudioBytesWritten = 0L
    private var activeSampleRate = 48000
    private var activeBitDepth = 16
    private var activeChannels = 1
    private var maxPeakDb = -60f
    private var totalClips = 0

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (_metrics.value.status == RecorderStatus.RECORDING &&
                removedDevices?.any { it.isSource } == true
            ) {
                pauseRecording()
                _metrics.value = _metrics.value.copy(
                    deviceDisconnectedWarning = "Input audio device disconnected; session paused safely."
                )
            }
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        val outputStatus = AudioDeviceInspector.inspectOutputMonitoringStatus(context)
        // Prevent acoustic feedback howl when no headphones are attached
        monitorEnabled = enabled && outputStatus.hasHeadphonesOrExternalOut
    }

    fun setInputGainDb(gainDb: Float) {
        inputGainMultiplier = Math.pow(10.0, (gainDb / 20.0)).toFloat().coerceIn(0.25f, 4.0f)
    }

    @SuppressLint("MissingPermission")
    fun startMicCheck(
        sampleRate: Int,
        bitDepth: Int,
        channels: Int,
        preferredDevice: AudioDeviceInfo?
    ) {
        stopInternal(saveFile = false)
        startCaptureLoop(
            targetFile = null,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            channels = channels,
            preferredDevice = preferredDevice,
            isMicCheckOnly = true
        )
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        targetFile: File,
        sampleRate: Int,
        bitDepth: Int,
        channels: Int,
        preferredDevice: AudioDeviceInfo?
    ) {
        stopInternal(saveFile = false)
        targetFile.parentFile?.mkdirs()
        startCaptureLoop(
            targetFile = targetFile,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            channels = channels,
            preferredDevice = preferredDevice,
            isMicCheckOnly = false
        )
    }

    fun pauseRecording() {
        if (_metrics.value.status == RecorderStatus.RECORDING) {
            isPaused = true
            outputFile?.let { file ->
                try {
                    fileStream?.flush()
                    WavAudioCodec.updateHeaderSizes(
                        file,
                        totalAudioBytesWritten,
                        activeSampleRate,
                        activeChannels,
                        activeBitDepth
                    )
                } catch (_: Exception) {
                }
            }
            _metrics.value = _metrics.value.copy(status = RecorderStatus.PAUSED)
        }
    }

    fun resumeRecording() {
        if (_metrics.value.status == RecorderStatus.PAUSED) {
            isPaused = false
            _metrics.value = _metrics.value.copy(
                status = RecorderStatus.RECORDING,
                deviceDisconnectedWarning = null
            )
        }
    }

    fun stopAndFinalize(): CompletedRecordingResult? {
        val file = outputFile
        val elapsed = _metrics.value.elapsedMs
        val result = if (file != null && file.exists() && totalAudioBytesWritten > 0L) {
            CompletedRecordingResult(
                file = file,
                durationMs = elapsed,
                sampleRate = activeSampleRate,
                bitDepth = activeBitDepth,
                channels = activeChannels,
                peakDb = maxPeakDb,
                clipCount = totalClips
            )
        } else {
            null
        }
        stopInternal(saveFile = true)
        return result
    }

    fun stopMicCheck() {
        stopInternal(saveFile = false)
    }

    @SuppressLint("MissingPermission")
    private fun startCaptureLoop(
        targetFile: File?,
        sampleRate: Int,
        bitDepth: Int,
        channels: Int,
        preferredDevice: AudioDeviceInfo?,
        isMicCheckOnly: Boolean
    ) {
        val channelMask = if (channels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val encoding = if (bitDepth == 24 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AudioFormat.ENCODING_PCM_24BIT_PACKED
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
        val actualBitDepth = if (encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED) 24 else 16

        var minBuf = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
        var resolvedChannels = channels
        var resolvedRate = sampleRate
        if (minBuf <= 0) {
            resolvedChannels = 1
            resolvedRate = 44100
            minBuf = AudioRecord.getMinBufferSize(
                resolvedRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
        }

        val bufferSize = max(minBuf * 2, 4096)
        val audioSource = MediaRecorder.AudioSource.VOICE_RECOGNITION

        val format = AudioFormat.Builder()
            .setEncoding(if (minBuf > 0) encoding else AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(resolvedRate)
            .setChannelMask(if (resolvedChannels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO)
            .build()

        val recorder = AudioRecord.Builder()
            .setAudioSource(audioSource)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSize)
            .build()

        if (preferredDevice != null) {
            recorder.setPreferredDevice(preferredDevice)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            _metrics.value = _metrics.value.copy(
                status = RecorderStatus.IDLE,
                deviceDisconnectedWarning = "Failed to initialize microphone hardware."
            )
            return
        }

        audioRecord = recorder
        activeSampleRate = resolvedRate
        activeBitDepth = actualBitDepth
        activeChannels = resolvedChannels
        totalAudioBytesWritten = 0L
        maxPeakDb = -60f
        totalClips = 0
        isPaused = false

        if (!isMicCheckOnly && targetFile != null) {
            outputFile = targetFile
            fileStream = FileOutputStream(targetFile).also { fos ->
                WavAudioCodec.writeInitialHeader(fos, activeSampleRate, activeChannels, activeBitDepth)
            }
        } else {
            outputFile = null
            fileStream = null
        }

        // Prepare optional low-latency headphone monitor track (16-bit output)
        val outBuf = AudioTrack.getMinBufferSize(
            resolvedRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)
        monitorTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(resolvedRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(outBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        _metrics.value = RecordingMetrics(
            status = if (isMicCheckOnly) RecorderStatus.TESTING_MIC else RecorderStatus.RECORDING,
            activeSampleRate = activeSampleRate,
            activeBitDepth = activeBitDepth,
            activeChannels = activeChannels,
            currentFilePath = targetFile?.absolutePath
        )

        recorder.startRecording()
        monitorTrack?.play()

        recordJob = scope.launch {
            val readBuf = ByteArray(bufferSize)
            val waveQueue = ArrayDeque<Float>(64)
            repeat(64) { waveQueue.addLast(0.02f) }
            val bytesPerSample = activeBitDepth / 8
            val bytesPerFrame = activeChannels * bytesPerSample
            var lastAutosaveSyncBytes = 0L

            while (isActive) {
                val read = recorder.read(readBuf, 0, readBuf.size)
                if (read <= 0) continue

                val frameCount = read / bytesPerFrame
                var sumSq = 0.0
                var chunkPeak = 0f
                var chunkClip = false
                val monoFloat = FloatArray(frameCount)

                for (f in 0 until frameCount) {
                    var frameMono = 0f
                    for (ch in 0 until activeChannels) {
                        val pos = f * bytesPerFrame + ch * bytesPerSample
                        val raw = WavAudioCodec.decodeSampleNorm(readBuf, pos, activeBitDepth)
                        val gained = raw * inputGainMultiplier
                        if (abs(gained) >= 0.992f) {
                            chunkClip = true
                        }
                        if (inputGainMultiplier != 1.0f && !isPaused && !isMicCheckOnly) {
                            WavAudioCodec.encodeSampleNorm(gained, activeBitDepth, readBuf, pos)
                        }
                        frameMono += gained
                    }
                    frameMono /= activeChannels
                    monoFloat[f] = frameMono.coerceIn(-1f, 1f)
                    val a = abs(monoFloat[f])
                    if (a > chunkPeak) chunkPeak = a
                    sumSq += frameMono * frameMono
                }

                if (!isPaused && !isMicCheckOnly && fileStream != null) {
                    val validBytes = frameCount * bytesPerFrame
                    fileStream?.write(readBuf, 0, validBytes)
                    totalAudioBytesWritten += validBytes
                    if (totalAudioBytesWritten - lastAutosaveSyncBytes >= activeSampleRate * bytesPerFrame) {
                        fileStream?.flush()
                        outputFile?.let { f ->
                            WavAudioCodec.updateHeaderSizes(
                                f,
                                totalAudioBytesWritten,
                                activeSampleRate,
                                activeChannels,
                                activeBitDepth
                            )
                        }
                        lastAutosaveSyncBytes = totalAudioBytesWritten
                    }
                }

                if (monitorEnabled && !isPaused) {
                    val pcmOut = ShortArray(frameCount) { idx ->
                        (monoFloat[idx] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    monitorTrack?.write(pcmOut, 0, pcmOut.size, AudioTrack.WRITE_NON_BLOCKING)
                }

                val rms = sqrt((sumSq / frameCount.coerceAtLeast(1)).coerceAtLeast(1e-12))
                val rmsDb = (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f)
                val peakDb = (20.0 * log10(chunkPeak.toDouble().coerceAtLeast(1e-6))).toFloat().coerceIn(-60f, 0f)
                if (!isPaused && peakDb > maxPeakDb) maxPeakDb = peakDb
                if (!isPaused && chunkClip) totalClips++

                if (waveQueue.size >= 64) waveQueue.removeFirst()
                waveQueue.addLast(chunkPeak.coerceIn(0.02f, 1f))

                val spectrum = computeQuickSpectrumBands(monoFloat, 32)
                val elapsedMs = if (isMicCheckOnly) 0L else {
                    val framesWritten = totalAudioBytesWritten / bytesPerFrame.coerceAtLeast(1)
                    (framesWritten * 1000L) / activeSampleRate.coerceAtLeast(1)
                }

                val lowStorage = outputFile?.parentFile?.let {
                    AudioDeviceInspector.getAvailableStorageBytes(it) < 200L * 1024L * 1024L
                } ?: false

                _metrics.value = _metrics.value.copy(
                    elapsedMs = elapsedMs,
                    rmsDb = rmsDb,
                    peakDb = peakDb,
                    isClipping = chunkClip,
                    clipCount = totalClips,
                    waveformBars = waveQueue.toList(),
                    spectrumDb = spectrum,
                    lowStorageWarning = lowStorage
                )
            }
        }
    }

    private fun stopInternal(saveFile: Boolean) {
        recordJob?.cancel()
        recordJob = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        try {
            monitorTrack?.stop()
            monitorTrack?.release()
        } catch (_: Exception) {
        }
        monitorTrack = null

        try {
            fileStream?.flush()
            fileStream?.close()
        } catch (_: Exception) {
        }
        fileStream = null

        if (saveFile) {
            outputFile?.let { file ->
                if (totalAudioBytesWritten > 0L) {
                    WavAudioCodec.updateHeaderSizes(
                        file,
                        totalAudioBytesWritten,
                        activeSampleRate,
                        activeChannels,
                        activeBitDepth
                    )
                }
            }
        }
        outputFile = null
        isPaused = false
        _metrics.value = RecordingMetrics(status = RecorderStatus.IDLE)
    }

    fun release() {
        stopInternal(saveFile = true)
        try {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
        } catch (_: Exception) {
        }
    }

    companion object {
        fun computeQuickSpectrumBands(samples: FloatArray, bandCount: Int = 32): List<Float> {
            val n = 256
            if (samples.size < n) return List(bandCount) { -80f }
            val windowed = FloatArray(n) { i ->
                val w = 0.5f * (1f - cos((2.0 * PI * i) / (n - 1)).toFloat())
                samples[i] * w
            }
            val bands = MutableList(bandCount) { -80f }
            for (b in 0 until bandCount) {
                val bin = 1 + ((b * (n / 2 - 2)) / bandCount.coerceAtLeast(1))
                var re = 0.0
                var im = 0.0
                val omega = 2.0 * PI * bin / n
                for (k in 0 until n) {
                    val angle = omega * k
                    re += windowed[k] * cos(angle)
                    im -= windowed[k] * sin(angle)
                }
                val mag = sqrt(re * re + im * im) / (n / 2.0)
                val db = (20.0 * log10(mag.coerceAtLeast(1e-5))).toFloat().coerceIn(-80f, 0f)
                bands[b] = db
            }
            return bands
        }
    }
}
