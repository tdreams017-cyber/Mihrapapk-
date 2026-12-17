package com.example.export

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.audio.WavAudioCodec
import de.sciss.jump3r.Main as LameMain
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min

enum class ExportFormat(
    val ext: String,
    val mimeType: String,
    val isLossless: Boolean,
    val labelAr: String,
    val labelEn: String
) {
    WAV_PCM("wav", "audio/wav", true, "WAV PCM (غير مضغوط - Lossless)", "WAV PCM (Lossless)"),
    FLAC("flac", "audio/flac", true, "FLAC (ضغط بدون فقدان - Lossless)", "FLAC (Lossless)"),
    MP3("mp3", "audio/mpeg", false, "MP3 (صيغة مضغوطة - Lossy)", "MP3 (Compressed Lossy)"),
    M4A_AAC("m4a", "audio/mp4", false, "M4A / AAC (صيغة مضغوطة - Lossy)", "M4A / AAC (Compressed Lossy)")
}

data class ExportSettings(
    val format: ExportFormat = ExportFormat.WAV_PCM,
    val sampleRate: Int = 48000,
    val bitDepth: Int = 16,
    val bitrateKbps: Int = 256,
    val channels: Int = 1,
    val title: String = "Quran Recitation",
    val reciterName: String = "Studio Reciter",
    val albumOrMushaf: String = "Mihrab Studio Production"
)

data class ExportResult(
    val outputFile: File,
    val format: ExportFormat,
    val fileSizeBytes: Long,
    val durationMs: Long
)

object AudioExportEngine {

    fun exportAudio(
        sourceWav: File,
        destFile: File,
        settings: ExportSettings
    ): ExportResult {
        require(sourceWav.exists()) { "Source audio file does not exist: ${sourceWav.absolutePath}" }
        destFile.parentFile?.mkdirs()

        // First prepare normalized intermediate WAV matching requested sampleRate / channels / bitDepth
        val preparedWav = File(destFile.parentFile, ".tmp_export_src_${System.currentTimeMillis()}.wav")
        try {
            resampleAndConvertWav(
                sourceWav = sourceWav,
                destWav = preparedWav,
                targetSampleRate = settings.sampleRate,
                targetChannels = settings.channels,
                targetBitDepth = if (settings.format == ExportFormat.WAV_PCM) settings.bitDepth else 16
            )

            when (settings.format) {
                ExportFormat.WAV_PCM -> {
                    if (destFile.exists()) destFile.delete()
                    if (!preparedWav.renameTo(destFile)) {
                        preparedWav.copyTo(destFile, overwrite = true)
                    }
                }
                ExportFormat.MP3 -> {
                    encodeWavToMp3(preparedWav, destFile, settings)
                }
                ExportFormat.M4A_AAC -> {
                    encodeWavToM4aAac(preparedWav, destFile, settings)
                }
                ExportFormat.FLAC -> {
                    encodeWavToLosslessFlac(preparedWav, destFile)
                }
            }
        } finally {
            if (preparedWav.exists()) preparedWav.delete()
        }

        val meta = WavAudioCodec.parseMetadata(sourceWav)
        return ExportResult(
            outputFile = destFile,
            format = settings.format,
            fileSizeBytes = destFile.length(),
            durationMs = meta?.durationMs ?: 0L
        )
    }

