package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.formatPercent
import com.example.domain.formatScore
import com.example.ui.AssessmentUiState
import com.example.ui.ExportFormat
import com.example.ui.LocalAppStrings
import com.example.ui.components.SectionComparisonCard
import com.example.ui.theme.AssessmentThemeExtras
import com.example.ui.theme.NumericStyle

@Composable
fun ReportsScreen(
    state: AssessmentUiState,
    onExport: (ExportFormat, allSections: Boolean) -> Unit,
    onShare: (ExportFormat, allSections: Boolean) -> Unit,
    onImport: (ExportFormat, replaceExisting: Boolean) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onSelectSectionById: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val stats = state.activeStats
    val bands = AssessmentThemeExtras.bands
    var replaceOnImport by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Section Report Preview Card
        if (stats != null) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.sectionReportCard}: ${stats.gradeName} — ${stats.sectionName}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${state.settings.subject.ifBlank { strings.subject }} • ${state.settings.academicYear}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "${stats.assessedStudents}/${stats.totalStudents}",
                                    style = NumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            ReportStatMini(
                                label = strings.average,
                                value = if (stats.assessedStudents > 0) "${formatPercent(stats.averagePercentage)}%" else "—",
                                color = MaterialTheme.colorScheme.primary,
                            )
                            ReportStatMini(
                                label = strings.highest,
                                value = if (stats.assessedStudents > 0) formatScore(stats.highestTotal) else "—",
                                color = bands.high,
                            )
                            ReportStatMini(
                                label = strings.lowest,
                                value = if (stats.assessedStudents > 0) formatScore(stats.lowestTotal) else "—",
                                color = bands.low,
                            )
                            ReportStatMini(
                                label = strings.totalShort,
                                value = "/${formatScore(stats.totalWeight)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BandSummaryChip(
                                label = "<50%",
                                count = stats.below50Count,
                                bg = bands.lowContainer,
                                fg = bands.low,
                                modifier = Modifier.weight(1f),
                            )
                            BandSummaryChip(
                                label = "50–74.99%",
                                count = stats.between50And75Count,
                                bg = bands.midContainer,
                                fg = bands.mid,
                                modifier = Modifier.weight(1f),
                            )
                            BandSummaryChip(
                                label = "≥75%",
                                count = stats.above75Count,
                                bg = bands.highContainer,
                                fg = bands.high,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Export Actions Card
        item {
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
                        text = strings.reportsTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    ExportActionRow(
                        icon = Icons.Rounded.TableChart,
                        label = strings.exportXlsx,
                        accent = bands.high,
                        onSave = { onExport(ExportFormat.XLSX, false) },
                        onShare = { onShare(ExportFormat.XLSX, false) },
                        testTag = "export_xlsx_button",
                    )
                    ExportActionRow(
                        icon = Icons.Rounded.TableChart,
                        label = strings.exportAllXlsx,
                        accent = MaterialTheme.colorScheme.primary,
                        onSave = { onExport(ExportFormat.XLSX, true) },
                        onShare = { onShare(ExportFormat.XLSX, true) },
                        testTag = "export_all_xlsx_button",
                    )
                    ExportActionRow(
                        icon = Icons.Rounded.Description,
                        label = strings.exportDocx,
                        accent = MaterialTheme.colorScheme.tertiary,
                        onSave = { onExport(ExportFormat.DOCX, false) },
                        onShare = { onShare(ExportFormat.DOCX, false) },
                        testTag = "export_docx_button",
                    )
                    ExportActionRow(
                        icon = Icons.Rounded.Download,
                        label = strings.exportCsv,
                        accent = MaterialTheme.colorScheme.secondary,
                        onSave = { onExport(ExportFormat.CSV, false) },
                        onShare = { onShare(ExportFormat.CSV, false) },
                        testTag = "export_csv_button",
                    )
                }
            }
        }

        // Import Actions Card
        item {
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
                        text = "${strings.importTitle} (${state.activeSection?.name.orEmpty()})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = strings.importSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = strings.importReplaceToggle,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = replaceOnImport,
                            onCheckedChange = { replaceOnImport = it },
                            modifier = Modifier.testTag("replace_on_import_switch"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onImport(ExportFormat.XLSX, replaceOnImport) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_xlsx_button"),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(".xlsx", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onImport(ExportFormat.DOCX, replaceOnImport) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_docx_button"),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(".docx", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onImport(ExportFormat.CSV, replaceOnImport) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_csv_button"),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(".csv", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Backup & Restore Card
        item {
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
                        text = strings.backupRestoreTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Button(
                        onClick = onBackup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_data_button"),
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.backupData)
                    }
                    OutlinedButton(
                        onClick = onRestore,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_data_button"),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.restoreData)
                    }
                }
            }
        }

        item {
            SectionComparisonCard(
                allStats = state.allSectionStats,
                activeSectionId = state.activeSection?.id,
                onSelectSection = onSelectSectionById,
            )
        }
    }
}

@Composable
private fun ReportStatMini(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = NumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BandSummaryChip(
    label: String,
    count: Int,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "$count",
                style = NumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                color = fg,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ExportActionRow(
    icon: ImageVector,
    label: String,
    accent: Color,
    onSave: () -> Unit,
    onShare: () -> Unit,
    testTag: String,
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onShare,
                modifier = Modifier.testTag("${testTag}_share"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = strings.shareReport,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onSave,
                modifier = Modifier.testTag(testTag),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
