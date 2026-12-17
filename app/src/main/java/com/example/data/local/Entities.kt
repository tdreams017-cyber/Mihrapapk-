package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class StudioRole(
    val labelAr: String,
    val labelEn: String,
    val canRecord: Boolean,
    val canEditAudio: Boolean,
    val canApproveFinal: Boolean,
    val canManageArchive: Boolean
) {
    STUDIO_DIRECTOR("مدير الاستوديو", "Studio Director", true, true, true, true),
    SOUND_ENGINEER("مهندس الصوت", "Sound Engineer", true, true, false, true),
    RECITER("القارئ", "Reciter", true, false, false, false),
    QURAN_REVIEWER("المراجع القرآني", "Quran Reviewer", false, false, true, false),
    ARCHIVE_MANAGER("مدير الأرشيف", "Archive Manager", false, false, false, true)
}

enum class ProjectStatus(val labelAr: String, val labelEn: String) {
    RECORDING("قيد التسجيل", "Recording"),
    EDITING("قيد التحرير", "Editing"),
    IN_REVIEW("قيد المراجعة", "In Review"),
    NEEDS_RERECORD("يحتاج إعادة تسجيل", "Needs Re-record"),
    APPROVED("معتمد ونهائي", "Approved")
}

enum class TakeType(val labelAr: String, val labelEn: String) {
    ORIGINAL("تسجيل أصلي", "Original Raw"),
    PROCESSED("نسخة معالجة", "Processed"),
    MASTER("نسخة ماستر نهائية", "Final Master")
}

@Entity(tableName = "reciters")
data class ReciterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bio: String = "",
    val riwayah: String = "حفص عن عاصم",
    val avatarUri: String? = null,
    val reviewNotes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "engineers")
data class EngineerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val specialty: String = "هندسة الصوت والماسترينغ",
    val role: String = StudioRole.SOUND_ENGINEER.name,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "studio_projects")
data class StudioProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val reciterId: Long,
    val engineerId: Long? = null,
    val surahNumber: Int,
    val ayahFrom: Int,
    val ayahTo: Int,
    val status: String = ProjectStatus.RECORDING.name,
    val tags: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val notes: String = "",
    val lastDspConfigJson: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audio_takes")
data class AudioTakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val surahNumber: Int,
    val ayahFrom: Int,
    val ayahTo: Int,
    val takeType: String = TakeType.ORIGINAL.name,
    val title: String,
    val filePath: String,
    val sampleRate: Int = 48000,
    val bitDepth: Int = 16,
    val channels: Int = 1,
    val durationMs: Long = 0L,
    val peakDb: Float = -60f,
    val lufs: Float = -18f,
    val clipCount: Int = 0,
    val isOriginalLocked: Boolean = true,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daw_tracks")
data class DawTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val trackOrder: Int,
    val gainDb: Float = 0f,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false
)

@Entity(tableName = "daw_regions")
data class DawRegionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val trackId: Long,
    val takeId: Long,
    val title: String,
    val filePath: String,
    val startMs: Long,
    val sourceOffsetMs: Long,
    val durationMs: Long,
    val fadeInMs: Int = 20,
    val fadeOutMs: Int = 30
)

@Entity(tableName = "daw_markers")
data class DawMarkerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val label: String,
    val timestampMs: Long,
    val markerType: String = "AYAH"
)

@Entity(tableName = "dsp_presets")
data class DspPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val configJson: String,
    val isFactory: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "revision_logs")
data class RevisionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val actorName: String,
    val actorRole: String,
    val actionSummary: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_review_reports")
data class AiReviewReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val takeId: Long,
    val detectedSurah: String,
    val detectedAyahRange: String,
    val wordMatchSummary: String,
    val tajweedNotes: String,
    val acousticQualityNotes: String,
    val certaintyClassification: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "mushaf_projects")
data class MushafProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val reciterId: Long,
    val riwayah: String = "حفص عن عاصم",
    val targetLufs: Float = -16f,
    val targetFormat: String = "WAV_PCM",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "mushaf_surah_items")
data class MushafSurahItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mushafId: Long,
    val surahNumber: Int,
    val projectId: Long? = null,
    val masterTakeId: Long? = null,
    val status: String = "PENDING", // PENDING, RECORDING, IN_REVIEW, NEEDS_RERECORD, APPROVED
    val durationMs: Long = 0L,
    val lufs: Float = 0f,
    val integrityPassed: Boolean = false,
    val notes: String = ""
)

@Entity(tableName = "room_check_reports")
data class RoomCheckReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noiseFloorDb: Float,
    val peakHumHz: Float?,
    val decayEstimateSec: Float?,
    val qualityScore: Int,
    val ratingLabel: String,
    val recommendationsSummary: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "export_history")
data class ExportHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long?,
    val mushafId: Long?,
    val format: String,
    val filePath: String,
    val sampleRate: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val fileSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "quran_bookmarks")
data class QuranBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surahNumber: Int,
    val ayahNumber: Int,
    val tagType: String = "REVIEW", // REVIEW, HIFZ, RECORDED
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
