package com.example.dsp

import com.example.audio.WavAudioCodec
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class SpectrumAnalysisResult(
    val spectrumBandsDb: List<Float>,
    val spectrogramColumns: List<List<Float>>,
    val peakFrequencyHz: Float,
    val dominantHarmonicHz: Float,
    val noiseFloorDb: Float,
    val clippingZoneSeconds: List<Float>
)

data class RoomEnvironmentReport(
    val noiseFloorDb: Float,
    val peakHumHz: Float?,
    val hasContinuousHum: Boolean,
    val hasLowVibrationRumble: Boolean,
    val hasClippingDistortion: Boolean,
    val approximateDecaySec: Float?,
    val qualityScore: Int, // 0..100
    val ratingLabelAr: String,
    val ratingLabelEn: String,
    val issuesAr: List<String>,
    val issuesEn: List<String>,
    val recommendationsAr: List<String>,
    val recommendationsEn: List<String>,
    val measurementHonestyNoteAr: String,
    val measurementHonestyNoteEn: String
)

object SpectrumAndRoomAnalyzer {

    fun analyzeFileSpectrum(file: File): SpectrumAnalysisResult? {
        val meta = WavAudioCodec.parseMetadata(file) ?: return null
        if (meta.totalFrames <= 0L) return null

        val fftSize = 1024
        val bandCount = 64
        val colsCount = 32
        val specBandsAccum = DoubleArray(bandCount)
        val spectrogram = mutableListOf<List<Float>>()

        val step = max(fftSize.toLong(), meta.totalFrames / colsCount)
        val fullBandAccum = DoubleArray(fftSize / 2)
        var validCols = 0

        for (c in 0 until colsCount) {
            val start = (c * step).coerceAtMost((meta.totalFrames - 1).coerceAtLeast(0L))
            val (_, win) = WavAudioCodec.readNormalizedWindow(file, start, fftSize) ?: continue
            if (win.isEmpty()) continue
            val padded = FloatArray(fftSize)
            win.copyInto(padded, 0, 0, min(win.size, fftSize))
            val mags = computeFftMagnitudes(padded)
            for (k in mags.indices) fullBandAccum[k] += mags[k]
            validCols++

            val colBins = List(32) { b ->
                val binStart = 1 + (b * (mags.size - 2)) / 32
                val binEnd = max(binStart + 1, 1 + ((b + 1) * (mags.size - 2)) / 32)
                var maxM = 0.0
                for (k in binStart until min(binEnd, mags.size)) {
                    if (mags[k] > maxM) maxM = mags[k]
                }
                val db = (20.0 * log10(maxM.coerceAtLeast(1e-5))).toFloat()
                ((db + 75f) / 75f).coerceIn(0f, 1f)
            }
            spectrogram.add(colBins)
        }

        val denom = validCols.coerceAtLeast(1)
        var peakBin = 1
        var peakVal = 0.0
        for (k in 1 until fullBandAccum.size) {
            val avg = fullBandAccum[k] / denom
            if (avg > peakVal) {
                peakVal = avg
                peakBin = k
            }
        }
        val peakFreqHz = (peakBin.toFloat() * meta.sampleRate) / fftSize.toFloat()
        val harmonicHz = peakFreqHz * 2f

        val bandsDb = List(bandCount) { b ->
            val binStart = 1 + (b * (fullBandAccum.size - 2)) / bandCount
            val binEnd = max(binStart + 1, 1 + ((b + 1) * (fullBandAccum.size - 2)) / bandCount)
            var sum = 0.0
            for (k in binStart until min(binEnd, fullBandAccum.size)) {
                sum += (fullBandAccum[k] / denom)
            }
            val avg = sum / (binEnd - binStart).coerceAtLeast(1)
            (20.0 * log10(avg.coerceAtLeast(1e-5))).toFloat().coerceIn(-80f, 0f)
        }

        // Scan for clipping zones
        val clipTimes = mutableListOf<Float>()
        val probeFrames = (meta.sampleRate / 2).coerceAtLeast(1)
        var pos = 0L
        while (pos < meta.totalFrames && clipTimes.size < 16) {
            val (_, chunk) = WavAudioCodec.readNormalizedWindow(file, pos, min(probeFrames, 4096)) ?: break
            if (chunk.any { abs(it) >= 0.992f }) {
                clipTimes.add(pos.toFloat() / meta.sampleRate.toFloat())
            }
            pos += probeFrames
        }

        val analysis = AudioDspEngine.analyzeAudio(file)
        return SpectrumAnalysisResult(
            spectrumBandsDb = bandsDb,
            spectrogramColumns = spectrogram,
            peakFrequencyHz = peakFreqHz,
            dominantHarmonicHz = harmonicHz,
            noiseFloorDb = analysis?.noiseFloorDb ?: -60f,
            clippingZoneSeconds = clipTimes
        )
    }

