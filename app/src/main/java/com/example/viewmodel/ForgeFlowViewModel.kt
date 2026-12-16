package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ForgeFlowRepository
import com.example.data.friendlyFirestoreMessage
import com.example.data.model.AppNotification
import com.example.data.model.ChecklistItem
import com.example.data.model.DueDateFilter
import com.example.data.model.Project
import com.example.data.model.ProjectStatus
import com.example.data.model.TaskActivity
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskComment
import com.example.data.model.TaskFilterState
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TeamWorkloadStat
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.data.model.Workspace
import com.example.data.model.WorkspaceMember
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit

data class WorkspaceDashboardMetrics(
    val myOpenTasks: Int = 0,
    val overdueTasks: Int = 0,
    val inReviewTasks: Int = 0,
    val doneTasks: Int = 0,
    val totalTasks: Int = 0,
    val countByStatus: Map<TaskStatus, Int> = emptyMap(),
    val workloadByTeam: List<TeamWorkloadStat> = emptyList(),
    val urgentTasks: List<TaskItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ForgeFlowViewModel(
    private val repository: ForgeFlowRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String
) : ViewModel() {

    private val _selectedWorkspaceId = MutableStateFlow<String?>(null)
    private val _filterState = MutableStateFlow(TaskFilterState())
    val filterState: StateFlow<TaskFilterState> = _filterState.asStateFlow()

    private val _previewRole = MutableStateFlow<UserRole?>(null)
    val previewRole: StateFlow<UserRole?> = _previewRole.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = currentUserName,
                email = currentUserEmail
            )
        }
    }

    private fun <T> Flow<T>.toSafeUiState(tag: String, fallbackError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tag", rootError)
                emit(UiState.Error(rootError.friendlyFirestoreMessage(fallbackError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val workspacesState: StateFlow<UiState<List<Workspace>>> =
        repository.observeWorkspaces(currentUserId)
            .toSafeUiState("workspaces", "Unable to load organization workspaces")

    val activeWorkspace: StateFlow<Workspace?> = combine(workspacesState, _selectedWorkspaceId) { wsState, selectedId ->
        val list = (wsState as? UiState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val membersState: StateFlow<UiState<List<WorkspaceMember>>> =
        activeWorkspace.flatMapLatest { ws ->
            if (ws == null) flowOf(emptyList()) else repository.observeMembers(ws.id, currentUserId)
        }.toSafeUiState("members", "Unable to load team members")

    val projectsState: StateFlow<UiState<List<Project>>> =
        activeWorkspace.flatMapLatest { ws ->
            if (ws == null) flowOf(emptyList()) else repository.observeProjects(ws.id, currentUserId)
        }.toSafeUiState("projects", "Unable to load projects")

    val tasksState: StateFlow<UiState<List<TaskItem>>> =
        activeWorkspace.flatMapLatest { ws ->
            if (ws == null) flowOf(emptyList()) else repository.observeTasks(ws.id, currentUserId)
        }.toSafeUiState("tasks", "Unable to load tasks")

    val commentsState: StateFlow<UiState<List<TaskComment>>> =
        activeWorkspace.flatMapLatest { ws ->
            if (ws == null) flowOf(emptyList()) else repository.observeComments(ws.id, currentUserId)
        }.toSafeUiState("comments", "Unable to load comments")

    val activitiesState: StateFlow<UiState<List<TaskActivity>>> =
        activeWorkspace.flatMapLatest { ws ->
            if (ws == null) flowOf(emptyList()) else repository.observeActivities(ws.id, currentUserId)
        }.toSafeUiState("activities", "Unable to load activity log")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications(currentUserId)
            .toSafeUiState("notifications", "Unable to load notifications")

    val actualRole: StateFlow<UserRole> = combine(membersState, activeWorkspace) { membersUi, ws ->
        val members = (membersUi as? UiState.Success)?.data.orEmpty()
        val mine = members.firstOrNull { it.id == currentUserId || it.linkedAuthUid == currentUserId }
        when {
            mine != null -> mine.resolvedRole()
            ws?.ownerId == currentUserId -> UserRole.ADMIN
            else -> UserRole.EMPLOYEE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UserRole.EMPLOYEE)

    val effectiveRole: StateFlow<UserRole> = combine(actualRole, _previewRole) { real, preview ->
        if (real == UserRole.ADMIN && preview != null) preview else real
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UserRole.EMPLOYEE)

    val filteredTasks: StateFlow<List<TaskItem>> = combine(tasksState, _filterState) { tasksUi, filter ->
        val tasks = (tasksUi as? UiState.Success)?.data.orEmpty()
        val now = System.currentTimeMillis()
        val startOfToday = startOfDayMillis(now)
        val endOfToday = startOfToday + TimeUnit.DAYS.toMillis(1) - 1L
        val endOfWeek = startOfToday + TimeUnit.DAYS.toMillis(7)
        val q = filter.query.trim().lowercase()

        tasks.filter { task ->
            val matchesQuery = q.isEmpty() ||
                task.title.lowercase().contains(q) ||
                task.description.lowercase().contains(q) ||
                task.taskCode.lowercase().contains(q) ||
                task.projectName.lowercase().contains(q) ||
                task.assigneeName.lowercase().contains(q) ||
                task.labels.any { it.lowercase().contains(q) }
            val matchesProject = filter.projectId == null || task.projectId == filter.projectId
            val matchesStatus = filter.status == null || task.resolvedStatus() == filter.status
            val matchesPriority = filter.priority == null || task.resolvedPriority() == filter.priority
            val matchesAssignee = filter.assigneeId == null || task.assigneeId == filter.assigneeId
            val matchesDue = when (filter.dueDateFilter) {
                DueDateFilter.ALL -> true
                DueDateFilter.OVERDUE -> task.overdueAt(now)
                DueDateFilter.TODAY -> task.dueDateMillis in startOfToday..endOfToday
                DueDateFilter.THIS_WEEK -> task.dueDateMillis in startOfToday..endOfWeek && task.resolvedStatus() != TaskStatus.DONE
            }
            matchesQuery && matchesProject && matchesStatus && matchesPriority && matchesAssignee && matchesDue
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val dashboardMetrics: StateFlow<WorkspaceDashboardMetrics> = combine(tasksState, activeWorkspace) { tasksUi, ws ->
        val tasks = (tasksUi as? UiState.Success)?.data.orEmpty()
        val now = System.currentTimeMillis()
        val byStatus = TaskStatus.entries.associateWith { status ->
            tasks.count { it.resolvedStatus() == status }
        }
        val teamNames = (ws?.teams.orEmpty() + tasks.map { it.teamName }).filter { it.isNotBlank() }.distinct()
        val workload = teamNames.map { team ->
            val teamTasks = tasks.filter { it.teamName == team }
            TeamWorkloadStat(
                teamName = team,
                totalTasks = teamTasks.size,
                activeTasks = teamTasks.count { it.resolvedStatus() != TaskStatus.DONE },
                overdueTasks = teamTasks.count { it.overdueAt(now) },
                completedTasks = teamTasks.count { it.resolvedStatus() == TaskStatus.DONE }
            )
        }.sortedByDescending { it.activeTasks }

        val urgent = tasks
            .filter { it.resolvedStatus() != TaskStatus.DONE }
            .sortedWith(
                compareByDescending<TaskItem> { it.overdueAt(now) }
                    .thenByDescending { it.resolvedPriority().weight }
                    .thenBy { if (it.dueDateMillis > 0L) it.dueDateMillis else Long.MAX_VALUE }
            )
            .take(5)

        WorkspaceDashboardMetrics(
            myOpenTasks = tasks.count { it.assigneeId == currentUserId && it.resolvedStatus() != TaskStatus.DONE },
            overdueTasks = tasks.count { it.overdueAt(now) },
            inReviewTasks = byStatus[TaskStatus.IN_REVIEW] ?: 0,
            doneTasks = byStatus[TaskStatus.DONE] ?: 0,
            totalTasks = tasks.size,
            countByStatus = byStatus,
            workloadByTeam = workload,
            urgentTasks = urgent
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WorkspaceDashboardMetrics())

    val unreadNotificationCount: StateFlow<Int> = notificationsState.map { ui ->
        (ui as? UiState.Success)?.data?.count { !it.read } ?: 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    // --- ROLE CAPABILITY CHECKS ---

    fun canManageWorkspace(role: UserRole = effectiveRole.value): Boolean = role == UserRole.ADMIN
    fun canManageProjectsAndTasks(role: UserRole = effectiveRole.value): Boolean =
        role == UserRole.ADMIN || role == UserRole.MANAGER
    fun canComment(role: UserRole = effectiveRole.value): Boolean = role != UserRole.GUEST
    fun canEditTask(task: TaskItem, role: UserRole = effectiveRole.value): Boolean = when (role) {
        UserRole.ADMIN, UserRole.MANAGER -> true
        UserRole.EMPLOYEE -> task.assigneeId == currentUserId && task.resolvedStatus() != TaskStatus.DONE
        UserRole.GUEST -> false
    }

    // --- UI STATE MUTATORS ---

    fun selectWorkspace(workspaceId: String) {
        _selectedWorkspaceId.value = workspaceId
        _filterState.value = TaskFilterState()
    }

    fun setPreviewRole(role: UserRole?) {
        if (actualRole.value == UserRole.ADMIN) {
            _previewRole.value = role
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun updateFilter(transform: (TaskFilterState) -> TaskFilterState) {
        _filterState.value = transform(_filterState.value)
    }

    fun clearFilters() {
        _filterState.value = TaskFilterState()
    }

    // --- WORKSPACE & PROJECT ACTIONS ---

    fun createWorkspace(orgName: String, industry: String, seedSampleData: Boolean) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.createWorkspace(orgName, industry, currentUserName, seedSampleData)
            _busy.value = false
            result.onSuccess { ws ->
                _selectedWorkspaceId.value = ws.id
                _actionMessage.value = if (seedSampleData) {
                    "Workspace \"${ws.name}\" created with sample manufacturing data."
                } else {
                    "Workspace \"${ws.name}\" created."
                }
            }.onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Could not create workspace.")
            }
        }
    }

    fun joinWorkspace(joinCode: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.joinWorkspaceByCode(joinCode, currentUserName)
            _busy.value = false
            result.onSuccess { wsId ->
                _selectedWorkspaceId.value = wsId
                _actionMessage.value = "Joined organization workspace."
            }.onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Could not join workspace.")
            }
        }
    }

    fun loadSampleData() {
        val ws = activeWorkspace.value ?: return
        viewModelScope.launch {
            _busy.value = true
            val result = repository.seedSampleDataForWorkspace(ws, currentUserName)
            _busy.value = false
            result.onSuccess {
                _actionMessage.value = "Loaded sample manufacturing projects, tasks, and team roster."
            }.onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Could not load sample data.")
            }
        }
    }

    fun createProject(
        name: String,
        code: String,
        clientName: String,
        teamName: String,
        description: String,
        accentHex: String
    ) {
        val ws = activeWorkspace.value ?: return
        viewModelScope.launch {
            _busy.value = true
            val result = repository.createProject(ws, name, code, clientName, teamName, description, accentHex)
            _busy.value = false
            result.onSuccess {
                _actionMessage.value = "Project \"$name\" created."
            }.onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Failed to create project.")
            }
        }
    }

    fun updateProjectStatus(projectId: String, status: ProjectStatus) {
        viewModelScope.launch {
            repository.updateProjectStatus(projectId, status).onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Failed to update project status.")
            }
        }
    }

    // --- TASK ACTIONS ---

    fun createTask(
        project: Project,
        title: String,
        description: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueDateMillis: Long,
        assignee: WorkspaceMember?,
        teamName: String,
        labels: List<String>,
        checklistTexts: List<String>,
        onCreated: () -> Unit = {}
    ) {
        val ws = activeWorkspace.value ?: return
        viewModelScope.launch {
            _busy.value = true
            val result = repository.createTask(
                workspace = ws,
                project = project,
                actorName = currentUserName,
                title = title,
                description = description,
                priority = priority,
                status = status,
                dueDateMillis = dueDateMillis,
                assignee = assignee,
                teamName = teamName,
                labels = labels,
                checklistTexts = checklistTexts
            )
            _busy.value = false
            result.onSuccess {
                _actionMessage.value = "Task \"$title\" created."
                onCreated()
            }.onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Could not create task.")
            }
        }
    }

    fun updateTaskDetails(
        task: TaskItem,
        title: String,
        description: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueDateMillis: Long,
        assignee: WorkspaceMember?,
        teamName: String,
        labels: List<String>,
        onUpdated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.updateTaskDetails(
                task = task,
                actorName = currentUserName,
                title = title,
                description = description,
                priority = priority,
                status = status,
                dueDateMillis = dueDateMillis,
                assignee = assignee,
                teamName = teamName,
                labels = labels
            )
            _busy.value = false
            result.onSuccess {
                _actionMessage.value = "Updated ${task.taskCode}."
                onUpdated()
            }.onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Could not update task.")
            }
        }
    }

    fun moveTaskStatus(task: TaskItem, newStatus: TaskStatus) {
        if (!canEditTask(task)) {
            _actionMessage.value = "Your role cannot move this task."
            return
        }
        viewModelScope.launch {
            repository.moveTaskStatus(task, newStatus, currentUserName)
                .onSuccess {
                    _actionMessage.value = "${task.taskCode} moved to ${newStatus.label}."
                }
                .onFailure { err ->
                    _actionMessage.value = err.friendlyFirestoreMessage("Could not change task stage.")
                }
        }
    }

    fun toggleChecklistItem(task: TaskItem, itemId: String) {
        if (!canEditTask(task)) return
        val updated = task.checklist.map { item ->
            if (item.itemId == itemId) item.copy(done = !item.done) else item
        }
        val target = updated.firstOrNull { it.itemId == itemId } ?: return
        val stateWord = if (target.done) "Completed" else "Reopened"
        viewModelScope.launch {
            repository.updateTaskChecklist(
                task = task,
                updatedChecklist = updated,
                actorName = currentUserName,
                changeSummary = "$stateWord subtask \"${target.text}\""
            ).onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Failed to update checklist.")
            }
        }
    }

    fun addChecklistItem(task: TaskItem, text: String) {
        if (!canEditTask(task)) return
        val clean = text.trim()
        if (clean.isBlank()) return
        val newItem = ChecklistItem(
            itemId = UUID.randomUUID().toString().take(8),
            text = clean.take(160),
            done = false
        )
        viewModelScope.launch {
            repository.updateTaskChecklist(
                task = task,
                updatedChecklist = task.checklist + newItem,
                actorName = currentUserName,
                changeSummary = "Added subtask \"$clean\""
            ).onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Failed to add subtask.")
            }
        }
    }

    fun removeChecklistItem(task: TaskItem, itemId: String) {
        if (!canEditTask(task)) return
        val removed = task.checklist.firstOrNull { it.itemId == itemId } ?: return
        viewModelScope.launch {
            repository.updateTaskChecklist(
                task = task,
                updatedChecklist = task.checklist.filterNot { it.itemId == itemId },
                actorName = currentUserName,
                changeSummary = "Removed subtask \"${removed.text}\""
            ).onFailure { err ->
                _actionMessage.value = err.friendlyFirestoreMessage("Failed to remove subtask.")
            }
        }
    }

    fun addAttachment(task: TaskItem, name: String, mimeType: String, uriString: String, sizeLabel: String) {
        if (!canEditTask(task)) return
        val attachment = TaskAttachment(
            attachmentId = UUID.randomUUID().toString().take(8),
            name = name.take(100),
            mimeType = mimeType.take(60),
            uriString = uriString.take(400),
            sizeLabel = sizeLabel.take(30),
            addedBy = currentUserName.take(80)
        )
        viewModelScope.launch {
            repository.addTaskAttachment(task, attachment, currentUserName)
                .onSuccess { _actionMessage.value = "Attached \"$name\"." }
                .onFailure { err -> _actionMessage.value = err.friendlyFirestoreMessage("Failed to attach file.") }
        }
    }

    fun logTime(task: TaskItem, minutes: Long) {
        if (!canEditTask(task)) return
        viewModelScope.launch {
            repository.logTaskTime(task, minutes, currentUserName)
                .onSuccess { _actionMessage.value = "Logged ${minutes}m on ${task.taskCode}." }
                .onFailure { err -> _actionMessage.value = err.friendlyFirestoreMessage("Failed to log time.") }
        }
    }

    fun deleteTask(task: TaskItem, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteTask(task)
                .onSuccess {
                    _actionMessage.value = "Deleted ${task.taskCode}."
                    onDeleted()
                }
                .onFailure { err ->
                    _actionMessage.value = err.friendlyFirestoreMessage("Could not delete task.")
                }
        }
    }

    // --- COMMENTS ---

    fun addComment(task: TaskItem, body: String, mentionedMembers: List<WorkspaceMember>) {
        if (!canComment()) return
        viewModelScope.launch {
            repository.addComment(task, currentUserName, body, mentionedMembers)
                .onFailure { err ->
                    _actionMessage.value = err.friendlyFirestoreMessage("Could not post comment.")
                }
        }
    }

    // --- TEAM & ADMIN ---

    fun addRosterMember(displayName: String, jobTitle: String, teamName: String, role: UserRole) {
        val ws = activeWorkspace.value ?: return
        viewModelScope.launch {
            repository.addRosterMember(ws, displayName, jobTitle, teamName, role)
                .onSuccess { _actionMessage.value = "Added $displayName (${role.label})." }
                .onFailure { err -> _actionMessage.value = err.friendlyFirestoreMessage("Could not add member.") }
        }
    }

    fun updateMemberRole(memberId: String, newRole: UserRole, newTeam: String) {
        val ws = activeWorkspace.value ?: return
        viewModelScope.launch {
            repository.updateMemberRole(ws.id, memberId, newRole, newTeam)
                .onSuccess { _actionMessage.value = "Updated member role to ${newRole.label}." }
                .onFailure { err -> _actionMessage.value = err.friendlyFirestoreMessage("Could not update role.") }
        }
    }

    fun addTeam(teamName: String) {
        val ws = activeWorkspace.value ?: return
        viewModelScope.launch {
            repository.addTeamToWorkspace(ws, teamName)
                .onSuccess { _actionMessage.value = "Added team \"$teamName\"." }
                .onFailure { err -> _actionMessage.value = err.friendlyFirestoreMessage("Could not add team.") }
        }
    }

    // --- NOTIFICATIONS ---

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun markAllNotificationsRead() {
        val list = (notificationsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            repository.markAllNotificationsRead(list)
                .onSuccess { _actionMessage.value = "All notifications marked read." }
        }
    }

    private fun startOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private companion object {
        const val TAG = "ForgeFlowVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
