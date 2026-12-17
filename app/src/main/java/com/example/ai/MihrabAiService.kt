package com.example.ai

import android.util.Log
import com.example.audio.WavAudioCodec
import com.example.data.quran.QuranRepository
import com.example.data.quran.QuranSurah
import com.example.dsp.AudioDspEngine
import com.example.dsp.DspConfig
import com.example.dsp.MasteringPresets
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File

private const val TAG = "MihrabQuranAi"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class QuranAiReviewResult(
    val detectedSurah: String,
    val detectedAyahRange: String,
    val wordMatchSummary: String,
    val unclearSegments: List<String>,
    val suspectedDeviations: List<String>,
    val certaintyClassification: String, // CONFIRMED_BY_REFERENCE / NEEDS_REVIEW / UNCERTAIN_AUDIO
    val tajweedFeedback: String,
    val acousticNotes: String,
    val disclaimer: String,
    val usedCloudAi: Boolean
)

sealed interface StudioAssistantAction {
    data class ApplyPreset(val presetName: String, val config: DspConfig) : StudioAssistantAction
    data class OpenProjectBySurah(val surahNumber: Int) : StudioAssistantAction
    data object ShowIncompleteSurahs : StudioAssistantAction
    data object OpenSpectrum : StudioAssistantAction
    data object CompareOriginalVsProcessed : StudioAssistantAction
    data object CheckMushafIntegrity : StudioAssistantAction
    data object GenerateSessionReport : StudioAssistantAction
    data object AnalyzeCurrentTake : StudioAssistantAction
    data class TextResponseOnly(val reply: String) : StudioAssistantAction
}

class MihrabAiService {