    /**
     * Analyzes a short room-check WAV sample.
     * Transparently marks hardware limitations for phone-based acoustic estimation.
     */
    fun analyzeRoomSample(roomSampleFile: File): RoomEnvironmentReport? {
        val meta = WavAudioCodec.parseMetadata(roomSampleFile) ?: return null
        val analysis = AudioDspEngine.analyzeAudio(roomSampleFile) ?: return null
        val spectrum = analyzeFileSpectrum(roomSampleFile) ?: return null

        val noiseFloorDb = analysis.noiseFloorDb
        val hasClip = analysis.clippingSamples > 0

        // Check low-frequency rumble (< 90 Hz excess vs mid band)
        val hasRumble = analysis.lowBandDb > analysis.midBandDb + 6f && analysis.lowBandDb > -42f

        // Check narrowband continuous hum (e.g. 50/60 Hz AC or fan harmonic peak)
        val peakHz = spectrum.peakFrequencyHz
        val peakDb = spectrum.spectrumBandsDb.maxOrNull() ?: -80f
        val medianDb = spectrum.spectrumBandsDb.sorted().let { it[it.size / 2] }
        val hasHum = (peakDb - medianDb) > 12f && peakHz in 45f..420f

        // Estimate approximate decay only if a sharp transient (> -18 dBFS) followed by quiet tail exists
        val decayEstimate = estimateApproximateDecay(roomSampleFile, meta.sampleRate, meta.totalFrames)

        var score = 100
        val issuesAr = mutableListOf<String>()
        val issuesEn = mutableListOf<String>()
        val recsAr = mutableListOf<String>()
        val recsEn = mutableListOf<String>()

        if (noiseFloorDb > -40f) {
            score -= 35
            issuesAr.add("ضوضاء محيطة مرتفعة (${String.format("%.1f", noiseFloorDb)} dBFS)")
            issuesEn.add("High ambient noise floor (${String.format("%.1f", noiseFloorDb)} dBFS)")
            recsAr.add("أغلق أجهزة التكييف والمراوح والنوافذ أو انتقل لغرفة مبطنة.")
            recsEn.add("Turn off AC/fans, close windows, or move to a softer furnished room.")
        } else if (noiseFloorDb > -50f) {
            score -= 18
            issuesAr.add("ضوضاء خلفية متوسطة (${String.format("%.1f", noiseFloorDb)} dBFS)")
            issuesEn.add("Moderate background noise (${String.format("%.1f", noiseFloorDb)} dBFS)")
            recsAr.add("استخدم أداة تقليل الضوضاء الخفيفة في مختبر DSP واقترب من الميكروفون (15-20 سم).")
            recsEn.add("Use gentle noise reduction in DSP Lab and keep mic distance 15–20 cm.")
        }

        if (hasHum) {
            score -= 15
            issuesAr.add("رصد طنين مستمر قرب ${peakHz.toInt()} هرتز")
            issuesEn.add("Continuous hum detected near ${peakHz.toInt()} Hz")
            recsAr.add("ابتعد عن المحولات الكهربائية والإضاءة أو فعّل مرشح الترددات المنخفضة 80 Hz.")
            recsEn.add("Move away from power adapters/dimmers and enable the 80 Hz high-pass filter.")
        }

        if (hasRumble) {
            score -= 12
            issuesAr.add("اهتزازات منخفضة التردد عبر سطح المكتب")
            issuesEn.add("Low-frequency desk/stand vibration rumble")
            recsAr.add("ضع الميكروفون على حامل معزول أو وسادة ماصة للاهتزاز.")
            recsEn.add("Mount the mic on a shock mount or place a foam pad under the stand.")
        }

        if (hasClip) {
            score -= 20
            issuesAr.add("تشويه رقمي (Clipping) أثناء الاختبار")
            issuesEn.add("Digital clipping detected during room test")
            recsAr.add("اخفض كسب الإدخال (Input Gain) قبل بدء التلاوة.")
            recsEn.add("Lower Input Gain before beginning recitation.")
        }

        if (decayEstimate != null && decayEstimate > 0.65f) {
            score -= 15
            issuesAr.add("صدى غرفة ملحوظ (~${String.format("%.2f", decayEstimate)} ث)")
            issuesEn.add("Noticeable room reflection decay (~${String.format("%.2f", decayEstimate)} s)")
            recsAr.add("سجل أمام ستائر ثقيلة أو خزانة ملابس مفتوحة لتشتيت الانعكاسات.")
            recsEn.add("Record facing heavy curtains or an open wardrobe to absorb reflections.")
        }

        if (recsAr.isEmpty()) {
            recsAr.add("بيئة الغرفة هادئة ومناسبة لتسجيل التلاوة باحترافية.")
            recsEn.add("Room environment is quiet and well-suited for clean Quran recitation.")
        }

        score = score.coerceIn(10, 100)
        val (ratingAr, ratingEn) = when {
            score >= 82 -> "ممتازة للاستوديو" to "Studio Grade"
            score >= 62 -> "جيدة مع تنقية خفيفة" to "Good (Light DSP Recommended)"
            else -> "تحتاج معالجة بيئية" to "Needs Acoustic Improvement"
        }

        return RoomEnvironmentReport(
            noiseFloorDb = noiseFloorDb,
            peakHumHz = if (hasHum) peakHz else null,
            hasContinuousHum = hasHum,
            hasLowVibrationRumble = hasRumble,
            hasClippingDistortion = hasClip,
            approximateDecaySec = decayEstimate,
            qualityScore = score,
            ratingLabelAr = ratingAr,
            ratingLabelEn = ratingEn,
            issuesAr = issuesAr,
            issuesEn = issuesEn,
            recommendationsAr = recsAr,
            recommendationsEn = recsEn,
            measurementHonestyNoteAr = "تنبيه تقني: قياسات الهاتف تعتمد على استجابة ميكروفون الجهاز وليست بديلاً عن ميكروفون قياس معايَر (SPL/RT60).",
            measurementHonestyNoteEn = "Technical note: Phone measurements reflect device mic response and are approximate estimates, not calibrated acoustic lab RT60/SPL instruments."
        )
    }

