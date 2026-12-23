package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        AssessmentSettingsEntity::class,
        GradeEntity::class,
        SectionEntity::class,
        StudentEntity::class,
        MarkEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AssessmentDatabase : RoomDatabase() {
    abstract fun dao(): AssessmentDao

    companion object {
        @Volatile
        private var INSTANCE: AssessmentDatabase? = null

        fun getInstance(context: Context): AssessmentDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): AssessmentDatabase {
            return Room.databaseBuilder(
                context,
                AssessmentDatabase::class.java,
                "student_assessment.db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            seedInitialStructure(getInstance(context).dao())
                        }
                    }
                })
                .build()
        }

        suspend fun seedInitialStructure(dao: AssessmentDao) {
            if (dao.getGradesOnce().isEmpty()) {
                val grade6Id = dao.insertGrade(GradeEntity(id = 1L, name = "Grade 6", sortOrder = 0))
                val secA = dao.insertSection(SectionEntity(id = 1L, gradeId = grade6Id, name = "6A", sortOrder = 0))
                dao.insertSection(SectionEntity(id = 2L, gradeId = grade6Id, name = "6B", sortOrder = 1))
                dao.insertSection(SectionEntity(id = 3L, gradeId = grade6Id, name = "6C", sortOrder = 2))
                dao.upsertSettings(
                    AssessmentSettingsEntity(
                        id = 1,
                        schoolName = "",
                        academicYear = "2026 / 2018 E.C.",
                        subject = "",
                        languageCode = "en",
                        caWeight = 25.0,
                        midtermWeight = 10.0,
                        finalWeight = 15.0,
                        activeGradeId = grade6Id,
                        activeSectionId = secA,
                        darkMode = "system",
                    )
                )
            } else if (dao.getSettingsOnce() == null) {
                val firstGrade = dao.getGradesOnce().first()
                val firstSection = dao.getAllSectionsOnce().firstOrNull { it.gradeId == firstGrade.id }
                dao.upsertSettings(
                    AssessmentSettingsEntity(
                        id = 1,
                        activeGradeId = firstGrade.id,
                        activeSectionId = firstSection?.id ?: 0L,
                    )
                )
            }
        }
    }
}
