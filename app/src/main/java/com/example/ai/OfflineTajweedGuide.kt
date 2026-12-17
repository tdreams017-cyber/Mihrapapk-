package com.example.ai

data class TajweedObservation(
    val categoryAr: String,
    val categoryEn: String,
    val snippet: String,
    val ruleExplanationAr: String,
    val ruleExplanationEn: String,
    val referenceNote: String
)

data class TajweedModuleTopic(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val summaryAr: String,
    val summaryEn: String,
    val examples: List<String>
)

object OfflineTajweedGuide {

    val modules: List<TajweedModuleTopic> = listOf(
        TajweedModuleTopic(
            id = "noon_sakinah",
            titleAr = "أحكام النون الساكنة والتنوين",
            titleEn = "Noon Sakinah & Tanween",
            summaryAr = "تشمل الإظهار الحلقي (ء هـ ع ح غ خ)، والإدغام (يرملون: بغنة في ينمو، وبغير غنة في ل ر)، والإقلاب (عند الباء)، والإخفاء الحقيقي (15 حرفاً).",
            summaryEn = "Includes Izhar Halqi, Idgham (Yarmaloon with/without Ghunnah), Iqlab (before Ba), and Ikhfa Haqiqi (15 letters).",
            examples = listOf("مَنۡ ءَامَنَ (إظهار)", "مِن يَّقُولُ (إدغام بغنة)", "مِنۢ بَعۡدِ (إقلاب)", "مِن قَبۡلِ (إخفاء)")
        ),
        TajweedModuleTopic(
            id = "meem_sakinah",
            titleAr = "أحكام الميم الساكنة",
            titleEn = "Meem Sakinah Rules",
            summaryAr = "الإخفاء الشفوي عند الباء مع الغنة، وإدغام المثلين الصغير عند الميم، والإظهار الشفوي عند بقية الحروف (خاصة عند الواو والفاء).",
            summaryEn = "Ikhfa Shafawi before Ba, Idgham Mithlayn before Meem, and Izhar Shafawi before remaining letters.",
            examples = listOf("تَرۡمِيهِم بِحِجَارَةٍ (إخفاء شفوي)", "لَهُم مَّغۡفِرَةٌ (إدغام شفوي)", "هُمۡ فِيهَا (إظهار شفوي)")
        ),
        TajweedModuleTopic(
            id = "ghunnah",
            titleAr = "الغنة (النون والميم المشددتان)",
            titleEn = "Ghunnah (Nasalization)",
            summaryAr = "صوت لذيذ مركب في جسم النون والميم بمقدار حركتين، وأكمل ما يكون في المشددتين والمدغمتين بغنة.",
            summaryEn = "Two-count nasal resonance inherent in stressed Noon/Meem (نّ / مّ) and merged Ghunnah positions.",
            examples = listOf("إِنَّ", "ثُمَّ", "مِن نِّعۡمَةٍ")
        ),
        TajweedModuleTopic(
            id = "mudood",
            titleAr = "المدود",
            titleEn = "Mudood (Elongations)",
            summaryAr = "المد الطبيعي (حركتان)، والمد المتصل والمنفصل (4-5 حركات)، والمد اللازم الكلمي والحرفي (6 حركات)، والمد العارض للسكون (2/4/6).",
            summaryEn = "Natural Madd (2), Connected/Separated (4–5), Necessary Lazim (6), and Madd Arid lil-Sukoon (2/4/6).",
            examples = listOf("السَّمَآءِ (متصل)", "بِمَآ أُنزِلَ (منفصل)", "الضَّآلِّينَ (لازم)")
        ),
        TajweedModuleTopic(
            id = "qalqalah",
            titleAr = "القلقلة",
            titleEn = "Qalqalah (Echoing Bounce)",
            summaryAr = "اضطراب المخرج عند النطق بالحرف الساكن من حروف (ق ط ب ج د)، صغرى في وسط الكلمة وكبرى عند الوقف.",
            summaryEn = "Clear release bounce on quiescent letters (ق ط ب ج د); minor mid-word, major upon stopping.",
            examples = listOf("يَقۡطَعُونَ (صغرى)", "ٱلۡفَلَقِ (كبرى عند الوقف)", "مُحِيطٌ (كبرى)")
        ),
        TajweedModuleTopic(
            id = "makharij_sifat",
            titleAr = "مخارج الحروف وصفاتها",
            titleEn = "Articulation Points & Attributes",
            summaryAr = "المخارج العامة الخمسة: الجوف، الحلق، اللسان، الشفتان، الخيشوم. والصفات: التفخيم والترقيق، الهمس والجهر، الشدة والرخاوة.",
            summaryEn = "Five articulation regions (Jawf, Throat, Tongue, Lips, Nasal) and attributes (Tafkheem, Tarqeeq, Hams, Jahr).",
            examples = listOf("خص ضغط قظ (استعلاء وتفخيم)", "فحثه شخص سكت (همس)")
        ),
        TajweedModuleTopic(
            id = "waqf_ibtida",
            titleAr = "الوقف والابتداء",
            titleEn = "Stopping & Starting (Waqf/Ibtida)",
            summaryAr = "رموز ضبط المصحف: مـ (وقف لازم)، قلي (الوقف أولى)، ج (جائز)، صلي (الوصل أولى)، لا (لا تقف)، ۛ ۛ (تعانق).",
            summaryEn = "Uthmani pause marks: مـ (Obligatory), قلي (Pause preferred), ج (Permissible), صلي (Continue preferred), لا (Avoid pause).",
            examples = listOf("ذَٰلِكَ ٱلۡكِتَٰبُ لَا رَيۡبَۛ فِيهِۛ (تعانق)", "إِنَّمَا يَسۡتَجِيبُ ٱلَّذِينَ يَسۡمَعُونَۘ (لازم)")
        )
    )

