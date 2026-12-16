package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val key: String, val label: String, val summary: String) {
    ADMIN("admin", "Admin", "Full control over organization settings, teams, roles, projects, tasks, and sample data."),
    MANAGER("manager", "Manager", "Creates projects, assigns and edits tasks, monitors team workload, and reopens completed work."),
    EMPLOYEE("employee", "Employee", "Views team work, updates own assigned tasks, checks subtasks, logs time, attaches files, and comments."),
    GUEST("guest", "Read-Only Guest", "Client or auditor view with read-only access to projects, boards, calendar, and discussions.");

    companion object {
        fun fromKey(raw: String?): UserRole =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: EMPLOYEE
    }
}

enum class TaskStatus(val key: String, val label: String) {
    TODO("todo", "To Do"),
    IN_PROGRESS("in_progress", "In Progress"),
    IN_REVIEW("in_review", "In Review"),
    DONE("done", "Done");

    companion object {
        fun fromKey(raw: String?): TaskStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: TODO
    }
}

enum class TaskPriority(val key: String, val label: String, val weight: Int) {
    LOW("low", "Low", 1),
    MEDIUM("medium", "Medium", 2),
    HIGH("high", "High", 3),
    URGENT("urgent", "Urgent", 4);

    companion object {
        fun fromKey(raw: String?): TaskPriority =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class ProjectStatus(val key: String, val label: String) {
    ACTIVE("active", "Active"),
    ON_HOLD("on_hold", "On Hold"),
    COMPLETED("completed", "Completed");

    companion object {
        fun fromKey(raw: String?): ProjectStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

enum class ActivityActionType(val key: String, val label: String) {
    CREATED("created", "Created"),
    EDITED("edited", "Updated"),
    STATUS_CHANGED("status_changed", "Status"),
    ASSIGNED("assigned", "Assigned"),
    CHECKLIST_UPDATED("checklist_updated", "Checklist"),
    COMMENTED("commented", "Commented"),
    ATTACHMENT_ADDED("attachment_added", "Attachment"),
    TIME_LOGGED("time_logged", "Time Logged");

    companion object {
        fun fromKey(raw: String?): ActivityActionType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: EDITED
    }
}

enum class NotificationCategory(val key: String, val label: String) {
    ASSIGNMENT("assignment", "Assignment"),
    MENTION("mention", "Mention"),
    DUE_SOON("due_soon", "Due Reminder"),
    STATUS("status", "Status Update");

    companion object {
        fun fromKey(raw: String?): NotificationCategory =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: STATUS
    }
}

enum class DueDateFilter(val label: String) {
    ALL("Any Date"),
    OVERDUE("Overdue"),
    TODAY("Due Today"),
    THIS_WEEK("Next 7 Days")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeWorkspaceId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Workspace(
    @DocumentId val id: String = "",
    val name: String = "",
    val industry: String = "Manufacturing & Project Execution",
    val joinCode: String = "",
    val joinEnabled: Boolean = true,
    val ownerId: String = "",
    val teams: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val taskCounter: Long = 100L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkspaceMember(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val displayName: String = "",
    val jobTitle: String = "",
    val teamName: String = "",
    val role: String = UserRole.EMPLOYEE.key,
    val linkedAuthUid: String = "",
    val active: Boolean = true,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): UserRole = UserRole.fromKey(role)
}

@Keep
@IgnoreExtraProperties
data class Project(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val name: String = "",
    val code: String = "",
    val clientName: String = "",
    val teamName: String = "",
    val description: String = "",
    val status: String = ProjectStatus.ACTIVE.key,
    val accentHex: String = "#0D9488",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): ProjectStatus = ProjectStatus.fromKey(status)
}

@Keep
@IgnoreExtraProperties
data class ChecklistItem(
    val itemId: String = "",
    val text: String = "",
    val done: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "itemId" to itemId,
        "text" to text,
        "done" to done
    )
}

@Keep
@IgnoreExtraProperties
data class TaskAttachment(
    val attachmentId: String = "",
    val name: String = "",
    val mimeType: String = "",
    val uriString: String = "",
    val sizeLabel: String = "",
    val addedBy: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "attachmentId" to attachmentId,
        "name" to name,
        "mimeType" to mimeType,
        "uriString" to uriString,
        "sizeLabel" to sizeLabel,
        "addedBy" to addedBy
    )
}

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val taskCode: String = "",
    val title: String = "",
    val description: String = "",
    val status: String = TaskStatus.TODO.key,
    val priority: String = TaskPriority.MEDIUM.key,
    val dueDateMillis: Long = 0L,
    val assigneeId: String = "",
    val assigneeName: String = "",
    val teamName: String = "",
    val labels: List<String> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val attachments: List<TaskAttachment> = emptyList(),
    val loggedMinutes: Long = 0L,
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): TaskStatus = TaskStatus.fromKey(status)
    fun resolvedPriority(): TaskPriority = TaskPriority.fromKey(priority)
    fun overdueAt(nowMillis: Long): Boolean =
        dueDateMillis > 0L && dueDateMillis < nowMillis && resolvedStatus() != TaskStatus.DONE
}

@Keep
@IgnoreExtraProperties
data class TaskComment(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val taskId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val body: String = "",
    val mentionedIds: List<String> = emptyList(),
    val mentionedNames: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskActivity(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val taskId: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actionType: String = ActivityActionType.EDITED.key,
    val summary: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedAction(): ActivityActionType = ActivityActionType.fromKey(actionType)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val recipientId: String = "",
    val senderId: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = NotificationCategory.STATUS.key,
    val taskId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedCategory(): NotificationCategory = NotificationCategory.fromKey(category)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class TaskFilterState(
    val query: String = "",
    val projectId: String? = null,
    val status: TaskStatus? = null,
    val priority: TaskPriority? = null,
    val assigneeId: String? = null,
    val dueDateFilter: DueDateFilter = DueDateFilter.ALL
) {
    fun activeCount(): Int = listOfNotNull(
        projectId,
        status,
        priority,
        assigneeId,
        dueDateFilter.takeIf { it != DueDateFilter.ALL }
    ).size
}

data class TeamWorkloadStat(
    val teamName: String,
    val totalTasks: Int,
    val activeTasks: Int,
    val overdueTasks: Int,
    val completedTasks: Int
)

val DEFAULT_MANUFACTURING_TEAMS = listOf(
    "Design & CAD",
    "Factory Production",
    "QA & Dispatch",
    "Site Installation"
)

val DEFAULT_MANUFACTURING_LABELS = listOf(
    "CNC",
    "Fabrication",
    "Procurement",
    "QA Check",
    "Dispatch",
    "Site Install",
    "Client Sign-Off",
    "Safety"
)
