package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MihrabDao {

    // Reciters
    @Query("SELECT * FROM reciters ORDER BY createdAt ASC")
    fun observeReciters(): Flow<List<ReciterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReciter(reciter: ReciterEntity): Long

    @Update
    suspend fun updateReciter(reciter: ReciterEntity)

    @Query("DELETE FROM reciters WHERE id = :id")
    suspend fun deleteReciter(id: Long)

    // Engineers
    @Query("SELECT * FROM engineers ORDER BY createdAt ASC")
    fun observeEngineers(): Flow<List<EngineerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEngineer(engineer: EngineerEntity): Long

    @Query("DELETE FROM engineers WHERE id = :id")
    suspend fun deleteEngineer(id: Long)

    // Projects
    @Query("SELECT * FROM studio_projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<StudioProjectEntity>>

    @Query("SELECT * FROM studio_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): StudioProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: StudioProjectEntity): Long

    @Update
    suspend fun updateProject(project: StudioProjectEntity)

    @Query("DELETE FROM studio_projects WHERE id = :id")
    suspend fun deleteProject(id: Long)

    // Audio Takes
    @Query("SELECT * FROM audio_takes ORDER BY createdAt DESC")
    fun observeAllTakes(): Flow<List<AudioTakeEntity>>

    @Query("SELECT * FROM audio_takes WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeTakesForProject(projectId: Long): Flow<List<AudioTakeEntity>>

    @Query("SELECT * FROM audio_takes WHERE id = :id LIMIT 1")
    suspend fun getTakeById(id: Long): AudioTakeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTake(take: AudioTakeEntity): Long

    @Update
    suspend fun updateTake(take: AudioTakeEntity)

    @Query("DELETE FROM audio_takes WHERE id = :id")
    suspend fun deleteTakeById(id: Long)

    // DAW Tracks, Regions, Markers
    @Query("SELECT * FROM daw_tracks WHERE projectId = :projectId ORDER BY trackOrder ASC")
    fun observeTracksForProject(projectId: Long): Flow<List<DawTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: DawTrackEntity): Long

    @Update
    suspend fun updateTrack(track: DawTrackEntity)

    @Query("SELECT * FROM daw_regions WHERE projectId = :projectId ORDER BY startMs ASC")
    fun observeRegionsForProject(projectId: Long): Flow<List<DawRegionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRegion(region: DawRegionEntity): Long

    @Query("DELETE FROM daw_regions WHERE projectId = :projectId")
    suspend fun clearRegionsForProject(projectId: Long)

    @Query("SELECT * FROM daw_markers WHERE projectId = :projectId ORDER BY timestampMs ASC")
    fun observeMarkersForProject(projectId: Long): Flow<List<DawMarkerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarker(marker: DawMarkerEntity): Long

    @Query("DELETE FROM daw_markers WHERE id = :id")
    suspend fun deleteMarker(id: Long)

    // DSP Presets
    @Query("SELECT * FROM dsp_presets ORDER BY isFactory DESC, createdAt DESC")
    fun observeDspPresets(): Flow<List<DspPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDspPreset(preset: DspPresetEntity): Long

    // Revision Logs
    @Query("SELECT * FROM revision_logs ORDER BY timestampMs DESC LIMIT 200")
    fun observeAllLogs(): Flow<List<RevisionLogEntity>>

    @Query("SELECT * FROM revision_logs WHERE projectId = :projectId ORDER BY timestampMs DESC")
    fun observeLogsForProject(projectId: Long): Flow<List<RevisionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: RevisionLogEntity): Long

    // AI Reports
    @Query("SELECT * FROM ai_review_reports ORDER BY createdAt DESC")
    fun observeAiReports(): Flow<List<AiReviewReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAiReport(report: AiReviewReportEntity): Long

    // Mushaf Production
    @Query("SELECT * FROM mushaf_projects ORDER BY createdAt DESC")
    fun observeMushafs(): Flow<List<MushafProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMushaf(mushaf: MushafProjectEntity): Long

    @Query("SELECT * FROM mushaf_surah_items WHERE mushafId = :mushafId ORDER BY surahNumber ASC")
    fun observeMushafItems(mushafId: Long): Flow<List<MushafSurahItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMushafItems(items: List<MushafSurahItemEntity>)

    @Update
    suspend fun updateMushafItem(item: MushafSurahItemEntity)

    // Room Checks
    @Query("SELECT * FROM room_check_reports ORDER BY createdAt DESC LIMIT 20")
    fun observeRoomChecks(): Flow<List<RoomCheckReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoomCheck(report: RoomCheckReportEntity): Long

    // Exports
    @Query("SELECT * FROM export_history ORDER BY createdAt DESC")
    fun observeExports(): Flow<List<ExportHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExport(export: ExportHistoryEntity): Long

    // Quran Bookmarks
    @Query("SELECT * FROM quran_bookmarks ORDER BY createdAt DESC")
    fun observeBookmarks(): Flow<List<QuranBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: QuranBookmarkEntity): Long

    @Query("DELETE FROM quran_bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)
}