    private val reviewSchema = Schema.obj(
        properties = mapOf(
            "detectedSurah" to Schema.string("Likely Surah name in Arabic and number"),
            "detectedAyahRange" to Schema.string("Detected Ayah range e.g. 1-7"),
            "wordMatchSummary" to Schema.string("Comparison summary against the verified Uthmani text provided"),
            "unclearSegments" to Schema.array(Schema.string(), "Timestamps or phrases that sound acoustically unclear"),
            "suspectedDeviations" to Schema.array(Schema.string(), "Words/positions needing human reciter/reviewer check with timestamps"),
            "certaintyClassification" to Schema.enumeration(
                listOf("CONFIRMED_BY_REFERENCE", "NEEDS_REVIEW", "UNCERTAIN_AUDIO"),
                "Distinguish confirmed mismatch vs needs review vs ASR uncertainty"
            ),
            "tajweedFeedback" to Schema.string("Advisory Tajweed observations citing classical rules"),
            "acousticNotes" to Schema.string("Recording clarity, noise, clipping, or breath notes")
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are MIHRAB QURAN AI, a specialized Quranic recitation review assistant inside Mihrab Studio.
            STRICT RULES (NON-NEGOTIABLE):
            1. NEVER invent, alter, or regenerate Quranic verses. Compare strictly against the verified Uthmani reference text provided in the prompt.
            2. NEVER declare automatic speech recognition as a final authoritative Tajweed ruling. Always distinguish clearly between:
               - CONFIRMED_BY_REFERENCE (clear text divergence against verified Uthmani script)
               - NEEDS_REVIEW (possible pronunciation/Tajweed item requiring human scholar/reciter review)
               - UNCERTAIN_AUDIO (low audio clarity or ASR uncertainty)
            3. NEVER claim accuracy beyond what the audio signal supports.
            4. Respond in clear, respectful Arabic (with technical terms when helpful).
            """.trimIndent()
        )
    }

    private fun buildReviewConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = reviewSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryReviewModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildReviewConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackReviewModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildReviewConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Reviews a recording against verified Uthmani text.
     * Cloud AI is invoked ONLY when [cloudConsentGranted] is true.
     * Otherwise performs authentic offline DSP acoustic check + Uthmani Tajweed guide scan.
     */
    suspend fun reviewRecitation(
        audioFile: File,
        expectedSurah: QuranSurah,
        ayahFrom: Int,
        ayahTo: Int,
        uthmaniReferenceText: String,
        cloudConsentGranted: Boolean
    ): QuranAiReviewResult {
        val acoustic = AudioDspEngine.analyzeAudio(audioFile)
        val acousticSummary = if (acoustic != null) {
            "الجهارة: ${String.format("%.1f", acoustic.integratedLufs)} LUFS | الذروة: ${String.format("%.1f", acoustic.peakDb)} dBFS | الضوضاء: ${String.format("%.1f", acoustic.noiseFloorDb)} dBFS | عينات التشويش: ${acoustic.clippingSamples}"
        } else {
            "تعذر قراءة خصائص الصوت."
        }

        val offlineRules = OfflineTajweedGuide.scanUthmaniTextForTajweed(uthmaniReferenceText)
        val offlineTajweedSummary = offlineRules.take(8).joinToString("\n") {
            "• [${it.categoryAr}] ${it.snippet}: ${it.ruleExplanationAr}"
        }

        if (!cloudConsentGranted) {
            return QuranAiReviewResult(
                detectedSurah = "${expectedSurah.arabicName} (${expectedSurah.number})",
                detectedAyahRange = "$ayahFrom - $ayahTo",
                wordMatchSummary = "الوضع المحلي (دون إرسال للسحابة): تم التحقق من جودة الصوت واستخراج مواضع التجويد من النص العثماني الموثوق. لمطابقة الألفاظ سمعياً، فعّل الذكاء الاصطناعي السحابي بموافقتك من الإعدادات.",
                unclearSegments = if ((acoustic?.clippingSamples ?: 0) > 0) {
                    listOf("توجد ${acoustic?.clippingSamples} عينة مشوهة (Clipping) يُنصح بمراجعتها")
                } else emptyList(),
                suspectedDeviations = listOf("تحتاج مطابقة سمعية بشرية أو تفعيل الذكاء الاصطناعي السحابي الاختياري"),
                certaintyClassification = "NEEDS_REVIEW",
                tajweedFeedback = offlineTajweedSummary.ifBlank { "راجع أحكام الغنة والمدود والوقف في النص العثماني المرفق." },
                acousticNotes = acousticSummary,
                disclaimer = "التحليل الآلي أداة مساعدة للمراجعة فقط، والمرجع المعتمد لإجازة التلاوة هو المراجع القرآني المختص.",
                usedCloudAi = false
            )
        }

        // Enforce < 15 MB inline media limit per Firebase AI Logic contract
        val fileBytes = if (audioFile.length() <= 15L * 1024L * 1024L) {
            audioFile.readBytes()
        } else {
            // Take first ~90 seconds 16-bit mono slice if recording is very long
            val meta = WavAudioCodec.parseMetadata(audioFile)
            val maxFrames = ((meta?.sampleRate ?: 48000) * 90).coerceAtLeast(48000)
            val (_, slice) = WavAudioCodec.readNormalizedWindow(audioFile, 0L, maxFrames)
                ?: throw IllegalStateException("Unable to read audio slice")
            val tmpSlice = File.createTempFile("ai_slice", ".wav")
            try {
                WavAudioCodec.writeMonoFloatTo16BitWav(slice, meta?.sampleRate ?: 48000, tmpSlice)
                tmpSlice.readBytes()
            } finally {
                tmpSlice.delete()
            }
        }

        val prompt = content {
            inlineData(fileBytes, "audio/wav")
            text(
                """
                حلل هذه التلاوة القرآنية مقارنة بالنص العثماني الموثوق التالي:
                السورة المتوقعة: ${expectedSurah.arabicName} (رقم ${expectedSurah.number})
                نطاق الآيات: $ayahFrom إلى $ayahTo
                النص العثماني الموثوق:
                $uthmaniReferenceText

                المعطيات الصوتية المقاسة محلياً:
                $acousticSummary

                اذكر التوقيت التقريبي (mm:ss) لأي موضع غير واضح أو محتمل للمراجعة، وميّز بدقة بين الخطأ المؤكد والاحتمال وعدم اليقين الصوتي.
                """.trimIndent()
            )
        }

        val jsonStr = runWithFallback(primaryReviewModel, fallbackReviewModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        if (jsonStr.isBlank()) {
            throw IllegalStateException("Cloud AI returned an empty response.")
        }

        val json = JSONObject(jsonStr)
        val unclearArr = json.optJSONArray("unclearSegments")
        val unclearList = List(unclearArr?.length() ?: 0) { unclearArr!!.getString(it) }
        val devArr = json.optJSONArray("suspectedDeviations")
        val devList = List(devArr?.length() ?: 0) { devArr!!.getString(it) }

        return QuranAiReviewResult(
            detectedSurah = json.optString("detectedSurah", expectedSurah.arabicName),
            detectedAyahRange = json.optString("detectedAyahRange", "$ayahFrom-$ayahTo"),
            wordMatchSummary = json.optString("wordMatchSummary", ""),
            unclearSegments = unclearList,
            suspectedDeviations = devList,
            certaintyClassification = json.optString("certaintyClassification", "NEEDS_REVIEW"),
            tajweedFeedback = json.optString("tajweedFeedback", offlineTajweedSummary),
            acousticNotes = json.optString("acousticNotes", acousticSummary),
            disclaimer = "مخرجات الذكاء الاصطناعي استرشادية للمراجعة فقط ولا تُعد حكماً نهائياً بصحة التجويد.",
            usedCloudAi = true
        )
    }

    /**
     * Parses Arabic/English studio assistant commands deterministically for non-destructive execution,
     * with optional Gemini enrichment when Cloud AI consent is enabled.
     */
    suspend fun interpretStudioCommand(
        command: String,
        surahs: List<QuranSurah>,
        cloudConsentGranted: Boolean
    ): StudioAssistantAction {
        val norm = QuranRepository.normalizeArabicForSearch(command).lowercase()

        if (norm.contains("حلل") || norm.contains("analyz")) {
            return StudioAssistantAction.AnalyzeCurrentTake
        }
        if (norm.contains("نظف") || norm.contains("ضوضاء") || norm.contains("noise") || norm.contains("clean")) {
            return StudioAssistantAction.ApplyPreset(
                "تنظيف الضوضاء وتنقية التلاوة",
                DspConfig(noiseReductionStrength = 0.45f, popFilterEnabled = true, deClickEnabled = true, reverbWet = 0f)
            )
        }
        if (norm.contains("موجة") || norm.contains("تشويش") || norm.contains("طيف") || norm.contains("clip") || norm.contains("wave") || norm.contains("spectrum")) {
            return StudioAssistantAction.OpenSpectrum
        }
        if (norm.contains("ارشيفي") || norm.contains("أرشيف") || norm.contains("archive")) {
            return StudioAssistantAction.ApplyPreset(
                "Quran Archive Master",
                MasteringPresets.templates.first().config
            )
        }
        if (norm.contains("غير المكتمل") || norm.contains("incomplete") || norm.contains("ناقص")) {
            return StudioAssistantAction.ShowIncompleteSurahs
        }
        if (norm.contains("افحص") || norm.contains("المصحف") || norm.contains("mushaf") || norm.contains("check")) {
            return StudioAssistantAction.CheckMushafIntegrity
        }
        if (norm.contains("تقرير") || norm.contains("report")) {
            return StudioAssistantAction.GenerateSessionReport
        }
        if (norm.contains("قارن") || norm.contains("compare") || norm.contains("الأصلية")) {
            return StudioAssistantAction.CompareOriginalVsProcessed
        }
        if (norm.contains("افتح") || norm.contains("سورة") || norm.contains("open") || norm.contains("surah")) {
            val matched = surahs.firstOrNull { s ->
                val sName = QuranRepository.normalizeArabicForSearch(s.arabicName).removePrefix("سوره ").trim()
                norm.contains(sName) || norm.contains(s.englishName.lowercase())
            }
            if (matched != null) {
                return StudioAssistantAction.OpenProjectBySurah(matched.number)
            }
        }

        if (!cloudConsentGranted) {
            return StudioAssistantAction.TextResponseOnly(
                "يمكنني تنفيذ أوامر مثل: «حلل هذا التسجيل»، «نظف الضوضاء»، «اكتشف مواضع التشويش»، «جهز نسخة أرشيفية»، «افتح مشروع سورة البقرة»، «اعرض السور غير المكتملة»، «أنشئ تقريراً للجلسة»، «قارن النسخة الأصلية بالنسخة المعالجة»، «افحص ملفات المصحف الصوتي»."
            )
        }

        val reply = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(
                "أنت مساعد هندسة صوتية قرآنية داخل استوديو مِحْرَاب. أجب بإيجاز عملي على طلب المهندس دون تنفيذ أي حذف: $command"
            ).collect { chunk -> sb.append(chunk.text.orEmpty()) }
            sb.toString()
        }
        return StudioAssistantAction.TextResponseOnly(reply.ifBlank { "لم تتضح الاستجابة السحابية." })
    }
}
