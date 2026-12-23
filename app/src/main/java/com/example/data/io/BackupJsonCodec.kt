package com.example.data.io

import com.example.data.BackupPayload
import com.example.data.local.AssessmentSettingsEntity
import com.example.data.local.GradeEntity
import com.example.data.local.MarkEntity
import com.example.data.local.SectionEntity
import com.example.data.local.StudentEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.nio.charset.StandardCharsets

object BackupJsonCodec {

    fun encode(payload: BackupPayload): ByteArray {
        val root = JSONObject().apply {
            put("app", "StudentAssessment")
            put("schemaVersion", payload.schemaVersion)
            put("exportedAtMillis", payload.exportedAtMillis)
            put(
                "settings",
                JSONObject().apply {
                    put("schoolName", payload.settings.schoolName)
                    put("academicYear", payload.settings.academicYear)
                    put("subject", payload.settings.subject)
                    put("languageCode", payload.settings.languageCode)
                    put("caWeight", payload.settings.caWeight)
                    put("midtermWeight", payload.settings.midtermWeight)
                    put("finalWeight", payload.settings.finalWeight)
                    put("activeGradeId", payload.settings.activeGradeId)
                    put("activeSectionId", payload.settings.activeSectionId)
                    put("darkMode", payload.settings.darkMode)
                }
            )
            put(
                "grades",
                JSONArray().apply {
                    payload.grades.forEach { g ->
                        put(
                            JSONObject().apply {
                                put("id", g.id)
                                put("name", g.name)
                                put("sortOrder", g.sortOrder)
                            }
                        )
                    }
                }
            )
            put(
                "sections",
                JSONArray().apply {
                    payload.sections.forEach { s ->
                        put(
                            JSONObject().apply {
                                put("id", s.id)
                                put("gradeId", s.gradeId)
                                put("name", s.name)
                                put("sortOrder", s.sortOrder)
                            }
                        )
                    }
                }
            )
            put(
                "students",
                JSONArray().apply {
                    payload.students.forEach { st ->
                        put(
                            JSONObject().apply {
                                put("id", st.id)
                                put("sectionId", st.sectionId)
                                put("studentCode", st.studentCode)
                                put("fullName", st.fullName)
                                put("gender", st.gender)
                                put("createdAt", st.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "marks",
                JSONArray().apply {
                    payload.marks.forEach { m ->
                        put(
                            JSONObject().apply {
                                put("studentId", m.studentId)
                                put("sectionId", m.sectionId)
                                put("caScore", m.caScore ?: JSONObject.NULL)
                                put("midtermScore", m.midtermScore ?: JSONObject.NULL)
                                put("finalScore", m.finalScore ?: JSONObject.NULL)
                                put("updatedAt", m.updatedAt)
                            }
                        )
                    }
                }
            )
        }
        return root.toString(2).toByteArray(StandardCharsets.UTF_8)
    }

    fun decode(input: InputStream): BackupPayload {
        val text = input.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        require(root.has("grades") && root.has("sections")) {
            "Invalid backup file format."
        }
        val settingsObj = root.optJSONObject("settings") ?: JSONObject()
        val settings = AssessmentSettingsEntity(
            id = 1,
            schoolName = settingsObj.optString("schoolName", ""),
            academicYear = settingsObj.optString("academicYear", "2026 / 2018 E.C."),
            subject = settingsObj.optString("subject", ""),
            languageCode = settingsObj.optString("languageCode", "en"),
            caWeight = settingsObj.optDouble("caWeight", 25.0).coerceAtLeast(0.5),
            midtermWeight = settingsObj.optDouble("midtermWeight", 10.0).coerceAtLeast(0.5),
            finalWeight = settingsObj.optDouble("finalWeight", 15.0).coerceAtLeast(0.5),
            activeGradeId = settingsObj.optLong("activeGradeId", 1L),
            activeSectionId = settingsObj.optLong("activeSectionId", 1L),
            darkMode = settingsObj.optString("darkMode", "system"),
        )

        val gradesArr = root.getJSONArray("grades")
        val grades = (0 until gradesArr.length()).map { i ->
            val o = gradesArr.getJSONObject(i)
            GradeEntity(
                id = o.getLong("id"),
                name = o.getString("name"),
                sortOrder = o.optInt("sortOrder", i),
            )
        }

        val sectionsArr = root.getJSONArray("sections")
        val sections = (0 until sectionsArr.length()).map { i ->
            val o = sectionsArr.getJSONObject(i)
            SectionEntity(
                id = o.getLong("id"),
                gradeId = o.getLong("gradeId"),
                name = o.getString("name"),
                sortOrder = o.optInt("sortOrder", i),
            )
        }

        val studentsArr = root.optJSONArray("students") ?: JSONArray()
        val students = (0 until studentsArr.length()).map { i ->
            val o = studentsArr.getJSONObject(i)
            StudentEntity(
                id = o.getLong("id"),
                sectionId = o.getLong("sectionId"),
                studentCode = o.optString("studentCode", ""),
                fullName = o.getString("fullName"),
                gender = o.optString("gender", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }

        val marksArr = root.optJSONArray("marks") ?: JSONArray()
        val marks = (0 until marksArr.length()).map { i ->
            val o = marksArr.getJSONObject(i)
            MarkEntity(
                studentId = o.getLong("studentId"),
                sectionId = o.getLong("sectionId"),
                caScore = o.optNullableDouble("caScore"),
                midtermScore = o.optNullableDouble("midtermScore"),
                finalScore = o.optNullableDouble("finalScore"),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        return BackupPayload(
            schemaVersion = root.optInt("schemaVersion", 1),
            exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
            settings = settings,
            grades = grades,
            sections = sections,
            students = students,
            marks = marks,
        )
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN()) null else v
    }
}
