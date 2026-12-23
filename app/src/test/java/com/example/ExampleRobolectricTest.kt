package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AssessmentRepository
import com.example.data.io.BackupJsonCodec
import com.example.data.io.CsvDocumentCodec
import com.example.data.io.DocxDocumentCodec
import com.example.data.io.SectionExportBundle
import com.example.data.io.XlsxDocumentCodec
import com.example.data.local.AssessmentDatabase
import com.example.data.local.AssessmentSettingsEntity
import com.example.domain.AssessmentCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: AssessmentDatabase
    private lateinit var repo: AssessmentRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AssessmentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AssessmentRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `app name matches Student Assessment`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals("Student Assessment", context.getString(R.string.app_name))
    }

    @Test
    fun `seeds Grade 6 with sections 6A 6B 6C and zero fake students`() = runTest {
        repo.ensureSeeded()
        val grades = repo.gradesFlow.first()
        val sections = repo.sectionsFlow.first()
        val students = repo.studentsFlow.first()
        val settings = repo.settingsFlow.first()

        assertEquals(1, grades.size)
        assertEquals("Grade 6", grades.first().name)
        assertEquals(listOf("6A", "6B", "6C"), sections.map { it.name })
        assertTrue(students.isEmpty())
        assertEquals(25.0, settings.caWeight, 1e-6)
        assertEquals(10.0, settings.midtermWeight, 1e-6)
        assertEquals(15.0, settings.finalWeight, 1e-6)
        assertEquals(50.0, settings.totalWeight, 1e-6)
    }

    @Test
    fun `keeps students and marks strictly isolated by section and supports backup restore`() = runTest {
        repo.ensureSeeded()
        val sections = repo.sectionsFlow.first()
        val secA = sections.first { it.name == "6A" }
        val secB = sections.first { it.name == "6B" }

        val s1 = repo.addStudent(secA.id, "አበበ በቀለ", "6A-01", "M", 22.0, 9.0, 14.0)
        val s2 = repo.addStudent(secB.id, "Selamawit Haile", "6B-01", "F", 12.0, 5.0, 6.0)

        val secAStudents = db.dao().getStudentsForSectionOnce(secA.id)
        val secBStudents = db.dao().getStudentsForSectionOnce(secB.id)
        assertEquals(listOf(s1), secAStudents.map { it.id })
        assertEquals(listOf(s2), secBStudents.map { it.id })

        // Backup & restore round-trip
        val payload = repo.createBackupPayload()
        val encoded = BackupJsonCodec.encode(payload)
        db.dao().clearStudents()
        assertTrue(db.dao().getAllStudentsOnce().isEmpty())

        val decoded = BackupJsonCodec.decode(ByteArrayInputStream(encoded))
        repo.restoreBackupPayload(decoded)
        assertEquals(2, db.dao().getAllStudentsOnce().size)
        assertEquals(2, db.dao().getAllMarksOnce().size)
    }

    @Test
    fun `csv xlsx and docx export and re-import round trip with Amharic UTF-8`() = runTest {
        repo.ensureSeeded()
        val settings = AssessmentSettingsEntity(
            schoolName = "Bole Academy",
            subject = "Mathematics",
            languageCode = "en",
            caWeight = 25.0,
            midtermWeight = 10.0,
            finalWeight = 15.0,
        )
        val secA = repo.sectionsFlow.first().first { it.name == "6A" }
        repo.addStudent(secA.id, "አበበ ከበደ", "01", "M", 20.0, 8.0, 12.0)
        repo.addStudent(secA.id, "Tigist Alemu", "02", "F", 10.0, 4.0, 5.0)

        val students = db.dao().getStudentsForSectionOnce(secA.id)
        val marks = db.dao().getMarksForSectionOnce(secA.id).associateBy { it.studentId }
        val rows = AssessmentCalculator.buildRows(students, marks, settings)
        val stats = AssessmentCalculator.computeStats(secA.id, "6A", "Grade 6", rows, settings)

        // CSV round-trip
        val csvBytes = CsvDocumentCodec.exportSection(rows, stats, settings)
        val csvImported = CsvDocumentCodec.importCsv(ByteArrayInputStream(csvBytes))
        assertEquals(2, csvImported.size)
        assertTrue(csvImported.any { it.fullName == "አበበ ከበደ" && it.caScore == 20.0 && it.finalScore == 12.0 })

        // XLSX round-trip
        val xlsxBytes = XlsxDocumentCodec.exportWorkbook(
            listOf(SectionExportBundle("6A", rows, stats)),
            settings,
        )
        val xlsxImported = XlsxDocumentCodec.importXlsx(ByteArrayInputStream(xlsxBytes))
        assertEquals(2, xlsxImported.size)
        assertTrue(xlsxImported.any { it.fullName == "Tigist Alemu" && it.midtermScore == 4.0 })

        // DOCX round-trip
        val docxBytes = DocxDocumentCodec.exportSectionReport(rows, stats, settings)
        val docxImported = DocxDocumentCodec.importDocx(ByteArrayInputStream(docxBytes))
        assertEquals(2, docxImported.size)
        assertTrue(docxImported.any { it.fullName == "አበበ ከበደ" && it.caScore == 20.0 })
    }
}
