package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DueDateFilter
import com.example.data.model.Project
import com.example.data.model.TaskFilterState
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.WorkspaceMember
import com.example.ui.components.TaskSummaryCard

@Composable
fun TaskListScreen(
    tasks: List<TaskItem>,
    projects: List<Project>,
    members: List<WorkspaceMember>,
    filterState: TaskFilterState,
    onQueryChange: (String) -> Unit,
    onUpdateFilter: ((TaskFilterState) -> TaskFilterState) -> Unit,
    onClearFilters: () -> Unit,
    onOpenTask: (String) -> Unit
) {
    var showProjectMenu by remember { mutableStateOf(false) }
    var showAssigneeMenu by remember { mutableStateOf(false) }
    var showPriorityMenu by remember { mutableStateOf(false) }
    var showDueMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("task_list_screen")
    ) {
        // Search bar + filter row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = filterState.query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.search_tasks_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search tasks"
                    )
                },
                trailingIcon = {
                    if (filterState.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_search_input")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                // Status quick pills
                FilterChip(
                    selected = filterState.status == null,
                    onClick = { onUpdateFilter { it.copy(status = null) } },
                    label = { Text("All Stages") }
                )
                TaskStatus.entries.forEach { st ->
                    FilterChip(
                        selected = filterState.status == st,
                        onClick = {
                            onUpdateFilter { cur ->
                                cur.copy(status = if (cur.status == st) null else st)
                            }
                        },
                        label = { Text(st.label) }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                // Project dropdown chip
                Box {
                    val selectedProj = projects.firstOrNull { it.id == filterState.projectId }
                    FilterChip(
                        selected = selectedProj != null,
                        onClick = { showProjectMenu = true },
                        label = { Text(selectedProj?.code ?: "Project") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.FilterList,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    DropdownMenu(
                        expanded = showProjectMenu,
                        onDismissRequest = { showProjectMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("All Projects") },
                            onClick = {
                                onUpdateFilter { it.copy(projectId = null) }
                                showProjectMenu = false
                            }
                        )
                        projects.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.code} · ${p.name}") },
                                onClick = {
                                    onUpdateFilter { it.copy(projectId = p.id) }
                                    showProjectMenu = false
                                }
                            )
                        }
                    }
                }

                // Priority dropdown chip
                Box {
                    FilterChip(
                        selected = filterState.priority != null,
                        onClick = { showPriorityMenu = true },
                        label = { Text(filterState.priority?.label ?: "Priority") }
                    )
                    DropdownMenu(
                        expanded = showPriorityMenu,
                        onDismissRequest = { showPriorityMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Any Priority") },
                            onClick = {
                                onUpdateFilter { it.copy(priority = null) }
                                showPriorityMenu = false
                            }
                        )
                        TaskPriority.entries.reversed().forEach { pr ->
                            DropdownMenuItem(
                                text = { Text(pr.label) },
                                onClick = {
                                    onUpdateFilter { it.copy(priority = pr) }
                                    showPriorityMenu = false
                                }
                            )
                        }
                    }
                }

                // Assignee dropdown chip
                Box {
                    val selectedAssignee = members.firstOrNull {
                        it.id == filterState.assigneeId || it.linkedAuthUid == filterState.assigneeId
                    }
                    FilterChip(
                        selected = selectedAssignee != null,
                        onClick = { showAssigneeMenu = true },
                        label = { Text(selectedAssignee?.displayName?.substringBefore(" ") ?: "Assignee") }
                    )
                    DropdownMenu(
                        expanded = showAssigneeMenu,
                        onDismissRequest = { showAssigneeMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Anyone") },
                            onClick = {
                                onUpdateFilter { it.copy(assigneeId = null) }
                                showAssigneeMenu = false
                            }
                        )
                        members.forEach { m ->
                            val targetId = m.linkedAuthUid.ifBlank { m.id }
                            DropdownMenuItem(
                                text = { Text("${m.displayName} (${m.teamName})") },
                                onClick = {
                                    onUpdateFilter { it.copy(assigneeId = targetId) }
                                    showAssigneeMenu = false
                                }
                            )
                        }
                    }
                }

                // Due date dropdown chip
                Box {
                    FilterChip(
                        selected = filterState.dueDateFilter != DueDateFilter.ALL,
                        onClick = { showDueMenu = true },
                        label = { Text(filterState.dueDateFilter.label) }
                    )
                    DropdownMenu(
                        expanded = showDueMenu,
                        onDismissRequest = { showDueMenu = false }
                    ) {
                        DueDateFilter.entries.forEach { due ->
                            DropdownMenuItem(
                                text = { Text(due.label) },
                                onClick = {
                                    onUpdateFilter { it.copy(dueDateFilter = due) }
                                    showDueMenu = false
                                }
                            )
                        }
                    }
                }

                if (filterState.activeCount() > 0 || filterState.query.isNotBlank()) {
                    TextButton(onClick = onClearFilters) {
                        Text("Reset (${filterState.activeCount()})")
                    }
                }
            }
        }

        if (tasks.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No matching tasks",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Adjust your search or filters, or tap New Task to create a deliverable.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (filterState.activeCount() > 0 || filterState.query.isNotBlank()) {
                            TextButton(onClick = onClearFilters) {
                                Text("Clear all filters")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = "${tasks.size} deliverable${if (tasks.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
                items(tasks, key = { it.id }) { task ->
                    TaskSummaryCard(
                        task = task,
                        onClick = { onOpenTask(task.id) }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
