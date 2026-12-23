package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.AppTab
import com.example.ui.AssessmentViewModel
import com.example.ui.ExportFormat
import com.example.ui.LocalAppStrings
import com.example.ui.components.SectionSwitcherBar
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScoresScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudentsScreen
import com.example.ui.stringsFor
import com.example.ui.theme.StudentAssessmentTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent BEFORE setContent, ViewModels, or Firebase ops.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display and compose UI.
        enableEdgeToEdge()
        setContent {
            StudentAssessmentApp()
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentAssessmentApp(viewModel: AssessmentViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiSending by viewModel.aiSending.collectAsStateWithLifecycle()
    val pendingRestore by viewModel.pendingRestorePayload.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    val mergedState = remember(state, isOnline) { state.copy(isOnline = isOnline) }
    val strings = remember(state.settings.languageCode) { stringsFor(state.settings.languageCode) }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (state.settings.darkMode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(AppTab.OVERVIEW) }
    var showSettings by remember { mutableStateOf(false) }
    var triggerAddStudent by remember { mutableStateOf(false) }

    // Pending SAF export/import parameters
    var pendingExportFormat by remember { mutableStateOf(ExportFormat.XLSX) }
    var pendingExportAll by remember { mutableStateOf(false) }
    var pendingImportFormat by remember { mutableStateOf(ExportFormat.XLSX) }
    var pendingImportReplace by remember { mutableStateOf(false) }

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.exportToUri(context, uri, pendingExportFormat, pendingExportAll)
        }
    }

    val importDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromUri(context, uri, pendingImportFormat, pendingImportReplace)
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stageRestoreBackup(context, uri)
        }
    }

    val launchExport: (ExportFormat, Boolean) -> Unit = { format, allSections ->
        pendingExportFormat = format
        pendingExportAll = allSections
        exportDocLauncher.launch(viewModel.suggestedFileName(format, allSections))
    }

    val launchImport: (ExportFormat, Boolean) -> Unit = { format, replace ->
        pendingImportFormat = format
        pendingImportReplace = replace
        val mimeTypes = when (format) {
            ExportFormat.XLSX -> arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/octet-stream",
            )
            ExportFormat.DOCX -> arrayOf(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/octet-stream",
            )
            ExportFormat.CSV -> arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")
            ExportFormat.BACKUP_JSON -> arrayOf("application/json", "*/*")
        }
        importDocLauncher.launch(mimeTypes)
    }

    val launchRestore: () -> Unit = {
        restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    StudentAssessmentTheme(darkTheme = darkTheme, isAmharic = strings.isAmharic) {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            if (showSettings) {
                SettingsScreen(
                    state = mergedState,
                    onBack = { showSettings = false },
                    onSetLanguage = viewModel::setLanguage,
                    onSetDarkMode = viewModel::setDarkMode,
                    onSaveSchoolProfile = viewModel::saveSchoolProfile,
                    onSaveWeights = viewModel::saveWeights,
                    onAddGrade = viewModel::addGrade,
                    onDeleteGrade = viewModel::deleteGrade,
                    onAddSection = viewModel::addSection,
                    onDeleteSection = viewModel::deleteSection,
                    onBackup = { launchExport(ExportFormat.BACKUP_JSON, false) },
                    onRestore = launchRestore,
                    onLoadDemoData = viewModel::loadOptionalDemoData,
                )
            } else {
                // Back press on secondary tabs returns cleanly to Overview
                BackHandler(enabled = currentTab != AppTab.OVERVIEW) {
                    currentTab = AppTab.OVERVIEW
                }

                val destinations = listOf(
                    NavDestination(
                        AppTab.OVERVIEW, strings.navOverview,
                        Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_overview"
                    ),
                    NavDestination(
                        AppTab.STUDENTS, strings.navStudents,
                        Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_students"
                    ),
                    NavDestination(
                        AppTab.SCORES, strings.navScores,
                        Icons.Rounded.EditNote, Icons.Outlined.EditNote, "nav_scores"
                    ),
                    NavDestination(
                        AppTab.REPORTS, strings.navReports,
                        Icons.Rounded.Analytics, Icons.Outlined.Analytics, "nav_reports"
                    ),
                    NavDestination(
                        AppTab.AI, strings.navAi,
                        Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"
                    ),
                )

                val topBarTitle = when (currentTab) {
                    AppTab.OVERVIEW -> strings.appTitle
                    AppTab.STUDENTS -> strings.navStudents
                    AppTab.SCORES -> strings.scoreEntryTitle
                    AppTab.REPORTS -> strings.reportsTitle
                    AppTab.AI -> strings.aiTitle
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useRail) {
                            NavigationRail(
                                modifier = Modifier.fillMaxHeight(),
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                destinations.forEach { dest ->
                                    val selected = dest.tab == currentTab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = dest.tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label,
                                            )
                                        },
                                        label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag(dest.testTag),
                                    )
                                }
                            }
                        }

                        Scaffold(
                            modifier = Modifier.weight(1f),
                            containerColor = MaterialTheme.colorScheme.background,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                TopAppBar(
                                    title = {
                                        Text(
                                            text = topBarTitle,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    actions = {
                                        // One-tap EN <-> አማ bilingual switch
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            onClick = {
                                                val next = if (strings.isAmharic) "en" else "am"
                                                viewModel.setLanguage(next)
                                            },
                                            modifier = Modifier.testTag("quick_language_toggle"),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Translate,
                                                    contentDescription = strings.languageLabel,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                                Text(
                                                    text = if (strings.isAmharic) "EN" else "አማ",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { showSettings = true },
                                            modifier = Modifier.testTag("open_settings_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Settings,
                                                contentDescription = strings.settings,
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.background,
                                    ),
                                )
                            },
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 2.dp,
                                    ) {
                                        destinations.forEach { dest ->
                                            val selected = dest.tab == currentTab
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { currentTab = dest.tab },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                        contentDescription = dest.label,
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = dest.label,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                },
                                                modifier = Modifier.testTag(dest.testTag),
                                            )
                                        }
                                    }
                                }
                            },
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 760.dp),
                                ) {
                                    // Global Section Switcher keeps every tab strictly separated by section!
                                    SectionSwitcherBar(
                                        grades = mergedState.grades,
                                        activeGrade = mergedState.activeGrade,
                                        sections = mergedState.activeGradeSections,
                                        activeSection = mergedState.activeSection,
                                        sectionCounts = mergedState.sectionStudentCounts,
                                        onSelectGrade = viewModel::selectGrade,
                                        onSelectSection = viewModel::selectSection,
                                        onManageSections = { showSettings = true },
                                    )

                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        when (currentTab) {
                                            AppTab.OVERVIEW -> OverviewScreen(
                                                state = mergedState,
                                                onNavigateTab = { currentTab = it },
                                                onQuickAddStudent = {
                                                    triggerAddStudent = true
                                                    currentTab = AppTab.STUDENTS
                                                },
                                                onSelectSectionById = { secId ->
                                                    mergedState.allSections.find { it.id == secId }
                                                        ?.let { viewModel.selectSection(it) }
                                                },
                                                onLoadDemoData = viewModel::loadOptionalDemoData,
                                            )

                                            AppTab.STUDENTS -> StudentsScreen(
                                                state = mergedState,
                                                onAddStudent = viewModel::addStudent,
                                                onUpdateStudent = viewModel::updateStudent,
                                                onDeleteStudent = viewModel::deleteStudent,
                                                onOpenImport = { currentTab = AppTab.REPORTS },
                                                onLoadDemoData = viewModel::loadOptionalDemoData,
                                                externalAddDialogTrigger = triggerAddStudent,
                                                onConsumeExternalAdd = { triggerAddStudent = false },
                                            )

                                            AppTab.SCORES -> ScoresScreen(
                                                state = mergedState,
                                                onSaveMarks = viewModel::saveMarks,
                                                onQuickAddStudent = {
                                                    triggerAddStudent = true
                                                    currentTab = AppTab.STUDENTS
                                                },
                                                onOpenImport = { currentTab = AppTab.REPORTS },
                                                onLoadDemoData = viewModel::loadOptionalDemoData,
                                            )

                                            AppTab.REPORTS -> ReportsScreen(
                                                state = mergedState,
                                                onExport = launchExport,
                                                onShare = { fmt, all -> viewModel.shareReport(context, fmt, all) },
                                                onImport = launchImport,
                                                onBackup = { launchExport(ExportFormat.BACKUP_JSON, false) },
                                                onRestore = launchRestore,
                                                onSelectSectionById = { secId ->
                                                    mergedState.allSections.find { it.id == secId }
                                                        ?.let { viewModel.selectSection(it) }
                                                },
                                            )

                                            AppTab.AI -> AiAssistantScreen(
                                                state = mergedState,
                                                messages = aiMessages,
                                                isSending = aiSending,
                                                onSendPrompt = viewModel::sendAiPrompt,
                                                onClearChat = viewModel::clearAiChat,
                                                onShowMessage = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Full Restore Confirmation Dialog
            pendingRestore?.let { payload ->
                AlertDialog(
                    onDismissRequest = viewModel::cancelRestore,
                    title = { Text(strings.restoreConfirmTitle) },
                    text = {
                        Text(
                            "${strings.restoreConfirmMsg}\n\n" +
                                "• ${strings.grade}: ${payload.grades.size}\n" +
                                "• ${strings.section}: ${payload.sections.size}\n" +
                                "• ${strings.enrolled}: ${payload.students.size}"
                        )
                    },
                    confirmButton = {
                        Button(onClick = viewModel::confirmRestore) {
                            Text(strings.confirm)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = viewModel::cancelRestore) {
                            Text(strings.cancel)
                        }
                    },
                )
            }
        }
    }
}
