package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "settings")
data class AssessmentSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val schoolName: String = "",
    val academicYear: String = "2026 / 2018 E.C.",
    val subject: String = "",
    val languageCode: String = "en", // "en" or "am"
    val caWeight: Double = 25.0,
    val midtermWeight: Double = 10.0,
    val finalWeight: Double = 15.0,
    val activeGradeId: Long = 1L,
    val activeSectionId: Long = 1L,
    val darkMode: String = "system", // "system", "light", "dark"
) {
    val totalWeight: Double
        get() = caWeight + midtermWeight + finalWeight

    val isAmharic: Boolean
        get() = languageCode == "am"
}

@Entity(tableName = "grades")
data class GradeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "sections",
    foreignKeys = [
        ForeignKey(
            entity = GradeEntity::class,
            parentColumns = ["id"],
            childColumns = ["gradeId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("gradeId")]
)
data class SectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val gradeId: Long,
    val name: String,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "students",
    foreignKeys = [
        ForeignKey(
            entity = SectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sectionId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("sectionId")]
)
data class StudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sectionId: Long,
    val studentCode: String = "",
    val fullName: String,
    val gender: String = "", // "M", "F", or ""
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "marks",
    foreignKeys = [
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("sectionId")]
)
data class MarkEntity(
    @PrimaryKey val studentId: Long,
    val sectionId: Long,
    val caScore: Double? = null,
    val midtermScore: Double? = null,
    val finalScore: Double? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)