    private fun estimateApproximateDecay(file: File, sampleRate: Int, totalFrames: Long): Float? {
        val windowFrames = (sampleRate / 20).coerceAtLeast(1) // 50ms
        val envs = mutableListOf<Float>()
        var pos = 0L
        while (pos < totalFrames) {
            val (_, win) = WavAudioCodec.readNormalizedWindow(file, pos, windowFrames) ?: break
            if (win.isEmpty()) break
            var maxA = 0f
            for (s in win) if (abs(s) > maxA) maxA = abs(s)
            envs.add(20f * log10(maxA.coerceAtLeast(1e-5f)))
            pos += windowFrames
        }
        val peakIdx = envs.indices.maxByOrNull { envs[it] } ?: return null
        val peakDb = envs[peakIdx]
        if (peakDb < -22f) return null // No clap/impulse transient in sample
        val targetDb = peakDb - 25f
        for (i in (peakIdx + 1) until envs.size) {
            if (envs[i] <= targetDb) {
                val dt = (i - peakIdx) * 0.05f
                return (dt * 2.4f).coerceIn(0.1f, 2.5f)
            }
        }
        return null
    }

    fun computeFftMagnitudes(samples: FloatArray): DoubleArray {
        val n = samples.size
        // Radix-2 iterative Cooley-Tukey FFT
        val real = DoubleArray(n)
        val imag = DoubleArray(n)
        for (i in 0 until n) {
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            real[i] = samples[i] * hann
        }

        var j = 0
        for (i in 0 until n) {
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
            var m = n shr 1
            while (m >= 1 && j >= m) {
                j -= m
                m = m shr 1
            }
            j += m
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = real[i + k]
                    val uIm = imag[i + k]
                    val vRe = real[i + k + len / 2] * wRe - imag[i + k + len / 2] * wIm
                    val vIm = real[i + k + len / 2] * wIm + imag[i + k + len / 2] * wRe
                    real[i + k] = uRe + vRe
                    imag[i + k] = uIm + vIm
                    real[i + k + len / 2] = uRe - vRe
                    imag[i + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }

        val half = n / 2
        return DoubleArray(half) { k ->
            sqrt(real[k] * real[k] + imag[k] * imag[k]) / (n / 2.0)
        }
    }
}
