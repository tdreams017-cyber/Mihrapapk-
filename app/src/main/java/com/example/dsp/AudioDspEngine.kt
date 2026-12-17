package com.example.dsp

import com.example.audio.WavAudioCodec
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class EqBandParam(
    val freqHz: Float,
    val gainDb: Float,
    val q: Float = 1.1f
)

data class DspConfig(
    val noiseReductionStrength: Float = 0.25f, // 0..1
    val eqBands: List<EqBandParam> = defaultQuranEqBands(),
    val compEnabled: Boolean = true,
    val compThresholdDb: Float = -20f,
    val compRatio: Float = 2.5f,
    val compAttackMs: Float = 15f,
    val compReleaseMs: Float = 180f,
    val compMakeupDb: Float = 2f,
    val limiterEnabled: Boolean = true,
    val limiterCeilingDb: Float = -1.0f,
    val deEsserStrength: Float = 0.25f, // 0..1
    val reverbWet: Float = 0f, // Strictly 0 by default for pure Quranic recitation
    val reverbRoomSize: Float = 0.4f,
    val deClickEnabled: Boolean = true,
    val popFilterEnabled: Boolean = true,
    val fadeInMs: Int = 40,
    val fadeOutMs: Int = 80,
    val gainDb: Float = 0f,
    val convertToMono: Boolean = false,
    val targetLufs: Float? = -16f
) {
    companion object {
        fun defaultQuranEqBands(): List<EqBandParam> = listOf(
            EqBandParam(80f, -2.0f, 0.9f),
            EqBandParam(220f, 0.5f, 1.0f),
            EqBandParam(650f, 0.0f, 1.1f),
            EqBandParam(2000f, 1.5f, 1.1f),
            EqBandParam(5500f, 0.5f, 1.2f),
            EqBandParam(10000f, 0.0f, 0.9f)
        )
    }
}

data class AudioAnalysisMetrics(
    val integratedLufs: Float,
    val peakDb: Float,
    val truePeakDb: Float,
    val rmsDb: Float,
    val dynamicRangeDb: Float,
    val noiseFloorDb: Float,
    val clippingSamples: Int,
    val lowBandDb: Float,
    val midBandDb: Float,
    val highBandDb: Float,
    val stereoCorrelation: Float,
    val silenceRegionsCount: Int,
    val durationMs: Long
)

data class SilenceRegion(
    val startMs: Long,
    val endMs: Long
)

