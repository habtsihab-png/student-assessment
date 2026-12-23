package com.example.data.io

import com.example.data.ImportedStudentRecord

internal data class ColumnMapping(
    val nameCol: Int,
    val codeCol: Int?,
    val genderCol: Int?,
    val caCol: Int?,
    val midtermCol: Int?,
    val finalCol: Int?,
)

internal object DocumentHeaderMatcher {

    private fun norm(raw: String): String =
        raw.trim().lowercase()
            .replace("\uFEFF", "")
            .replace(Regex("[()\\[\\]/:._-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun detectHeaderRow(rows: List<List<String>>): Pair<Int, ColumnMapping>? {
        for (i in rows.indices.take(25)) {
            val row = rows[i]
            if (row.size < 2) continue
            val mapping = mapHeaderRow(row)
            if (mapping != null) return i to mapping
        }
        return null
    }

    private fun mapHeaderRow(cells: List<String>): ColumnMapping? {
        var nameCol: Int? = null
        var codeCol: Int? = null
        var genderCol: Int? = null
        var caCol: Int? = null
        var midCol: Int? = null
        var finCol: Int? = null

        cells.forEachIndexed { idx, raw ->
            val h = norm(raw)
            if (h.isEmpty()) return@forEachIndexed
            when {
                nameCol == null && (
                    h.contains("student name") || h == "name" || h == "full name" || h == "fullname" ||
                        h.contains("የተማሪ ስም") || h == "ስም" || h.contains("ሙሉ ስም")
                    ) -> nameCol = idx

                codeCol == null && (
                    h.contains("student id") || h == "id" || h.contains("roll") || h == "code" ||
                        h == "reg no" || h == "admission" || h.contains("መታወቂያ") || h.contains("ተራ ቁጥር") || h == "ኮድ"
                    ) -> codeCol = idx

                genderCol == null && (
                    h == "gender" || h == "sex" || h == "m f" || h == "ጾታ"
                    ) -> genderCol = idx

                caCol == null && (
                    h == "ca" || h.startsWith("ca ") || h.contains("continuous") || h.contains("assessment") ||
                        h.contains("quiz") || h.contains("assignment") || h.contains("ተከታታይ") || h.contains("ሲኤ")
                    ) -> caCol = idx

                midCol == null && (
                    h.contains("midterm") || h.contains("mid term") || h == "mid" || h.startsWith("mid ") ||
                        h.contains("መካከለኛ") || h.contains("ሚድ")
                    ) -> midCol = idx

                finCol == null && (
                    h == "final" || h.startsWith("final ") || h.contains("final exam") ||
                        h.contains("ማጠቃለያ") || h.contains("ፋይናል")
                    ) -> finCol = idx
            }
        }

        // Require at least a name column AND one other relevant column to confirm header row
        val resolvedName = nameCol ?: return null
        val matchedOthers = listOf(codeCol, genderCol, caCol, midCol, finCol).count { it != null }
        if (matchedOthers == 0) return null
        return ColumnMapping(
            nameCol = resolvedName,
            codeCol = codeCol,
            genderCol = genderCol,
            caCol = caCol,
            midtermCol = midCol,
            finalCol = finCol,
        )
    }

    fun rowsToRecords(rows: List<List<String>>): List<ImportedStudentRecord> {
        if (rows.isEmpty()) return emptyList()
        val detected = detectHeaderRow(rows)
        val startIndex: Int
        val mapping: ColumnMapping

        if (detected != null) {
            startIndex = detected.first + 1
            mapping = detected.second
        } else {
            // Fallback assumption: No header -> Col0=Name (or Col0=ID, Col1=Name if col0 looks numeric)
            val first = rows.first()
            val col0LooksId = first.size >= 2 && first[0].trim().all { it.isDigit() || it == '-' || it == '.' }
            startIndex = 0
            mapping = if (col0LooksId) {
                ColumnMapping(
                    nameCol = 1,
                    codeCol = 0,
                    genderCol = if (first.size >= 6) 2 else null,
                    caCol = if (first.size >= 6) 3 else first.getOrNull(2)?.let { 2 },
                    midtermCol = if (first.size >= 6) 4 else first.getOrNull(3)?.let { 3 },
                    finalCol = if (first.size >= 6) 5 else first.getOrNull(4)?.let { 4 },
                )
            } else {
                ColumnMapping(
                    nameCol = 0,
                    codeCol = null,
                    genderCol = null,
                    caCol = first.getOrNull(1)?.let { 1 },
                    midtermCol = first.getOrNull(2)?.let { 2 },
                    finalCol = first.getOrNull(3)?.let { 3 },
                )
            }
        }

        val summaryPrefixes = listOf(
            "average", "class average", "highest", "lowest", "total", "pass rate",
            "summary", "grand total", "አማካይ", "ከፍተኛ", "ዝቅተኛ", "ድምር", "ጠቅላላ",
        )
        val out = mutableListOf<ImportedStudentRecord>()
        for (i in startIndex until rows.size) {
            val r = rows[i]
            val name = r.getOrNull(mapping.nameCol)?.trim().orEmpty()
            if (name.isEmpty()) continue
            val col0Lower = r.getOrNull(0)?.trim()?.lowercase().orEmpty()
            val codeLower = mapping.codeCol?.let { r.getOrNull(it)?.trim()?.lowercase().orEmpty() }.orEmpty()
            val nameLower = name.lowercase()
            val isSummaryRow = summaryPrefixes.any { prefix ->
                nameLower.startsWith(prefix) || col0Lower.startsWith(prefix) || codeLower.startsWith(prefix)
            }
            val nameLooksNumericOnly = name.all { it.isDigit() || it == '/' || it == '.' || it == '-' || it == '%' || it == ' ' }
            if (isSummaryRow || nameLooksNumericOnly) {
                continue
            }

            out.add(
                ImportedStudentRecord(
                    fullName = name,
                    studentCode = mapping.codeCol?.let { r.getOrNull(it)?.trim().orEmpty() }.orEmpty(),
                    gender = normalizeGender(mapping.genderCol?.let { r.getOrNull(it).orEmpty() }.orEmpty()),
                    caScore = parseScore(mapping.caCol?.let { r.getOrNull(it) }),
                    midtermScore = parseScore(mapping.midtermCol?.let { r.getOrNull(it) }),
                    finalScore = parseScore(mapping.finalCol?.let { r.getOrNull(it) }),
                )
            )
        }
        return out
    }

    private fun normalizeGender(raw: String): String {
        return when (raw.trim().lowercase()) {
            "m", "male", "boy", "ወ", "ወንድ" -> "M"
            "f", "female", "girl", "ሴ", "ሴት" -> "F"
            else -> ""
        }
    }

    fun parseScore(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(",", ".")
            .replace("%", "")
        if (cleaned == "-" || cleaned.equals("N/A", ignoreCase = true)) return null
        return cleaned.toDoubleOrNull()
    }

    fun xmlEscape(text: String): String = buildString(text.length + 8) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\u0000', '\u0001', '\u0002', '\u0003', '\u0004', '\u0005', '\u0006', '\u0007',
                '\u0008', '\u000B', '\u000C', '\u000E', '\u000F' -> {} // strip invalid XML 1.0 chars
                else -> append(ch)
            }
        }
    }
}
