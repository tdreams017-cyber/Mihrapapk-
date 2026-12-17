package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ReciterEntity::class,
        EngineerEntity::class,
        StudioProjectEntity::class,
        AudioTakeEntity::class,
        DawTrackEntity::class,
        DawRegionEntity::class,
        DawMarkerEntity::class,
        DspPresetEntity::class,
        RevisionLogEntity::class,
        AiReviewReportEntity::class,
        MushafProjectEntity::class,
        MushafSurahItemEntity::class,
        RoomCheckReportEntity::class,
        ExportHistoryEntity::class,
        QuranBookmarkEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MihrabDatabase : RoomDatabase() {
    abstract fun mihrabDao(): MihrabDao

    companion object {
        @Volatile
        private var INSTANCE: MihrabDatabase? = null

        fun getInstance(context: Context): MihrabDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MihrabDatabase::class.java,
                    "mihrab_studio.db"
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val dao = getInstance(context).mihrabDao()
                                val reciterId = dao.insertReciter(
                                    ReciterEntity(
                                        name = "القارئ الرئيسي",
                                        bio = "الملف الافتراضي للوضع الفردي في استوديو مِحْرَاب",
                                        riwayah = "حفص عن عاصم"
                                    )
                                )
                                val engineerId = dao.insertEngineer(
                                    EngineerEntity(
                                        name = "مهندس الاستوديو",
                                        specialty = "المعالجة الصوتية والماسترينغ القرآني",
                                        role = StudioRole.STUDIO_DIRECTOR.name
                                    )
                                )
                                dao.insertProject(
                                    StudioProjectEntity(
                                        title = "سورة الفاتحة - تسجيل افتتاحي",
                                        reciterId = reciterId,
                                        engineerId = engineerId,
                                        surahNumber = 1,
                                        ayahFrom = 1,
                                        ayahTo = 7,
                                        status = ProjectStatus.RECORDING.name,
                                        tags = "الفاتحة,استوديو",
                                        notes = "مشروع افتتاحي جاهز للتسجيل والمعالجة"
                                    )
                                )
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
