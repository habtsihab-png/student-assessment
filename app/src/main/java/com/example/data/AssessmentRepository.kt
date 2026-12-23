package com.example.data

import androidx.room.withTransaction
import com.example.data.local.AssessmentDatabase
import com.example.data.local.AssessmentSettingsEntity
import com.example.data.local.GradeEntity
import com.example.data.local.MarkEntity
import com.example.data.local.SectionEntity
import com.example.data.local.StudentEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ImportedStudentRecord(
    val fullName: String,
    val studentCode: String = "",
    val gender: String = "",
    val caScore: Double? = null,
    val midtermScore: Double? = null,
    val finalScore: Double? = null,
)

data class BackupPayload(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val settings: AssessmentSettingsEntity,
    val grades: List<GradeEntity>,
    val sections: List<SectionEntity>,
    val students: List<StudentEntity>,
    val marks: List<MarkEntity>,
)

class AssessmentRepository(private val db: AssessmentDatabase) {
    private val dao = db.dao()

    val settingsFlow: Flow<AssessmentSettingsEntity> = dao.observeSettings().map {
        it ?: AssessmentSettingsEntity()
    }
    val gradesFlow: Flow<List<GradeEntity>> = dao.observeGrades()
    val sectionsFlow: Flow<List<SectionEntity>> = dao.observeAllSections()
    val studentsFlow: Flow<List<StudentEntity>> = dao.observeAllStudents()
    val marksFlow: Flow<List<MarkEntity>> = dao.observeAllMarks()

    suspend fun ensureSeeded() {
        AssessmentDatabase.seedInitialStructure(dao)
    }

    suspend fun updateSettings(settings: AssessmentSettingsEntity) {
        dao.upsertSettings(settings.copy(id = 1))
    }

    suspend fun setActiveSection(gradeId: Long, sectionId: Long) {
        val current = dao.getSettingsOnce() ?: AssessmentSettingsEntity()
        dao.upsertSettings(current.copy(activeGradeId = gradeId, activeSectionId = sectionId))
    }

    suspend fun setLanguage(languageCode: String) {
        val current = dao.getSettingsOnce() ?: AssessmentSettingsEntity()
        dao.upsertSettings(current.copy(languageCode = languageCode))
    }

    suspend fun addGrade(name: String, initialSections: List<String>): Long = db.withTransaction {
        val existing = dao.getGradesOnce()
        val gradeId = dao.insertGrade(
            GradeEntity(name = name.trim(), sortOrder = existing.size)
        )
        var firstSectionId = 0L
        initialSections.map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { idx, sName ->
            val sid = dao.insertSection(
                SectionEntity(gradeId = gradeId, name = sName, sortOrder = idx)
            )
            if (idx == 0) firstSectionId = sid
        }
        firstSectionId
    }

    suspend fun renameGrade(grade: GradeEntity, newName: String) {
        dao.updateGrade(grade.copy(name = newName.trim()))
    }

    suspend fun deleteGrade(grade: GradeEntity) = db.withTransaction {
        val allGrades = dao.getGradesOnce()
        if (allGrades.size <= 1) return@withTransaction
        dao.deleteGrade(grade)
        val remainingGrades = dao.getGradesOnce()
        val settings = dao.getSettingsOnce() ?: AssessmentSettingsEntity()
        if (settings.activeGradeId == grade.id && remainingGrades.isNotEmpty()) {
            val nextGrade = remainingGrades.first()
            val nextSection = dao.getSectionsForGradeOnce(nextGrade.id).firstOrNull()
            dao.upsertSettings(
                settings.copy(
                    activeGradeId = nextGrade.id,
                    activeSectionId = nextSection?.id ?: 0L,
                )
            )
        }
    }

    suspend fun addSection(gradeId: Long, name: String): Long {
        val existing = dao.getSectionsForGradeOnce(gradeId)
        return dao.insertSection(
            SectionEntity(gradeId = gradeId, name = name.trim(), sortOrder = existing.size)
        )
    }

    suspend fun renameSection(section: SectionEntity, newName: String) {
        dao.updateSection(section.copy(name = newName.trim()))
    }

    suspend fun deleteSection(section: SectionEntity) = db.withTransaction {
        dao.deleteSection(section)
        val settings = dao.getSettingsOnce() ?: AssessmentSettingsEntity()
        if (settings.activeSectionId == section.id) {
            val fallback = dao.getSectionsForGradeOnce(section.gradeId).firstOrNull()
                ?: dao.getAllSectionsOnce().firstOrNull()
            dao.upsertSettings(
                settings.copy(
                    activeGradeId = fallback?.gradeId ?: settings.activeGradeId,
                    activeSectionId = fallback?.id ?: 0L,
                )
            )
        }
    }

