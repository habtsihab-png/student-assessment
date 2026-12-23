package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AssessmentDao {

    // Settings
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observeSettings(): Flow<AssessmentSettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun getSettingsOnce(): AssessmentSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: AssessmentSettingsEntity)

    // Grades
    @Query("SELECT * FROM grades ORDER BY sortOrder ASC, name ASC")
    fun observeGrades(): Flow<List<GradeEntity>>

    @Query("SELECT * FROM grades ORDER BY sortOrder ASC, name ASC")
    suspend fun getGradesOnce(): List<GradeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrade(grade: GradeEntity): Long

    @Update
    suspend fun updateGrade(grade: GradeEntity)

    @Delete
    suspend fun deleteGrade(grade: GradeEntity)

    // Sections
    @Query("SELECT * FROM sections ORDER BY sortOrder ASC, name ASC")
    fun observeAllSections(): Flow<List<SectionEntity>>

    @Query("SELECT * FROM sections ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllSectionsOnce(): List<SectionEntity>

    @Query("SELECT * FROM sections WHERE gradeId = :gradeId ORDER BY sortOrder ASC, name ASC")
    suspend fun getSectionsForGradeOnce(gradeId: Long): List<SectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSection(section: SectionEntity): Long

    @Update
    suspend fun updateSection(section: SectionEntity)

    @Delete
    suspend fun deleteSection(section: SectionEntity)

    // Students
    @Query("SELECT * FROM students ORDER BY fullName COLLATE NOCASE ASC")
    fun observeAllStudents(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students ORDER BY fullName COLLATE NOCASE ASC")
    suspend fun getAllStudentsOnce(): List<StudentEntity>

    @Query("SELECT * FROM students WHERE sectionId = :sectionId ORDER BY fullName COLLATE NOCASE ASC")
    suspend fun getStudentsForSectionOnce(sectionId: Long): List<StudentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudent(student: StudentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudents(students: List<StudentEntity>): List<Long>

    @Update
    suspend fun updateStudent(student: StudentEntity)

    @Delete
    suspend fun deleteStudent(student: StudentEntity)

    @Query("DELETE FROM students WHERE sectionId = :sectionId")
    suspend fun deleteStudentsInSection(sectionId: Long)

    // Marks
    @Query("SELECT * FROM marks")
    fun observeAllMarks(): Flow<List<MarkEntity>>

    @Query("SELECT * FROM marks")
    suspend fun getAllMarksOnce(): List<MarkEntity>

    @Query("SELECT * FROM marks WHERE sectionId = :sectionId")
    suspend fun getMarksForSectionOnce(sectionId: Long): List<MarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMark(mark: MarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarks(marks: List<MarkEntity>)

    // Full backup restore wipe helpers
    @Query("DELETE FROM marks")
    suspend fun clearMarks()

    @Query("DELETE FROM students")
    suspend fun clearStudents()

    @Query("DELETE FROM sections")
    suspend fun clearSections()

    @Query("DELETE FROM grades")
    suspend fun clearGrades()
}
