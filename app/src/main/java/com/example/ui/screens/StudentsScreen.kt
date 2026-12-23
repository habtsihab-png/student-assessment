package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StudentEntity
import com.example.domain.StudentAssessmentRow
import com.example.domain.formatPercent
import com.example.domain.formatScore
import com.example.ui.AssessmentUiState
import com.example.ui.LocalAppStrings
import com.example.ui.components.BandBadge
import com.example.ui.components.EmptySectionCard
import com.example.ui.theme.NumericStyle

@Composable
fun StudentsScreen(
    state: AssessmentUiState,
    onAddStudent: (name: String, code: String, gender: String) -> Unit,
    onUpdateStudent: (student: StudentEntity, name: String, code: String, gender: String) -> Unit,
    onDeleteStudent: (StudentEntity) -> Unit,
    onOpenImport: () -> Unit,
    onLoadDemoData: () -> Unit,
    externalAddDialogTrigger: Boolean = false,
    onConsumeExternalAdd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var editingStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var showAddDialog by remember(externalAddDialogTrigger) { mutableStateOf(externalAddDialogTrigger) }
    var deletingStudent by remember { mutableStateOf<StudentEntity?>(null) }

    val filteredRows = remember(state.activeRows, searchQuery) {
        if (searchQuery.isBlank()) state.activeRows
        else {
            val q = searchQuery.trim().lowercase()
            state.activeRows.filter {
                it.student.fullName.lowercase().contains(q) ||
                    it.student.studentCode.lowercase().contains(q)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(strings.addStudent) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_student"),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.search) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.close)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("student_search_input"),
            )

            Spacer(Modifier.height(8.dp))
            Text(
                text = "${state.activeSection?.name.orEmpty()} • ${filteredRows.size} ${strings.studentsCountSuffix}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(8.dp))

            if (state.activeRows.isEmpty()) {
                EmptySectionCard(
                    onAddStudent = { showAddDialog = true },
                    onImportClick = onOpenImport,
                    onLoadDemoClick = onLoadDemoData,
                    showDemoButton = state.totalStudentsAllSections == 0,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    items(filteredRows, key = { it.student.id }) { row ->
                        StudentListCard(
                            row = row,
                            totalWeight = state.settings.totalWeight,
                            onEdit = { editingStudent = row.student },
                            onDelete = { deletingStudent = row.student },
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        StudentEditorDialog(
            title = strings.addStudent,
            initialName = "",
            initialCode = "",
            initialGender = "",
            onDismiss = {
                showAddDialog = false
                onConsumeExternalAdd()
            },
            onSave = { name, code, gender ->
                onAddStudent(name, code, gender)
                showAddDialog = false
                onConsumeExternalAdd()
            },
        )
    }

    editingStudent?.let { st ->
        StudentEditorDialog(
            title = strings.editStudent,
            initialName = st.fullName,
            initialCode = st.studentCode,
            initialGender = st.gender,
            onDismiss = { editingStudent = null },
            onSave = { name, code, gender ->
                onUpdateStudent(st, name, code, gender)
                editingStudent = null
            },
        )
    }

    deletingStudent?.let { st ->
        AlertDialog(
            onDismissRequest = { deletingStudent = null },
            title = { Text(strings.deleteStudentTitle) },
            text = { Text("${st.fullName}\n\n${strings.deleteStudentMsg}") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStudent(st)
                        deletingStudent = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingStudent = null }) {
                    Text(strings.cancel)
                }
            },
        )
    }
}

@Composable
private fun StudentListCard(
    row: StudentAssessmentRow,
    totalWeight: Double,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val initials = row.student.fullName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "S" }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("student_card_${row.student.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = row.student.fullName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (row.student.studentCode.isNotBlank()) {
                        Text(
                            text = "#${row.student.studentCode}",
                            style = NumericStyle.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (row.student.gender.isNotBlank()) {
                        Text(
                            text = row.student.gender,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (row.hasAnyMark) {
                        Text(
                            text = "${formatScore(row.totalScore)}/${formatScore(totalWeight)} (${formatPercent(row.percentage)}%)",
                            style = NumericStyle.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                BandBadge(band = row.band)
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_student_${row.student.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = strings.edit,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_student_${row.student.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = strings.delete,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun StudentEditorDialog(
    title: String,
    initialName: String,
    initialCode: String,
    initialGender: String,
    onDismiss: () -> Unit,
    onSave: (name: String, code: String, gender: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(initialName) }
    var code by remember { mutableStateOf(initialCode) }
    var gender by remember { mutableStateOf(initialGender) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text(strings.studentName) },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text(strings.nameRequiredError) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_name_input"),
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(strings.studentIdCode) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_code_input"),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.gender,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "M" to strings.genderMale,
                            "F" to strings.genderFemale,
                            "" to strings.genderUnspecified,
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = gender == value,
                                onClick = { gender = value },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = true
                    } else {
                        onSave(name, code, gender)
                    }
                },
                modifier = Modifier.testTag("save_student_button"),
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}