    suspend fun addStudent(
        sectionId: Long,
        fullName: String,
        studentCode: String,
        gender: String,
        caScore: Double? = null,
        midtermScore: Double? = null,
        finalScore: Double? = null,
    ): Long = db.withTransaction {
        val id = dao.insertStudent(
            StudentEntity(
                sectionId = sectionId,
                fullName = fullName.trim(),
                studentCode = studentCode.trim(),
                gender = gender.trim().uppercase(),
            )
        )
        if (caScore != null || midtermScore != null || finalScore != null) {
            dao.upsertMark(
                MarkEntity(
                    studentId = id,
                    sectionId = sectionId,
                    caScore = caScore,
                    midtermScore = midtermScore,
                    finalScore = finalScore,
                )
            )
        }
        id
    }

    suspend fun updateStudent(student: StudentEntity) {
        dao.updateStudent(
            student.copy(
                fullName = student.fullName.trim(),
                studentCode = student.studentCode.trim(),
                gender = student.gender.trim().uppercase(),
            )
        )
    }

    suspend fun deleteStudent(student: StudentEntity) {
        dao.deleteStudent(student)
    }

    suspend fun saveMark(
        studentId: Long,
        sectionId: Long,
        caScore: Double?,
        midtermScore: Double?,
        finalScore: Double?,
    ) {
        dao.upsertMark(
            MarkEntity(
                studentId = studentId,
                sectionId = sectionId,
                caScore = caScore,
                midtermScore = midtermScore,
                finalScore = finalScore,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun importStudentsIntoSection(
        sectionId: Long,
        records: List<ImportedStudentRecord>,
        settings: AssessmentSettingsEntity,
        replaceExisting: Boolean = false,
    ): Int = db.withTransaction {
        if (replaceExisting) {
            dao.deleteStudentsInSection(sectionId)
        }
        val existing = dao.getStudentsForSectionOnce(sectionId)
        val byCode = existing.filter { it.studentCode.isNotBlank() }
            .associateBy { it.studentCode.lowercase() }
        val byName = existing.associateBy { it.fullName.lowercase() }
        var imported = 0
        for (record in records) {
            val cleanName = record.fullName.trim()
            if (cleanName.isEmpty()) continue

            val matched = if (record.studentCode.isNotBlank()) {
                byCode[record.studentCode.trim().lowercase()] ?: byName[cleanName.lowercase()]
            } else {
                byName[cleanName.lowercase()]
            }

            val studentId = if (matched != null && !replaceExisting) {
                dao.updateStudent(
                    matched.copy(
                        fullName = cleanName,
                        studentCode = record.studentCode.ifBlank { matched.studentCode },
                        gender = record.gender.ifBlank { matched.gender }.uppercase(),
                    )
                )
                matched.id
            } else {
                dao.insertStudent(
                    StudentEntity(
                        sectionId = sectionId,
                        fullName = cleanName,
                        studentCode = record.studentCode.trim(),
                        gender = record.gender.trim().uppercase(),
                    )
                )
            }

            val ca = record.caScore?.coerceIn(0.0, settings.caWeight)
            val mid = record.midtermScore?.coerceIn(0.0, settings.midtermWeight)
            val fin = record.finalScore?.coerceIn(0.0, settings.finalWeight)
            if (ca != null || mid != null || fin != null) {
                dao.upsertMark(
                    MarkEntity(
                        studentId = studentId,
                        sectionId = sectionId,
                        caScore = ca,
                        midtermScore = mid,
                        finalScore = fin,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
            }
            imported++
        }
        imported
    }

    suspend fun createBackupPayload(): BackupPayload = db.withTransaction {
        BackupPayload(
            schemaVersion = 1,
            exportedAtMillis = System.currentTimeMillis(),
            settings = dao.getSettingsOnce() ?: AssessmentSettingsEntity(),
            grades = dao.getGradesOnce(),
            sections = dao.getAllSectionsOnce(),
            students = dao.getAllStudentsOnce(),
            marks = dao.getAllMarksOnce(),
        )
    }

    suspend fun restoreBackupPayload(payload: BackupPayload) = db.withTransaction {
        require(payload.grades.isNotEmpty() && payload.sections.isNotEmpty()) {
            "Backup file must contain at least one grade and section."
        }
        dao.clearMarks()
        dao.clearStudents()
        dao.clearSections()
        dao.clearGrades()

        payload.grades.forEach { dao.insertGrade(it) }
        payload.sections.forEach { dao.insertSection(it) }
        if (payload.students.isNotEmpty()) {
            dao.insertStudents(payload.students)
        }
        if (payload.marks.isNotEmpty()) {
            dao.upsertMarks(payload.marks)
        }

        val validGrade = payload.grades.find { it.id == payload.settings.activeGradeId }
            ?: payload.grades.first()
        val validSection = payload.sections.find { it.id == payload.settings.activeSectionId }
            ?: payload.sections.firstOrNull { it.gradeId == validGrade.id }
            ?: payload.sections.first()

        dao.upsertSettings(
            payload.settings.copy(
                id = 1,
                activeGradeId = validGrade.id,
                activeSectionId = validSection.id,
            )
        )
    }

    /**
     * Explicit, opt-in sample dataset ONLY triggered when the user clicks "Load Demo Class".
     */
    suspend fun loadOptionalDemoData() = db.withTransaction {
        val sections = dao.getAllSectionsOnce()
        if (sections.isEmpty()) ensureSeeded()
        val currentSections = dao.getAllSectionsOnce()
        val settings = dao.getSettingsOnce() ?: AssessmentSettingsEntity()
        val maxCa = settings.caWeight
        val maxMid = settings.midtermWeight
        val maxFin = settings.finalWeight

        val sampleRoster = mapOf(
            "6A" to listOf(
                Triple("Abebe Bikila", "6A-01", "M") to Triple(0.88, 0.90, 0.85),
                Triple("Almaz Ayana", "6A-02", "F") to Triple(0.95, 0.92, 0.94),
                Triple("Dawit Tadesse", "6A-03", "M") to Triple(0.64, 0.60, 0.66),
                Triple("Hanna Girma", "6A-04", "F") to Triple(0.76, 0.70, 0.80),
                Triple("Yonas Kebede", "6A-05", "M") to Triple(0.42, 0.40, 0.45),
                Triple("Meron Alemu", "6A-06", "F") to Triple(0.80, 0.78, 0.75),
                Triple("Samuel Tesfaye", "6A-07", "M") to Triple(0.54, 0.50, 0.58),
                Triple("Tigist Bekele", "6A-08", "F") to Triple(0.46, 0.45, 0.40),
            ),
            "6B" to listOf(
                Triple("Biniam Mekonnen", "6B-01", "M") to Triple(0.72, 0.68, 0.74),
                Triple("Selamawit Haile", "6B-02", "F") to Triple(0.90, 0.85, 0.92),
                Triple("Nahom Dereje", "6B-03", "M") to Triple(0.58, 0.55, 0.60),
                Triple("Eyerusalem Asfaw", "6B-04", "F") to Triple(0.84, 0.80, 0.86),
                Triple("Robel Solomon", "6B-05", "M") to Triple(0.38, 0.35, 0.42),
                Triple("Bethel Fikadu", "6B-06", "F") to Triple(0.68, 0.65, 0.70),
            ),
            "6C" to listOf(
                Triple("Mikiyas Worku", "6C-01", "M") to Triple(0.62, 0.58, 0.65),
                Triple("Rahel Getachew", "6C-02", "F") to Triple(0.82, 0.84, 0.80),
                Triple("Eyob Lemma", "6C-03", "M") to Triple(0.44, 0.42, 0.46),
                Triple("Sara Negussie", "6C-04", "F") to Triple(0.78, 0.75, 0.79),
                Triple("Kaleab Desta", "6C-05", "M") to Triple(0.52, 0.50, 0.55),
                Triple("Lidya Yilma", "6C-06", "F") to Triple(0.92, 0.90, 0.88),
            )
        )

        for (sec in currentSections) {
            val entries = sampleRoster[sec.name] ?: continue
            if (dao.getStudentsForSectionOnce(sec.id).isNotEmpty()) continue
            entries.forEach { (info, ratios) ->
                val studentId = dao.insertStudent(
                    StudentEntity(
                        sectionId = sec.id,
                        fullName = info.first,
                        studentCode = info.second,
                        gender = info.third,
                    )
                )
                val ca = kotlin.math.round(maxCa * ratios.first * 2.0) / 2.0
                val mid = kotlin.math.round(maxMid * ratios.second * 2.0) / 2.0
                val fin = kotlin.math.round(maxFin * ratios.third * 2.0) / 2.0
                dao.upsertMark(
                    MarkEntity(
                        studentId = studentId,
                        sectionId = sec.id,
                        caScore = ca,
                        midtermScore = mid,
                        finalScore = fin,
                    )
                )
            }
        }
    }
}