    /**
     * Scans verified Uthmani text to highlight real Tajweed & Waqf positions for pre-recording or post-recording review.
     */
    fun scanUthmaniTextForTajweed(uthmaniText: String): List<TajweedObservation> {
        val observations = mutableListOf<TajweedObservation>()
        val words = uthmaniText.split(Regex("\\s+")).filter { it.isNotBlank() }

        val idghamLetters = setOf('ي', 'ر', 'م', 'ل', 'و', 'ن')
        val izharLetters = setOf('ء', 'أ', 'إ', 'آ', 'ه', 'ع', 'ح', 'غ', 'خ')
        val qalqalahLetters = setOf('ق', 'ط', 'ب', 'ج', 'د')
        val sukunChars = setOf('\u0652', '\u06E1') // standard sukun & Uthmani ras al-kha

        for (idx in words.indices) {
            val w = words[idx]
            val nextWord = words.getOrNull(idx + 1)

            // Madd markers (~ \u0653)
            if (w.contains('\u0653')) {
                observations.add(
                    TajweedObservation(
                        categoryAr = "مد فرعي",
                        categoryEn = "Secondary Madd",
                        snippet = w,
                        ruleExplanationAr = "تحقق من إتمام مقدار المد (4-6 حركات حسب نوع المد المتصل/المنفصل/اللازم).",
                        ruleExplanationEn = "Verify full Madd elongation (4–6 counts depending on Muttasil/Munfasil/Lazim).",
                        referenceNote = "علم التجويد — باب المد والقصر"
                    )
                )
            }

            // Stressed Noon or Meem (Ghunnah)
            if (w.contains("ن\u0651") || w.contains("م\u0651")) {
                observations.add(
                    TajweedObservation(
                        categoryAr = "غنة أكمل ما تكون",
                        categoryEn = "Stressed Ghunnah",
                        snippet = w,
                        ruleExplanationAr = "نون أو ميم مشددة: أظهر الغنة بمقدار حركتين بوضوح من الخيشوم.",
                        ruleExplanationEn = "Shaddah on Noon/Meem: hold clear 2-count nasal Ghunnah.",
                        referenceNote = "أحكام النون والميم المشددتين"
                    )
                )
            }

            // Qalqalah detection
            for (cIdx in 0 until w.length - 1) {
                if (w[cIdx] in qalqalahLetters && w[cIdx + 1] in sukunChars) {
                    observations.add(
                        TajweedObservation(
                            categoryAr = "قلقلة",
                            categoryEn = "Qalqalah",
                            snippet = w,
                            ruleExplanationAr = "حرف (${w[cIdx]}) ساكن: طبّق القلقلة بوضوح دون مزجها بحركة.",
                            ruleExplanationEn = "Quiescent (${w[cIdx]}): apply crisp Qalqalah without vowel coloration.",
                            referenceNote = "باب صفات الحروف — القلقلة"
                        )
                    )
                    break
                }
            }

            // Waqf marks
            val waqfMarks = listOf('\u06D6' to "صلي", '\u06D7' to "قلي", '\u06D8' to "مـ (وقف لازم)", '\u06DA' to "ج", '\u06DB' to "تعانق")
            for ((mark, label) in waqfMarks) {
                if (w.contains(mark)) {
                    observations.add(
                        TajweedObservation(
                            categoryAr = "علامة وقف ($label)",
                            categoryEn = "Waqf Mark ($label)",
                            snippet = w,
                            ruleExplanationAr = "انتبه لموضع الوقف والابتداء عند علامة ($label) للحفاظ على تمام المعنى.",
                            ruleExplanationEn = "Observe pause/continuation guidance ($label) to preserve Quranic meaning.",
                            referenceNote = "علم الوقف والابتداء"
                        )
                    )
                }
            }

            // Noon Sakinah / Tanween across word boundary
            val hasTanween = w.any { it == '\u064B' || it == '\u064C' || it == '\u064D' }
            val endsWithNoonSakin = w.endsWith("ن\u06E1") || w.endsWith("ن\u0652") || w.endsWith("ن")
            if ((hasTanween || endsWithNoonSakin) && nextWord != null) {
                val firstNext = nextWord.firstOrNull { it in '\u0621'..'\u064A' }
                if (firstNext != null) {
                    val rule = when {
                        firstNext in izharLetters -> "إظهار حلقي"
                        firstNext in idghamLetters -> "إدغام"
                        firstNext == 'ب' -> "إقلاب"
                        else -> "إخفاء حقيقي"
                    }
                    observations.add(
                        TajweedObservation(
                            categoryAr = "حكم النون الساكنة/التنوين ($rule)",
                            categoryEn = "Noon Sakinah / Tanween ($rule)",
                            snippet = "$w $nextWord",
                            ruleExplanationAr = "التقاء النون الساكنة أو التنوين بحرف ($firstNext) يقتضي حكم: $rule.",
                            ruleExplanationEn = "Noon Sakinah/Tanween followed by ($firstNext) requires: $rule.",
                            referenceNote = "تحفة الأطفال — أحكام النون الساكنة والتنوين"
                        )
                    )
                }
            }

            // Meem Sakinah across word boundary
            val endsWithMeemSakin = w.endsWith("م\u06E1") || w.endsWith("م\u0652")
            if (endsWithMeemSakin && nextWord != null) {
                val firstNext = nextWord.firstOrNull { it in '\u0621'..'\u064A' }
                if (firstNext != null) {
                    val rule = when (firstNext) {
                        'ب' -> "إخفاء شفوي"
                        'م' -> "إدغام مثلين صغير"
                        else -> "إظهار شفوي"
                    }
                    observations.add(
                        TajweedObservation(
                            categoryAr = "حكم الميم الساكنة ($rule)",
                            categoryEn = "Meem Sakinah ($rule)",
                            snippet = "$w $nextWord",
                            ruleExplanationAr = "التقاء الميم الساكنة بحرف ($firstNext) يقتضي حكم: $rule.",
                            ruleExplanationEn = "Meem Sakinah followed by ($firstNext) requires: $rule.",
                            referenceNote = "تحفة الأطفال — أحكام الميم الساكنة"
                        )
                    )
                }
            }

            if (observations.size >= 24) break
        }
        return observations
    }
}
