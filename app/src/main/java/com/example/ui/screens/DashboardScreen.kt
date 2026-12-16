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
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DueDateFilter
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TeamWorkloadStat
import com.example.data.model.UserRole
import com.example.data.model.Workspace
import com.example.ui.components.RoleBadge
import com.example.ui.components.TaskSummaryCard
import com.example.ui.components.statusColors
import com.example.ui.theme.DoneEmerald
import com.example.ui.theme.MediumCobalt
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.ReviewViolet
import com.example.ui.theme.TealSecondary
import com.example.ui.theme.UrgentRed
import com.example.viewmodel.WorkspaceDashboardMetrics

@Composable
fun DashboardScreen(
    workspace: Workspace,
    userName: String,
    effectiveRole: UserRole,
    metrics: WorkspaceDashboardMetrics,
    canSeedSample: Boolean,
    busy: Boolean,
    onLoadSampleData: () -> Unit,
    onOpenTask: (String) -> Unit,
    onJumpToFilteredTasks: (status: TaskStatus?, dueFilter: DueDateFilter?, mineOnly: Boolean) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen")
    ) {
        // Hero command banner
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(NavyPrimary, Color(0xFF133B5C), Color(0xFF0E6E74))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = workspace.name.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF99F6E4)
                            )
                            RoleBadge(role = effectiveRole)
                        }
                        Text(
                            text = "Good day, ${userName.substringBefore(" ")}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        val completionPct = if (metrics.totalTasks > 0) {
                            (metrics.doneTasks * 100) / metrics.totalTasks
                        } else 0
                        Text(
                            text = if (metrics.totalTasks > 0) {
                                "${metrics.totalTasks} active deliverables tracked · $completionPct% completed · ${metrics.overdueTasks} overdue"
                            } else {
                                "Your manufacturing command hub is ready. Create tasks or load sample plant data."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        // Empty workspace quick-seed banner for Admins
        if (metrics.totalTasks == 0 && canSeedSample) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Populate Sample Manufacturing Workspace",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = "Load 3 realistic modular production & site fit-out projects, 4 teams, 9 tasks, checklists, comments, and audit logs to explore all views instantly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Button(
                            onClick = onLoadSampleData,
                            enabled = !busy,
                            modifier = Modifier.testTag("dashboard_seed_sample_button")
                        ) {
                            Text(if (busy) "Loading sample data…" else "Load Sample Data")
                        }
                    }
                }
            }
        }

        // 2x2 KPI Metric Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiCard(
                        title = "My Open Tasks",
                        value = metrics.myOpenTasks.toString(),
                        accent = MediumCobalt,
                        icon = Icons.Outlined.FactCheck,
                        onClick = { onJumpToFilteredTasks(null, null, true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_my_tasks")
                    )
                    KpiCard(
                        title = "Overdue",
                        value = metrics.overdueTasks.toString(),
                        accent = UrgentRed,
                        icon = Icons.Outlined.WarningAmber,
                        onClick = { onJumpToFilteredTasks(null, DueDateFilter.OVERDUE, false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_overdue")
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiCard(
                        title = "In Review",
                        value = metrics.inReviewTasks.toString(),
                        accent = ReviewViolet,
                        icon = Icons.Outlined.RateReview,
                        onClick = { onJumpToFilteredTasks(TaskStatus.IN_REVIEW, null, false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_in_review")
                    )
                    KpiCard(
                        title = "Completed",
                        value = metrics.doneTasks.toString(),
                        accent = DoneEmerald,
                        icon = Icons.Outlined.AssignmentTurnedIn,
                        onClick = { onJumpToFilteredTasks(TaskStatus.DONE, null, false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_done")
                    )
                }
            }
        }

        // Tasks by Status Breakdown Card
        item {
            StatusDistributionCard(
                metrics = metrics,
                onSelectStatus = { st -> onJumpToFilteredTasks(st, null, false) }
            )
        }

        // Team Workload Breakdown Card
        if (metrics.workloadByTeam.isNotEmpty()) {
            item {
                TeamWorkloadCard(stats = metrics.workloadByTeam)
            }
        }

        // Urgent & Overdue Attention List
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Needs Attention",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(onClick = { onJumpToFilteredTasks(null, null, false) }) {
                    Text("View all")
                }
            }
        }

        if (metrics.urgentTasks.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "All caught up! No urgent or overdue deliverables pending.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(metrics.urgentTasks, key = { it.id }) { task ->
                TaskSummaryCard(
                    task = task,
                    onClick = { onOpenTask(task.id) }
                )
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusDistributionCard(
    metrics: WorkspaceDashboardMetrics,
    onSelectStatus: (TaskStatus) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Tasks by Status",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Segmented horizontal bar
            val total = metrics.totalTasks.coerceAtLeast(1)
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                TaskStatus.entries.forEach { st ->
                    val count = metrics.countByStatus[st] ?: 0
                    if (count > 0) {
                        val (fg, _) = statusColors(st)
                        Box(
                            modifier = Modifier
                                .weight(count.toFloat() / total.toFloat())
                                .height(12.dp)
                                .background(fg)
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                TaskStatus.entries.forEach { st ->
                    val count = metrics.countByStatus[st] ?: 0
                    val (fg, _) = statusColors(st)
                    Surface(
                        onClick = { onSelectStatus(st) },
                        color = Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(fg)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamWorkloadCard(stats: List<TeamWorkloadStat>) {
    val maxTotal = (stats.maxOfOrNull { it.totalTasks } ?: 1).coerceAtLeast(1)
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Groups,
                    contentDescription = null,
                    tint = TealSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Team Workload",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            stats.forEach { team ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = team.teamName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "${team.activeTasks} active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (team.overdueTasks > 0) {
                                Text(
                                    text = "${team.overdueTasks} overdue",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = UrgentRed
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (team.activeTasks.toFloat() / maxTotal.toFloat()).coerceIn(0f, 1f) },
                        color = if (team.overdueTasks > 0) UrgentRed else TealSecondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}
