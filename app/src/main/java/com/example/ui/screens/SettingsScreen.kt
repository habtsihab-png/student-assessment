package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.GradeEntity
import com.example.data.local.SectionEntity
import com.example.domain.formatScore
import com.example.ui.AssessmentUiState
import com.example.ui.LocalAppStrings
import com.example.ui.theme.NumericStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AssessmentUiState,
    onBack: () -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetDarkMode: (String) -> Unit,
    onSaveSchoolProfile: (school: String, year: String, subject: String) -> Unit,
    onSaveWeights: (ca: Double, mid: Double, fin: Double) -> Unit,
    onAddGrade: (name: String, initialSectionsCsv: String) -> Unit,
    onDeleteGrade: (GradeEntity) -> Unit,
    onAddSection: (gradeId: Long, name: String) -> Unit,
    onDeleteSection: (SectionEntity) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onLoadDemoData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    val settings = state.settings

    var schoolName by remember(settings.schoolName) { mutableStateOf(settings.schoolName) }
    var academicYear by remember(settings.academicYear) { mutableStateOf(settings.academicYear) }
    var subject by remember(settings.subject) { mutableStateOf(settings.subject) }

    var caText by remember(settings.caWeight) { mutableStateOf(formatScore(settings.caWeight)) }
    var midText by remember(settings.midtermWeight) { mutableStateOf(formatScore(settings.midtermWeight)) }
    var finText by remember(settings.finalWeight) { mutableStateOf(formatScore(settings.finalWeight)) }
    var weightError by remember { mutableStateOf(false) }

    var showAddGradeDialog by remember { mutableStateOf(false) }
    var addSectionForGrade by remember { mutableStateOf<GradeEntity?>(null) }
    var gradeToDelete by remember { mutableStateOf<GradeEntity?>(null) }
    var sectionToDelete by remember { mutableStateOf<SectionEntity?>(null) }

    val liveCa = caText.toDoubleOrNull() ?: 0.0
    val liveMid = midText.toDoubleOrNull() ?: 0.0
    val liveFin = finText.toDoubleOrNull() ?: 0.0
    val liveTotal = liveCa + liveMid + liveFin

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.close,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Language & Theme
            item {
                SettingsCard(title = strings.languageLabel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = settings.languageCode == "en",
                            onClick = { onSetLanguage("en") },
                            label = { Text("English") },
                            modifier = Modifier.testTag("lang_en_chip"),
                        )
                        FilterChip(
                            selected = settings.languageCode == "am",
                            onClick = { onSetLanguage("am") },
                            label = { Text("አማርኛ") },
                            modifier = Modifier.testTag("lang_am_chip"),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.themeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "system" to strings.themeSystem,
                            "light" to strings.themeLight,
                            "dark" to strings.themeDark,
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = settings.darkMode == mode,
                                onClick = { onSetDarkMode(mode) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            // School Profile
            item {
                SettingsCard(title = strings.schoolProfileTitle) {
                    OutlinedTextField(
                        value = schoolName,
                        onValueChange = { schoolName = it },
                        label = { Text(strings.schoolName) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("school_name_input"),
                    )
                    OutlinedTextField(
                        value = academicYear,
                        onValueChange = { academicYear = it },
                        label = { Text(strings.academicYear) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text(strings.subject) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subject_input"),
                    )
                    Button(
                        onClick = { onSaveSchoolProfile(schoolName, academicYear, subject) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_school_profile_button"),
                    ) {
                        Text(strings.save)
                    }
                }
            }

            // Configurable Weights
            item {
                SettingsCard(title = strings.weightsTitle, subtitle = strings.weightsSubtitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = caText,
                            onValueChange = { caText = it.replace(",", "."); weightError = false },
                            label = { Text(strings.caShort) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("weight_ca_input"),
                        )
                        OutlinedTextField(
                            value = midText,
                            onValueChange = { midText = it.replace(",", "."); weightError = false },
                            label = { Text(strings.midShort) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("weight_mid_input"),
                        )
                        OutlinedTextField(
                            value = finText,
                            onValueChange = { finText = it.replace(",", "."); weightError = false },
                            label = { Text(strings.finalShort) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("weight_final_input"),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = strings.totalWeightLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = formatScore(liveTotal),
                                style = NumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    if (weightError) {
                        Text(
                            text = strings.invalidWeightError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(
                        onClick = {
                            if (liveCa <= 0.0 || liveMid <= 0.0 || liveFin <= 0.0) {
                                weightError = true
                            } else {
                                onSaveWeights(liveCa, liveMid, liveFin)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_weights_button"),
                    ) {
                        Text(strings.saveWeights)
                    }
                }
            }

            // Dynamic Grades & Sections
            item {
                SettingsCard(title = strings.gradesSectionsTitle) {
                    state.grades.forEach { grade ->
                        val gradeSections = state.allSections.filter { it.gradeId == grade.id }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = grade.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { addSectionForGrade = grade }) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.addSection)
                                    }
                                    if (state.grades.size > 1) {
                                        IconButton(onClick = { gradeToDelete = grade }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = strings.delete,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                gradeSections.forEach { sec ->
                                    val count = state.sectionStudentCounts[sec.id] ?: 0
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                        ) {
                                            Text(
                                                text = "${sec.name} ($count)",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                            if (gradeSections.size > 1) {
                                                IconButton(onClick = { sectionToDelete = sec }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = strings.delete,
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddGradeDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_grade_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addGrade)
                    }
                }
            }

            // Backup, Restore & Optional Demo Data
            item {
                SettingsCard(title = strings.backupRestoreTitle) {
                    Button(
                        onClick = onBackup,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.backupData)
                    }
                    OutlinedButton(
                        onClick = onRestore,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.restoreData)
                    }
                    if (state.totalStudentsAllSections == 0) {
                        TextButton(
                            onClick = onLoadDemoData,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Dataset, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.loadDemoData)
                        }
                    }
                }
            }

            // Privacy Statement
            item {
                SettingsCard(title = strings.dataPrivacyTitle) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = strings.dataPrivacyNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showAddGradeDialog) {
        var newGradeName by remember { mutableStateOf("") }
        var newSectionsCsv by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddGradeDialog = false },
            title = { Text(strings.addGrade) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newGradeName,
                        onValueChange = { newGradeName = it },
                        label = { Text(strings.gradeNameHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newSectionsCsv,
                        onValueChange = { newSectionsCsv = it },
                        label = { Text("${strings.section} (e.g., 7A, 7B, 7C)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newGradeName.isNotBlank(),
                    onClick = {
                        onAddGrade(newGradeName, newSectionsCsv)
                        showAddGradeDialog = false
                    },
                ) { Text(strings.add) }
            },
            dismissButton = {
                TextButton(onClick = { showAddGradeDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    addSectionForGrade?.let { g ->
        var newSectionName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addSectionForGrade = null },
            title = { Text("${strings.addSection} — ${g.name}") },
            text = {
                OutlinedTextField(
                    value = newSectionName,
                    onValueChange = { newSectionName = it },
                    label = { Text(strings.sectionNameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = newSectionName.isNotBlank(),
                    onClick = {
                        onAddSection(g.id, newSectionName)
                        addSectionForGrade = null
                    },
                ) { Text(strings.add) }
            },
            dismissButton = {
                TextButton(onClick = { addSectionForGrade = null }) { Text(strings.cancel) }
            },
        )
    }

    gradeToDelete?.let { g ->
        AlertDialog(
            onDismissRequest = { gradeToDelete = null },
            title = { Text("${strings.delete} ${g.name}?") },
            text = { Text(strings.deleteGradeWarning) },
            confirmButton = {
                Button(
                    onClick = { onDeleteGrade(g); gradeToDelete = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { gradeToDelete = null }) { Text(strings.cancel) }
            },
        )
    }

    sectionToDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { sectionToDelete = null },
            title = { Text("${strings.delete} ${s.name}?") },
            text = { Text(strings.deleteSectionWarning) },
            confirmButton = {
                Button(
                    onClick = { onDeleteSection(s); sectionToDelete = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { sectionToDelete = null }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}