    fun resampleAndConvertWav(
        sourceWav: File,
        destWav: File,
        targetSampleRate: Int,
        targetChannels: Int,
        targetBitDepth: Int
    ) {
        val meta = WavAudioCodec.parseMetadata(sourceWav)
            ?: throw IllegalArgumentException("Invalid WAV file")
        val srcRate = meta.sampleRate
        val srcCh = meta.channels
        val srcDepth = meta.bitDepth
        val srcBytesPerSample = (srcDepth / 8).coerceAtLeast(1)
        val srcBytesPerFrame = srcCh * srcBytesPerSample

        val outDepth = if (targetBitDepth == 24) 24 else 16
        val outBytesPerSample = outDepth / 8
        val outBytesPerFrame = targetChannels * outBytesPerSample

        val targetFrames = if (srcRate == targetSampleRate) {
            meta.totalFrames
        } else {
            ((meta.totalFrames.toDouble() * targetSampleRate.toDouble()) / srcRate.toDouble()).toLong().coerceAtLeast(1L)
        }

        BufferedOutputStream(FileOutputStream(destWav), 32 * 1024).use { bos ->
            bos.write(WavAudioCodec.buildHeaderBytes(targetFrames * outBytesPerFrame, targetSampleRate, targetChannels, outDepth))

            if (srcRate == targetSampleRate) {
                RandomAccessFile(sourceWav, "r").use { raf ->
                    raf.seek(meta.dataOffsetBytes)
                    val chunkFrames = 4096
                    val inBuf = ByteArray(chunkFrames * srcBytesPerFrame)
                    val outBuf = ByteArray(chunkFrames * outBytesPerFrame)
                    var cursor = 0L
                    while (cursor < meta.totalFrames) {
                        val toRead = min(chunkFrames.toLong(), meta.totalFrames - cursor).toInt()
                        raf.readFully(inBuf, 0, toRead * srcBytesPerFrame)
                        for (f in 0 until toRead) {
                            val l = WavAudioCodec.decodeSampleNorm(inBuf, f * srcBytesPerFrame, srcDepth)
                            val r = if (srcCh > 1) {
                                WavAudioCodec.decodeSampleNorm(inBuf, f * srcBytesPerFrame + srcBytesPerSample, srcDepth)
                            } else l
                            if (targetChannels == 1) {
                                val mono = (l + r) * 0.5f
                                WavAudioCodec.encodeSampleNorm(mono, outDepth, outBuf, f * outBytesPerFrame)
                            } else {
                                WavAudioCodec.encodeSampleNorm(l, outDepth, outBuf, f * outBytesPerFrame)
                                WavAudioCodec.encodeSampleNorm(r, outDepth, outBuf, f * outBytesPerFrame + outBytesPerSample)
                            }
                        }
                        bos.write(outBuf, 0, toRead * outBytesPerFrame)
                        cursor += toRead
                    }
                }
            } else {
                // Streaming linear interpolation resampler in blocks
                val ratio = srcRate.toDouble() / targetSampleRate.toDouble()
                val outBlock = ByteArray(4096 * outBytesPerFrame)
                var outIdx = 0
                val srcWinSize = 8192
                var cachedStart = -1L
                var cachedL = FloatArray(0)
                var cachedR = FloatArray(0)

                RandomAccessFile(sourceWav, "r").use { raf ->
                    fun ensureWindow(framePos: Long) {
                        if (framePos >= cachedStart && framePos + 1 < cachedStart + cachedL.size) return
                        cachedStart = framePos.coerceIn(0L, (meta.totalFrames - 1).coerceAtLeast(0L))
                        val count = min(srcWinSize.toLong(), meta.totalFrames - cachedStart).toInt().coerceAtLeast(1)
                        val raw = ByteArray(count * srcBytesPerFrame)
                        raf.seek(meta.dataOffsetBytes + cachedStart * srcBytesPerFrame)
                        raf.readFully(raw)
                        cachedL = FloatArray(count)
                        cachedR = FloatArray(count)
                        for (i in 0 until count) {
                            val l = WavAudioCodec.decodeSampleNorm(raw, i * srcBytesPerFrame, srcDepth)
                            val r = if (srcCh > 1) {
                                WavAudioCodec.decodeSampleNorm(raw, i * srcBytesPerFrame + srcBytesPerSample, srcDepth)
                            } else l
                            cachedL[i] = l
                            cachedR[i] = r
                        }
                    }

                    for (outF in 0L until targetFrames) {
                        val srcExact = outF * ratio
                        val i0 = srcExact.toLong().coerceIn(0L, (meta.totalFrames - 1).coerceAtLeast(0L))
                        val frac = (srcExact - i0).toFloat()
                        ensureWindow(i0)
                        val local0 = (i0 - cachedStart).toInt().coerceIn(0, cachedL.lastIndex)
                        val local1 = (local0 + 1).coerceIn(0, cachedL.lastIndex)
                        val l = cachedL[local0] + (cachedL[local1] - cachedL[local0]) * frac
                        val r = cachedR[local0] + (cachedR[local1] - cachedR[local0]) * frac

                        if (targetChannels == 1) {
                            WavAudioCodec.encodeSampleNorm((l + r) * 0.5f, outDepth, out = outBlock, offset = outIdx)
                            outIdx += outBytesPerSample
                        } else {
                            WavAudioCodec.encodeSampleNorm(l, outDepth, out = outBlock, offset = outIdx)
                            outIdx += outBytesPerSample
                            WavAudioCodec.encodeSampleNorm(r, outDepth, out = outBlock, offset = outIdx)
                            outIdx += outBytesPerSample
                        }
                        if (outIdx >= outBlock.size) {
                            bos.write(outBlock, 0, outIdx)
                            outIdx = 0
                        }
                    }
                    if (outIdx > 0) bos.write(outBlock, 0, outIdx)
                }
            }
        }
    }

