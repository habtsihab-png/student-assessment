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

/**
 * Pure Kotlin OOXML (.docx) Word report generator & table importer.
 * Zero external dependencies — outputs real styled Word documents readable by MS Word, LibreOffice, and Google Docs.
 */
object DocxDocumentCodec {

    fun exportSectionReport(
        rows: List<StudentAssessmentRow>,
        stats: SectionStatistics,
        settings: AssessmentSettingsEntity,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml())
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "word/_rels/document.xml.rels", documentRelsXml())
            writeZipEntry(zip, "word/styles.xml", stylesXml())
            writeZipEntry(zip, "word/document.xml", buildDocumentXml(rows, stats, settings))
        }
        return baos.toByteArray()
    }

    fun importDocx(input: InputStream): List<ImportedStudentRecord> {
        var docXmlBytes: ByteArray? = null
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                    docXmlBytes = zis.readBytes()
                    break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val bytes = docXmlBytes ?: error("Invalid DOCX file: word/document.xml not found.")
        val tables = parseWordTables(bytes)
        // Prefer the table with the most rows / valid detected header
        for (table in tables.sortedByDescending { it.size }) {
            val records = DocumentHeaderMatcher.rowsToRecords(table)
            if (records.isNotEmpty()) return records
        }
        return emptyList()
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun documentRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Noto Sans Ethiopic"/>
        <w:sz w:val="20"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
</w:styles>"""

    private fun buildDocumentXml(
        rows: List<StudentAssessmentRow>,
        stats: SectionStatistics,
        settings: AssessmentSettingsEntity,
    ): String = buildString {
        val isAm = settings.isAmharic
        val schoolTitle = settings.schoolName.ifBlank { if (isAm) "የተማሪዎች ምዘና ሪፖርት" else "Student Assessment Report" }
        val subject = settings.subject.ifBlank { "-" }

        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")

        // Title Banner
        append(para(schoolTitle, bold = true, sizeHalfPts = 36, colorHex = "0E5A4C", spaceAfter = 60))
        append(
            para(
                "${if (isAm) "የክፍል ደረጃ እና ምድብ" else "Grade & Section"}: ${stats.gradeName} — ${stats.sectionName}   |   " +
                    "${if (isAm) "ትምህርት" else "Subject"}: $subject   |   " +
                    "${if (isAm) "ዓመተ ትምህርት" else "Year"}: ${settings.academicYear}",
                bold = false,
                sizeHalfPts = 21,
                colorHex = "475750",
                spaceAfter = 160
            )
        )

        // Weights & Summary Heading
        append(
            para(
                if (isAm) "የምዘና ክብደት እና የክፍል አፈጻጸም ማጠቃለያ" else "Assessment Weights & Performance Summary",
                bold = true,
                sizeHalfPts = 24,
                colorHex = "0E5A4C",
                spaceAfter = 80
            )
        )

        // KPI Summary Table
        append(tableStart())
        append(
            tableRow(
                listOf(
                    if (isAm) "ክብደት (CA/Mid/Final/Total)" else "Weights (CA/Mid/Final/Total)",
                    if (isAm) "አማካይ" else "Average",
                    if (isAm) "ከፍተኛ / ዝቅተኛ" else "High / Low",
                    "< 50%",
                    "50 – 74.99%",
                    "≥ 75%",
                ),
                fillHex = "0E5A4C",
                textColor = "FFFFFF",
                bold = true,
            )
        )
        val avgStr = if (stats.assessedStudents > 0) "${formatScore(stats.averageTotal)} (${formatPercent(stats.averagePercentage)}%)" else "-"
        val hiLoStr = if (stats.assessedStudents > 0) "${formatScore(stats.highestTotal)} / ${formatScore(stats.lowestTotal)}" else "-"
        append(
            tableRow(
                listOf(
                    "${formatScore(settings.caWeight)} / ${formatScore(settings.midtermWeight)} / ${formatScore(settings.finalWeight)} / ${formatScore(settings.totalWeight)}",
                    avgStr,
                    hiLoStr,
                    "${stats.below50Count} (${formatPercent(stats.below50Percent)}%)",
                    "${stats.between50And75Count} (${formatPercent(stats.between50And75Percent)}%)",
                    "${stats.above75Count} (${formatPercent(stats.above75Percent)}%)",
                ),
                fillHex = "F5F7F5",
                textColor = "141E1A",
                bold = false,
            )
        )
        append("</w:tbl>")

        append(para("", bold = false, sizeHalfPts = 14, colorHex = "000000", spaceAfter = 160))

        // Roster Table Heading
        append(
            para(
                "${if (isAm) "የተማሪዎች ውጤት ዝርዝር" else "Student Assessment Results"} (${stats.assessedStudents}/${stats.totalStudents})",
                bold = true,
                sizeHalfPts = 24,
                colorHex = "0E5A4C",
                spaceAfter = 80
            )
        )

        // Student Marks Table (clean headers so Word re-import works seamlessly!)
        append(tableStart())
        append(
            tableRow(
                if (isAm) {
                    listOf(
                        "መታወቂያ", "የተማሪ ስም", "ጾታ",
                        "ተከታታይ (${formatScore(settings.caWeight)})",
                        "መካከለኛ (${formatScore(settings.midtermWeight)})",
                        "ማጠቃለያ (${formatScore(settings.finalWeight)})",
                        "ድምር", "%", "ደረጃ"
                    )
                } else {
                    listOf(
                        "Student ID", "Student Name", "Gender",
                        "CA (${formatScore(settings.caWeight)})",
                        "Midterm (${formatScore(settings.midtermWeight)})",
                        "Final (${formatScore(settings.finalWeight)})",
                        "Total", "%", "Rank"
                    )
                },
                fillHex = "0E5A4C",
                textColor = "FFFFFF",
                bold = true,
            )
        )

        rows.forEachIndexed { idx, r ->
            val bg = when {
                r.band == PerformanceBand.BELOW_50 -> "FCEAE8"
                idx % 2 == 1 -> "F5F7F5"
                else -> "FFFFFF"
            }
            append(
                tableRow(
                    listOf(
                        r.student.studentCode,
                        r.student.fullName,
                        r.student.gender,
                        r.caScore?.let { formatScore(it) } ?: "-",
                        r.midtermScore?.let { formatScore(it) } ?: "-",
                        r.finalScore?.let { formatScore(it) } ?: "-",
                        if (r.hasAnyMark) formatScore(r.totalScore) else "-",
                        if (r.hasAnyMark) "${formatPercent(r.percentage)}%" else "-",
                        r.rank?.toString() ?: "-",
                    ),
                    fillHex = bg,
                    textColor = "141E1A",
                    bold = false,
                )
            )
        }
        append("</w:tbl>")

        // Section properties (A4 Landscape margins for crisp printable tables)
        append(
            """<w:sectPr>
              <w:pgSz w:w="16838" w:h="11906" w:orient="landscape"/>
              <w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720"/>
            </w:sectPr>"""
        )
        append("</w:body></w:document>")
    }

    private fun para(
        text: String,
        bold: Boolean,
        sizeHalfPts: Int,
        colorHex: String,
        spaceAfter: Int,
    ): String = """<w:p>
      <w:pPr><w:spacing w:after="$spaceAfter"/></w:pPr>
      <w:r>
        <w:rPr>
          <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Noto Sans Ethiopic"/>
          ${if (bold) "<w:b/>" else ""}
          <w:color w:val="$colorHex"/>
          <w:sz w:val="$sizeHalfPts"/>
        </w:rPr>
        <w:t xml:space="preserve">${DocumentHeaderMatcher.xmlEscape(text)}</w:t>
      </w:r>
    </w:p>"""

    private fun tableStart(): String = """<w:tbl>
      <w:tblPr>
        <w:tblW w:w="5000" w:type="pct"/>
        <w:tblBorders>
          <w:top w:val="single" w:sz="6" w:color="C2CEC8"/>
          <w:left w:val="single" w:sz="6" w:color="C2CEC8"/>
          <w:bottom w:val="single" w:sz="6" w:color="C2CEC8"/>
          <w:right w:val="single" w:sz="6" w:color="C2CEC8"/>
          <w:insideH w:val="single" w:sz="4" w:color="DCE4DF"/>
          <w:insideV w:val="single" w:sz="4" w:color="DCE4DF"/>
        </w:tblBorders>
      </w:tblPr>"""

    private fun tableRow(
        cells: List<String>,
        fillHex: String,
        textColor: String,
        bold: Boolean,
    ): String = buildString {
        append("<w:tr>")
        cells.forEach { cellText ->
            append(
                """<w:tc>
                  <w:tcPr>
                    <w:shd w:val="clear" w:fill="$fillHex"/>
                    <w:tcMar>
                      <w:top w:w="70" w:type="dxa"/>
                      <w:left w:w="90" w:type="dxa"/>
                      <w:bottom w:w="70" w:type="dxa"/>
                      <w:right w:w="90" w:type="dxa"/>
                    </w:tcMar>
                  </w:tcPr>
                  <w:p>
                    <w:pPr><w:spacing w:after="0"/></w:pPr>
                    <w:r>
                      <w:rPr>
                        <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Noto Sans Ethiopic"/>
                        ${if (bold) "<w:b/>" else ""}
                        <w:color w:val="$textColor"/>
                        <w:sz w:val="18"/>
                      </w:rPr>
                      <w:t xml:space="preserve">${DocumentHeaderMatcher.xmlEscape(cellText)}</w:t>
                    </w:r>
                  </w:p>
                </w:tc>"""
            )
        }
        append("</w:tr>")
    }

    private fun parseWordTables(bytes: ByteArray): List<List<List<String>>> {
        val tables = mutableListOf<List<List<String>>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentTable: MutableList<List<String>>? = null
        var currentRow: MutableList<String>? = null
        var currentCell: StringBuilder? = null
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                    "tbl" -> currentTable = mutableListOf()
                    "tr" -> if (currentTable != null) currentRow = mutableListOf()
                    "tc" -> if (currentRow != null) currentCell = StringBuilder()
                    "t" -> if (currentCell != null) inText = true
                }
                XmlPullParser.TEXT -> if (inText) currentCell?.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                    "t" -> inText = false
                    "tc" -> {
                        currentCell?.let { currentRow?.add(it.toString().trim()) }
                        currentCell = null
                    }
                    "tr" -> {
                        currentRow?.let { if (it.any { c -> c.isNotBlank() }) currentTable?.add(it) }
                        currentRow = null
                    }
                    "tbl" -> {
                        currentTable?.let { if (it.isNotEmpty()) tables.add(it) }
                        currentTable = null
                    }
                }
            }
            event = parser.next()
        }
        return tables
    }
}
