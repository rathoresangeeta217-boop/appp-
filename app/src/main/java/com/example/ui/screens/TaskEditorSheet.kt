package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DEFAULT_MANUFACTURING_LABELS
import com.example.data.model.DEFAULT_MANUFACTURING_TEAMS
import com.example.data.model.Project
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.WorkspaceMember
import com.example.ui.components.formatFullDate
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorBottomSheet(
    existingTask: TaskItem?,
    projects: List<Project>,
    members: List<WorkspaceMember>,
    teams: List<String>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSaveNew: (
        project: Project,
        title: String,
        description: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueDateMillis: Long,
        assignee: WorkspaceMember?,
        teamName: String,
        labels: List<String>,
        checklistTexts: List<String>
    ) -> Unit,
    onSaveEdit: (
        task: TaskItem,
        title: String,
        description: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueDateMillis: Long,
        assignee: WorkspaceMember?,
        teamName: String,
        labels: List<String>
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val availableTeams = teams.ifEmpty { DEFAULT_MANUFACTURING_TEAMS }

    var title by remember(existingTask) { mutableStateOf(existingTask?.title.orEmpty()) }
    var description by remember(existingTask) { mutableStateOf(existingTask?.description.orEmpty()) }
    var selectedProject by remember(existingTask, projects) {
        mutableStateOf(
            projects.firstOrNull { it.id == existingTask?.projectId } ?: projects.firstOrNull()
        )
    }
    var priority by remember(existingTask) {
        mutableStateOf(existingTask?.resolvedPriority() ?: TaskPriority.MEDIUM)
    }
    var status by remember(existingTask) {
        mutableStateOf(existingTask?.resolvedStatus() ?: TaskStatus.TODO)
    }
    var teamName by remember(existingTask) {
        mutableStateOf(existingTask?.teamName?.ifBlank { availableTeams.first() } ?: availableTeams.first())
    }
    var selectedAssignee by remember(existingTask, members) {
        mutableStateOf(
            members.firstOrNull {
                val id = it.linkedAuthUid.ifBlank { it.id }
                id == existingTask?.assigneeId
            } ?: members.firstOrNull()
        )
    }
    var dueDateMillis by remember(existingTask) {
        mutableLongStateOf(
            existingTask?.dueDateMillis?.takeIf { it > 0L }
                ?: (System.currentTimeMillis() + TimeUnit.DAYS.toMillis(3))
        )
    }
    val selectedLabels = remember(existingTask) {
        mutableStateListOf<String>().apply {
            addAll(existingTask?.labels.orEmpty())
        }
    }
    var draftSubtask by remember { mutableStateOf("") }
    val initialChecklist = remember { mutableStateListOf<String>() }

    var showProjectDropdown by remember { mutableStateOf(false) }
    var showTeamDropdown by remember { mutableStateOf(false) }
    var showAssigneeDropdown by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (existingTask == null) "Create Deliverable Task" else "Edit ${existingTask.taskCode}",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Task Title *") },
                placeholder = { Text("e.g., Inspect CNC cabinet batch Lot 5") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_editor_title")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Specifications & Notes") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_editor_description")
            )

            // Project & Team selectors
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (existingTask == null) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { showProjectDropdown = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = selectedProject?.code ?: "Select Project",
                                maxLines = 1
                            )
                        }
                        DropdownMenu(
                            expanded = showProjectDropdown,
                            onDismissRequest = { showProjectDropdown = false }
                        ) {
                            projects.forEach { proj ->
                                DropdownMenuItem(
                                    text = { Text("${proj.code} · ${proj.name}") },
                                    onClick = {
                                        selectedProject = proj
                                        teamName = proj.teamName.ifBlank { teamName }
                                        showProjectDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { showTeamDropdown = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = teamName, maxLines = 1)
                    }
                    DropdownMenu(
                        expanded = showTeamDropdown,
                        onDismissRequest = { showTeamDropdown = false }
                    ) {
                        availableTeams.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t) },
                                onClick = {
                                    teamName = t
                                    showTeamDropdown = false
                                }
                            )
                        }
                    }
                }
            }

            // Assignee & Due Date
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { showAssigneeDropdown = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = selectedAssignee?.displayName ?: "Assign Member",
                            maxLines = 1
                        )
                    }
                    DropdownMenu(
                        expanded = showAssigneeDropdown,
                        onDismissRequest = { showAssigneeDropdown = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Unassigned") },
                            onClick = {
                                selectedAssignee = null
                                showAssigneeDropdown = false
                            }
                        )
                        members.forEach { m ->
                            DropdownMenuItem(
                                text = { Text("${m.displayName} (${m.teamName})") },
                                onClick = {
                                    selectedAssignee = m
                                    showAssigneeDropdown = false
                                }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(formatFullDate(dueDateMillis).substringBefore(","), maxLines = 1)
                }
            }

            // Priority chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Priority", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    TaskPriority.entries.forEach { pr ->
                        FilterChip(
                            selected = priority == pr,
                            onClick = { priority = pr },
                            label = { Text(pr.label) }
                        )
                    }
                }
            }

            // Stage chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Stage", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    TaskStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }
            }

            // Labels multi-select
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Labels", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DEFAULT_MANUFACTURING_LABELS.forEach { lbl ->
                        val active = lbl in selectedLabels
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active) selectedLabels.remove(lbl)
                                else if (selectedLabels.size < 10) selectedLabels.add(lbl)
                            },
                            label = { Text(lbl) }
                        )
                    }
                }
            }

            // Optional initial checklist when creating
            if (existingTask == null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Initial Subtasks (Optional)", style = MaterialTheme.typography.labelMedium)
                    initialChecklist.forEachIndexed { idx, item ->
                        Text(
                            text = "• $item",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draftSubtask,
                            onValueChange = { draftSubtask = it },
                            placeholder = { Text("Add checklist step…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (draftSubtask.trim().isNotEmpty()) {
                                    initialChecklist.add(draftSubtask.trim())
                                    draftSubtask = ""
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add initial checklist item")
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            val canSubmit = title.trim().isNotEmpty() && (existingTask != null || selectedProject != null)
            Button(
                onClick = {
                    if (existingTask == null) {
                        selectedProject?.let { proj ->
                            onSaveNew(
                                proj,
                                title,
                                description,
                                priority,
                                status,
                                dueDateMillis,
                                selectedAssignee,
                                teamName,
                                selectedLabels.toList(),
                                initialChecklist.toList()
                            )
                        }
                    } else {
                        onSaveEdit(
                            existingTask,
                            title,
                            description,
                            priority,
                            status,
                            dueDateMillis,
                            selectedAssignee,
                            teamName,
                            selectedLabels.toList()
                        )
                    }
                },
                enabled = !busy && canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("task_editor_save_button")
            ) {
                Text(if (existingTask == null) "Create Task" else "Save Changes")
            }

            if (existingTask == null && projects.isEmpty()) {
                Text(
                    text = "Create a project in the Workspace tab before adding tasks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { dueDateMillis = it }
                        showDatePicker = false
                    }
                ) {
                    Text("Set Due Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