    private fun encodeWavToMp3(sourceWav: File, destMp3: File, settings: ExportSettings) {
        val br = settings.bitrateKbps.coerceIn(64, 320)
        val args = arrayOf(
            "--silent",
            "-b", br.toString(),
            "-q", "2",
            "--tt", settings.title,
            "--ta", settings.reciterName,
            "--tl", settings.albumOrMushaf,
            sourceWav.absolutePath,
            destMp3.absolutePath
        )
        val rc = LameMain().run(args)
        if (rc != 0 || !destMp3.exists() || destMp3.length() == 0L) {
            throw IllegalStateException("MP3 encoding failed with code $rc")
        }
    }

    private fun encodeWavToM4aAac(sourceWav: File, destM4a: File, settings: ExportSettings) {
        val meta = WavAudioCodec.parseMetadata(sourceWav)
            ?: throw IllegalStateException("Invalid WAV for AAC encoding")
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, meta.sampleRate, meta.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, settings.bitrateKbps.coerceIn(64, 320) * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val codec = MediaCodec.createEncoderByType(mime)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(destM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val bufferInfo = MediaCodec.BufferInfo()
            val bytesPerFrame = meta.channels * (meta.bitDepth / 8)
            var inputDone = false
            var outputDone = false
            var framesSent = 0L

            BufferedInputStream(FileInputStream(sourceWav), 32 * 1024).use { bis ->
                var skipped = 0L
                while (skipped < meta.dataOffsetBytes) {
                    val s = bis.skip(meta.dataOffsetBytes - skipped)
                    if (s <= 0) break
                    skipped += s
                }
                val chunk = ByteArray(4096)

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            val maxRead = min(chunk.size, inBuf.remaining())
                            val read = bis.read(chunk, 0, maxRead)
                            if (read <= 0) {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    (framesSent * 1_000_000L) / meta.sampleRate.coerceAtLeast(1),
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                inBuf.put(chunk, 0, read)
                                val ptsUs = (framesSent * 1_000_000L) / meta.sampleRate.coerceAtLeast(1)
                                framesSent += read / bytesPerFrame.coerceAtLeast(1)
                                codec.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)!!
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            try { codec.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    /**
     * Pure-Kotlin RFC-9639 / Xiph FLAC Lossless encoder using VERBATIM lossless subframes.
     * Produces genuine, bit-exact lossless `.flac` streams playable in VLC/Android/FFmpeg.
     */
    fun encodeWavToLosslessFlac(sourceWav: File, destFlac: File) {
        val meta = WavAudioCodec.parseMetadata(sourceWav)
            ?: throw IllegalArgumentException("Invalid WAV for FLAC encoding")
        val blockSize = 1152
        val sampleRate = meta.sampleRate
        val channels = meta.channels.coerceIn(1, 2)
        val bps = 16 // 16-bit lossless PCM
        val bytesPerFrame = channels * (meta.bitDepth / 8)

        BufferedOutputStream(FileOutputStream(destFlac), 32 * 1024).use { bos ->
            // 1. "fLaC" stream marker
            bos.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))

            // 2. Last metadata block header: isLast=1, type=0 (STREAMINFO), length=34
            bos.write(byteArrayOf(0x80.toByte(), 0x00, 0x00, 34))

            // 3. STREAMINFO (34 bytes)
            val streamInfo = ByteArray(34)
            // min/max block size (1152)
            streamInfo[0] = ((blockSize ushr 8) and 0xFF).toByte()
            streamInfo[1] = (blockSize and 0xFF).toByte()
            streamInfo[2] = ((blockSize ushr 8) and 0xFF).toByte()
            streamInfo[3] = (blockSize and 0xFF).toByte()
            // min/max frame size = 0 (unknown)
            // bytes 10..17: 20-bit sampleRate | 3-bit (channels-1) | 5-bit (bps-1) | 36-bit totalSamples
            val sr = sampleRate.toLong()
            val chMinus1 = (channels - 1).toLong()
            val bpsMinus1 = (bps - 1).toLong()
            val totalSamples = meta.totalFrames
            val packedHigh = (sr shl 12) or (chMinus1 shl 9) or (bpsMinus1 shl 4) or ((totalSamples ushr 32) and 0x0FL)
            streamInfo[10] = ((packedHigh ushr 24) and 0xFF).toByte()
            streamInfo[11] = ((packedHigh ushr 16) and 0xFF).toByte()
            streamInfo[12] = ((packedHigh ushr 8) and 0xFF).toByte()
            streamInfo[13] = (packedHigh and 0xFF).toByte()
            streamInfo[14] = ((totalSamples ushr 24) and 0xFF).toByte()
            streamInfo[15] = ((totalSamples ushr 16) and 0xFF).toByte()
            streamInfo[16] = ((totalSamples ushr 8) and 0xFF).toByte()
            streamInfo[17] = (totalSamples and 0xFF).toByte()
            bos.write(streamInfo)

            // 4. Write lossless VERBATIM FLAC audio frames
            RandomAccessFile(sourceWav, "r").use { raf ->
                raf.seek(meta.dataOffsetBytes)
                var frameNumber = 0L
                var remaining = meta.totalFrames
                val rawBuf = ByteArray(blockSize * bytesPerFrame)

                while (remaining > 0L) {
                    val curBlock = min(blockSize.toLong(), remaining).toInt()
                    val toReadBytes = curBlock * bytesPerFrame
                    raf.readFully(rawBuf, 0, toReadBytes)

                    val frameBytes = encodeFlacVerbatimFrame(
                        frameNumber = frameNumber,
                        blockSize = curBlock,
                        sampleRate = sampleRate,
                        channels = channels,
                        rawPcm = rawBuf,
                        srcBitDepth = meta.bitDepth,
                        bytesPerFrame = bytesPerFrame
                    )
                    bos.write(frameBytes)
                    frameNumber++
                    remaining -= curBlock
                }
            }
        }
    }

    private fun encodeFlacVerbatimFrame(
        frameNumber: Long,
        blockSize: Int,
        sampleRate: Int,
        channels: Int,
        rawPcm: ByteArray,
        srcBitDepth: Int,
        bytesPerFrame: Int
    ): ByteArray {
        val headerList = ArrayList<Byte>(16)
        // Sync code 0x3FFE + reserved 0 + blocking strategy 0 (fixed) -> 0xFF, 0xF8
        headerList.add(0xFF.toByte())
        headerList.add(0xF8.toByte())

        // Block size code (4 bits) + Sample rate code (4 bits)
        val bsCode = when (blockSize) {
            1152 -> 0x03
            4096 -> 0x0C
            else -> 0x07 // 16-bit (blockSize - 1) at end of header
        }
        val srCode = when (sampleRate) {
            44100 -> 0x09
            48000 -> 0x0A
            else -> 0x0D // 16-bit sampleRate (in Hz) at end of header
        }
        headerList.add(((bsCode shl 4) or srCode).toByte())

        // Channel assignment (0 = mono, 1 = L/R independent) + sample size code (4 = 16-bit) + reserved 0
        val chCode = if (channels == 2) 1 else 0
        headerList.add(((chCode shl 4) or (0x04 shl 1)).toByte())

        // UTF-8 coded frame number
        appendUtf8Number(headerList, frameNumber)

        if (bsCode == 0x07) {
            val bsMinus1 = blockSize - 1
            headerList.add(((bsMinus1 ushr 8) and 0xFF).toByte())
            headerList.add((bsMinus1 and 0xFF).toByte())
        }
        if (srCode == 0x0D) {
            headerList.add(((sampleRate ushr 8) and 0xFF).toByte())
            headerList.add((sampleRate and 0xFF).toByte())
        }

        // Frame header CRC-8 (poly 0x07)
        val headerBytes = headerList.toByteArray()
        val crc8 = computeCrc8(headerBytes)

        // Subframes (verbatim: 1 byte subframe header 0x02 = 0 (pad) | 000001 (verbatim) | 0 (no wasted bits), then raw big-endian 16-bit samples)
        val subframeSize = 1 + blockSize * 2
        val totalSize = headerBytes.size + 1 + (channels * subframeSize) + 2
        val out = ByteArray(totalSize)
        headerBytes.copyInto(out, 0)
        var pos = headerBytes.size
        out[pos++] = crc8.toByte()

        val bytesPerSample = (srcBitDepth / 8).coerceAtLeast(1)
        for (ch in 0 until channels) {
            out[pos++] = 0x02 // VERBATIM subframe
            for (i in 0 until blockSize) {
                val norm = WavAudioCodec.decodeSampleNorm(
                    rawPcm,
                    i * bytesPerFrame + ch * bytesPerSample,
                    srcBitDepth
                )
                val s16 = (norm * 32767f).toInt().coerceIn(-32768, 32767)
                out[pos++] = ((s16 ushr 8) and 0xFF).toByte()
                out[pos++] = (s16 and 0xFF).toByte()
            }
        }

        val crc16 = computeCrc16(out, pos)
        out[pos++] = ((crc16 ushr 8) and 0xFF).toByte()
        out[pos] = (crc16 and 0xFF).toByte()
        return out
    }

    private fun appendUtf8Number(dest: MutableList<Byte>, v: Long) {
        when {
            v < 0x80L -> dest.add(v.toByte())
            v < 0x800L -> {
                dest.add((0xC0 or ((v ushr 6).toInt() and 0x1F)).toByte())
                dest.add((0x80 or (v.toInt() and 0x3F)).toByte())
            }
            v < 0x10000L -> {
                dest.add((0xE0 or ((v ushr 12).toInt() and 0x0F)).toByte())
                dest.add((0x80 or ((v ushr 6).toInt() and 0x3F)).toByte())
                dest.add((0x80 or (v.toInt() and 0x3F)).toByte())
            }
            else -> {
                dest.add((0xF0 or ((v ushr 18).toInt() and 0x07)).toByte())
                dest.add((0x80 or ((v ushr 12).toInt() and 0x3F)).toByte())
                dest.add((0x80 or ((v ushr 6).toInt() and 0x3F)).toByte())
                dest.add((0x80 or (v.toInt() and 0x3F)).toByte())
            }
        }
    }

    private fun computeCrc8(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) else (crc shl 1)
                crc = crc and 0xFF
            }
        }
        return crc
    }

    private fun computeCrc16(data: ByteArray, len: Int): Int {
        var crc = 0
        for (i in 0 until len) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) ((crc shl 1) xor 0x8005) else (crc shl 1)
                crc = crc and 0xFFFF
            }
        }
        return crc
    }

    fun packageArchiveZip(
        files: List<File>,
        manifestText: String,
        destZip: File
    ): File {
        destZip.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip))).use { zos ->
            zos.putNextEntry(ZipEntry("PRODUCTION_REPORT.txt"))
            zos.write(manifestText.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val buf = ByteArray(16 * 1024)
            files.filter { it.exists() }.distinctBy { it.name }.forEach { f ->
                zos.putNextEntry(ZipEntry("audio/${f.name}"))
                FileInputStream(f).use { fis ->
                    while (true) {
                        val r = fis.read(buf)
                        if (r <= 0) break
                        zos.write(buf, 0, r)
                    }
                }
                zos.closeEntry()
            }
        }
        return destZip
    }
}
