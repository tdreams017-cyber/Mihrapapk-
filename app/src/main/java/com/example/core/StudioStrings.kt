package com.example.core

import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    ENGLISH("en", false)
}

data class StudioText(
    val isArabic: Boolean
) {
    fun pick(ar: String, en: String): String = if (isArabic) ar else en

    val brandTitle: String get() = pick("مِحْرَاب ستوديو", "MIHRAB STUDIO")
    val brandSubtitle: String get() = pick("صوتٌ نقيّ، وتلاوةٌ متقنة", "Pure Voice, Perfected Recitation")
    val navDashboard: String get() = pick("الرئيسية", "Console")
    val navRecord: String get() = pick("التسجيل", "Record")
    val navDsp: String get() = pick("المعالجة", "DSP Lab")
    val navDaw: String get() = pick("المحرر", "Tracks")
    val navQuran: String get() = pick("المصحف", "Quran")
    val navMore: String get() = pick("الاستوديو", "Studio")
}

val LocalStudioText = staticCompositionLocalOf { StudioText(isArabic = true) }
