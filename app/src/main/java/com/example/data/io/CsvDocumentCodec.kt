package com.example.data.io

import com.example.data.ImportedStudentRecord
import com.example.data.local.AssessmentSettingsEntity
import com.example.domain.PerformanceBand
import com.example.domain.SectionStatistics
import com.example.domain.StudentAssessmentRow
import com.example.domain.formatPercent
import com.example.domain.formatScore
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

object CsvDocumentCodec {

    fun exportSection(
        rows: List<StudentAssessmentRow>,
        stats: SectionStatistics,
        settings: AssessmentSettingsEntity,
    ): ByteArray {
        val sb = StringBuilder()
        // UTF-8 BOM ensures Microsoft Excel displays Amharic Ethiopic characters cleanly
        sb.append('\uFEFF')

        val isAm = settings.isAmharic
        if (isAm) {
            sb.appendLine(
                csvRow(
                    listOf(
                        "ተራ ቁ.",
                        "መታወቂያ",
                        "የተማሪ ስም",
                        "ጾታ",
                        "ተከታታይ (${formatScore(settings.caWeight)})",
                        "መካከለኛ (${formatScore(settings.midtermWeight)})",
                        "ማጠቃለያ (${formatScore(settings.finalWeight)})",
                        "ድምር (${formatScore(settings.totalWeight)})",
                        "መቶኛ (%)",
                        "ደረጃ",
                        "ሁኔታ",
                    )
                )
            )
        } else {
            sb.appendLine(
                csvRow(
                    listOf(
                        "No.",
                        "Student ID",
                        "Student Name",
                        "Gender",
                        "CA (${formatScore(settings.caWeight)})",
                        "Midterm (${formatScore(settings.midtermWeight)})",
                        "Final (${formatScore(settings.finalWeight)})",
                        "Total (${formatScore(settings.totalWeight)})",
                        "Percentage (%)",
                        "Rank",
                        "Performance Band",
                    )
                )
            )
        }

        rows.forEachIndexed { index, r ->
            val bandLabel = when (r.band) {
                PerformanceBand.BELOW_50 -> if (isAm) "ከ50% በታች" else "Below 50%"
                PerformanceBand.BETWEEN_50_75 -> if (isAm) "50–74.99%" else "50-74.99%"
                PerformanceBand.ABOVE_75 -> if (isAm) "75% እና በላይ" else "75% or above"
                PerformanceBand.UNASSESSED -> if (isAm) "ያልተሞላ" else "Pending"
            }
            sb.appendLine(
                csvRow(
                    listOf(
                        (index + 1).toString(),
                        r.student.studentCode,
                        r.student.fullName,
                        r.student.gender,
                        r.caScore?.let { formatScore(it) } ?: "",
                        r.midtermScore?.let { formatScore(it) } ?: "",
                        r.finalScore?.let { formatScore(it) } ?: "",
                        if (r.hasAnyMark) formatScore(r.totalScore) else "",
                        if (r.hasAnyMark) formatPercent(r.percentage) else "",
                        r.rank?.toString() ?: "",
                        bandLabel,
                    )
                )
            )
        }

        sb.appendLine()
        sb.appendLine(
            csvRow(
                listOf(
                    if (isAm) "አማካይ" else "Class Average",
                    "${stats.gradeName} - ${stats.sectionName}",
                    "${stats.assessedStudents}/${stats.totalStudents}",
                    "",
                    if (stats.assessedStudents > 0) formatScore(stats.averageCa) else "",
                    if (stats.assessedStudents > 0) formatScore(stats.averageMidterm) else "",
                    if (stats.assessedStudents > 0) formatScore(stats.averageFinal) else "",
                    if (stats.assessedStudents > 0) formatScore(stats.averageTotal) else "",
                    if (stats.assessedStudents > 0) formatPercent(stats.averagePercentage) else "",
                    "",
                    "",
                )
            )
        )
        sb.appendLine(
            csvRow(
                listOf(
                    if (isAm) "ከፍተኛ / ዝቅተኛ" else "Highest / Lowest",
                    if (stats.assessedStudents > 0) formatScore(stats.highestTotal) else "-",
                    if (stats.assessedStudents > 0) formatScore(stats.lowestTotal) else "-",
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                )
            )
        )

        val out = ByteArrayOutputStream()
        out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
        return out.toByteArray()
    }

    fun importCsv(input: InputStream): List<ImportedStudentRecord> {
        val rawText = input.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            .removePrefix("\uFEFF")
        val rows = parseRfc4180(rawText)
        return DocumentHeaderMatcher.rowsToRecords(rows)
    }

    internal fun parseRfc4180(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                ch == '\r' -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                ch == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
        }
        return rows
    }

    private fun csvRow(cells: List<String>): String =
        cells.joinToString(",") { cell ->
            val needsQuote = cell.contains(',') || cell.contains('"') ||
                cell.contains('\n') || cell.contains('\r')
            if (needsQuote) {
                "\"${cell.replace("\"", "\"\"")}\""
            } else {
                cell
            }
        }
}
