package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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
import java.io.RandomAccessFile
import kotlin.math.min

data class PlaybackState(
    val isPlaying: Boolean = false,
    val activeFilePath: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val abModeLabel: String = "A"
)

class AudioPlayerEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var requestedSeekMs: Long? = null
    @Volatile
    private var switchTargetFile: File? = null
    @Volatile
    private var switchLabel: String = "A"

    fun play(file: File, startMs: Long = 0L, label: String = "A") {
        stop()
        if (!file.exists()) return
        val meta = WavAudioCodec.parseMetadata(file) ?: return
        _state.value = PlaybackState(
            isPlaying = true,
            activeFilePath = file.absolutePath,
            positionMs = startMs.coerceIn(0L, meta.durationMs),
            durationMs = meta.durationMs,
            abModeLabel = label
        )

        playJob = scope.launch {
            var currentFile = file
            var currentMeta = meta
            var currentFrame = ((startMs * currentMeta.sampleRate) / 1000L)
                .coerceIn(0L, currentMeta.totalFrames)

            val track = createTrack(currentMeta.sampleRate, currentMeta.channels)
            audioTrack = track
            track.play()

            val chunkFrames = 2048
            while (isActive && currentFrame < currentMeta.totalFrames) {
                val nextTarget = switchTargetFile
                if (nextTarget != null && nextTarget.exists()) {
                    val newMeta = WavAudioCodec.parseMetadata(nextTarget)
                    if (newMeta != null) {
                        val posMs = (currentFrame * 1000L) / currentMeta.sampleRate.coerceAtLeast(1)
                        currentFile = nextTarget
                        currentMeta = newMeta
                        currentFrame = ((posMs * newMeta.sampleRate) / 1000L)
                            .coerceIn(0L, newMeta.totalFrames)
                        _state.value = _state.value.copy(
                            activeFilePath = currentFile.absolutePath,
                            durationMs = currentMeta.durationMs,
                            abModeLabel = switchLabel
                        )
                    }
                    switchTargetFile = null
                }

                val seekTarget = requestedSeekMs
                if (seekTarget != null) {
                    currentFrame = ((seekTarget * currentMeta.sampleRate) / 1000L)
                        .coerceIn(0L, currentMeta.totalFrames)
                    requestedSeekMs = null
                }

                val framesToRead = min(chunkFrames.toLong(), currentMeta.totalFrames - currentFrame).toInt()
                if (framesToRead <= 0) break

                val bytesPerSample = (currentMeta.bitDepth / 8).coerceAtLeast(1)
                val bytesPerFrame = currentMeta.channels * bytesPerSample
                val raw = ByteArray(framesToRead * bytesPerFrame)
                RandomAccessFile(currentFile, "r").use { raf ->
                    raf.seek(currentMeta.dataOffsetBytes + currentFrame * bytesPerFrame)
                    raf.readFully(raw)
                }

                val pcm16 = ShortArray(framesToRead * currentMeta.channels)
                for (f in 0 until framesToRead) {
                    for (ch in 0 until currentMeta.channels) {
                        val norm = WavAudioCodec.decodeSampleNorm(
                            raw,
                            f * bytesPerFrame + ch * bytesPerSample,
                            currentMeta.bitDepth
                        )
                        pcm16[f * currentMeta.channels + ch] =
                            (norm * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                }
                track.write(pcm16, 0, pcm16.size)
                currentFrame += framesToRead
                val posMs = (currentFrame * 1000L) / currentMeta.sampleRate.coerceAtLeast(1)
                _state.value = _state.value.copy(positionMs = posMs)
            }

            try {
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
            audioTrack = null
            _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
        }
    }

    fun switchAbSource(file: File, label: String) {
        if (!file.exists()) return
        if (_state.value.isPlaying) {
            switchLabel = label
            switchTargetFile = file
        } else {
            play(file, _state.value.positionMs, label)
        }
    }

    fun seekTo(ms: Long) {
        requestedSeekMs = ms.coerceAtLeast(0L)
        _state.value = _state.value.copy(positionMs = ms.coerceAtLeast(0L))
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
        _state.value = _state.value.copy(isPlaying = false)
    }

    private fun createTrack(sampleRate: Int, channels: Int): AudioTrack {
        val chMask = if (channels >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, chMask, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(chMask)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }
}
