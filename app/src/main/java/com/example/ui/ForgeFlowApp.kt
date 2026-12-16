package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.ViewKanban
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.ForgeFlowRepository
import com.example.data.model.TaskItem
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.data.signOutUser
import com.example.ui.components.ErrorBannerCard
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.KanbanBoardScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.screens.TaskEditorBottomSheet
import com.example.ui.screens.TaskListScreen
import com.example.ui.screens.WorkspaceAdminScreen
import com.example.ui.screens.WorkspaceOnboardingScreen
import com.example.viewmodel.ForgeFlowViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class ForgeTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    DASHBOARD(R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "tab_dashboard"),
    TASKS(R.string.nav_tasks, Icons.Filled.FormatListBulleted, Icons.Outlined.FormatListBulleted, "tab_tasks"),
    BOARD(R.string.nav_board, Icons.Filled.ViewKanban, Icons.Outlined.ViewKanban, "tab_board"),
    CALENDAR(R.string.nav_calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "tab_calendar"),
    WORKSPACE(R.string.nav_workspace, Icons.Filled.Groups, Icons.Outlined.Groups, "tab_workspace")
}

@Composable
fun ForgeFlowRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedForgeFlow(
                currentUserId = user.uid,
                currentUserName = user.displayName?.takeIf { it.isNotBlank() } ?: "Operations Lead",
                currentUserEmail = user.email?.takeIf { it.isNotBlank() } ?: "${user.uid}@forgeflow.app"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedForgeFlow(
    currentUserId: String,
    currentUserName: String,
    currentUserEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ForgeFlowViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ForgeFlowViewModel(
                    repository = ForgeFlowRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName,
                    currentUserEmail = currentUserEmail
                )
            }
        }
    )

    val workspacesState by viewModel.workspacesState.collectAsStateWithLifecycle()
    val activeWorkspace by viewModel.activeWorkspace.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val filteredTasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val commentsState by viewModel.commentsState.collectAsStateWithLifecycle()
    val activitiesState by viewModel.activitiesState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val actualRole by viewModel.actualRole.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val previewRole by viewModel.previewRole.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val handleSignOut: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    when (val wsState = workspacesState) {
        is UiState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                CircularProgressIndicator()
            }
            return
        }
        is UiState.Error -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ErrorBannerCard(message = wsState.message)
                    TextButton(onClick = handleSignOut) { Text("Sign out") }
                }
            }
            return
        }
        is UiState.Success -> {
            val ws = activeWorkspace
            if (ws == null) {
                WorkspaceOnboardingScreen(
                    userName = currentUserName,
                    busy = busy,
                    errorMessage = actionMessage,
                    onCreateWorkspace = { org, ind, seed -> viewModel.createWorkspace(org, ind, seed) },
                    onJoinWorkspace = { code -> viewModel.joinWorkspace(code) },
                    onSignOut = handleSignOut
                )
                return
            }

            val allTasks = (tasksState as? UiState.Success)?.data.orEmpty()
            val allProjects = (projectsState as? UiState.Success)?.data.orEmpty()
            val allMembers = (membersState as? UiState.Success)?.data.orEmpty()
            val allComments = (commentsState as? UiState.Success)?.data.orEmpty()
            val allActivities = (activitiesState as? UiState.Success)?.data.orEmpty()
            val allNotifications = (notificationsState as? UiState.Success)?.data.orEmpty()

            var selectedTab by rememberSaveable { mutableStateOf(ForgeTab.DASHBOARD) }
            var openedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
            var showNotifications by rememberSaveable { mutableStateOf(false) }
            var showTaskEditor by remember { mutableStateOf(false) }
            var editingTask by remember { mutableStateOf<TaskItem?>(null) }

            val openedTask = openedTaskId?.let { id -> allTasks.firstOrNull { it.id == id } }

            if (showNotifications) {
                NotificationsScreen(
                    notifications = allNotifications,
                    onBack = { showNotifications = false },
                    onMarkAllRead = { viewModel.markAllNotificationsRead() },
                    onNotificationClick = { notif ->
                        if (!notif.read) viewModel.markNotificationRead(notif.id)
                        if (notif.taskId.isNotBlank()) {
                            openedTaskId = notif.taskId
                            showNotifications = false
                        }
                    }
                )
                return
            }

            if (openedTask != null) {
                TaskDetailScreen(
                    task = openedTask,
                    comments = allComments.filter { it.taskId == openedTask.id },
                    activities = allActivities.filter { it.taskId == openedTask.id },
                    members = allMembers,
                    canEditTask = viewModel.canEditTask(openedTask, effectiveRole),
                    canManageTask = viewModel.canManageProjectsAndTasks(effectiveRole),
                    canComment = viewModel.canComment(effectiveRole),
                    onBack = { openedTaskId = null },
                    onEditClick = {
                        editingTask = openedTask
                        showTaskEditor = true
                    },
                    onDeleteTask = {
                        viewModel.deleteTask(openedTask) { openedTaskId = null }
                    },
                    onMoveStatus = { st -> viewModel.moveTaskStatus(openedTask, st) },
                    onToggleChecklist = { id -> viewModel.toggleChecklistItem(openedTask, id) },
                    onAddChecklist = { text -> viewModel.addChecklistItem(openedTask, text) },
                    onRemoveChecklist = { id -> viewModel.removeChecklistItem(openedTask, id) },
                    onAddAttachment = { name, mime, uri, size ->
                        viewModel.addAttachment(openedTask, name, mime, uri, size)
                    },
                    onLogTime = { mins -> viewModel.logTime(openedTask, mins) },
                    onAddComment = { body, mentions -> viewModel.addComment(openedTask, body, mentions) }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 720.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                ForgeTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { selectedTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }

                        Scaffold(
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                Column {
                                    TopAppBar(
                                        title = {
                                            Column {
                                                Text(
                                                    text = stringResource(selectedTab.labelRes),
                                                    style = MaterialTheme.typography.titleLarge
                                                )
                                                Text(
                                                    text = ws.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        actions = {
                                            IconButton(
                                                onClick = { showNotifications = true },
                                                modifier = Modifier.testTag("notifications_bell_button")
                                            ) {
                                                BadgedBox(
                                                    badge = {
                                                        if (unreadCount > 0) {
                                                            Badge { Text("$unreadCount") }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Notifications,
                                                        contentDescription = "Open notifications"
                                                    )
                                                }
                                            }
                                        }
                                    )

                                    if (previewRole != null) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "Previewing UI as ${previewRole!!.label}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(onClick = { viewModel.setPreviewRole(null) }) {
                                                    Text("Exit Preview")
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            bottomBar = {
                                if (!useNavRail) {
                                    NavigationBar(
                                        windowInsets = WindowInsets.navigationBars,
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ) {
                                        ForgeTab.entries.forEach { tab ->
                                            val selected = selectedTab == tab
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { selectedTab = tab },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = stringResource(tab.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(tab.labelRes)) },
                                                modifier = Modifier.testTag(tab.tag)
                                            )
                                        }
                                    }
                                }
                            },
                            floatingActionButton = {
                                if (selectedTab != ForgeTab.WORKSPACE &&
                                    viewModel.canManageProjectsAndTasks(effectiveRole)
                                ) {
                                    ExtendedFloatingActionButton(
                                        onClick = {
                                            editingTask = null
                                            showTaskEditor = true
                                        },
                                        icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                                        text = { Text(stringResource(R.string.create_task)) },
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.testTag("create_task_fab")
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                val dataError = listOf(tasksState, projectsState, membersState)
                                    .filterIsInstance<UiState.Error>()
                                    .firstOrNull()
                                if (dataError != null) {
                                    ErrorBannerCard(
                                        message = dataError.message,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                } else {
                                    when (selectedTab) {
                                        ForgeTab.DASHBOARD -> DashboardScreen(
                                            workspace = ws,
                                            userName = currentUserName,
                                            effectiveRole = effectiveRole,
                                            metrics = metrics,
                                            canSeedSample = actualRole == UserRole.ADMIN,
                                            busy = busy,
                                            onLoadSampleData = { viewModel.loadSampleData() },
                                            onOpenTask = { id -> openedTaskId = id },
                                            onJumpToFilteredTasks = { status, due, mineOnly ->
                                                viewModel.updateFilter {
                                                    it.copy(
                                                        status = status,
                                                        dueDateFilter = due ?: com.example.data.model.DueDateFilter.ALL,
                                                        assigneeId = if (mineOnly) currentUserId else null
                                                    )
                                                }
                                                selectedTab = ForgeTab.TASKS
                                            }
                                        )

                                        ForgeTab.TASKS -> TaskListScreen(
                                            tasks = filteredTasks,
                                            projects = allProjects,
                                            members = allMembers,
                                            filterState = filterState,
                                            onQueryChange = { viewModel.updateSearchQuery(it) },
                                            onUpdateFilter = { viewModel.updateFilter(it) },
                                            onClearFilters = { viewModel.clearFilters() },
                                            onOpenTask = { id -> openedTaskId = id }
                                        )

                                        ForgeTab.BOARD -> KanbanBoardScreen(
                                            tasks = filteredTasks,
                                            canMoveTask = { t -> viewModel.canEditTask(t, effectiveRole) },
                                            onMoveTask = { t, st -> viewModel.moveTaskStatus(t, st) },
                                            onOpenTask = { id -> openedTaskId = id }
                                        )

                                        ForgeTab.CALENDAR -> CalendarScreen(
                                            tasks = allTasks,
                                            onOpenTask = { id -> openedTaskId = id }
                                        )

                                        ForgeTab.WORKSPACE -> WorkspaceAdminScreen(
                                            workspace = ws,
                                            projects = allProjects,
                                            tasks = allTasks,
                                            members = allMembers,
                                            actualRole = actualRole,
                                            effectiveRole = effectiveRole,
                                            previewRole = previewRole,
                                            canManageProjects = viewModel.canManageProjectsAndTasks(effectiveRole),
                                            canManageWorkspace = viewModel.canManageWorkspace(effectiveRole),
                                            busy = busy,
                                            onSetPreviewRole = { viewModel.setPreviewRole(it) },
                                            onCreateProject = { name, code, client, team, desc, accent ->
                                                viewModel.createProject(name, code, client, team, desc, accent)
                                            },
                                            onUpdateProjectStatus = { pid, st -> viewModel.updateProjectStatus(pid, st) },
                                            onAddTeam = { viewModel.addTeam(it) },
                                            onAddMember = { n, j, t, r -> viewModel.addRosterMember(n, j, t, r) },
                                            onUpdateMemberRole = { mid, r, t -> viewModel.updateMemberRole(mid, r, t) },
                                            onLoadSampleData = { viewModel.loadSampleData() },
                                            onSignOut = handleSignOut,
                                            onCopiedCode = {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Join code ${ws.joinCode} copied to clipboard")
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showTaskEditor) {
                TaskEditorBottomSheet(
                    existingTask = editingTask,
                    projects = allProjects,
                    members = allMembers,
                    teams = ws.teams,
                    busy = busy,
                    onDismiss = { showTaskEditor = false },
                    onSaveNew = { proj, title, desc, prio, st, due, assignee, team, labels, checklist ->
                        viewModel.createTask(
                            project = proj,
                            title = title,
                            description = desc,
                            priority = prio,
                            status = st,
                            dueDateMillis = due,
                            assignee = assignee,
                            teamName = team,
                            labels = labels,
                            checklistTexts = checklist
                        ) { showTaskEditor = false }
                    },
                    onSaveEdit = { task, title, desc, prio, st, due, assignee, team, labels ->
                        viewModel.updateTaskDetails(
                            task = task,
                            title = title,
                            description = desc,
                            priority = prio,
                            status = st,
                            dueDateMillis = due,
                            assignee = assignee,
                            teamName = team,
                            labels = labels
                        ) { showTaskEditor = false }
                    }
                )
            }
        }
    }
}
