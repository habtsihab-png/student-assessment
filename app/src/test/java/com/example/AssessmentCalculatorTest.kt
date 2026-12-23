package com.example

import com.example.data.local.AssessmentSettingsEntity
import com.example.data.local.MarkEntity
import com.example.data.local.StudentEntity
import com.example.domain.AssessmentCalculator
import com.example.domain.PerformanceBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentCalculatorTest {

    private val defaultSettings = AssessmentSettingsEntity(
        caWeight = 25.0,
        midtermWeight = 10.0,
        finalWeight = 15.0,
    )

    @Test
    fun `initial weights sum to 50`() {
        assertEquals(50.0, defaultSettings.totalWeight, 1e-6)
    }

    @Test
    fun `performance band boundary classification`() {
        assertEquals(PerformanceBand.UNASSESSED, AssessmentCalculator.classifyBand(0.0, false))
        assertEquals(PerformanceBand.BELOW_50, AssessmentCalculator.classifyBand(49.99, true))
        assertEquals(PerformanceBand.BETWEEN_50_75, AssessmentCalculator.classifyBand(50.0, true))
        assertEquals(PerformanceBand.BETWEEN_50_75, AssessmentCalculator.classifyBand(74.99, true))
        assertEquals(PerformanceBand.ABOVE_75, AssessmentCalculator.classifyBand(75.0, true))
        assertEquals(PerformanceBand.ABOVE_75, AssessmentCalculator.classifyBand(100.0, true))
    }

    @Test
    fun `computes averages, highs, lows, ranks, and bands accurately`() {
        val students = listOf(
            StudentEntity(id = 1, sectionId = 1, studentCode = "6A-01", fullName = "Abebe SecretName"),
            StudentEntity(id = 2, sectionId = 1, studentCode = "6A-02", fullName = "Almaz Confidential"),
            StudentEntity(id = 3, sectionId = 1, studentCode = "6A-03", fullName = "Dawit PrivateId"),
            StudentEntity(id = 4, sectionId = 1, studentCode = "6A-04", fullName = "Hanna Unassessed"),
        )
        val marks = mapOf(
            1L to MarkEntity(studentId = 1, sectionId = 1, caScore = 20.0, midtermScore = 8.0, finalScore = 12.0), // 40/50 = 80% (>=75)
            2L to MarkEntity(studentId = 2, sectionId = 1, caScore = 15.0, midtermScore = 5.0, finalScore = 10.0), // 30/50 = 60% (50-74.99)
            3L to MarkEntity(studentId = 3, sectionId = 1, caScore = 10.0, midtermScore = 4.0, finalScore = 6.0),  // 20/50 = 40% (<50)
        )

        val rows = AssessmentCalculator.buildRows(students, marks, defaultSettings)
        assertEquals(1, rows.first { it.student.id == 1L }.rank)
        assertEquals(2, rows.first { it.student.id == 2L }.rank)
        assertEquals(3, rows.first { it.student.id == 3L }.rank)
        assertEquals(null, rows.first { it.student.id == 4L }.rank)

        val stats = AssessmentCalculator.computeStats(1L, "6A", "Grade 6", rows, defaultSettings)
        assertEquals(4, stats.totalStudents)
        assertEquals(3, stats.assessedStudents)
        assertEquals(1, stats.unassessedStudents)
        assertEquals(30.0, stats.averageTotal, 1e-6)
        assertEquals(60.0, stats.averagePercentage, 1e-6)
        assertEquals(40.0, stats.highestTotal, 1e-6)
        assertEquals(20.0, stats.lowestTotal, 1e-6)
        assertEquals(1, stats.below50Count)
        assertEquals(1, stats.between50And75Count)
        assertEquals(1, stats.above75Count)
        assertEquals(200.0 / 3.0, stats.passRatePercentage, 1e-4)

        // Strictly verify NO personal student names or IDs leak into the Gemini AI payload!
        val aiPayload = stats.toAnonymousAiSummary("2026", "Mathematics")
        assertTrue(aiPayload.contains("Grade 6 - 6A"))
        assertTrue(aiPayload.contains("Below 50%: 1"))
        assertFalse(aiPayload.contains("Abebe"))
        assertFalse(aiPayload.contains("Almaz"))
        assertFalse(aiPayload.contains("Dawit"))
        assertFalse(aiPayload.contains("Hanna"))
        assertFalse(aiPayload.contains("6A-01"))
        assertFalse(aiPayload.contains("6A-02"))
    }

    @Test
    fun `custom weights recalculate percentages properly`() {
        val customSettings = defaultSettings.copy(caWeight = 40.0, midtermWeight = 20.0, finalWeight = 40.0)
        val student = StudentEntity(id = 10, sectionId = 1, fullName = "Test Learner")
        val mark = MarkEntity(studentId = 10, sectionId = 1, caScore = 30.0, midtermScore = 15.0, finalScore = 35.0)
        val rows = AssessmentCalculator.buildRows(listOf(student), mapOf(10L to mark), customSettings)
        assertEquals(80.0, rows.first().totalScore, 1e-6)
        assertEquals(80.0, rows.first().percentage, 1e-6)
        assertEquals(PerformanceBand.ABOVE_75, rows.first().band)
    }
}
