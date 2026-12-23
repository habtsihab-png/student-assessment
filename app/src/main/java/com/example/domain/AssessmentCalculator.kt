package com.example.domain

import com.example.data.local.AssessmentSettingsEntity
import com.example.data.local.MarkEntity
import com.example.data.local.StudentEntity
import java.util.Locale
import kotlin.math.abs

enum class PerformanceBand {
    BELOW_50,       // < 50%
    BETWEEN_50_75,  // 50% - 74.99%
    ABOVE_75,       // >= 75%
    UNASSESSED,     // no marks entered yet
}

data class StudentAssessmentRow(
    val student: StudentEntity,
    val mark: MarkEntity?,
    val caScore: Double?,
    val midtermScore: Double?,
    val finalScore: Double?,
    val hasAnyMark: Boolean,
    val totalScore: Double,
    val percentage: Double,
    val band: PerformanceBand,
    val rank: Int?,
)

data class SectionStatistics(
    val sectionId: Long,
    val sectionName: String,
    val gradeName: String,
    val totalStudents: Int,
    val assessedStudents: Int,
    val unassessedStudents: Int,
    val caWeight: Double,
    val midtermWeight: Double,
    val finalWeight: Double,
    val totalWeight: Double,
    val averageTotal: Double,
    val averagePercentage: Double,
    val highestTotal: Double,
    val lowestTotal: Double,
    val highestPercentage: Double,
    val lowestPercentage: Double,
    val averageCa: Double,
    val averageMidterm: Double,
    val averageFinal: Double,
    val below50Count: Int,
    val between50And75Count: Int,
    val above75Count: Int,
    val passRatePercentage: Double,
) {
    val below50Percent: Double
        get() = if (assessedStudents > 0) (below50Count * 100.0) / assessedStudents else 0.0

    val between50And75Percent: Double
        get() = if (assessedStudents > 0) (between50And75Count * 100.0) / assessedStudents else 0.0

    val above75Percent: Double
        get() = if (assessedStudents > 0) (above75Count * 100.0) / assessedStudents else 0.0

    val averageCaPercent: Double
        get() = if (caWeight > 0 && assessedStudents > 0) (averageCa * 100.0) / caWeight else 0.0

    val averageMidtermPercent: Double
        get() = if (midtermWeight > 0 && assessedStudents > 0) (averageMidterm * 100.0) / midtermWeight else 0.0

    val averageFinalPercent: Double
        get() = if (finalWeight > 0 && assessedStudents > 0) (averageFinal * 100.0) / finalWeight else 0.0

    /**
     * Strictly ANONYMOUS class statistics summary sent to Gemini AI.
     * Contains ZERO student names, IDs, genders, or individual student scores.
     */
    fun toAnonymousAiSummary(academicYear: String, subject: String): String {
        val subj = subject.ifBlank { "General Subject" }
        val year = academicYear.ifBlank { "Current Academic Year" }
        return buildString {
            appendLine("=== ANONYMOUS CLASS STATISTICS (NO PERSONAL DATA) ===")
            appendLine("Grade / Section: $gradeName - $sectionName")
            appendLine("Academic Year: $year")
            appendLine("Subject: $subj")
            appendLine("Weights: CA=${formatScore(caWeight)}, Midterm=${formatScore(midtermWeight)}, Final=${formatScore(finalWeight)}, Total=${formatScore(totalWeight)}")
            appendLine("Enrolled Students: $totalStudents")
            appendLine("Assessed Students: $assessedStudents")
            appendLine("Unassessed Students: $unassessedStudents")
            if (assessedStudents > 0) {
                appendLine("Class Average: ${formatScore(averageTotal)} / ${formatScore(totalWeight)} (${formatPercent(averagePercentage)}%)")
                appendLine("Highest Mark: ${formatScore(highestTotal)} / ${formatScore(totalWeight)} (${formatPercent(highestPercentage)}%)")
                appendLine("Lowest Mark: ${formatScore(lowestTotal)} / ${formatScore(totalWeight)} (${formatPercent(lowestPercentage)}%)")
                appendLine("Component Averages:")
                appendLine("  - CA: ${formatScore(averageCa)} / ${formatScore(caWeight)} (${formatPercent(averageCaPercent)}%)")
                appendLine("  - Midterm: ${formatScore(averageMidterm)} / ${formatScore(midtermWeight)} (${formatPercent(averageMidtermPercent)}%)")
                appendLine("  - Final: ${formatScore(averageFinal)} / ${formatScore(finalWeight)} (${formatPercent(averageFinalPercent)}%)")
                appendLine("Performance Bands:")
                appendLine("  - Below 50%: $below50Count students (${formatPercent(below50Percent)}%)")
                appendLine("  - 50% to 74.99%: $between50And75Count students (${formatPercent(between50And75Percent)}%)")
                appendLine("  - 75% and above: $above75Count students (${formatPercent(above75Percent)}%)")
                appendLine("Pass Rate (>=50%): ${formatPercent(passRatePercentage)}%")
            } else {
                appendLine("Note: No assessment scores recorded yet for this section.")
            }
            appendLine("=== END ANONYMOUS STATISTICS ===")
        }
    }
}

