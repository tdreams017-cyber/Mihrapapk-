package com.example.dsp

data class MasteringTemplate(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val descriptionAr: String,
    val descriptionEn: String,
    val config: DspConfig
)

object MasteringPresets {

    val templates: List<MasteringTemplate> = listOf(
        MasteringTemplate(
            id = "archive_master",
            nameAr = "أرشفة قرآنية نقية (Quran Archive Master)",
            nameEn = "Quran Archive Master",
            descriptionAr = "معالجة فائقة التحفظ تحافظ على ديناميكية صوت القارئ الكاملة دون تلوين (-18 LUFS).",
            descriptionEn = "Ultra-conservative archival mastering preserving full natural voice dynamics (-18 LUFS).",
            config = DspConfig(
                noiseReductionStrength = 0.15f,
                eqBands = listOf(
                    EqBandParam(80f, -1.5f, 0.8f),
                    EqBandParam(220f, 0.0f, 1.0f),
                    EqBandParam(650f, 0.0f, 1.0f),
                    EqBandParam(2000f, 0.5f, 1.0f),
                    EqBandParam(5500f, 0.0f, 1.1f),
                    EqBandParam(10000f, 0.0f, 0.9f)
                ),
                compEnabled = true,
                compThresholdDb = -24f,
                compRatio = 1.6f,
                compAttackMs = 25f,
                compReleaseMs = 240f,
                compMakeupDb = 1.0f,
                limiterEnabled = true,
                limiterCeilingDb = -1.5f,
                deEsserStrength = 0.15f,
                reverbWet = 0f,
                deClickEnabled = true,
                popFilterEnabled = true,
                targetLufs = -18.0f
            )
        ),
        MasteringTemplate(
            id = "hq_listening",
            nameAr = "استماع عالي الدقة (High Quality Listening)",
            nameEn = "High Quality Listening",
            descriptionAr = "توازن دافئ ووضوح حروف لطيف مع مدى ديناميكي مريح لسماعات الرأس (-16 LUFS).",
            descriptionEn = "Warm tonal balance and gentle consonant clarity tailored for high-fidelity headphones (-16 LUFS).",
            config = DspConfig(
                noiseReductionStrength = 0.25f,
                eqBands = listOf(
                    EqBandParam(80f, -2.0f, 0.9f),
                    EqBandParam(220f, 0.8f, 1.0f),
                    EqBandParam(650f, -0.5f, 1.1f),
                    EqBandParam(2000f, 1.2f, 1.1f),
                    EqBandParam(5500f, 0.5f, 1.2f),
                    EqBandParam(10000f, 0.5f, 0.9f)
                ),
                compEnabled = true,
                compThresholdDb = -21f,
                compRatio = 2.0f,
                compAttackMs = 18f,
                compReleaseMs = 200f,
                compMakeupDb = 1.5f,
                limiterEnabled = true,
                limiterCeilingDb = -1.0f,
                deEsserStrength = 0.22f,
                reverbWet = 0f,
                deClickEnabled = true,
                popFilterEnabled = true,
                targetLufs = -16.0f
            )
        ),
        MasteringTemplate(
            id = "broadcast_master",
            nameAr = "البث الإذاعي والتلفزيوني (Broadcast Master)",
            nameEn = "Broadcast Master",
            descriptionAr = "ثبات جهارة وفق معيار البث -16 LUFS وذروة حقيقية محمية عند -1.0 dBTP.",
            descriptionEn = "Broadcast-compliant loudness (-16 LUFS) with strict -1.0 dBTP ceiling protection.",
            config = DspConfig(
                noiseReductionStrength = 0.30f,
                eqBands = listOf(
                    EqBandParam(80f, -3.0f, 0.9f),
                    EqBandParam(220f, 0.5f, 1.0f),
                    EqBandParam(650f, 0.0f, 1.1f),
                    EqBandParam(2000f, 1.8f, 1.2f),
                    EqBandParam(5500f, 0.8f, 1.2f),
                    EqBandParam(10000f, 0.0f, 0.9f)
                ),
                compEnabled = true,
                compThresholdDb = -19f,
                compRatio = 2.6f,
                compAttackMs = 12f,
                compReleaseMs = 160f,
                compMakeupDb = 2.2f,
                limiterEnabled = true,
                limiterCeilingDb = -1.0f,
                deEsserStrength = 0.30f,
                reverbWet = 0f,
                deClickEnabled = true,
                popFilterEnabled = true,
                targetLufs = -16.0f
            )
        ),
        MasteringTemplate(
            id = "online_publishing",
            nameAr = "النشر الرقمي والمنصات (Online Publishing)",
            nameEn = "Online Publishing",
            descriptionAr = "مستوى متوازن للمنصات الرقمية (-14 LUFS) مع حماية تامة من التشويه عند التحويل.",
            descriptionEn = "Streaming-ready loudness (-14 LUFS) with inter-sample peak headroom.",
            config = DspConfig(
                noiseReductionStrength = 0.28f,
                eqBands = listOf(
                    EqBandParam(80f, -2.5f, 0.9f),
                    EqBandParam(220f, 0.6f, 1.0f),
                    EqBandParam(650f, -0.4f, 1.1f),
                    EqBandParam(2000f, 1.6f, 1.1f),
                    EqBandParam(5500f, 0.6f, 1.2f),
                    EqBandParam(10000f, 0.4f, 0.9f)
                ),
                compEnabled = true,
                compThresholdDb = -18f,
                compRatio = 2.5f,
                compAttackMs = 14f,
                compReleaseMs = 150f,
                compMakeupDb = 2.5f,
                limiterEnabled = true,
                limiterCeilingDb = -1.0f,
                deEsserStrength = 0.28f,
                reverbWet = 0f,
                deClickEnabled = true,
                popFilterEnabled = true,
                targetLufs = -14.0f
            )
        ),
        MasteringTemplate(
            id = "mobile_listening",
            nameAr = "الاستماع عبر الجوال (Mobile Listening)",
            nameEn = "Mobile Listening",
            descriptionAr = "تعزيز لطيف لوضوح المخارج في سماعات الهواتف الصغيرة مع ضبط الترددات المنخفضة (-14 LUFS).",
            descriptionEn = "Clear vocal presence tuned for smartphone speakers with controlled sub-bass (-14 LUFS).",
            config = DspConfig(
                noiseReductionStrength = 0.32f,
                eqBands = listOf(
                    EqBandParam(80f, -4.0f, 0.85f),
                    EqBandParam(220f, 1.0f, 1.0f),
                    EqBandParam(650f, 0.5f, 1.1f),
                    EqBandParam(2000f, 2.2f, 1.1f),
                    EqBandParam(5500f, 1.0f, 1.2f),
                    EqBandParam(10000f, 0.0f, 0.9f)
                ),
                compEnabled = true,
                compThresholdDb = -17f,
                compRatio = 2.8f,
                compAttackMs = 10f,
                compReleaseMs = 140f,
                compMakeupDb = 2.8f,
                limiterEnabled = true,
                limiterCeilingDb = -0.8f,
                deEsserStrength = 0.32f,
                reverbWet = 0f,
                deClickEnabled = true,
                popFilterEnabled = true,
                targetLufs = -14.0f
            )
        )
    )
}
