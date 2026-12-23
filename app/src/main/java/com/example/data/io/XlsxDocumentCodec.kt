package com.example.data.io

import com.example.data.ImportedStudentRecord
import com.example.data.local.AssessmentSettingsEntity
import com.example.domain.PerformanceBand
import com.example.domain.SectionStatistics
import com.example.domain.StudentAssessmentRow
import com.example.domain.formatPercent
import com.example.domain.formatScore
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class SectionExportBundle(
    val sheetName: String,
    val rows: List<StudentAssessmentRow>,
    val stats: SectionStatistics,
)

/**
 * Pure Kotlin OOXML (.xlsx) writer & reader with zero external dependencies.
 * Generates genuine Excel spreadsheets readable by Microsoft Excel, Google Sheets, and WPS Office.
 */
object XlsxDocumentCodec {

    fun exportWorkbook(
        bundles: List<SectionExportBundle>,
        settings: AssessmentSettingsEntity,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(bundles.size))
            writeZipEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml(bundles))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(bundles.size))
            writeZipEntry(zip, "xl/styles.xml", buildStylesXml())
            bundles.forEachIndexed { index, bundle ->
                writeZipEntry(
                    zip,
                    "xl/worksheets/sheet${index + 1}.xml",
                    buildSheetXml(bundle, settings),
                )
            }
        }
        return baos.toByteArray()
    }

    fun importXlsx(input: InputStream): List<ImportedStudentRecord> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val lower = entry.name.lowercase()
                    if (lower == "xl/sharedstrings.xml" || lower.startsWith("xl/worksheets/sheet")) {
                        entries[lower] = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedstrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val firstSheetEntry = entries.entries
            .filter { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }
            .minByOrNull { it.key }
            ?: error("Invalid XLSX file: no worksheet found.")

        val tableRows = parseWorksheetRows(firstSheetEntry.value, sharedStrings)
        return DocumentHeaderMatcher.rowsToRecords(tableRows)
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        val entry = ZipEntry(path)
        zip.putNextEntry(entry)
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun sanitizeSheetName(raw: String, fallbackIndex: Int): String {
        val cleaned = raw.replace(Regex("[\\\\/?*\\[\\]:]"), " ").trim().take(28)
        return cleaned.ifEmpty { "Section $fallbackIndex" }
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildRootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun buildWorkbookXml(bundles: List<SectionExportBundle>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        bundles.forEachIndexed { idx, b ->
            val safeName = DocumentHeaderMatcher.xmlEscape(sanitizeSheetName(b.sheetName, idx + 1))
            append("""<sheet name="$safeName" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    /**
     * Style indices (xf):
     * 0 = normal text
     * 1 = bold title (14pt dark emerald)
     * 2 = metadata label/value (subtle sage fill)
     * 3 = table header (emerald #0E5A4C fill, white bold text, centered)
     * 4 = bordered cell (left text)
     * 5 = bordered numeric cell (centered)
     * 6 = band High (#D9F3E9)
     * 7 = band Mid (#FDF2DA)
     * 8 = band Low (#FCEAE8)
     * 9 = summary bold row (#EAF0EC)
     */
    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="5">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FF0E5A4C"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF141E1A"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0E5A4C"/><name val="Calibri"/></font>
  </fonts>
  <fills count="8">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0E5A4C"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFEAF0EC"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD9F3E9"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFDF2DA"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFCEAE8"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF5F7F5"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFC2CEC8"/></left>
      <right style="thin"><color rgb="FFC2CEC8"/></right>
      <top style="thin"><color rgb="FFC2CEC8"/></top>
      <bottom style="thin"><color rgb="FFC2CEC8"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="10">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="4" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""

    private fun buildSheetXml(bundle: SectionExportBundle, settings: AssessmentSettingsEntity): String = buildString {
        val isAm = settings.isAmharic
        val stats = bundle.stats
        val school = settings.schoolName.ifBlank { if (isAm) "የተማሪዎች ምዘና መዝገብ" else "Student Assessment Report" }
        val subject = settings.subject.ifBlank { "-" }

        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("""<cols>""")
        append("""<col min="1" max="1" width="7" customWidth="1"/>""")
        append("""<col min="2" max="2" width="13" customWidth="1"/>""")
        append("""<col min="3" max="3" width="28" customWidth="1"/>""")
        append("""<col min="4" max="4" width="10" customWidth="1"/>""")
        append("""<col min="5" max="8" width="13" customWidth="1"/>""")
        append("""<col min="9" max="9" width="13" customWidth="1"/>""")
        append("""<col min="10" max="10" width="9" customWidth="1"/>""")
        append("""<col min="11" max="11" width="18" customWidth="1"/>""")
        append("""</cols>""")
        append("""<sheetData>""")

        // Title Row 1
        append("""<row r="1" ht="26" customHeight="1">""")
        append(inlineStrCell("A1", "$school — ${stats.gradeName} / ${stats.sectionName}", 1))
        append("</row>")

        // Metadata Row 2
        append("""<row r="2" ht="20" customHeight="1">""")
        append(inlineStrCell("A2", if (isAm) "ትምህርት:" else "Subject:", 2))
        append(inlineStrCell("B2", subject, 2))
        append(inlineStrCell("C2", "${if (isAm) "ዓመተ ትምህርት" else "Academic Year"}: ${settings.academicYear}", 2))
        append(inlineStrCell("D2", if (isAm) "ክብደት:" else "Weights:", 2))
        append(inlineStrCell("E2", "CA ${formatScore(settings.caWeight)}", 2))
        append(inlineStrCell("F2", "Mid ${formatScore(settings.midtermWeight)}", 2))
        append(inlineStrCell("G2", "Final ${formatScore(settings.finalWeight)}", 2))
        append(inlineStrCell("H2", "Total ${formatScore(settings.totalWeight)}", 2))
        append("</row>")

        // Performance summary banner Row 3
        append("""<row r="3" ht="20" customHeight="1">""")
        val avgText = if (stats.assessedStudents > 0) "${formatScore(stats.averageTotal)} (${formatPercent(stats.averagePercentage)}%)" else "-"
        val hiText = if (stats.assessedStudents > 0) formatScore(stats.highestTotal) else "-"
        val loText = if (stats.assessedStudents > 0) formatScore(stats.lowestTotal) else "-"
        append(inlineStrCell("A3", if (isAm) "አማካይ:" else "Avg:", 9))
        append(inlineStrCell("B3", avgText, 9))
        append(inlineStrCell("C3", "${if (isAm) "ከፍተኛ" else "High"}: $hiText  |  ${if (isAm) "ዝቅተኛ" else "Low"}: $loText", 9))
        append(inlineStrCell("D3", "<50%: ${stats.below50Count}", 8))
        append(inlineStrCell("E3", "50-74.99%: ${stats.between50And75Count}", 7))
        append(inlineStrCell("F3", ">=75%: ${stats.above75Count}", 6))
        append("</row>")

        // Table Header Row 5
        val headers = if (isAm) {
            listOf(
                "ተ.ቁ", "መታወቂያ", "የተማሪ ስም", "ጾታ",
                "ተከታታይ (${formatScore(settings.caWeight)})",
                "መካከለኛ (${formatScore(settings.midtermWeight)})",
                "ማጠቃለያ (${formatScore(settings.finalWeight)})",
                "ድምር (${formatScore(settings.totalWeight)})",
                "መቶኛ (%)", "ደረጃ", "ሁኔታ"
            )
        } else {
            listOf(
                "No.", "Student ID", "Student Name", "Gender",
                "CA (${formatScore(settings.caWeight)})",
                "Midterm (${formatScore(settings.midtermWeight)})",
                "Final (${formatScore(settings.finalWeight)})",
                "Total (${formatScore(settings.totalWeight)})",
                "Percent (%)", "Rank", "Performance"
            )
        }
        append("""<row r="5" ht="28" customHeight="1">""")
        headers.forEachIndexed { c, h ->
            append(inlineStrCell("${colLetter(c)}5", h, 3))
        }
        append("</row>")

        // Student Data Rows starting at row 6
        bundle.rows.forEachIndexed { idx, r ->
            val excelRow = 6 + idx
            append("""<row r="$excelRow" ht="21" customHeight="1">""")
            append(numCell("A$excelRow", (idx + 1).toDouble(), 5))
            append(inlineStrCell("B$excelRow", r.student.studentCode, 5))
            append(inlineStrCell("C$excelRow", r.student.fullName, 4))
            append(inlineStrCell("D$excelRow", r.student.gender, 5))
            if (r.caScore != null) append(numCell("E$excelRow", r.caScore, 5)) else append(emptyCell("E$excelRow", 5))
            if (r.midtermScore != null) append(numCell("F$excelRow", r.midtermScore, 5)) else append(emptyCell("F$excelRow", 5))
            if (r.finalScore != null) append(numCell("G$excelRow", r.finalScore, 5)) else append(emptyCell("G$excelRow", 5))
            if (r.hasAnyMark) {
                append(formulaNumCell("H$excelRow", "SUM(E$excelRow:G$excelRow)", r.totalScore, 5))
                val pctVal = formatPercent(r.percentage).toDoubleOrNull() ?: r.percentage
                append(numCell("I$excelRow", pctVal, 5))
                append(numCell("J$excelRow", (r.rank ?: 0).toDouble(), 5))
            } else {
                append(emptyCell("H$excelRow", 5))
                append(emptyCell("I$excelRow", 5))
                append(emptyCell("J$excelRow", 5))
            }
            val (bandLabel, styleIdx) = when (r.band) {
                PerformanceBand.BELOW_50 -> (if (isAm) "ከ50% በታች" else "Below 50%") to 8
                PerformanceBand.BETWEEN_50_75 -> (if (isAm) "50–74.99%" else "50-74.99%") to 7
                PerformanceBand.ABOVE_75 -> (if (isAm) "75% እና በላይ" else "75%+") to 6
                PerformanceBand.UNASSESSED -> (if (isAm) "ያልተሞላ" else "Pending") to 5
            }
            append(inlineStrCell("K$excelRow", bandLabel, styleIdx))
            append("</row>")
        }

        append("</sheetData></worksheet>")
    }

    private fun inlineStrCell(ref: String, text: String, style: Int): String =
        """<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">${DocumentHeaderMatcher.xmlEscape(text)}</t></is></c>"""

    private fun numCell(ref: String, value: Double, style: Int): String =
        """<c r="$ref" s="$style"><v>${formatScore(value)}</v></c>"""

    private fun formulaNumCell(ref: String, formula: String, cached: Double, style: Int): String =
        """<c r="$ref" s="$style"><f>$formula</f><v>${formatScore(cached)}</v></c>"""

    private fun emptyCell(ref: String, style: Int): String =
        """<c r="$ref" s="$style"/>"""

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun colRefToIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                idx = idx * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var inSi = false
        var inT = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                    "si" -> { inSi = true; current.setLength(0) }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inSi && inT) current.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                    "t" -> inT = false
                    "si" -> { result.add(current.toString()); inSi = false }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentRow = mutableMapOf<Int, String>()
        var currentColIdx = 0
        var currentType = ""
        var inValue = false
        var inInlineT = false
        val cellText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                    "row" -> currentRow = mutableMapOf()
                    "c" -> {
                        val ref = parser.getAttributeValue(null, "r").orEmpty()
                        currentColIdx = if (ref.isNotEmpty()) colRefToIndex(ref) else currentRow.size
                        currentType = parser.getAttributeValue(null, "t").orEmpty()
                        cellText.setLength(0)
                    }
                    "v" -> inValue = true
                    "t" -> inInlineT = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineT) cellText.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                    "v" -> inValue = false
                    "t" -> inInlineT = false
                    "c" -> {
                        val raw = cellText.toString().trim()
                        val resolved = if (currentType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                        } else {
                            raw
                        }
                        currentRow[currentColIdx] = resolved
                    }
                    "row" -> {
                        val maxCol = currentRow.keys.maxOrNull()
                        if (maxCol != null) {
                            val rowList = List(maxCol + 1) { c -> currentRow[c].orEmpty() }
                            if (rowList.any { it.isNotBlank() }) rows.add(rowList)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }
}
