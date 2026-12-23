package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.domain.AssessmentCalculator
import com.example.domain.PerformanceBand
import com.example.domain.StudentAssessmentRow
import com.example.domain.formatPercent
import com.example.domain.formatScore
import com.example.ui.AssessmentUiState
import com.example.ui.LocalAppStrings
import com.example.ui.components.BandBadge
import com.example.ui.components.EmptySectionCard
import com.example.ui.theme.AssessmentThemeExtras
import com.example.ui.theme.NumericStyle

@Composable
fun ScoresScreen(
    state: AssessmentUiState,
    onSaveMarks: (studentId: Long, ca: Double?, mid: Double?, fin: Double?) -> Unit,
    onQuickAddStudent: () -> Unit,
    onOpenImport: () -> Unit,
    onLoadDemoData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val settings = state.settings
    var selectedRowIndex by remember { mutableIntStateOf(-1) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        // Weight summary strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${strings.caShort} ${formatScore(settings.caWeight)} • ${strings.midShort} ${formatScore(settings.midtermWeight)} • ${strings.finalShort} ${formatScore(settings.finalWeight)}",
                    style = NumericStyle.copy(fontSize = 12.5.sp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "${strings.totalShort}: ${formatScore(settings.totalWeight)}",
                    style = NumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (state.activeRows.isEmpty()) {
            EmptySectionCard(
                onAddStudent = onQuickAddStudent,
                onImportClick = onOpenImport,
                onLoadDemoClick = onLoadDemoData,
                showDemoButton = state.totalStudentsAllSections == 0,
            )
        } else {
            Text(
                text = strings.scoreHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(8.dp))

            // Gradebook Table Header
            Surface(
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.studentName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.weight(1.9f),
                    )
                    TableHeaderCell(strings.caShort, Modifier.weight(0.7f))
                    TableHeaderCell(strings.midShort, Modifier.weight(0.7f))
                    TableHeaderCell(strings.finalShort, Modifier.weight(0.75f))
                    TableHeaderCell(strings.totalShort, Modifier.weight(0.85f))
                }
            }

            Card(
                shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 84.dp),
                ) {
                    itemsIndexed(state.activeRows, key = { _, r -> r.student.id }) { idx, row ->
                        ScoreTableRow(
                            row = row,
                            index = idx,
                            onClick = { selectedRowIndex = idx },
                        )
                        if (idx < state.activeRows.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (selectedRowIndex in state.activeRows.indices) {
        val currentRow = state.activeRows[selectedRowIndex]
        MarkEntryDialog(
            row = currentRow,
            positionLabel = "${selectedRowIndex + 1} / ${state.activeRows.size}",
            caMax = settings.caWeight,
            midMax = settings.midtermWeight,
            finalMax = settings.finalWeight,
            totalMax = settings.totalWeight,
            hasPrev = selectedRowIndex > 0,
            hasNext = selectedRowIndex < state.activeRows.lastIndex,
            onDismiss = { selectedRowIndex = -1 },
            onSaveAndClose = { ca, mid, fin ->
                onSaveMarks(currentRow.student.id, ca, mid, fin)
                selectedRowIndex = -1
            },
            onSaveAndMove = { ca, mid, fin, delta ->
                onSaveMarks(currentRow.student.id, ca, mid, fin)
                selectedRowIndex = (selectedRowIndex + delta).coerceIn(0, state.activeRows.lastIndex)
            },
        )
    }
}

@Composable
private fun TableHeaderCell(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onPrimary,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
private fun ScoreTableRow(
    row: StudentAssessmentRow,
    index: Int,
    onClick: () -> Unit,
) {
    val bands = AssessmentThemeExtras.bands
    val dotColor = when (row.band) {
        PerformanceBand.BELOW_50 -> bands.low
        PerformanceBand.BETWEEN_50_75 -> bands.mid
        PerformanceBand.ABOVE_75 -> bands.high
        PerformanceBand.UNASSESSED -> MaterialTheme.colorScheme.outline
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (index % 2 == 1) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.surface
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp)
            .testTag("score_row_${row.student.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1.9f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = row.student.fullName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.rank != null) {
                    Text(
                        text = "#${row.rank} • ${formatPercent(row.percentage)}%",
                        style = NumericStyle.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        ScoreCell(row.caScore?.let { formatScore(it) } ?: "—", Modifier.weight(0.7f))
        ScoreCell(row.midtermScore?.let { formatScore(it) } ?: "—", Modifier.weight(0.7f))
        ScoreCell(row.finalScore?.let { formatScore(it) } ?: "—", Modifier.weight(0.75f))
        Text(
            text = if (row.hasAnyMark) formatScore(row.totalScore) else "—",
            style = NumericStyle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
            color = if (row.hasAnyMark) dotColor else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(0.85f),
        )
    }
}

@Composable
private fun ScoreCell(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = NumericStyle.copy(fontSize = 12.5.sp),
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun MarkEntryDialog(
    row: StudentAssessmentRow,
    positionLabel: String,
    caMax: Double,
    midMax: Double,
    finalMax: Double,
    totalMax: Double,
    hasPrev: Boolean,
    hasNext: Boolean,
    onDismiss: () -> Unit,
    onSaveAndClose: (Double?, Double?, Double?) -> Unit,
    onSaveAndMove: (Double?, Double?, Double?, Int) -> Unit,
) {
    val strings = LocalAppStrings.current
    var caText by remember(row.student.id) { mutableStateOf(row.caScore?.let { formatScore(it) } ?: "") }
    var midText by remember(row.student.id) { mutableStateOf(row.midtermScore?.let { formatScore(it) } ?: "") }
    var finText by remember(row.student.id) { mutableStateOf(row.finalScore?.let { formatScore(it) } ?: "") }
    var errorMsg by remember(row.student.id) { mutableStateOf<String?>(null) }

    val parsedCa = caText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val parsedMid = midText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val parsedFin = finText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val hasAny = parsedCa != null || parsedMid != null || parsedFin != null
    val liveTotal = (parsedCa ?: 0.0) + (parsedMid ?: 0.0) + (parsedFin ?: 0.0)
    val livePct = if (totalMax > 0 && hasAny) (liveTotal / totalMax) * 100.0 else 0.0
    val liveBand = AssessmentCalculator.classifyBand(livePct, hasAny)

    fun validateAndExtract(): Triple<Double?, Double?, Double?>? {
        val ca = if (caText.isBlank()) null else caText.trim().toDoubleOrNull()
        val mid = if (midText.isBlank()) null else midText.trim().toDoubleOrNull()
        val fin = if (finText.isBlank()) null else finText.trim().toDoubleOrNull()

        if ((caText.isNotBlank() && ca == null) ||
            (midText.isNotBlank() && mid == null) ||
            (finText.isNotBlank() && fin == null)
        ) {
            errorMsg = strings.invalidScoreError
            return null
        }
        if ((ca != null && (ca < 0.0 || ca > caMax)) ||
            (mid != null && (mid < 0.0 || mid > midMax)) ||
            (fin != null && (fin < 0.0 || fin > finalMax))
        ) {
            errorMsg = strings.invalidScoreError
            return null
        }
        errorMsg = null
        return Triple(ca, mid, fin)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.editMarksFor}  •  $positionLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = row.student.fullName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                    }
                }

                // Live Auto-Total Preview Strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = strings.autoTotalLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (hasAny) {
                                    "${formatScore(liveTotal)} / ${formatScore(totalMax)}  (${formatPercent(livePct)}%)"
                                } else {
                                    "— / ${formatScore(totalMax)}"
                                },
                                style = NumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        BandBadge(band = liveBand)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = caText,
                        onValueChange = { caText = it.replace(",", "."); errorMsg = null },
                        label = { Text("${strings.caShort} (/${formatScore(caMax)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("score_ca_input"),
                    )
                    OutlinedTextField(
                        value = midText,
                        onValueChange = { midText = it.replace(",", "."); errorMsg = null },
                        label = { Text("${strings.midShort} (/${formatScore(midMax)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("score_mid_input"),
                    )
                }
                OutlinedTextField(
                    value = finText,
                    onValueChange = { finText = it.replace(",", "."); errorMsg = null },
                    label = { Text("${strings.finalShort} (${strings.maxPrefix} ${formatScore(finalMax)})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("score_final_input"),
                )

                errorMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = hasPrev,
                        onClick = {
                            validateAndExtract()?.let { (c, m, f) -> onSaveAndMove(c, m, f, -1) }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(strings.previous)
                    }
                    if (hasNext) {
                        Button(
                            onClick = {
                                validateAndExtract()?.let { (c, m, f) -> onSaveAndMove(c, m, f, 1) }
                            },
                            modifier = Modifier
                                .weight(1.35f)
                                .testTag("save_and_next_button"),
                        ) {
                            Text(strings.saveAndNext, maxLines = 1)
                            Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Button(
                            onClick = {
                                validateAndExtract()?.let { (c, m, f) -> onSaveAndClose(c, m, f) }
                            },
                            modifier = Modifier
                                .weight(1.35f)
                                .testTag("save_marks_button"),
                        ) {
                            Text(strings.save)
                        }
                    }
                }
            }
        }
    }
}
