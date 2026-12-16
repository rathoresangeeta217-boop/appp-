package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DEFAULT_MANUFACTURING_TEAMS
import com.example.data.model.Project
import com.example.data.model.ProjectStatus
import com.example.data.model.TaskItem
import com.example.data.model.UserRole
import com.example.data.model.Workspace
import com.example.data.model.WorkspaceMember
import com.example.ui.components.AvatarInitials
import com.example.ui.components.RoleBadge
import com.example.ui.components.parseAccentColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceAdminScreen(
    workspace: Workspace,
    projects: List<Project>,
    tasks: List<TaskItem>,
    members: List<WorkspaceMember>,
    actualRole: UserRole,
    effectiveRole: UserRole,
    previewRole: UserRole?,
    canManageProjects: Boolean,
    canManageWorkspace: Boolean,
    busy: Boolean,
    onSetPreviewRole: (UserRole?) -> Unit,
    onCreateProject: (name: String, code: String, client: String, team: String, desc: String, accentHex: String) -> Unit,
    onUpdateProjectStatus: (String, ProjectStatus) -> Unit,
    onAddTeam: (String) -> Unit,
    onAddMember: (name: String, jobTitle: String, team: String, role: UserRole) -> Unit,
    onUpdateMemberRole: (memberId: String, role: UserRole, team: String) -> Unit,
    onLoadSampleData: () -> Unit,
    onSignOut: () -> Unit,
    onCopiedCode: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showNewMemberDialog by remember { mutableStateOf(false) }
    var showNewTeamDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("workspace_admin_screen")
    ) {
        // Organization Info & Join Code
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = workspace.name,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = workspace.industry,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RoleBadge(role = effectiveRole)
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column {
                                Text(
                                    text = "Workspace Join Code",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = workspace.joinCode,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(workspace.joinCode))
                                    onCopiedCode()
                                },
                                modifier = Modifier.testTag("copy_join_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy workspace join code"
                                )
                            }
                        }
                    }

                    if (actualRole == UserRole.ADMIN) {
                        OutlinedButton(
                            onClick = onLoadSampleData,
                            enabled = !busy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_seed_sample_button")
                        ) {
                            Text(if (busy) "Loading sample data…" else "Load Sample Manufacturing Data")
                        }
                    }
                }
            }
        }

        // Admin Role Preview Switcher (test how each role sees the app)
        if (actualRole == UserRole.ADMIN) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Preview,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Preview Experience by Role",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "Switch UI permissions temporarily to verify how Manager, Employee, and Read-Only Guest see your workspace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            UserRole.entries.forEach { role ->
                                val selected = (previewRole ?: UserRole.ADMIN) == role
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onSetPreviewRole(if (role == UserRole.ADMIN) null else role)
                                    },
                                    label = { Text(role.label) },
                                    modifier = Modifier.testTag("preview_role_${role.key}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Projects Section
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Projects (${projects.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                if (canManageProjects) {
                    TextButton(
                        onClick = { showNewProjectDialog = true },
                        modifier = Modifier.testTag("new_project_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Project")
                    }
                }
            }
        }

        items(projects, key = { it.id }) { proj ->
            val projectTaskCount = tasks.count { it.projectId == proj.id }
            val accent = parseAccentColor(proj.accentHex)
            var statusMenuOpen by remember { mutableStateOf(false) }

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${proj.code} · ${proj.name}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${proj.clientName.ifBlank { proj.teamName }} · $projectTaskCount task${if (projectTaskCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        TextButton(
                            onClick = { if (canManageProjects) statusMenuOpen = true },
                            enabled = canManageProjects
                        ) {
                            Text(proj.resolvedStatus().label)
                        }
                        DropdownMenu(
                            expanded = statusMenuOpen,
                            onDismissRequest = { statusMenuOpen = false }
                        ) {
                            ProjectStatus.entries.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st.label) },
                                    onClick = {
                                        statusMenuOpen = false
                                        onUpdateProjectStatus(proj.id, st)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Teams Section
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Teams (${workspace.teams.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (canManageWorkspace) {
                            TextButton(onClick = { showNewTeamDialog = true }) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Team")
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        workspace.teams.forEach { team ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = team,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Team Members & RBAC Directory
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Members & Roles (${members.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                if (canManageWorkspace) {
                    TextButton(
                        onClick = { showNewMemberDialog = true },
                        modifier = Modifier.testTag("add_member_button")
                    ) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Member")
                    }
                }
            }
        }

        items(members, key = { it.id }) { member ->
            var roleMenuOpen by remember { mutableStateOf(false) }
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    AvatarInitials(name = member.displayName, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = member.displayName,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${member.jobTitle.ifBlank { member.teamName }} · ${member.teamName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        Surface(
                            onClick = { if (canManageWorkspace) roleMenuOpen = true },
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            RoleBadge(role = member.resolvedRole())
                        }
                        DropdownMenu(
                            expanded = roleMenuOpen,
                            onDismissRequest = { roleMenuOpen = false }
                        ) {
                            UserRole.entries.forEach { role ->
                                DropdownMenuItem(
                                    text = { Text("Set as ${role.label}") },
                                    onClick = {
                                        roleMenuOpen = false
                                        onUpdateMemberRole(member.id, role, member.teamName)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Built-in Role Guide for all 4 roles
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "User Guide by Role",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    UserRole.entries.forEachIndexed { idx, role ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            RoleBadge(role = role)
                            Text(
                                text = role.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign out")
            }
            Spacer(Modifier.height(72.dp))
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            teams = workspace.teams.ifEmpty { DEFAULT_MANUFACTURING_TEAMS },
            onDismiss = { showNewProjectDialog = false },
            onCreate = { name, code, client, team, desc, accent ->
                showNewProjectDialog = false
                onCreateProject(name, code, client, team, desc, accent)
            }
        )
    }

    if (showNewMemberDialog) {
        NewMemberDialog(
            teams = workspace.teams.ifEmpty { DEFAULT_MANUFACTURING_TEAMS },
            onDismiss = { showNewMemberDialog = false },
            onAdd = { name, title, team, role ->
                showNewMemberDialog = false
                onAddMember(name, title, team, role)
            }
        )
    }

    if (showNewTeamDialog) {
        var teamInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewTeamDialog = false },
            title = { Text("Add Manufacturing Team") },
            text = {
                OutlinedTextField(
                    value = teamInput,
                    onValueChange = { teamInput = it },
                    label = { Text("Team Name") },
                    placeholder = { Text("e.g., Procurement & Stores") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddTeam(teamInput)
                        showNewTeamDialog = false
                    },
                    enabled = teamInput.trim().isNotEmpty()
                ) {
                    Text("Add Team")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewTeamDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun NewProjectDialog(
    teams: List<String>,
    onDismiss: () -> Unit,
    onCreate: (name: String, code: String, client: String, team: String, desc: String, accentHex: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var client by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedTeam by remember { mutableStateOf(teams.first()) }
    val accents = listOf("#0D9488", "#0F2942", "#2563EB", "#D97706", "#7C3AED")
    var selectedAccent by remember { mutableStateOf(accents.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project Name *") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(8) },
                    label = { Text("Code Prefix (e.g. TWR-C)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = client,
                    onValueChange = { client = it },
                    label = { Text("Client / Site Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Scope Summary") },
                    maxLines = 2
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    teams.forEach { t ->
                        FilterChip(
                            selected = selectedTeam == t,
                            onClick = { selectedTeam = t },
                            label = { Text(t) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accents.forEach { hex ->
                        FilterChip(
                            selected = selectedAccent == hex,
                            onClick = { selectedAccent = hex },
                            label = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(parseAccentColor(hex))
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, code, client, selectedTeam, desc, selectedAccent) },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun NewMemberDialog(
    teams: List<String>,
    onDismiss: () -> Unit,
    onAdd: (name: String, jobTitle: String, team: String, role: UserRole) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var jobTitle by remember { mutableStateOf("") }
    var selectedTeam by remember { mutableStateOf(teams.first()) }
    var selectedRole by remember { mutableStateOf(UserRole.EMPLOYEE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Team Member") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name *") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = jobTitle,
                    onValueChange = { jobTitle = it },
                    label = { Text("Job Title (e.g. QA Engineer)") },
                    singleLine = true
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    teams.forEach { t ->
                        FilterChip(
                            selected = selectedTeam == t,
                            onClick = { selectedTeam = t },
                            label = { Text(t) }
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    UserRole.entries.forEach { r ->
                        FilterChip(
                            selected = selectedRole == r,
                            onClick = { selectedRole = r },
                            label = { Text(r.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, jobTitle, selectedTeam, selectedRole) },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Add Member")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
