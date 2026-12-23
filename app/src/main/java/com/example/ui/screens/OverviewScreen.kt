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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.formatPercent
import com.example.domain.formatScore
import com.example.ui.AppTab
import com.example.ui.AssessmentUiState
import com.example.ui.LocalAppStrings
import com.example.ui.components.ComponentProgressBar
import com.example.ui.components.EmptySectionCard
import com.example.ui.components.OfflineStatusPill
import com.example.ui.components.PerformanceDonutChart
import com.example.ui.components.SectionComparisonCard
import com.example.ui.theme.AssessmentThemeExtras
import com.example.ui.theme.NumericStyle

@Composable
fun OverviewScreen(
    state: AssessmentUiState,
    onNavigateTab: (AppTab) -> Unit,
    onQuickAddStudent: () -> Unit,
    onSelectSectionById: (Long) -> Unit,
    onLoadDemoData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val stats = state.activeStats
    val settings = state.settings
    val bands = AssessmentThemeExtras.bands

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Academic Ledger Banner
        item {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.9f),
                                )
                            )
                        )
                        .padding(20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = settings.schoolName.ifBlank { strings.appTitle },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            OfflineStatusPill(isOnline = state.isOnline)
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = state.activeSection?.name ?: "—",
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                                Text(
                                    text = "${state.activeGrade?.name.orEmpty()} • ${settings.subject.ifBlank { strings.subject }}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                                )
                                Text(
                                    text = "${settings.academicYear}  •  ${strings.caShort} ${formatScore(settings.caWeight)} / ${strings.midShort} ${formatScore(settings.midtermWeight)} / ${strings.finalShort} ${formatScore(settings.finalWeight)} = ${formatScore(settings.totalWeight)}",
                                    style = NumericStyle.copy(fontSize = 11.5.sp),
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // KPI Grid (2x2)
        if (stats != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    KpiCard(
                        label = strings.enrolled,
                        value = "${stats.totalStudents}",
                        sub = "${strings.assessed}: ${stats.assessedStudents}",
                        icon = Icons.Rounded.Groups,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        label = strings.average,
                        value = if (stats.assessedStudents > 0) "${formatPercent(stats.averagePercentage)}%" else "—",
                        sub = if (stats.assessedStudents > 0) "${formatScore(stats.averageTotal)} / ${formatScore(stats.totalWeight)}" else strings.pendingLabel,
                        icon = Icons.Rounded.EditNote,
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    KpiCard(
                        label = strings.highest,
                        value = if (stats.assessedStudents > 0) formatScore(stats.highestTotal) else "—",
                        sub = if (stats.assessedStudents > 0) "${formatPercent(stats.highestPercentage)}%" else strings.pendingLabel,
                        icon = Icons.Rounded.TrendingUp,
                        accent = bands.high,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        label = strings.lowest,
                        value = if (stats.assessedStudents > 0) formatScore(stats.lowestTotal) else "—",
                        sub = if (stats.assessedStudents > 0) "${formatPercent(stats.lowestPercentage)}%" else strings.pendingLabel,
                        icon = Icons.Rounded.TrendingDown,
                        accent = bands.low,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Quick Actions Strip
        item {
            Text(
                text = strings.quickActions,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.PersonAdd,
                    label = strings.actionAddStudent,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = onQuickAddStudent,
                    testTag = "quick_add_student",
                    modifier = Modifier.weight(1f),
                )
                QuickActionTile(
                    icon = Icons.Rounded.EditNote,
                    label = strings.actionEnterMarks,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onNavigateTab(AppTab.SCORES) },
                    testTag = "quick_enter_marks",
                    modifier = Modifier.weight(1f),
                )
                QuickActionTile(
                    icon = Icons.Rounded.Description,
                    label = strings.actionExportReport,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { onNavigateTab(AppTab.REPORTS) },
                    testTag = "quick_export_report",
                    modifier = Modifier.weight(1f),
                )
                QuickActionTile(
                    icon = Icons.Rounded.AutoAwesome,
                    label = strings.actionAskAi,
                    color = bands.highContainer,
                    contentColor = bands.high,
                    onClick = { onNavigateTab(AppTab.AI) },
                    testTag = "quick_ask_ai",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (stats != null && stats.totalStudents == 0) {
            item {
                EmptySectionCard(
                    onAddStudent = onQuickAddStudent,
                    onImportClick = { onNavigateTab(AppTab.REPORTS) },
                    onLoadDemoClick = onLoadDemoData,
                    showDemoButton = state.totalStudentsAllSections == 0,
                )
            }
        } else if (stats != null) {
            // Performance Distribution Donut Card
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = strings.performanceDistribution,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (stats.assessedStudents > 0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = bands.highContainer,
                                ) {
                                    Text(
                                        text = "${strings.passRate}: ${formatPercent(stats.passRatePercentage)}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = bands.high,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        PerformanceDonutChart(stats = stats)
                    }
                }
            }

            // Component Averages Card (CA / Midterm / Final)
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = strings.componentAverages,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val hasData = stats.assessedStudents > 0
                        ComponentProgressBar(
                            label = "CA (${formatScore(stats.caWeight)})",
                            average = stats.averageCa,
                            maxWeight = stats.caWeight,
                            color = MaterialTheme.colorScheme.primary,
                            hasData = hasData,
                        )
                        ComponentProgressBar(
                            label = "Midterm (${formatScore(stats.midtermWeight)})",
                            average = stats.averageMidterm,
                            maxWeight = stats.midtermWeight,
                            color = MaterialTheme.colorScheme.secondary,
                            hasData = hasData,
                        )
                        ComponentProgressBar(
                            label = "Final (${formatScore(stats.finalWeight)})",
                            average = stats.averageFinal,
                            maxWeight = stats.finalWeight,
                            color = MaterialTheme.colorScheme.tertiary,
                            hasData = hasData,
                        )
                    }
                }
            }
        }

        // Section-by-Section Comparison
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
private fun KpiCard(
    label: String,
    value: String,
    sub: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = value,
                style = NumericStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    color: Color,
    contentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
