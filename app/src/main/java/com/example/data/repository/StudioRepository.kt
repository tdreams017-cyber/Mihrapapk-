package com.example.data.repository

import android.content.Context
import com.example.audio.WavAudioCodec
import com.example.data.local.*
import kotlinx.coroutines.flow.Flow
import java.io.File

data class MushafIntegrityReport(
    val totalSurahs: Int,
    val completedSurahs: Int,
    val missingSurahs: List<Int>,
    val duplicateSurahNumbers: List<Int>,
    val invalidFilesSurahs: List<Int>,
    val outOfSequenceCount: Int,
    val isReadyForFinalRelease: Boolean
)

class StudioRepository(
    private val context: Context,
    private val dao: MihrabDao
) {
    val reciters: Flow<List<ReciterEntity>> = dao.observeReciters()
    val engineers: Flow<List<EngineerEntity>> = dao.observeEngineers()
    val projects: Flow<List<StudioProjectEntity>> = dao.observeProjects()
    val allTakes: Flow<List<AudioTakeEntity>> = dao.observeAllTakes()
    val dspPresets: Flow<List<DspPresetEntity>> = dao.observeDspPresets()
    val allLogs: Flow<List<RevisionLogEntity>> = dao.observeAllLogs()
    val aiReports: Flow<List<AiReviewReportEntity>> = dao.observeAiReports()
    val mushafs: Flow<List<MushafProjectEntity>> = dao.observeMushafs()
    val roomChecks: Flow<List<RoomCheckReportEntity>> = dao.observeRoomChecks()
    val exports: Flow<List<ExportHistoryEntity>> = dao.observeExports()
    val bookmarks: Flow<List<QuranBookmarkEntity>> = dao.observeBookmarks()

    fun getStudioAudioDir(): File = File(context.filesDir, "mihrab_audio").apply { mkdirs() }
    fun getStudioExportsDir(): File = File(context.filesDir, "mihrab_exports").apply { mkdirs() }

    fun observeTakesForProject(projectId: Long) = dao.observeTakesForProject(projectId)
    fun observeTracksForProject(projectId: Long) = dao.observeTracksForProject(projectId)
    fun observeRegionsForProject(projectId: Long) = dao.observeRegionsForProject(projectId)
    fun observeMarkersForProject(projectId: Long) = dao.observeMarkersForProject(projectId)
    fun observeLogsForProject(projectId: Long) = dao.observeLogsForProject(projectId)
    fun observeMushafItems(mushafId: Long) = dao.observeMushafItems(mushafId)

    suspend fun addReciter(reciter: ReciterEntity): Long = dao.insertReciter(reciter)
    suspend fun updateReciter(reciter: ReciterEntity) = dao.updateReciter(reciter)
    suspend fun deleteReciter(id: Long) = dao.deleteReciter(id)

    suspend fun addEngineer(engineer: EngineerEntity): Long = dao.insertEngineer(engineer)
    suspend fun deleteEngineer(id: Long) = dao.deleteEngineer(id)

    suspend fun createProject(
        project: StudioProjectEntity,
        actorName: String,
        role: StudioRole
    ): Long {
        val id = dao.insertProject(project)
        dao.insertTrack(DawTrackEntity(projectId = id, name = "التلاوة الرئيسية", trackOrder = 0))
        dao.insertTrack(DawTrackEntity(projectId = id, name = "مقاطع بديلة / مراجعة", trackOrder = 1))
        dao.insertLog(
            RevisionLogEntity(
                projectId = id,
                actorName = actorName,
                actorRole = role.name,
                actionSummary = "إنشاء مشروع: ${project.title}"
            )
        )
        return id
    }

    suspend fun updateProject(
        project: StudioProjectEntity,
        actorName: String,
        role: StudioRole,
        action: String
    ) {
        dao.updateProject(project.copy(updatedAt = System.currentTimeMillis()))
        dao.insertLog(
            RevisionLogEntity(
                projectId = project.id,
                actorName = actorName,
                actorRole = role.name,
                actionSummary = action
            )
        )
    }

    suspend fun deleteProject(id: Long) = dao.deleteProject(id)

    suspend fun saveTake(
        take: AudioTakeEntity,
        actorName: String,
        role: StudioRole
    ): Long {
        val takeId = dao.insertTake(take)
        // Automatically attach original/processed take to Track 0 if no regions exist yet
        val trackId = dao.insertTrack(
            DawTrackEntity(projectId = take.projectId, name = "مسار ${take.surahNumber}", trackOrder = 0)
        )
        dao.insertRegion(
            DawRegionEntity(
                projectId = take.projectId,
                trackId = trackId,
                takeId = takeId,
                title = take.title,
                filePath = take.filePath,
                startMs = 0L,
                sourceOffsetMs = 0L,
                durationMs = take.durationMs
            )
        )
        dao.insertLog(
            RevisionLogEntity(
                projectId = take.projectId,
                actorName = actorName,
                actorRole = role.name,
                actionSummary = "حفظ تسجيل (${take.takeType}): ${take.title}"
            )
        )
        return takeId
    }

    suspend fun deleteTakeWithExplicitConsent(
        take: AudioTakeEntity,
        explicitOriginalDeleteApproved: Boolean,
        actorName: String,
        role: StudioRole
    ): Boolean {
        if (take.isOriginalLocked && !explicitOriginalDeleteApproved) {
            return false
        }
        dao.deleteTakeById(take.id)
        try {
            File(take.filePath).delete()
        } catch (_: Exception) {
        }
        dao.insertLog(
            RevisionLogEntity(
                projectId = take.projectId,
                actorName = actorName,
                actorRole = role.name,
                actionSummary = "حذف نسخة بموافقة صريحة: ${take.title}"
            )
        )
        return true
    }

    suspend fun saveDawSnapshot(
        projectId: Long,
        tracks: List<DawTrackEntity>,
        regions: List<DawRegionEntity>
    ) {
        tracks.forEach { dao.insertTrack(it) }
        dao.clearRegionsForProject(projectId)
        regions.forEach { dao.insertRegion(it) }
    }

    suspend fun addDawMarker(marker: DawMarkerEntity) = dao.insertMarker(marker)
    suspend fun deleteDawMarker(id: Long) = dao.deleteMarker(id)

    suspend fun saveDspPreset(preset: DspPresetEntity) = dao.insertDspPreset(preset)
    suspend fun saveAiReport(report: AiReviewReportEntity) = dao.insertAiReport(report)
    suspend fun saveRoomCheck(report: RoomCheckReportEntity) = dao.insertRoomCheck(report)
    suspend fun saveExportHistory(export: ExportHistoryEntity) = dao.insertExport(export)
    suspend fun addBookmark(bookmark: QuranBookmarkEntity) = dao.insertBookmark(bookmark)
    suspend fun deleteBookmark(id: Long) = dao.deleteBookmark(id)

    suspend fun createMushafProject(mushaf: MushafProjectEntity): Long {
        val mushafId = dao.insertMushaf(mushaf)
        val items = (1..114).map { surahNum ->
            MushafSurahItemEntity(
                mushafId = mushafId,
                surahNumber = surahNum,
                status = "PENDING"
            )
        }
        dao.insertMushafItems(items)
        return mushafId
    }

    suspend fun updateMushafItemWithValidation(
        item: MushafSurahItemEntity,
        takeFilePath: String?
    ): Boolean {
        val fileValid = takeFilePath != null &&
            File(takeFilePath).let { f -> f.exists() && (WavAudioCodec.parseMetadata(f)?.durationMs ?: 0L) > 0L }
        val resolvedStatus = if (item.status == "APPROVED" && !fileValid) {
            "NEEDS_RERECORD"
        } else {
            item.status
        }
        dao.updateMushafItem(
            item.copy(
                status = resolvedStatus,
                integrityPassed = fileValid
            )
        )
        return fileValid
    }

    fun inspectMushafIntegrity(
        items: List<MushafSurahItemEntity>,
        takesById: Map<Long, AudioTakeEntity>
    ): MushafIntegrityReport {
        val counts = items.groupingBy { it.surahNumber }.eachCount()
        val duplicates = counts.filterValues { it > 1 }.keys.sorted()
        val presentSet = items.filter { it.integrityPassed && it.masterTakeId != null }.map { it.surahNumber }.toSet()
        val missing = (1..114).filterNot { presentSet.contains(it) }
        val invalidFiles = items.filter { item ->
            val takeId = item.masterTakeId
            if (takeId == null) false else {
                val take = takesById[takeId]
                take == null || !File(take.filePath).exists() || File(take.filePath).length() < 128L
            }
        }.map { it.surahNumber }

        val outOfOrder = items.zipWithNext().count { (a, b) -> a.surahNumber > b.surahNumber }
        val ready = missing.isEmpty() && duplicates.isEmpty() && invalidFiles.isEmpty() && outOfOrder == 0

        return MushafIntegrityReport(
            totalSurahs = 114,
            completedSurahs = presentSet.size,
            missingSurahs = missing,
            duplicateSurahNumbers = duplicates,
            invalidFilesSurahs = invalidFiles,
            outOfSequenceCount = outOfOrder,
            isReadyForFinalRelease = ready
        )
    }
}
