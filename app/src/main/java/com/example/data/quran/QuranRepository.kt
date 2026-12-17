package com.example.data.quran

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class QuranAyah(
    val numberInSurah: Int,
    val globalNumber: Int,
    val uthmaniText: String,
    val juz: Int,
    val hizbQuarter: Int,
    val page: Int
)

data class QuranSurah(
    val number: Int,
    val arabicName: String,
    val englishName: String,
    val translationName: String,
    val revelationType: String,
    val ayahs: List<QuranAyah>
)

class QuranRepository(private val context: Context) {

    @Volatile
    private var cachedSurahs: List<QuranSurah>? = null
    @Volatile
    var sourceAttribution: String = "AlQuran Cloud / Tanzil Uthmani Verified Edition"
        private set

    suspend fun loadAllSurahs(): List<QuranSurah> {
        cachedSurahs?.let { return it }
        return withContext(Dispatchers.IO) {
            cachedSurahs?.let { return@withContext it }
            val jsonStr = context.assets.open("quran_uthmani.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val root = JSONObject(jsonStr)
            sourceAttribution = root.optString("source", sourceAttribution)
            val arr = root.getJSONArray("surahs")
            val list = ArrayList<QuranSurah>(arr.length())
            for (i in 0 until arr.length()) {
                val sObj = arr.getJSONObject(i)
                val aArr = sObj.getJSONArray("ayahs")
                val ayahs = ArrayList<QuranAyah>(aArr.length())
                for (j in 0 until aArr.length()) {
                    val aObj = aArr.getJSONObject(j)
                    ayahs.add(
                        QuranAyah(
                            numberInSurah = aObj.getInt("n"),
                            globalNumber = aObj.getInt("g"),
                            uthmaniText = aObj.getString("t"),
                            juz = aObj.getInt("j"),
                            hizbQuarter = aObj.getInt("h"),
                            page = aObj.getInt("p")
                        )
                    )
                }
                list.add(
                    QuranSurah(
                        number = sObj.getInt("n"),
                        arabicName = sObj.getString("ar"),
                        englishName = sObj.getString("en"),
                        translationName = sObj.getString("tr"),
                        revelationType = sObj.getString("rev"),
                        ayahs = ayahs
                    )
                )
            }
            cachedSurahs = list
            list
        }
    }

    suspend fun getSurah(surahNumber: Int): QuranSurah? =
        loadAllSurahs().firstOrNull { it.number == surahNumber }

    suspend fun getAyahRangeText(surahNumber: Int, fromAyah: Int, toAyah: Int): String {
        val surah = getSurah(surahNumber) ?: return ""
        return surah.ayahs
            .filter { it.numberInSurah in fromAyah..toAyah }
            .joinToString(" ") { "${it.uthmaniText} ﴿${it.numberInSurah}﴾" }
    }

    suspend fun searchSurahsAndAyahs(query: String): List<QuranSurah> {
        val q = normalizeArabicForSearch(query)
        val all = loadAllSurahs()
        if (q.isBlank()) return all
        return all.filter { surah ->
            normalizeArabicForSearch(surah.arabicName).contains(q) ||
                surah.englishName.lowercase().contains(q.lowercase()) ||
                surah.number.toString() == q ||
                surah.ayahs.any { normalizeArabicForSearch(it.uthmaniText).contains(q) }
        }
    }

    companion object {
        private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")

        fun normalizeArabicForSearch(input: String): String {
            return input
                .replace(DIACRITICS_REGEX, "")
                .replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ٱ', 'ا')
                .replace('ى', 'ي')
                .replace('ة', 'ه')
                .trim()
        }
    }
}
