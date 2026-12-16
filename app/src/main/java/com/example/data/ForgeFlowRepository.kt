package com.example.data

import android.content.Context
import com.example.R
import com.example.data.model.ActivityActionType
import com.example.data.model.AppNotification
import com.example.data.model.ChecklistItem
import com.example.data.model.DEFAULT_MANUFACTURING_TEAMS
import com.example.data.model.NotificationCategory
import com.example.data.model.Project
import com.example.data.model.ProjectStatus
import com.example.data.model.TaskActivity
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskComment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.Workspace
import com.example.data.model.WorkspaceMember
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ForgeFlowRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> observeListFlow(
        path: String,
        uid: String,
        source: Flow<List<T>>
    ): Flow<List<T>> = flow {
        emitAll(
            source.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    // --- REALTIME OBSERVATION STREAMS ---

    fun observeWorkspaces(uid: String): Flow<List<Workspace>> = observeListFlow(
        path = "workspaces",
        uid = uid,
        source = db.collection("workspaces")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Workspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
    )

    fun observeMembers(workspaceId: String, uid: String): Flow<List<WorkspaceMember>> = observeListFlow(
        path = "workspaces/$workspaceId/members",
        uid = uid,
        source = db.collection("workspaces").document(workspaceId).collection("members")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(WorkspaceMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareBy<WorkspaceMember> { roleRank(it.resolvedRole()) }.thenBy { it.displayName })
            }
    )

    fun observeProjects(workspaceId: String, uid: String): Flow<List<Project>> = observeListFlow(
        path = "projects",
        uid = uid,
        source = db.collection("projects")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Project::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.workspaceId == workspaceId }
                    .sortedBy { it.name.lowercase() }
            }
    )

    fun observeTasks(workspaceId: String, uid: String): Flow<List<TaskItem>> = observeListFlow(
        path = "tasks",
        uid = uid,
        source = db.collection("tasks")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.workspaceId == workspaceId }
                    .sortedWith(
                        compareBy<TaskItem> { it.resolvedStatus() == TaskStatus.DONE }
                            .thenByDescending { it.resolvedPriority().weight }
                            .thenBy { if (it.dueDateMillis > 0L) it.dueDateMillis else Long.MAX_VALUE }
                    )
            }
    )

    fun observeComments(workspaceId: String, uid: String): Flow<List<TaskComment>> = observeListFlow(
        path = "comments",
        uid = uid,
        source = db.collection("comments")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TaskComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.workspaceId == workspaceId }
                    .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
    )

    fun observeActivities(workspaceId: String, uid: String): Flow<List<TaskActivity>> = observeListFlow(
        path = "activities",
        uid = uid,
        source = db.collection("activities")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TaskActivity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.workspaceId == workspaceId }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
    )

    fun observeNotifications(uid: String): Flow<List<AppNotification>> = observeListFlow(
        path = "notifications",
        uid = uid,
        source = db.collection("notifications")
            .whereEqualTo("recipientId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
    )

    // --- USER PROFILE & WORKSPACE LIFECYCLE ---

    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        activeWorkspaceId: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            requireUserId()
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            val safeName = displayName.trim().ifBlank { "ForgeFlow Member" }.take(80)
            val safeEmail = email.trim().ifBlank { "$uid@forgeflow.local" }.take(160)
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!activeWorkspaceId.isNullOrBlank()) {
                    payload["activeWorkspaceId"] = activeWorkspaceId.take(128)
                }
                ref.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!activeWorkspaceId.isNullOrBlank()) {
                    updates["activeWorkspaceId"] = activeWorkspaceId.take(128)
                }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createWorkspace(
        orgName: String,
        industry: String,
        creatorName: String,
        seedSampleData: Boolean
    ): Result<Workspace> {
        var path = "workspaces"
        return try {
            val uid = requireUserId()
            val cleanOrg = orgName.trim().take(100)
            require(cleanOrg.isNotBlank()) { "Organization name is required" }
            val cleanIndustry = industry.trim().ifBlank { "Manufacturing & Project Execution" }.take(100)
            val cleanCreator = creatorName.trim().ifBlank { "Workspace Admin" }.take(80)

            val wsRef = db.collection("workspaces").document()
            val wsId = wsRef.id
            path = wsRef.path
            val joinCode = "FG-${wsId.take(6).uppercase().replace(Regex("[^A-Z0-9]"), "7")}"
            val memberUids = listOf(uid)

            val batch = db.batch()
            batch.set(
                wsRef,
                mapOf(
                    "name" to cleanOrg,
                    "industry" to cleanIndustry,
                    "joinCode" to joinCode,
                    "joinEnabled" to true,
                    "ownerId" to uid,
                    "teams" to DEFAULT_MANUFACTURING_TEAMS,
                    "memberUids" to memberUids,
                    "taskCounter" to 100L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                wsRef.collection("members").document(uid),
                mapOf(
                    "workspaceId" to wsId,
                    "displayName" to cleanCreator,
                    "jobTitle" to "Operations Director",
                    "teamName" to DEFAULT_MANUFACTURING_TEAMS.first(),
                    "role" to UserRole.ADMIN.key,
                    "linkedAuthUid" to uid,
                    "active" to true,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("workspaceInvites").document(joinCode),
                mapOf(
                    "workspaceId" to wsId,
                    "workspaceName" to cleanOrg,
                    "defaultRole" to UserRole.EMPLOYEE.key,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            val createdWorkspace = Workspace(
                id = wsId,
                name = cleanOrg,
                industry = cleanIndustry,
                joinCode = joinCode,
                joinEnabled = true,
                ownerId = uid,
                teams = DEFAULT_MANUFACTURING_TEAMS,
                memberUids = memberUids,
                taskCounter = 100L
            )
            if (seedSampleData) {
                SampleDataSeeder.seedManufacturingWorkspace(
                    db = db,
                    workspace = createdWorkspace,
                    adminUid = uid,
                    adminName = cleanCreator
                )
            }
            Result.success(createdWorkspace)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinWorkspaceByCode(
        rawJoinCode: String,
        memberName: String
    ): Result<String> {
        val code = rawJoinCode.trim().uppercase()
        var path = "workspaceInvites/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 4..32 && code.matches(Regex("^[A-Z0-9_\\-]+$"))) {
                "Enter a valid workspace join code (e.g. FG-A1B2C3)"
            }
            val inviteSnap = db.collection("workspaceInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No workspace found for code $code"))
            }
            val wsId = inviteSnap.getString("workspaceId")
                ?: return Result.failure(IllegalStateException("Invite is missing workspace ID"))
            val safeName = memberName.trim().ifBlank { "Team Member" }.take(80)
            path = "workspaces/$wsId"

            val batch = db.batch()
            val wsRef = db.collection("workspaces").document(wsId)
            batch.update(
                wsRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                wsRef.collection("members").document(uid),
                mapOf(
                    "workspaceId" to wsId,
                    "displayName" to safeName,
                    "jobTitle" to "Production Specialist",
                    "teamName" to DEFAULT_MANUFACTURING_TEAMS.first(),
                    "role" to UserRole.EMPLOYEE.key,
                    "linkedAuthUid" to uid,
                    "active" to true,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(wsId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun seedSampleDataForWorkspace(
        workspace: Workspace,
        adminName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            SampleDataSeeder.seedManufacturingWorkspace(
                db = db,
                workspace = workspace,
                adminUid = uid,
                adminName = adminName
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "workspaces/${workspace.id}/seed")
            Result.failure(e)
        }
    }

    // --- PROJECTS ---

    suspend fun createProject(
        workspace: Workspace,
        name: String,
        code: String,
        clientName: String,
        teamName: String,
        description: String,
        accentHex: String
    ): Result<String> {
        var path = "projects"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotBlank()) { "Project name is required" }
            val cleanCode = code.trim().uppercase().replace(Regex("[^A-Z0-9\\-]"), "").take(12)
                .ifBlank { cleanName.take(3).uppercase().padEnd(3, 'X') }
            val ref = db.collection("projects").document()
            path = ref.path
            ref.set(
                mapOf(
                    "workspaceId" to workspace.id,
                    "name" to cleanName,
                    "code" to cleanCode,
                    "clientName" to clientName.trim().take(100),
                    "teamName" to teamName.trim().ifBlank { DEFAULT_MANUFACTURING_TEAMS.first() }.take(60),
                    "description" to description.trim().take(500),
                    "status" to ProjectStatus.ACTIVE.key,
                    "accentHex" to accentHex.take(9),
                    "createdBy" to uid,
                    "memberUids" to workspace.memberUids.ifEmpty { listOf(uid) },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProjectStatus(projectId: String, status: ProjectStatus): Result<Unit> {
        val path = "projects/$projectId"
        return try {
            requireUserId()
            db.collection("projects").document(projectId).update(
                mapOf(
                    "status" to status.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- TASKS, CHECKLISTS, ATTACHMENTS, TIME & AUDIT TRAIL ---

    suspend fun createTask(
        workspace: Workspace,
        project: Project,
        actorName: String,
        title: String,
        description: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueDateMillis: Long,
        assignee: WorkspaceMember?,
        teamName: String,
        labels: List<String>,
        checklistTexts: List<String>
    ): Result<String> {
        var path = "tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotBlank()) { "Task title is required" }

            val nextNumber = workspace.taskCounter + 1L
            val codePrefix = project.code.ifBlank { "MFG" }.take(6)
            val taskCode = "$codePrefix-$nextNumber".take(20)
            val taskRef = db.collection("tasks").document()
            path = taskRef.path
            val memberUids = workspace.memberUids.ifEmpty { listOf(uid) }
            val assigneeId = assignee?.linkedAuthUid?.ifBlank { assignee.id } ?: ""
            val assigneeName = assignee?.displayName ?: "Unassigned"
            val checklistMaps = checklistTexts
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(30)
                .map { text ->
                    ChecklistItem(
                        itemId = UUID.randomUUID().toString().take(8),
                        text = text.take(160),
                        done = false
                    ).toMap()
                }

            val batch = db.batch()
            batch.set(
                taskRef,
                mapOf(
                    "workspaceId" to workspace.id,
                    "projectId" to project.id,
                    "projectName" to project.name.take(100),
                    "taskCode" to taskCode,
                    "title" to cleanTitle,
                    "description" to description.trim().take(2000),
                    "status" to status.key,
                    "priority" to priority.key,
                    "dueDateMillis" to dueDateMillis.coerceAtLeast(0L),
                    "assigneeId" to assigneeId.take(128),
                    "assigneeName" to assigneeName.take(80),
                    "teamName" to teamName.trim().ifBlank { project.teamName }.take(60),
                    "labels" to labels.take(10),
                    "checklist" to checklistMaps,
                    "attachments" to emptyList<Map<String, Any>>(),
                    "loggedMinutes" to 0L,
                    "createdBy" to uid,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("workspaces").document(workspace.id),
                mapOf(
                    "taskCounter" to nextNumber,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            recordActivity(
                workspaceId = workspace.id,
                taskId = taskRef.id,
                actorId = uid,
                actorName = actorName,
                actionType = ActivityActionType.CREATED,
                summary = "Created $taskCode (${priority.label} priority) assigned to $assigneeName",
                memberUids = memberUids
            )

            if (assignee != null && assignee.linkedAuthUid.isNotBlank()) {
                createNotification(
                    workspaceId = workspace.id,
                    recipientId = assignee.linkedAuthUid,
                    senderId = uid,
                    title = "Assigned: $taskCode",
                    body = "$actorName assigned you \"$cleanTitle\"",
                    category = NotificationCategory.ASSIGNMENT,
                    taskId = taskRef.id
                )
            }
            Result.success(taskRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskDetails(
        task: TaskItem,
        actorName: String,
        title: String,
        description: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueDateMillis: Long,
        assignee: WorkspaceMember?,
        teamName: String,
        labels: List<String>
    ): Result<Unit> {
        val path = "tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotBlank()) { "Task title is required" }
            val newAssigneeId = assignee?.linkedAuthUid?.ifBlank { assignee.id } ?: ""
            val newAssigneeName = assignee?.displayName ?: "Unassigned"

            db.collection("tasks").document(task.id).update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to description.trim().take(2000),
                    "priority" to priority.key,
                    "status" to status.key,
                    "dueDateMillis" to dueDateMillis.coerceAtLeast(0L),
                    "assigneeId" to newAssigneeId.take(128),
                    "assigneeName" to newAssigneeName.take(80),
                    "teamName" to teamName.trim().ifBlank { task.teamName }.take(60),
                    "labels" to labels.take(10),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val summary = buildString {
                append("Updated task details")
                if (task.resolvedStatus() != status) append(" · Stage → ${status.label}")
                if (task.assigneeId != newAssigneeId) append(" · Assigned to $newAssigneeName")
            }
            recordActivity(
                workspaceId = task.workspaceId,
                taskId = task.id,
                actorId = uid,
                actorName = actorName,
                actionType = if (task.assigneeId != newAssigneeId) ActivityActionType.ASSIGNED else ActivityActionType.EDITED,
                summary = summary,
                memberUids = task.memberUids
            )

            if (assignee != null && assignee.linkedAuthUid.isNotBlank() && assignee.linkedAuthUid != task.assigneeId) {
                createNotification(
                    workspaceId = task.workspaceId,
                    recipientId = assignee.linkedAuthUid,
                    senderId = uid,
                    title = "Assigned: ${task.taskCode}",
                    body = "$actorName assigned you \"$cleanTitle\"",
                    category = NotificationCategory.ASSIGNMENT,
                    taskId = task.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun moveTaskStatus(
        task: TaskItem,
        newStatus: TaskStatus,
        actorName: String
    ): Result<Unit> {
        val path = "tasks/${task.id}"
        return try {
            val uid = requireUserId()
            if (task.resolvedStatus() == newStatus) return Result.success(Unit)
            db.collection("tasks").document(task.id).update(
                mapOf(
                    "status" to newStatus.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recordActivity(
                workspaceId = task.workspaceId,
                taskId = task.id,
                actorId = uid,
                actorName = actorName,
                actionType = ActivityActionType.STATUS_CHANGED,
                summary = "Moved ${task.taskCode} from ${task.resolvedStatus().label} to ${newStatus.label}",
                memberUids = task.memberUids
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskChecklist(
        task: TaskItem,
        updatedChecklist: List<ChecklistItem>,
        actorName: String,
        changeSummary: String
    ): Result<Unit> {
        val path = "tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val bounded = updatedChecklist.take(30).map { it.toMap() }
            db.collection("tasks").document(task.id).update(
                mapOf(
                    "checklist" to bounded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recordActivity(
                workspaceId = task.workspaceId,
                taskId = task.id,
                actorId = uid,
                actorName = actorName,
                actionType = ActivityActionType.CHECKLIST_UPDATED,
                summary = changeSummary.take(300),
                memberUids = task.memberUids
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addTaskAttachment(
        task: TaskItem,
        attachment: TaskAttachment,
        actorName: String
    ): Result<Unit> {
        val path = "tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val updated = (task.attachments + attachment).take(15).map { it.toMap() }
            db.collection("tasks").document(task.id).update(
                mapOf(
                    "attachments" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recordActivity(
                workspaceId = task.workspaceId,
                taskId = task.id,
                actorId = uid,
                actorName = actorName,
                actionType = ActivityActionType.ATTACHMENT_ADDED,
                summary = "Attached file \"${attachment.name}\"".take(300),
                memberUids = task.memberUids
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logTaskTime(
        task: TaskItem,
        additionalMinutes: Long,
        actorName: String
    ): Result<Unit> {
        val path = "tasks/${task.id}"
        return try {
            val uid = requireUserId()
            require(additionalMinutes in 1L..4800L) { "Enter between 1 and 4800 minutes" }
            val newTotal = (task.loggedMinutes + additionalMinutes).coerceAtMost(1_000_000L)
            db.collection("tasks").document(task.id).update(
                mapOf(
                    "loggedMinutes" to newTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recordActivity(
                workspaceId = task.workspaceId,
                taskId = task.id,
                actorId = uid,
                actorName = actorName,
                actionType = ActivityActionType.TIME_LOGGED,
                summary = "Logged ${additionalMinutes}m (total ${newTotal / 60}h ${newTotal % 60}m)",
                memberUids = task.memberUids
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(task: TaskItem): Result<Unit> {
        val path = "tasks/${task.id}"
        return try {
            requireUserId()
            db.collection("tasks").document(task.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- COMMENTS & @MENTIONS ---

    suspend fun addComment(
        task: TaskItem,
        authorName: String,
        body: String,
        mentionedMembers: List<WorkspaceMember>
    ): Result<Unit> {
        var path = "comments"
        return try {
            val uid = requireUserId()
            val cleanBody = body.trim().take(1500)
            require(cleanBody.isNotBlank()) { "Comment cannot be empty" }
            val ref = db.collection("comments").document()
            path = ref.path
            val mentionedIds = mentionedMembers.map { it.linkedAuthUid.ifBlank { it.id } }.distinct().take(15)
            val mentionedNames = mentionedMembers.map { it.displayName }.distinct().take(15)

            ref.set(
                mapOf(
                    "workspaceId" to task.workspaceId,
                    "taskId" to task.id,
                    "authorId" to uid,
                    "authorName" to authorName.trim().ifBlank { "Team Member" }.take(80),
                    "body" to cleanBody,
                    "mentionedIds" to mentionedIds,
                    "mentionedNames" to mentionedNames,
                    "memberUids" to task.memberUids.ifEmpty { listOf(uid) },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recordActivity(
                workspaceId = task.workspaceId,
                taskId = task.id,
                actorId = uid,
                actorName = authorName,
                actionType = ActivityActionType.COMMENTED,
                summary = if (mentionedNames.isNotEmpty()) {
                    "Commented and mentioned ${mentionedNames.joinToString(", ") { "@$it" }}"
                } else {
                    "Added a comment on ${task.taskCode}"
                }.take(300),
                memberUids = task.memberUids
            )

            mentionedMembers.forEach { target ->
                val recipientUid = target.linkedAuthUid.ifBlank { uid }
                createNotification(
                    workspaceId = task.workspaceId,
                    recipientId = recipientUid,
                    senderId = uid,
                    title = "Mentioned in ${task.taskCode}",
                    body = "$authorName mentioned @${target.displayName}: \"${cleanBody.take(120)}\"",
                    category = NotificationCategory.MENTION,
                    taskId = task.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- TEAM & ROLE MANAGEMENT (ADMIN) ---

    suspend fun addRosterMember(
        workspace: Workspace,
        displayName: String,
        jobTitle: String,
        teamName: String,
        role: UserRole
    ): Result<Unit> {
        var path = "workspaces/${workspace.id}/members"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotBlank()) { "Member name is required" }
            val ref = db.collection("workspaces").document(workspace.id).collection("members").document()
            path = ref.path
            ref.set(
                mapOf(
                    "workspaceId" to workspace.id,
                    "displayName" to cleanName,
                    "jobTitle" to jobTitle.trim().take(80),
                    "teamName" to teamName.trim().ifBlank { DEFAULT_MANUFACTURING_TEAMS.first() }.take(60),
                    "role" to role.key,
                    "linkedAuthUid" to "",
                    "active" to true,
                    "memberUids" to workspace.memberUids.ifEmpty { listOf(uid) },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(
        workspaceId: String,
        memberId: String,
        newRole: UserRole,
        newTeam: String
    ): Result<Unit> {
        val path = "workspaces/$workspaceId/members/$memberId"
        return try {
            requireUserId()
            db.collection("workspaces").document(workspaceId)
                .collection("members").document(memberId)
                .update(
                    mapOf(
                        "role" to newRole.key,
                        "teamName" to newTeam.trim().take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addTeamToWorkspace(workspace: Workspace, newTeamName: String): Result<Unit> {
        val path = "workspaces/${workspace.id}"
        return try {
            requireUserId()
            val clean = newTeamName.trim().take(60)
            require(clean.isNotBlank()) { "Team name is required" }
            val updated = (workspace.teams + clean).distinct().take(20)
            db.collection("workspaces").document(workspace.id).update(
                mapOf(
                    "teams" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- NOTIFICATIONS ---

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf("read" to true)
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<AppNotification>): Result<Unit> {
        return try {
            requireUserId()
            val unread = notifications.filter { !it.read && it.id.isNotBlank() }
            if (unread.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unread.take(400).forEach { notif ->
                batch.update(db.collection("notifications").document(notif.id), mapOf("read" to true))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications")
            Result.failure(e)
        }
    }

    // --- INTERNAL AUDIT & NOTIFICATION HELPERS ---

    private suspend fun recordActivity(
        workspaceId: String,
        taskId: String,
        actorId: String,
        actorName: String,
        actionType: ActivityActionType,
        summary: String,
        memberUids: List<String>
    ) {
        val ref = db.collection("activities").document()
        try {
            ref.set(
                mapOf(
                    "workspaceId" to workspaceId,
                    "taskId" to taskId,
                    "actorId" to actorId,
                    "actorName" to actorName.trim().ifBlank { "Team Member" }.take(80),
                    "actionType" to actionType.key,
                    "summary" to summary.trim().take(300),
                    "memberUids" to memberUids.ifEmpty { listOf(actorId) },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
        }
    }

    private suspend fun createNotification(
        workspaceId: String,
        recipientId: String,
        senderId: String,
        title: String,
        body: String,
        category: NotificationCategory,
        taskId: String
    ) {
        val ref = db.collection("notifications").document()
        try {
            ref.set(
                mapOf(
                    "workspaceId" to workspaceId,
                    "recipientId" to recipientId.take(128),
                    "senderId" to senderId.take(128),
                    "title" to title.trim().take(120),
                    "body" to body.trim().take(300),
                    "category" to category.key,
                    "taskId" to taskId.take(128),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
        }
    }

    private fun roleRank(role: UserRole): Int = when (role) {
        UserRole.ADMIN -> 0
        UserRole.MANAGER -> 1
        UserRole.EMPLOYEE -> 2
        UserRole.GUEST -> 3
    }
}
