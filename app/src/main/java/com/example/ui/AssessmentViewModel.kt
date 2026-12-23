package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatMessage
import com.example.ai.GeminiAssistantService
import com.example.ai.NetworkMonitor
import com.example.data.AssessmentRepository
import com.example.data.BackupPayload
import com.example.data.io.BackupJsonCodec
import com.example.data.io.CsvDocumentCodec
import com.example.data.io.DocxDocumentCodec
import com.example.data.io.SectionExportBundle
import com.example.data.io.XlsxDocumentCodec
import com.example.data.local.AssessmentDatabase
import com.example.data.local.AssessmentSettingsEntity
import com.example.data.local.GradeEntity
import com.example.data.local.MarkEntity
import com.example.data.local.SectionEntity
import com.example.data.local.StudentEntity
import com.example.domain.AssessmentCalculator
import com.example.domain.SectionStatistics
import com.example.domain.StudentAssessmentRow
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "AssessmentViewModel"

enum class AppTab {
    OVERVIEW,
    STUDENTS,
    SCORES,
    REPORTS,
    AI,
}

enum class ExportFormat(val ext: String, val mimeType: String) {
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    CSV("csv", "text/csv"),
    BACKUP_JSON("json", "application/json"),
}

data class AssessmentUiState(
    val settings: AssessmentSettingsEntity = AssessmentSettingsEntity(),
    val grades: List<GradeEntity> = emptyList(),
    val allSections: List<SectionEntity> = emptyList(),
    val activeGrade: GradeEntity? = null,
    val activeGradeSections: List<SectionEntity> = emptyList(),
    val activeSection: SectionEntity? = null,
    val activeRows: List<StudentAssessmentRow> = emptyList(),
    val activeStats: SectionStatistics? = null,
    val allSectionStats: List<SectionStatistics> = emptyList(),
    val sectionStudentCounts: Map<Long, Int> = emptyMap(),
    val totalStudentsAllSections: Int = 0,
    val isOnline: Boolean = false,
)

class AssessmentViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AssessmentRepository(AssessmentDatabase.getInstance(application))
    private val geminiService = GeminiAssistantService()

    private val _allStudents = repository.studentsFlow
    private val _allMarks = repository.marksFlow

    val uiState: StateFlow<AssessmentUiState> = combine(
        repository.settingsFlow,
        repository.gradesFlow,
        repository.sectionsFlow,
        _allStudents,
        _allMarks,
    ) { settings, grades, sections, students, marks ->
        val activeGrade = grades.find { it.id == settings.activeGradeId } ?: grades.firstOrNull()
        val gradeSections = if (activeGrade != null) {
            sections.filter { it.gradeId == activeGrade.id }
        } else {
            emptyList()
        }
        val activeSection = gradeSections.find { it.id == settings.activeSectionId }
            ?: sections.find { it.id == settings.activeSectionId }
            ?: gradeSections.firstOrNull()
            ?: sections.firstOrNull()

        val marksByStudentId = marks.associateBy { it.studentId }
        val studentsBySection = students.groupBy { it.sectionId }

        val activeSectionStudents = if (activeSection != null) {
            studentsBySection[activeSection.id].orEmpty()
        } else {
            emptyList()
        }

        val activeRows = AssessmentCalculator.buildRows(
            students = activeSectionStudents,
            marksByStudentId = marksByStudentId,
            settings = settings,
        )

        val gradeById = grades.associateBy { it.id }
        val activeStats = activeSection?.let { sec ->
            AssessmentCalculator.computeStats(
                sectionId = sec.id,
                sectionName = sec.name,
                gradeName = gradeById[sec.gradeId]?.name.orEmpty(),
                rows = activeRows,
                settings = settings,
            )
        }

        val allSectionStats = sections.map { sec ->
            val secRows = AssessmentCalculator.buildRows(
                students = studentsBySection[sec.id].orEmpty(),
                marksByStudentId = marksByStudentId,
                settings = settings,
            )
            AssessmentCalculator.computeStats(
                sectionId = sec.id,
                sectionName = sec.name,
                gradeName = gradeById[sec.gradeId]?.name.orEmpty(),
                rows = secRows,
                settings = settings,
            )
        }

        AssessmentUiState(
            settings = settings,
            grades = grades,
            allSections = sections,
            activeGrade = activeGrade,
            activeGradeSections = gradeSections,
            activeSection = activeSection,
            activeRows = activeRows,
            activeStats = activeStats,
            allSectionStats = allSectionStats,
            sectionStudentCounts = studentsBySection.mapValues { it.value.size },
            totalStudentsAllSections = students.size,
            isOnline = _isOnline.value,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AssessmentUiState(),
    )

    private val _isOnline = MutableStateFlow(NetworkMonitor.isCurrentlyOnline(application))
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiSending = MutableStateFlow(false)
    val aiSending: StateFlow<Boolean> = _aiSending.asStateFlow()

    private val aiHistory = mutableListOf<Content>()
    private var nextMessageId = 1L

    private val _pendingRestorePayload = MutableStateFlow<BackupPayload?>(null)
    val pendingRestorePayload: StateFlow<BackupPayload?> = _pendingRestorePayload.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSeeded()
        }
        viewModelScope.launch {
            NetworkMonitor.observeOnline(application).collect { online ->
                _isOnline.value = online
            }
        }
    }

    // Store raw snapshots for multi-section workbook export
    private var cachedStudents: List<StudentEntity> = emptyList()
    private var cachedMarks: List<MarkEntity> = emptyList()

    init {
        viewModelScope.launch {
            _allStudents.collect { cachedStudents = it }
        }
        viewModelScope.launch {
            _allMarks.collect { cachedMarks = it }
        }
    }

    fun selectGrade(gradeId: Long) {
        viewModelScope.launch {
            val sections = uiState.value.allSections.filter { it.gradeId == gradeId }
            val nextSectionId = sections.firstOrNull()?.id ?: 0L
            repository.setActiveSection(gradeId, nextSectionId)
        }
    }

    fun selectSection(section: SectionEntity) {
        viewModelScope.launch {
            repository.setActiveSection(section.gradeId, section.id)
        }
    }

    fun setLanguage(languageCode: String) {
        viewModelScope.launch {
            repository.setLanguage(languageCode)
        }
    }

    fun setDarkMode(mode: String) {
        viewModelScope.launch {
            repository.updateSettings(uiState.value.settings.copy(darkMode = mode))
        }
    }

    fun saveSchoolProfile(schoolName: String, academicYear: String, subject: String) {
        viewModelScope.launch {
            repository.updateSettings(
                uiState.value.settings.copy(
                    schoolName = schoolName.trim(),
                    academicYear = academicYear.trim(),
                    subject = subject.trim(),
                )
            )
            emitToast(
                if (uiState.value.settings.isAmharic) "የትምህርት ቤት መረጃ ተቀምጧል።"
                else "School profile saved."
            )
        }
    }

    fun saveWeights(ca: Double, mid: Double, fin: Double) {
        if (ca <= 0.0 || mid <= 0.0 || fin <= 0.0) {
            emitToast(
                if (uiState.value.settings.isAmharic) "እያንዳንዱ ክብደት ከ0 በላይ መሆን አለበት።"
                else "Each weight must be greater than 0."
            )
            return
        }
        viewModelScope.launch {
            repository.updateSettings(
                uiState.value.settings.copy(
                    caWeight = ca,
                    midtermWeight = mid,
                    finalWeight = fin,
                )
            )
            emitToast(
                if (uiState.value.settings.isAmharic) "የምዘና ክብደቶች ተቀይረዋል።"
                else "Assessment weights updated."
            )
        }
    }

    fun addGrade(name: String, sectionsCsv: String) {
        if (name.isBlank()) return
        val sections = sectionsCsv.split(",", ";", "\n").map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf("${name.filter { it.isDigit() }.ifEmpty { name.take(1) }}A") }
        viewModelScope.launch {
            val firstSecId = repository.addGrade(name, sections)
            val createdGrade = uiState.value.grades.find { it.name.equals(name.trim(), ignoreCase = true) }
            if (createdGrade != null && firstSecId > 0L) {
                repository.setActiveSection(createdGrade.id, firstSecId)
            }
            emitToast(
                if (uiState.value.settings.isAmharic) "ክፍል \"$name\" ተጨምሯል።"
                else "Added $name with ${sections.size} section(s)."
            )
        }
    }

    fun renameGrade(grade: GradeEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repository.renameGrade(grade, newName) }
    }

    fun deleteGrade(grade: GradeEntity) {
        viewModelScope.launch {
            if (uiState.value.grades.size <= 1) {
                emitToast(
                    if (uiState.value.settings.isAmharic) "ቢያንስ አንድ ክፍል መኖር አለበት።"
                    else "At least one grade must remain."
                )
                return@launch
            }
            repository.deleteGrade(grade)
        }
    }

    fun addSection(gradeId: Long, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.addSection(gradeId, name)
            repository.setActiveSection(gradeId, id)
            emitToast(
                if (uiState.value.settings.isAmharic) "ምድብ \"$name\" ተጨምሯል።"
                else "Added section $name."
            )
        }
    }

    fun renameSection(section: SectionEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repository.renameSection(section, newName) }
    }

    fun deleteSection(section: SectionEntity) {
        viewModelScope.launch { repository.deleteSection(section) }
    }

    fun addStudent(fullName: String, studentCode: String, gender: String) {
        val secId = uiState.value.activeSection?.id ?: return
        if (fullName.isBlank()) return
        viewModelScope.launch {
            repository.addStudent(secId, fullName, studentCode, gender)
            emitToast(
                if (uiState.value.settings.isAmharic) "ተማሪ \"$fullName\" ተጨምሯል።"
                else "Added $fullName."
            )
        }
    }

    fun updateStudent(student: StudentEntity, fullName: String, studentCode: String, gender: String) {
        if (fullName.isBlank()) return
        viewModelScope.launch {
            repository.updateStudent(
                student.copy(
                    fullName = fullName,
                    studentCode = studentCode,
                    gender = gender,
                )
            )
            emitToast(
                if (uiState.value.settings.isAmharic) "የተማሪው መረጃ ተሻሽሏል።"
                else "Student updated."
            )
        }
    }

    fun deleteStudent(student: StudentEntity) {
        viewModelScope.launch {
            repository.deleteStudent(student)
            emitToast(
                if (uiState.value.settings.isAmharic) "ተማሪው ተሰርዟል።"
                else "Student removed."
            )
        }
    }

    fun saveMarks(studentId: Long, ca: Double?, mid: Double?, fin: Double?) {
        val secId = uiState.value.activeSection?.id ?: return
        viewModelScope.launch {
            repository.saveMark(studentId, secId, ca, mid, fin)
        }
    }

    fun loadOptionalDemoData() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.loadOptionalDemoData()
            emitToast(
                if (uiState.value.settings.isAmharic) "ናሙና የክፍል መረጃ ተጭኗል።"
                else "Sample class data loaded into Grade 6A, 6B, and 6C."
            )
        }
    }

    // ---------- Export & Share ----------

    fun suggestedFileName(format: ExportFormat, allSections: Boolean = false): String {
        val state = uiState.value
        val secSlug = if (allSections) {
            "All_Sections"
        } else {
            (state.activeSection?.name ?: "Section").replace(Regex("[^A-Za-z0-9_-]"), "_")
        }
        return when (format) {
            ExportFormat.BACKUP_JSON -> "StudentAssessment_Backup_${System.currentTimeMillis() / 1000}.json"
            else -> "Assessment_${secSlug}.${format.ext}"
        }
    }

    private suspend fun buildExportBytes(format: ExportFormat, allSections: Boolean): ByteArray =
        withContext(Dispatchers.IO) {
            val state = uiState.value
            val settings = state.settings
            when (format) {
                ExportFormat.CSV -> {
                    val stats = state.activeStats ?: error("No active section selected.")
                    CsvDocumentCodec.exportSection(state.activeRows, stats, settings)
                }

                ExportFormat.DOCX -> {
                    val stats = state.activeStats ?: error("No active section selected.")
                    DocxDocumentCodec.exportSectionReport(state.activeRows, stats, settings)
                }

                ExportFormat.XLSX -> {
                    val bundles = if (allSections) {
                        val marksMap = cachedMarks.associateBy { it.studentId }
                        val bySec = cachedStudents.groupBy { it.sectionId }
                        val gradeMap = state.grades.associateBy { it.id }
                        state.allSections.map { sec ->
                            val rows = AssessmentCalculator.buildRows(
                                students = bySec[sec.id].orEmpty(),
                                marksByStudentId = marksMap,
                                settings = settings,
                            )
                            val stats = AssessmentCalculator.computeStats(
                                sectionId = sec.id,
                                sectionName = sec.name,
                                gradeName = gradeMap[sec.gradeId]?.name.orEmpty(),
                                rows = rows,
                                settings = settings,
                            )
                            SectionExportBundle(sec.name, rows, stats)
                        }
                    } else {
                        val sec = state.activeSection ?: error("No active section selected.")
                        val stats = state.activeStats ?: error("No section stats available.")
                        listOf(SectionExportBundle(sec.name, state.activeRows, stats))
                    }
                    XlsxDocumentCodec.exportWorkbook(bundles, settings)
                }

                ExportFormat.BACKUP_JSON -> {
                    val payload = repository.createBackupPayload()
                    BackupJsonCodec.encode(payload)
                }
            }
        }

    fun exportToUri(context: Context, uri: Uri, format: ExportFormat, allSections: Boolean = false) {
        viewModelScope.launch {
            try {
                val bytes = buildExportBytes(format, allSections)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Could not open destination file.")
                }
                emitToast(
                    if (uiState.value.settings.isAmharic) "ፋይሉ በተሳካ ሁኔታ ተቀምጧል (.${format.ext})"
                    else "Exported .${format.ext} successfully."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                emitToast(e.localizedMessage ?: "Export failed.")
            }
        }
    }

    fun shareReport(context: Context, format: ExportFormat, allSections: Boolean = false) {
        viewModelScope.launch {
            try {
                val bytes = buildExportBytes(format, allSections)
                val fileName = suggestedFileName(format, allSections)
                val shareUri = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val file = File(dir, fileName)
                    file.writeBytes(bytes)
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = format.mimeType
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, fileName).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Share failed", e)
                emitToast(e.localizedMessage ?: "Share failed.")
            }
        }
    }

    // ---------- Import & Restore ----------

    fun importFromUri(
        context: Context,
        uri: Uri,
        format: ExportFormat,
        replaceExisting: Boolean,
    ) {
        val secId = uiState.value.activeSection?.id ?: return
        viewModelScope.launch {
            try {
                val records = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        when (format) {
                            ExportFormat.CSV -> CsvDocumentCodec.importCsv(input)
                            ExportFormat.XLSX -> XlsxDocumentCodec.importXlsx(input)
                            ExportFormat.DOCX -> DocxDocumentCodec.importDocx(input)
                            ExportFormat.BACKUP_JSON -> emptyList()
                        }
                    } ?: error("Could not open selected file.")
                }
                if (records.isEmpty()) {
                    emitToast(
                        if (uiState.value.settings.isAmharic) "በፋይሉ ውስጥ የሚገቡ የተማሪ መረጃዎች አልተገኙም።"
                        else "No student rows found in that file."
                    )
                    return@launch
                }
                val count = repository.importStudentsIntoSection(
                    sectionId = secId,
                    records = records,
                    settings = uiState.value.settings,
                    replaceExisting = replaceExisting,
                )
                emitToast(
                    if (uiState.value.settings.isAmharic) "$count ተማሪዎች ወደ ${uiState.value.activeSection?.name} ገብተዋል።"
                    else "Imported $count student(s) into ${uiState.value.activeSection?.name}."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                emitToast(e.localizedMessage ?: "Import failed. Please check file format.")
            }
        }
    }

    fun stageRestoreBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BackupJsonCodec.decode(input)
                    } ?: error("Could not read backup file.")
                }
                _pendingRestorePayload.value = payload
            } catch (e: Exception) {
                Log.e(TAG, "Backup decode failed", e)
                emitToast(e.localizedMessage ?: "Invalid backup JSON file.")
            }
        }
    }

    fun cancelRestore() {
        _pendingRestorePayload.value = null
    }

    fun confirmRestore() {
        val payload = _pendingRestorePayload.value ?: return
        _pendingRestorePayload.value = null
        viewModelScope.launch {
            try {
                repository.restoreBackupPayload(payload)
                emitToast(
                    if (payload.settings.isAmharic) "ምትኬው በተሳካ ሁኔታ ተመልሷል (${payload.students.size} ተማሪዎች)።"
                    else "Backup restored (${payload.students.size} students)."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Restore failed", e)
                emitToast(e.localizedMessage ?: "Restore failed.")
            }
        }
    }

    // ---------- Gemini AI Assistant (Strictly Anonymous Stats!) ----------

    fun clearAiChat() {
        aiHistory.clear()
        _aiMessages.value = emptyList()
    }

    fun sendAiPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _aiSending.value) return
        val state = uiState.value
        val stats = state.activeStats
        val anonPayload = stats?.toAnonymousAiSummary(
            academicYear = state.settings.academicYear,
            subject = state.settings.subject,
        ) ?: "No section currently selected."

        val userMsg = AiChatMessage(id = nextMessageId++, isUser = true, text = clean)
        val assistantMsgId = nextMessageId++
        val loadingMsg = AiChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            isStreaming = true,
        )
        _aiMessages.value = _aiMessages.value + userMsg + loadingMsg
        _aiSending.value = true

        viewModelScope.launch {
            try {
                val reply = geminiService.sendMessageStream(
                    userPrompt = clean,
                    anonymousStatsPayload = anonPayload,
                    preferredLanguageAmharic = state.settings.isAmharic,
                    history = aiHistory.toList(),
                    onChunk = { partial ->
                        updateAiMessage(assistantMsgId, partial, isStreaming = true, isError = false)
                    }
                )
                if (reply.isNotBlank()) {
                    aiHistory.add(content("user") { text(clean) })
                    aiHistory.add(content("model") { text(reply) })
                    updateAiMessage(assistantMsgId, reply, isStreaming = false, isError = false)
                } else {
                    updateAiMessage(
                        assistantMsgId,
                        if (state.settings.isAmharic) "AI ባዶ መልስ መልሷል። እባክዎ እንደገና ይሞክሩ።"
                        else "Gemini returned an empty response. Please try again.",
                        isStreaming = false,
                        isError = true,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                updateAiMessage(
                    assistantMsgId,
                    if (state.settings.isAmharic) "ጊዜው አልፏል። እባክዎ ኢንተርኔትዎን ያረጋግጡና እንደገና ይሞክሩ።"
                    else "Request timed out. Please check your internet connection and try again.",
                    isStreaming = false,
                    isError = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini AI call failed", e)
                updateAiMessage(
                    assistantMsgId,
                    e.localizedMessage
                        ?: if (state.settings.isAmharic) "AI ማገናኘት አልተቻለም።"
                        else "Unable to reach Gemini AI right now.",
                    isStreaming = false,
                    isError = true,
                )
            } finally {
                _aiSending.value = false
            }
        }
    }

    private fun updateAiMessage(id: Long, text: String, isStreaming: Boolean, isError: Boolean) {
        _aiMessages.value = _aiMessages.value.map { msg ->
            if (msg.id == id) msg.copy(text = text, isStreaming = isStreaming, isError = isError) else msg
        }
    }

    private fun emitToast(msg: String) {
        viewModelScope.launch { _messages.emit(msg) }
    }
}