object AssessmentCalculator {

    fun classifyBand(percentage: Double, hasAnyMark: Boolean): PerformanceBand {
        if (!hasAnyMark) return PerformanceBand.UNASSESSED
        return when {
            percentage < 50.0 -> PerformanceBand.BELOW_50
            percentage < 75.0 -> PerformanceBand.BETWEEN_50_75
            else -> PerformanceBand.ABOVE_75
        }
    }

    fun buildRows(
        students: List<StudentEntity>,
        marksByStudentId: Map<Long, MarkEntity>,
        settings: AssessmentSettingsEntity,
    ): List<StudentAssessmentRow> {
        val totalWeight = settings.totalWeight.coerceAtLeast(0.0)
        val rawRows = students.map { student ->
            val mark = marksByStudentId[student.id]
            val ca = mark?.caScore
            val mid = mark?.midtermScore
            val fin = mark?.finalScore
            val hasAny = ca != null || mid != null || fin != null
            val total = (ca ?: 0.0) + (mid ?: 0.0) + (fin ?: 0.0)
            val pct = if (totalWeight > 0.0 && hasAny) (total / totalWeight) * 100.0 else 0.0
            StudentAssessmentRow(
                student = student,
                mark = mark,
                caScore = ca,
                midtermScore = mid,
                finalScore = fin,
                hasAnyMark = hasAny,
                totalScore = total,
                percentage = pct,
                band = classifyBand(pct, hasAny),
                rank = null,
            )
        }

        // Standard competition ranking (1, 2, 2, 4) for assessed students only
        val sortedTotals = rawRows
            .filter { it.hasAnyMark }
            .sortedByDescending { it.totalScore }
        val rankMap = mutableMapOf<Long, Int>()
        sortedTotals.forEachIndexed { index, row ->
            val prev = sortedTotals.getOrNull(index - 1)
            val rank = if (prev != null && abs(prev.totalScore - row.totalScore) < 1e-9) {
                rankMap[prev.student.id] ?: (index + 1)
            } else {
                index + 1
            }
            rankMap[row.student.id] = rank
        }

        return rawRows.map { row ->
            row.copy(rank = if (row.hasAnyMark) rankMap[row.student.id] else null)
        }
    }

    fun computeStats(
        sectionId: Long,
        sectionName: String,
        gradeName: String,
        rows: List<StudentAssessmentRow>,
        settings: AssessmentSettingsEntity,
    ): SectionStatistics {
        val assessed = rows.filter { it.hasAnyMark }
        val count = assessed.size
        val totalWeight = settings.totalWeight

        val avgTotal = if (count > 0) assessed.sumOf { it.totalScore } / count else 0.0
        val avgPct = if (count > 0) assessed.sumOf { it.percentage } / count else 0.0
        val highestTotal = if (count > 0) assessed.maxOf { it.totalScore } else 0.0
        val lowestTotal = if (count > 0) assessed.minOf { it.totalScore } else 0.0
        val highestPct = if (count > 0) assessed.maxOf { it.percentage } else 0.0
        val lowestPct = if (count > 0) assessed.minOf { it.percentage } else 0.0

        val caValues = assessed.mapNotNull { it.caScore }
        val midValues = assessed.mapNotNull { it.midtermScore }
        val finValues = assessed.mapNotNull { it.finalScore }

        val avgCa = if (caValues.isNotEmpty()) caValues.average() else 0.0
        val avgMid = if (midValues.isNotEmpty()) midValues.average() else 0.0
        val avgFin = if (finValues.isNotEmpty()) finValues.average() else 0.0

        val below50 = assessed.count { it.band == PerformanceBand.BELOW_50 }
        val midBand = assessed.count { it.band == PerformanceBand.BETWEEN_50_75 }
        val above75 = assessed.count { it.band == PerformanceBand.ABOVE_75 }
        val passRate = if (count > 0) ((midBand + above75) * 100.0) / count else 0.0

        return SectionStatistics(
            sectionId = sectionId,
            sectionName = sectionName,
            gradeName = gradeName,
            totalStudents = rows.size,
            assessedStudents = count,
            unassessedStudents = rows.size - count,
            caWeight = settings.caWeight,
            midtermWeight = settings.midtermWeight,
            finalWeight = settings.finalWeight,
            totalWeight = totalWeight,
            averageTotal = avgTotal,
            averagePercentage = avgPct,
            highestTotal = highestTotal,
            lowestTotal = lowestTotal,
            highestPercentage = highestPct,
            lowestPercentage = lowestPct,
            averageCa = avgCa,
            averageMidterm = avgMid,
            averageFinal = avgFin,
            below50Count = below50,
            between50And75Count = midBand,
            above75Count = above75,
            passRatePercentage = passRate,
        )
    }
}

fun formatScore(value: Double): String {
    return if (abs(value - value.toLong()) < 1e-6) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

fun formatPercent(value: Double): String {
    return String.format(Locale.US, "%.1f", value)
}