private class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun configureHighPass(sampleRate: Int, freqHz: Double, q: Double = 0.707) {
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = ((1.0 + cosW0) / 2.0) / a0
        b1 = (-(1.0 + cosW0)) / a0
        b2 = ((1.0 + cosW0) / 2.0) / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun configurePeaking(sampleRate: Int, freqHz: Double, gainDb: Double, q: Double) {
        if (abs(gainDb) < 0.05) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q.coerceIn(0.3, 6.0))
        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cosW0) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun configureBandPass(sampleRate: Int, freqHz: Double, q: Double) {
        val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = alpha / a0
        b1 = 0.0
        b2 = -alpha / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun configureLowPass(sampleRate: Int, freqHz: Double, q: Double = 0.707) {
        val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = ((1.0 - cosW0) / 2.0) / a0
        b1 = (1.0 - cosW0) / a0
        b2 = ((1.0 - cosW0) / 2.0) / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun process(input: Float): Float {
        val x = input.toDouble()
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y.toFloat()
    }
}

object AudioDspEngine {

    /**
     * Non-destructive DSP processing pipeline: reads [sourceFile], writes to [destFile].
     * Original [sourceFile] is never modified.
     */
    fun processNonDestructive(
        sourceFile: File,
        destFile: File,
        config: DspConfig,
        onProgress: (Float) -> Unit = {}
    ): AudioAnalysisMetrics? {
        val meta = WavAudioCodec.parseMetadata(sourceFile) ?: return null
        if (meta.totalFrames <= 0L) return null
        destFile.parentFile?.mkdirs()

        val sr = meta.sampleRate
        val outChannels = if (config.convertToMono) 1 else meta.channels
        val bytesPerSample = (meta.bitDepth / 8).coerceAtLeast(1)
        val inBytesPerFrame = meta.channels * bytesPerSample
        val outBytesPerFrame = outChannels * bytesPerSample

        // Pass 1: Estimate stationary noise floor from quietest 100ms frames
        val noiseFloorLinear = estimateNoiseFloorLinear(sourceFile, meta)

        val tempFile = File(destFile.parentFile, "${destFile.nameWithoutExtension}_stage.tmp")
        val popFilters = Array(outChannels) { BiquadFilter().apply { configureHighPass(sr, 80.0, 0.75) } }
        val eqChains = Array(outChannels) {
            config.eqBands.map { band ->
                BiquadFilter().apply { configurePeaking(sr, band.freqHz.toDouble(), band.gainDb.toDouble(), band.q.toDouble()) }
            }
        }
        val sibilanceDetectors = Array(outChannels) { BiquadFilter().apply { configureBandPass(sr, 6500.0, 1.4) } }

        // Schroeder reverb delay lines (used ONLY when reverbWet > 0.005f)
        val combDelays = intArrayOf(
            (0.0297f * sr).toInt().coerceAtLeast(64),
            (0.0371f * sr).toInt().coerceAtLeast(64),
            (0.0411f * sr).toInt().coerceAtLeast(64),
            (0.0437f * sr).toInt().coerceAtLeast(64)
        )
        val combBuffers = Array(outChannels) { combDelays.map { FloatArray(it) } }
        val combIndices = Array(outChannels) { IntArray(combDelays.size) }

        val compEnv = FloatArray(outChannels)
        val deEssEnv = FloatArray(outChannels)
        val noiseGateEnv = FloatArray(outChannels) { 1f }
        val prevSample = FloatArray(outChannels)
        val prevPrevSample = FloatArray(outChannels)

        val atkCoeff = exp(-1.0 / (max(1f, config.compAttackMs) * 0.001f * sr)).toFloat()
        val relCoeff = exp(-1.0 / (max(10f, config.compReleaseMs) * 0.001f * sr)).toFloat()
        val makeupLin = 10.0.pow(config.compMakeupDb / 20.0).toFloat()
        val userGainLin = 10.0.pow(config.gainDb / 20.0).toFloat()
        val limiterCeilLin = 10.0.pow(config.limiterCeilingDb.coerceIn(-6f, -0.05f) / 20.0).toFloat()
        val fadeInFrames = (config.fadeInMs * sr) / 1000L
        val fadeOutFrames = (config.fadeOutMs * sr) / 1000L

        var sumSqTotal = 0.0
        var lufsWeightedSumSq = 0.0
        var processedFrames = 0L

        // K-weighting stage approximation for ITU-R BS.1770-4 loudness
        val kHighPass = BiquadFilter().apply { configureHighPass(sr, 60.0, 0.5) }

        RandomAccessFile(sourceFile, "r").use { raf ->
            tempFile.outputStream().buffered(32 * 1024).use { bos ->
                bos.write(WavAudioCodec.buildHeaderBytes(meta.totalFrames * outBytesPerFrame, sr, outChannels, meta.bitDepth))
                raf.seek(meta.dataOffsetBytes)

                val chunkFrames = 4096
                val inBuf = ByteArray(chunkFrames * inBytesPerFrame)
                val outBuf = ByteArray(chunkFrames * outBytesPerFrame)
                var frameCursor = 0L

                while (frameCursor < meta.totalFrames) {
                    val toRead = min(chunkFrames.toLong(), meta.totalFrames - frameCursor).toInt()
                    val bytesToRead = toRead * inBytesPerFrame
                    raf.readFully(inBuf, 0, bytesToRead)

                    for (f in 0 until toRead) {
                        val globalFrame = frameCursor + f
                        val chSamples = FloatArray(outChannels)
                        if (config.convertToMono && meta.channels > 1) {
                            var sum = 0f
                            for (ch in 0 until meta.channels) {
                                sum += WavAudioCodec.decodeSampleNorm(inBuf, f * inBytesPerFrame + ch * bytesPerSample, meta.bitDepth)
                            }
                            chSamples[0] = sum / meta.channels
                        } else {
                            for (ch in 0 until outChannels) {
                                chSamples[ch] = WavAudioCodec.decodeSampleNorm(inBuf, f * inBytesPerFrame + ch * bytesPerSample, meta.bitDepth)
                            }
                        }

                        var monoForLufs = 0f
                        for (ch in 0 until outChannels) {
                            var s = chSamples[ch] * userGainLin

                            // 1. De-click (spike suppressor preserving legitimate speech slope)
                            if (config.deClickEnabled) {
                                val expected = 0.5f * (prevPrevSample[ch] + s)
                                if (abs(prevSample[ch] - expected) > 0.28f &&
                                    abs(prevSample[ch] - prevPrevSample[ch]) > 0.25f
                                ) {
                                    prevSample[ch] = expected
                                }
                                val outS = prevSample[ch]
                                prevPrevSample[ch] = prevSample[ch]
                                prevSample[ch] = s
                                s = outS
                            }

                            // 2. Pop / Sub-80Hz Rumble HPF
                            if (config.popFilterEnabled) {
                                s = popFilters[ch].process(s)
                            }

                            // 3. Adaptive Noise Reduction (soft downward expander preserving voice consonants)
                            if (config.noiseReductionStrength > 0.01f) {
                                val threshold = noiseFloorLinear * (1.8f + config.noiseReductionStrength * 4.5f)
                                val absS = abs(s)
                                val targetGate = if (absS < threshold) {
                                    (1f - config.noiseReductionStrength * 0.85f).coerceIn(0.12f, 1f)
                                } else {
                                    1f
                                }
                                val gateCoeff = if (targetGate > noiseGateEnv[ch]) 0.08f else 0.004f
                                noiseGateEnv[ch] += gateCoeff * (targetGate - noiseGateEnv[ch])
                                s *= noiseGateEnv[ch]
                            }

                            // 4. Parametric 6-Band EQ
                            for (filter in eqChains[ch]) {
                                s = filter.process(s)
                            }

                            // 5. De-Esser (gentle dynamic attenuation on 6.5 kHz band)
                            if (config.deEsserStrength > 0.01f) {
                                val sib = abs(sibilanceDetectors[ch].process(s))
                                deEssEnv[ch] = 0.96f * deEssEnv[ch] + 0.04f * sib
                                val sibThresh = 0.09f - config.deEsserStrength * 0.05f
                                if (deEssEnv[ch] > sibThresh) {
                                    val excess = (deEssEnv[ch] - sibThresh) / deEssEnv[ch].coerceAtLeast(1e-5f)
                                    val duck = (1f - excess * config.deEsserStrength * 0.55f).coerceIn(0.45f, 1f)
                                    s *= duck
                                }
                            }

                            // 6. Dynamics Compressor
                            if (config.compEnabled) {
                                val absS = abs(s)
                                val coeff = if (absS > compEnv[ch]) atkCoeff else relCoeff
                                compEnv[ch] = coeff * compEnv[ch] + (1f - coeff) * absS
                                val envDb = 20f * log10(compEnv[ch].coerceAtLeast(1e-6f))
                                var gainReductionDb = 0f
                                if (envDb > config.compThresholdDb) {
                                    val over = envDb - config.compThresholdDb
                                    gainReductionDb = over * (1f - 1f / config.compRatio.coerceAtLeast(1f))
                                }
                                val compGain = 10.0.pow((-gainReductionDb) / 20.0).toFloat() * makeupLin
                                s *= compGain
                            }

                            // 7. Optional Reverb (NEVER added automatically; only if user explicitly raises reverbWet)
                            if (config.reverbWet > 0.005f) {
                                val feedback = (0.55f + config.reverbRoomSize * 0.32f).coerceIn(0.4f, 0.86f)
                                var wetSum = 0f
                                for (c in combDelays.indices) {
                                    val buf = combBuffers[ch][c]
                                    val idx = combIndices[ch][c]
                                    val delayed = buf[idx]
                                    buf[idx] = s * 0.35f + delayed * feedback
                                    combIndices[ch][c] = (idx + 1) % buf.size
                                    wetSum += delayed
                                }
                                wetSum /= combDelays.size
                                s = s * (1f - config.reverbWet) + wetSum * config.reverbWet
                            }

                            // 8. Fade In / Fade Out
                            if (fadeInFrames > 0 && globalFrame < fadeInFrames) {
                                s *= (globalFrame.toFloat() / fadeInFrames.toFloat()).coerceIn(0f, 1f)
                            }
                            if (fadeOutFrames > 0 && globalFrame > meta.totalFrames - fadeOutFrames) {
                                val rem = (meta.totalFrames - globalFrame).coerceAtLeast(0L)
                                s *= (rem.toFloat() / fadeOutFrames.toFloat()).coerceIn(0f, 1f)
                            }

                            // 9. Limiter Peak Protection
                            if (config.limiterEnabled && abs(s) > limiterCeilLin) {
                                val sign = if (s >= 0f) 1f else -1f
                                val over = abs(s) - limiterCeilLin
                                s = sign * (limiterCeilLin + over * 0.05f).coerceAtMost(limiterCeilLin)
                            }

                            s = s.coerceIn(-0.995f, 0.995f)
                            WavAudioCodec.encodeSampleNorm(
                                s,
                                meta.bitDepth,
                                outBuf,
                                f * outBytesPerFrame + ch * bytesPerSample
                            )
                            monoForLufs += s
                            sumSqTotal += s * s
                        }
                        monoForLufs /= outChannels
                        val kw = kHighPass.process(monoForLufs)
                        lufsWeightedSumSq += kw * kw
                    }
                    bos.write(outBuf, 0, toRead * outBytesPerFrame)
                    frameCursor += toRead
                    processedFrames += toRead
                    onProgress((frameCursor.toFloat() / meta.totalFrames.toFloat()) * 0.7f)
                }
            }
        }

        // Pass 2: Loudness Normalization to targetLufs + Limiter ceiling safety
        val targetLufs = config.targetLufs
        if (targetLufs != null && processedFrames > 0L) {
            val meanSquare = (lufsWeightedSumSq / processedFrames.toDouble()).coerceAtLeast(1e-12)
            val measuredLufs = (-0.691 + 10.0 * log10(meanSquare)).toFloat()
            val deltaDb = (targetLufs - measuredLufs).coerceIn(-18f, 18f)
            val normGain = 10.0.pow(deltaDb / 20.0).toFloat()

            applyGainAndLimiterStreaming(tempFile, destFile, normGain, limiterCeilLin) { p ->
                onProgress(0.7f + p * 0.3f)
            }
            tempFile.delete()
        } else {
            if (destFile.exists()) destFile.delete()
            tempFile.renameTo(destFile)
            onProgress(1f)
        }

        return analyzeAudio(destFile)
    }

    private fun applyGainAndLimiterStreaming(
        source: File,
        dest: File,
        gainLinear: Float,
        ceilingLinear: Float,
        onProgress: (Float) -> Unit
    ) {
        val meta = WavAudioCodec.parseMetadata(source) ?: return
        val bytesPerSample = (meta.bitDepth / 8).coerceAtLeast(1)
        val bytesPerFrame = meta.channels * bytesPerSample

        RandomAccessFile(source, "r").use { raf ->
            dest.outputStream().buffered(32 * 1024).use { bos ->
                bos.write(WavAudioCodec.buildHeaderBytes(meta.totalFrames * bytesPerFrame, meta.sampleRate, meta.channels, meta.bitDepth))
                raf.seek(meta.dataOffsetBytes)
                val chunkFrames = 4096
                val buf = ByteArray(chunkFrames * bytesPerFrame)
                var cursor = 0L
                while (cursor < meta.totalFrames) {
                    val toRead = min(chunkFrames.toLong(), meta.totalFrames - cursor).toInt()
                    raf.readFully(buf, 0, toRead * bytesPerFrame)
                    for (f in 0 until toRead) {
                        for (ch in 0 until meta.channels) {
                            val off = f * bytesPerFrame + ch * bytesPerSample
                            var s = WavAudioCodec.decodeSampleNorm(buf, off, meta.bitDepth) * gainLinear
                            if (abs(s) > ceilingLinear) {
                                s = if (s >= 0f) ceilingLinear else -ceilingLinear
                            }
                            WavAudioCodec.encodeSampleNorm(s, meta.bitDepth, buf, off)
                        }
                    }
                    bos.write(buf, 0, toRead * bytesPerFrame)
                    cursor += toRead
                    onProgress(cursor.toFloat() / meta.totalFrames.toFloat())
                }
            }
        }
    }

    fun analyzeAudio(file: File): AudioAnalysisMetrics? {
        val meta = WavAudioCodec.parseMetadata(file) ?: return null
        if (meta.totalFrames <= 0L) return null

        val bytesPerSample = (meta.bitDepth / 8).coerceAtLeast(1)
        val bytesPerFrame = meta.channels * bytesPerSample
        val lowFilter = BiquadFilter().apply { configureLowPass(meta.sampleRate, 250.0) }
        val midFilter = BiquadFilter().apply { configureBandPass(meta.sampleRate, 1500.0, 0.8) }
        val highFilter = BiquadFilter().apply { configureHighPass(meta.sampleRate, 4500.0) }
        val kFilter = BiquadFilter().apply { configureHighPass(meta.sampleRate, 60.0, 0.5) }

        var sumSq = 0.0
        var lufsSumSq = 0.0
        var peak = 0f
        var truePeak = 0f
        var prevMono = 0f
        var clipCount = 0
        var lowSq = 0.0
        var midSq = 0.0
        var highSq = 0.0
        var corrNum = 0.0
        var corrDenL = 0.0
        var corrDenR = 0.0

        val windowRmsList = mutableListOf<Float>()
        val framesPer100ms = (meta.sampleRate / 10).coerceAtLeast(1)
        var winSumSq = 0.0
        var winFrames = 0

        RandomAccessFile(file, "r").use { raf ->
            raf.seek(meta.dataOffsetBytes)
            val chunkFrames = 4096
            val buf = ByteArray(chunkFrames * bytesPerFrame)
            var cursor = 0L
            while (cursor < meta.totalFrames) {
                val toRead = min(chunkFrames.toLong(), meta.totalFrames - cursor).toInt()
                raf.readFully(buf, 0, toRead * bytesPerFrame)
                for (f in 0 until toRead) {
                    val left = WavAudioCodec.decodeSampleNorm(buf, f * bytesPerFrame, meta.bitDepth)
                    val right = if (meta.channels > 1) {
                        WavAudioCodec.decodeSampleNorm(buf, f * bytesPerFrame + bytesPerSample, meta.bitDepth)
                    } else left
                    val mono = (left + right) * 0.5f

                    val aL = abs(left)
                    val aR = abs(right)
                    val maxSample = max(aL, aR)
                    if (maxSample > peak) peak = maxSample
                    if (maxSample >= 0.992f) clipCount++

                    // 4x interpolated inter-sample true peak estimate
                    for (sub in 1..3) {
                        val interp = abs(prevMono + (mono - prevMono) * (sub / 4f))
                        if (interp > truePeak) truePeak = interp
                    }
                    if (maxSample > truePeak) truePeak = maxSample
                    prevMono = mono

                    sumSq += mono * mono
                    val kw = kFilter.process(mono)
                    lufsSumSq += kw * kw

                    val lBand = lowFilter.process(mono)
                    val mBand = midFilter.process(mono)
                    val hBand = highFilter.process(mono)
                    lowSq += lBand * lBand
                    midSq += mBand * mBand
                    highSq += hBand * hBand

                    corrNum += left * right
                    corrDenL += left * left
                    corrDenR += right * right

                    winSumSq += mono * mono
                    winFrames++
                    if (winFrames >= framesPer100ms) {
                        windowRmsList.add(sqrt((winSumSq / winFrames).coerceAtLeast(1e-12)).toFloat())
                        winSumSq = 0.0
                        winFrames = 0
                    }
                }
                cursor += toRead
            }
        }

        val total = meta.totalFrames.toDouble().coerceAtLeast(1.0)
        val rmsDb = (20.0 * log10(sqrt((sumSq / total).coerceAtLeast(1e-12)))).toFloat().coerceIn(-90f, 0f)
        val peakDb = (20.0 * log10(peak.toDouble().coerceAtLeast(1e-6))).toFloat().coerceIn(-90f, 0f)
        val truePeakDb = (20.0 * log10(truePeak.toDouble().coerceAtLeast(1e-6))).toFloat().coerceIn(-90f, 0f)
        val integratedLufs = (-0.691 + 10.0 * log10((lufsSumSq / total).coerceAtLeast(1e-12))).toFloat().coerceIn(-70f, 0f)

        val sortedWin = windowRmsList.sorted()
        val noiseLin = if (sortedWin.isNotEmpty()) sortedWin[(sortedWin.size * 0.1).toInt()] else 1e-4f
        val activeLin = if (sortedWin.isNotEmpty()) sortedWin[(sortedWin.size * 0.9).toInt()] else 1e-2f
        val noiseFloorDb = (20.0 * log10(noiseLin.toDouble().coerceAtLeast(1e-6))).toFloat().coerceIn(-90f, 0f)
        val activeDb = (20.0 * log10(activeLin.toDouble().coerceAtLeast(1e-6))).toFloat()
        val dynamicRangeDb = (activeDb - noiseFloorDb).coerceIn(0f, 60f)

        val corr = if (meta.channels == 1) 1f else {
            val den = sqrt(corrDenL * corrDenR).coerceAtLeast(1e-12)
            (corrNum / den).toFloat().coerceIn(-1f, 1f)
        }

        val silences = detectSilenceRegions(file, -45f, 400L)

        return AudioAnalysisMetrics(
            integratedLufs = integratedLufs,
            peakDb = peakDb,
            truePeakDb = truePeakDb,
            rmsDb = rmsDb,
            dynamicRangeDb = dynamicRangeDb,
            noiseFloorDb = noiseFloorDb,
            clippingSamples = clipCount,
            lowBandDb = (10.0 * log10((lowSq / total).coerceAtLeast(1e-12))).toFloat().coerceIn(-90f, 0f),
            midBandDb = (10.0 * log10((midSq / total).coerceAtLeast(1e-12))).toFloat().coerceIn(-90f, 0f),
            highBandDb = (10.0 * log10((highSq / total).coerceAtLeast(1e-12))).toFloat().coerceIn(-90f, 0f),
            stereoCorrelation = corr,
            silenceRegionsCount = silences.size,
            durationMs = meta.durationMs
        )
    }

    fun detectSilenceRegions(
        file: File,
        thresholdDb: Float = -45f,
        minDurationMs: Long = 350L
    ): List<SilenceRegion> {
        val meta = WavAudioCodec.parseMetadata(file) ?: return emptyList()
        val threshLin = 10.0.pow(thresholdDb / 20.0).toFloat()
        val stepFrames = (meta.sampleRate / 20).coerceAtLeast(1) // 50ms windows
        val regions = mutableListOf<SilenceRegion>()

        var silenceStartMs: Long? = null
        var framePos = 0L
        while (framePos < meta.totalFrames) {
            val (_, samples) = WavAudioCodec.readNormalizedWindow(file, framePos, stepFrames) ?: break
            if (samples.isEmpty()) break
            var sumSq = 0.0
            for (s in samples) sumSq += s * s
            val rms = sqrt((sumSq / samples.size).coerceAtLeast(1e-12)).toFloat()
            val curMs = (framePos * 1000L) / meta.sampleRate.coerceAtLeast(1)
            if (rms < threshLin) {
                if (silenceStartMs == null) silenceStartMs = curMs
            } else {
                val start = silenceStartMs
                if (start != null && curMs - start >= minDurationMs) {
                    regions.add(SilenceRegion(start, curMs))
                }
                silenceStartMs = null
            }
            framePos += samples.size
        }
        val tailStart = silenceStartMs
        if (tailStart != null && meta.durationMs - tailStart >= minDurationMs) {
            regions.add(SilenceRegion(tailStart, meta.durationMs))
        }
        return regions
    }

    private fun estimateNoiseFloorLinear(file: File, meta: com.example.audio.WavMetadata): Float {
        val stepFrames = (meta.sampleRate / 10).coerceAtLeast(1)
        val totalWindows = ((meta.totalFrames / stepFrames).toInt()).coerceIn(1, 60)
        val stride = max(1L, meta.totalFrames / totalWindows)
        val rmsValues = mutableListOf<Float>()
        for (i in 0 until totalWindows) {
            val pos = i * stride
            val (_, win) = WavAudioCodec.readNormalizedWindow(file, pos, min(stepFrames, 2048)) ?: continue
            if (win.isEmpty()) continue
            var sq = 0.0
            for (s in win) sq += s * s
            rmsValues.add(sqrt((sq / win.size).coerceAtLeast(1e-12)).toFloat())
        }
        if (rmsValues.isEmpty()) return 0.005f
        rmsValues.sort()
        return rmsValues[(rmsValues.size * 0.1).toInt()].coerceIn(0.0005f, 0.08f)
    }
}
