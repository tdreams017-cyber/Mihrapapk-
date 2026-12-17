package com.example.audio

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class WavMetadata(
    val sampleRate: Int,
    val channels: Int,
    val bitDepth: Int,
    val dataOffsetBytes: Long,
    val dataSizeBytes: Long,
    val totalFrames: Long,
    val durationMs: Long
)

object WavAudioCodec {

    private const val HEADER_SIZE = 44

    fun writeInitialHeader(
        out: FileOutputStream,
        sampleRate: Int,
        channels: Int,
        bitDepth: Int
    ) {
        val header = buildHeaderBytes(0L, sampleRate, channels, bitDepth)
        out.write(header)
    }

    fun updateHeaderSizes(
        file: File,
        totalAudioBytes: Long,
        sampleRate: Int,
        channels: Int,
        bitDepth: Int
    ) {
        if (!file.exists()) return
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(buildHeaderBytes(totalAudioBytes, sampleRate, channels, bitDepth))
        }
    }

    fun buildHeaderBytes(
        totalAudioBytes: Long,
        sampleRate: Int,
        channels: Int,
        bitDepth: Int
    ): ByteArray {
        val byteRate = sampleRate.toLong() * channels * (bitDepth / 8)
        val blockAlign = (channels * (bitDepth / 8)).toShort()
        val riffChunkSize = (36L + totalAudioBytes).coerceAtMost(0xFFFFFFFFL).toInt()
        val dataChunkSize = totalAudioBytes.coerceAtMost(0xFFFFFFFFL).toInt()

        val buf = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(riffChunkSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16) // PCM fmt chunk size
        buf.putShort(1) // PCM format tag
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate.toInt())
        buf.putShort(blockAlign)
        buf.putShort(bitDepth.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataChunkSize)
        return buf.array()
    }

    fun parseMetadata(file: File): WavMetadata? {
        if (!file.exists() || file.length() < HEADER_SIZE) return null
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val riff = ByteArray(12)
                raf.readFully(riff)
                if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                    String(riff, 8, 4, Charsets.US_ASCII) != "WAVE"
                ) {
                    return null
                }

                var sampleRate = 44100
                var channels = 1
                var bitDepth = 16
                var dataOffset = 44L
                var dataSize = (file.length() - 44L).coerceAtLeast(0L)

                var pos = 12L
                val len = raf.length()
                val chunkHeader = ByteArray(8)
                while (pos + 8 <= len) {
                    raf.seek(pos)
                    raf.readFully(chunkHeader)
                    val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val size = ByteBuffer.wrap(chunkHeader, 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    if (id == "fmt " && size >= 16) {
                        val fmt = ByteArray(16)
                        raf.readFully(fmt)
                        val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        bb.short // format
                        channels = bb.short.toInt().coerceAtLeast(1)
                        sampleRate = bb.int.coerceAtLeast(8000)
                        bb.int // byteRate
                        bb.short // blockAlign
                        bitDepth = bb.short.toInt().coerceIn(8, 32)
                    } else if (id == "data") {
                        dataOffset = pos + 8L
                        dataSize = min(size, (len - dataOffset).coerceAtLeast(0L))
                        break
                    }
                    pos += 8L + size + (size and 1L)
                }

                val bytesPerFrame = (channels * (bitDepth / 8)).coerceAtLeast(1)
                val totalFrames = dataSize / bytesPerFrame
                val durationMs = (totalFrames * 1000L) / sampleRate.coerceAtLeast(1)
                WavMetadata(
                    sampleRate = sampleRate,
                    channels = channels,
                    bitDepth = bitDepth,
                    dataOffsetBytes = dataOffset,
                    dataSizeBytes = dataSize,
                    totalFrames = totalFrames,
                    durationMs = durationMs
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Streaming waveform peak extractor: reads large WAV files in 32KB chunks with O(1) RAM.
     */
    fun extractWaveformPeaks(file: File, targetBars: Int = 96): List<Float> {
        val meta = parseMetadata(file) ?: return emptyList()
        if (meta.totalFrames <= 0L) return List(targetBars) { 0.02f }

        val bytesPerSample = (meta.bitDepth / 8).coerceAtLeast(1)
        val bytesPerFrame = meta.channels * bytesPerSample
        val framesPerBar = max(1L, meta.totalFrames / targetBars.coerceAtLeast(1))
        val peaks = FloatArray(targetBars)

        BufferedInputStream(FileInputStream(file), 32 * 1024).use { bis ->
            var skipped = 0L
            while (skipped < meta.dataOffsetBytes) {
                val s = bis.skip(meta.dataOffsetBytes - skipped)
                if (s <= 0) break
                skipped += s
            }

            val buffer = ByteArray(16 * 1024 - (16 * 1024 % bytesPerFrame))
            var frameIndex = 0L
            while (true) {
                val read = bis.read(buffer)
                if (read <= 0) break
                val framesInBuf = read / bytesPerFrame
                for (f in 0 until framesInBuf) {
                    val barIdx = min(targetBars - 1, (frameIndex / framesPerBar).toInt())
                    val offset = f * bytesPerFrame
                    val sampleNorm = decodeSampleNorm(buffer, offset, meta.bitDepth)
                    val a = abs(sampleNorm)
                    if (a > peaks[barIdx]) peaks[barIdx] = a
                    frameIndex++
                }
            }
        }
        return peaks.map { it.coerceIn(0.02f, 1f) }
    }

    /**
     * Reads normalized mono float samples for a frame range without loading the whole file.
     */
    fun readNormalizedWindow(
        file: File,
        startFrame: Long,
        frameCount: Int
    ): Pair<WavMetadata, FloatArray>? {
        val meta = parseMetadata(file) ?: return null
        val bytesPerSample = (meta.bitDepth / 8).coerceAtLeast(1)
        val bytesPerFrame = meta.channels * bytesPerSample
        val safeStart = startFrame.coerceIn(0L, meta.totalFrames)
        val availableFrames = (meta.totalFrames - safeStart).coerceAtLeast(0L)
        val count = min(frameCount.toLong(), availableFrames).toInt()
        val out = FloatArray(count)
        if (count == 0) return meta to out

        RandomAccessFile(file, "r").use { raf ->
            raf.seek(meta.dataOffsetBytes + safeStart * bytesPerFrame)
            val raw = ByteArray(count * bytesPerFrame)
            raf.readFully(raw)
            for (i in 0 until count) {
                var sum = 0f
                for (ch in 0 until meta.channels) {
                    sum += decodeSampleNorm(raw, i * bytesPerFrame + ch * bytesPerSample, meta.bitDepth)
                }
                out[i] = sum / meta.channels
            }
        }
        return meta to out
    }

    fun writeMonoFloatTo16BitWav(
        samples: FloatArray,
        sampleRate: Int,
        outputFile: File
    ) {
        outputFile.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(outputFile), 32 * 1024).use { bos ->
            val dataBytes = samples.size.toLong() * 2L
            bos.write(buildHeaderBytes(dataBytes, sampleRate, 1, 16))
            val outBuf = ByteArray(4096)
            var idx = 0
            for (s in samples) {
                val clamped = s.coerceIn(-1f, 1f)
                val v = (clamped * 32767f).toInt().coerceIn(-32768, 32767)
                outBuf[idx++] = (v and 0xFF).toByte()
                outBuf[idx++] = ((v ushr 8) and 0xFF).toByte()
                if (idx == outBuf.size) {
                    bos.write(outBuf)
                    idx = 0
                }
            }
            if (idx > 0) bos.write(outBuf, 0, idx)
        }
    }

    fun decodeSampleNorm(buf: ByteArray, offset: Int, bitDepth: Int): Float {
        return when (bitDepth) {
            16 -> {
                if (offset + 1 >= buf.size) return 0f
                val lo = buf[offset].toInt() and 0xFF
                val hi = buf[offset + 1].toInt()
                val sample = (hi shl 8) or lo
                sample / 32768f
            }
            24 -> {
                if (offset + 2 >= buf.size) return 0f
                val b0 = buf[offset].toInt() and 0xFF
                val b1 = buf[offset + 1].toInt() and 0xFF
                val b2 = buf[offset + 2].toInt()
                val sample = (b2 shl 16) or (b1 shl 8) or b0
                sample / 8388608f
            }
            else -> 0f
        }
    }

    fun encodeSampleNorm(sample: Float, bitDepth: Int, out: ByteArray, offset: Int) {
        val clamped = sample.coerceIn(-1f, 1f)
        when (bitDepth) {
            16 -> {
                val v = (clamped * 32767f).toInt().coerceIn(-32768, 32767)
                out[offset] = (v and 0xFF).toByte()
                out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            }
            24 -> {
                val v = (clamped * 8388607f).toInt().coerceIn(-8388608, 8388607)
                out[offset] = (v and 0xFF).toByte()
                out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
                out[offset + 2] = ((v ushr 16) and 0xFF).toByte()
            }
        }
    }
}
