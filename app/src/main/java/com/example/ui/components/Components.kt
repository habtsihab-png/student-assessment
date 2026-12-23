package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.GradeEntity
import com.example.data.local.SectionEntity
import com.example.domain.PerformanceBand
import com.example.domain.SectionStatistics
import com.example.domain.formatPercent
import com.example.domain.formatScore
import com.example.ui.LocalAppStrings
import com.example.ui.theme.AssessmentThemeExtras
import com.example.ui.theme.NumericStyle

@Composable
fun SectionSwitcherBar(
    grades: List<GradeEntity>,
    activeGrade: GradeEntity?,
    sections: List<SectionEntity>,
    activeSection: SectionEntity?,
    sectionCounts: Map<Long, Int>,
    onSelectGrade: (Long) -> Unit,
    onSelectSection: (SectionEntity) -> Unit,
    onManageSections: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var showGradeMenu by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (activeGrade != null) {
            Box {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showGradeMenu = true }
                        .testTag("grade_picker_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = strings.grade,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = activeGrade.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = showGradeMenu,
                    onDismissRequest = { showGradeMenu = false },
                ) {
                    grades.forEach { g ->
                        DropdownMenuItem(
                            text = { Text(g.name) },
                            onClick = {
                                showGradeMenu = false
                                onSelectGrade(g.id)
                            },
                        )
                    }
                }
            }
        }

        sections.forEach { sec ->
            val selected = sec.id == activeSection?.id
            val count = sectionCounts[sec.id] ?: 0
            FilterChip(
                selected = selected,
                onClick = { onSelectSection(sec) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = sec.name,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "$count",
                            style = NumericStyle.copy(fontSize = 11.sp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.testTag("section_chip_${sec.name}"),
            )
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onManageSections() }
                .testTag("manage_sections_chip"),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = strings.addSection,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun BandBadge(band: PerformanceBand, modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    val bands = AssessmentThemeExtras.bands
    val (label, bg, fg) = when (band) {
        PerformanceBand.BELOW_50 -> Triple(strings.bandBelow50, bands.lowContainer, bands.low)
        PerformanceBand.BETWEEN_50_75 -> Triple("50–74.99%", bands.midContainer, bands.mid)
        PerformanceBand.ABOVE_75 -> Triple("≥75%", bands.highContainer, bands.high)
        PerformanceBand.UNASSESSED -> Triple(
            strings.pendingLabel,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun PerformanceDonutChart(
    stats: SectionStatistics,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val bands = AssessmentThemeExtras.bands
    val assessed = stats.assessedStudents
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "donut_anim",
    )

    val lowSweep = if (assessed > 0) (stats.below50Count.toFloat() / assessed) * 360f * progress else 0f
    val midSweep = if (assessed > 0) (stats.between50And75Count.toFloat() / assessed) * 360f * progress else 0f
    val highSweep = if (assessed > 0) (stats.above75Count.toFloat() / assessed) * 360f * progress else 0f
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(124.dp)) {
                val strokeWidth = 18.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth),
                )

                if (assessed > 0) {
                    var start = -90f
                    if (highSweep > 0f) {
                        drawArc(
                            color = bands.high,
                            startAngle = start,
                            sweepAngle = highSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                        )
                        start += highSweep
                    }
                    if (midSweep > 0f) {
                        drawArc(
                            color = bands.mid,
                            startAngle = start,
                            sweepAngle = midSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                        )
                        start += midSweep
                    }
                    if (lowSweep > 0f) {
                        drawArc(
                            color = bands.low,
                            startAngle = start,
                            sweepAngle = lowSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (assessed > 0) "${formatPercent(stats.averagePercentage)}%" else "—",
                    style = NumericStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = strings.average,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BandLegendRow(
                color = bands.high,
                label = strings.bandAbove75,
                count = stats.above75Count,
                pct = stats.above75Percent,
            )
            BandLegendRow(
                color = bands.mid,
                label = strings.bandMid,
                count = stats.between50And75Count,
                pct = stats.between50And75Percent,
            )
            BandLegendRow(
                color = bands.low,
                label = strings.bandBelow50,
                count = stats.below50Count,
                pct = stats.below50Percent,
            )
            if (stats.unassessedStudents > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    Text(
                        text = "${strings.bandUnassessed}: ${stats.unassessedStudents}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BandLegendRow(
    color: Color,
    label: String,
    count: Int,
    pct: Double,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$count (${formatPercent(pct)}%)",
            style = NumericStyle.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ComponentProgressBar(
    label: String,
    average: Double,
    maxWeight: Double,
    color: Color,
    hasData: Boolean,
) {
    val ratio = if (hasData && maxWeight > 0) (average / maxWeight).toFloat().coerceIn(0f, 1f) else 0f
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "bar_anim",
    )
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (hasData) "${formatScore(average)} / ${formatScore(maxWeight)}" else "— / ${formatScore(maxWeight)}",
                style = NumericStyle.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animRatio)
                    .height(9.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(color),
            )
        }
    }
}

@Composable
fun SectionComparisonCard(
    allStats: List<SectionStatistics>,
    activeSectionId: Long?,
    onSelectSection: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    if (allStats.size <= 1) return

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = strings.compareSections,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            allStats.forEach { st ->
                val isSelected = st.sectionId == activeSectionId
                val ratio = if (st.assessedStudents > 0) {
                    (st.averagePercentage / 100.0).toFloat().coerceIn(0f, 1f)
                } else 0f
                val barColor = when {
                    st.assessedStudents == 0 -> MaterialTheme.colorScheme.outline
                    st.averagePercentage >= 75.0 -> AssessmentThemeExtras.bands.high
                    st.averagePercentage >= 50.0 -> AssessmentThemeExtras.bands.mid
                    else -> AssessmentThemeExtras.bands.low
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            else Color.Transparent
                        )
                        .clickable { onSelectSection(st.sectionId) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${st.sectionName}  (${st.assessedStudents}/${st.totalStudents})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (st.assessedStudents > 0) "${formatPercent(st.averagePercentage)}%" else "—",
                            style = NumericStyle.copy(fontSize = 13.sp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(barColor),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptySectionCard(
    onAddStudent: () -> Unit,
    onImportClick: () -> Unit,
    onLoadDemoClick: () -> Unit,
    showDemoButton: Boolean,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = strings.noStudentsTitle,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = strings.noStudentsSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 6.dp),
            ) {
                Button(
                    onClick = onAddStudent,
                    modifier = Modifier.testTag("empty_add_student_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.addStudent)
                }
                OutlinedButton(
                    onClick = onImportClick,
                    modifier = Modifier.testTag("empty_import_button"),
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.importStudents)
                }
            }
            if (showDemoButton) {
                TextButton(
                    onClick = onLoadDemoClick,
                    modifier = Modifier.testTag("load_demo_data_button"),
                ) {
                    Icon(Icons.Rounded.Dataset, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.loadDemoData)
                }
            }
        }
    }
}

@Composable
fun OfflineStatusPill(isOnline: Boolean, modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = if (isOnline) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = modifier.border(
            width = 1.dp,
            color = if (isOnline) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.outlineVariant,
            shape = RoundedCornerShape(99.dp),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudDone,
                contentDescription = null,
                tint = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = if (isOnline) strings.onlineBadge else strings.offlineBadge,
                style = MaterialTheme.typography.labelSmall,
                color = if (isOnline) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
