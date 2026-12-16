package com.example.data

import com.example.data.model.ActivityActionType
import com.example.data.model.ChecklistItem
import com.example.data.model.NotificationCategory
import com.example.data.model.ProjectStatus
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.UserRole
import com.example.data.model.Workspace
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

object SampleDataSeeder {

    suspend fun seedManufacturingWorkspace(
        db: FirebaseFirestore,
        workspace: Workspace,
        adminUid: String,
        adminName: String
    ) {
        val wsId = workspace.id
        val memberUids = workspace.memberUids.ifEmpty { listOf(adminUid) }
        val now = System.currentTimeMillis()
        val dayMs = TimeUnit.DAYS.toMillis(1)

        // 1. Seed realistic manufacturing team roster across all 4 roles
        val rosterMembers = listOf(
            Triple("roster_meera", "Meera Deshmukh", "Project Manager"),
            Triple("roster_rajesh", "Rajesh Kulkarni", "CNC Production Lead"),
            Triple("roster_priya", "Priya Nair", "Site Installation Engineer"),
            Triple("roster_arjun", "Arjun Verma", "QA & Dispatch Inspector"),
            Triple("roster_client", "Vikram Malhotra", "Client Representative (Skyline)")
        )
        val rosterMeta = mapOf(
            "roster_meera" to Pair("Design & CAD", UserRole.MANAGER.key),
            "roster_rajesh" to Pair("Factory Production", UserRole.EMPLOYEE.key),
            "roster_priya" to Pair("Site Installation", UserRole.EMPLOYEE.key),
            "roster_arjun" to Pair("QA & Dispatch", UserRole.EMPLOYEE.key),
            "roster_client" to Pair("Site Installation", UserRole.GUEST.key)
        )

        val memberBatch = db.batch()
        rosterMembers.forEach { (id, name, title) ->
            val (team, role) = rosterMeta.getValue(id)
            val ref = db.collection("workspaces").document(wsId).collection("members").document(id)
            memberBatch.set(
                ref,
                mapOf(
                    "workspaceId" to wsId,
                    "displayName" to name,
                    "jobTitle" to title,
                    "teamName" to team,
                    "role" to role,
                    "linkedAuthUid" to "",
                    "active" to true,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        memberBatch.commit().await()

        // 2. Seed 3 Manufacturing & Project Execution Projects
        val proj1Ref = db.collection("projects").document()
        val proj2Ref = db.collection("projects").document()
        val proj3Ref = db.collection("projects").document()

        val projectBatch = db.batch()
        projectBatch.set(
            proj1Ref,
            mapOf(
                "workspaceId" to wsId,
                "name" to "Modular Kitchen Batch — Tower B",
                "code" to "MK-B",
                "clientName" to "Skyline Residences",
                "teamName" to "Factory Production",
                "description" to "36-unit custom laminated carcass & hardware batch from CNC nesting through site handover.",
                "status" to ProjectStatus.ACTIVE.key,
                "accentHex" to "#0D9488",
                "createdBy" to adminUid,
                "memberUids" to memberUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        projectBatch.set(
            proj2Ref,
            mapOf(
                "workspaceId" to wsId,
                "name" to "CNC Line-2 Calibration & Tooling",
                "code" to "CNC",
                "clientName" to "Plant Operations",
                "teamName" to "Design & CAD",
                "description" to "Quarterly spindle alignment, dust extraction maintenance, and edge-banding jig upgrade.",
                "status" to ProjectStatus.ACTIVE.key,
                "accentHex" to "#0F2942",
                "createdBy" to adminUid,
                "memberUids" to memberUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        projectBatch.set(
            proj3Ref,
            mapOf(
                "workspaceId" to wsId,
                "name" to "Skyline Corporate Fit-Out Phase 2",
                "code" to "SITE",
                "clientName" to "Skyline Commercial",
                "teamName" to "Site Installation",
                "description" to "On-site modular workstation assembly, acoustic panels, and final punch-list closure.",
                "status" to ProjectStatus.ACTIVE.key,
                "accentHex" to "#2563EB",
                "createdBy" to adminUid,
                "memberUids" to memberUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        projectBatch.commit().await()

        // 3. Seed 9 realistic Tasks across all statuses, priorities, and dates
        data class SeedTaskSpec(
            val projId: String,
            val projName: String,
            val code: String,
            val title: String,
            val desc: String,
            val status: TaskStatus,
            val priority: TaskPriority,
            val dueOffsetDays: Long,
            val assigneeId: String,
            val assigneeName: String,
            val team: String,
            val labels: List<String>,
            val checklist: List<ChecklistItem>,
            val loggedMinutes: Long
        )

        val specs = listOf(
            SeedTaskSpec(
                projId = proj1Ref.id,
                projName = "Modular Kitchen Batch — Tower B",
                code = "MK-B-101",
                title = "Approve final CAD nesting sheets for Units B-101 to B-112",
                desc = "Verify hinge boring offsets, edge-banding thickness (2mm PVC), and sheet yield optimization before releasing to CNC Line-1.",
                status = TaskStatus.IN_REVIEW,
                priority = TaskPriority.URGENT,
                dueOffsetDays = -1L, // Overdue
                assigneeId = adminUid,
                assigneeName = adminName,
                team = "Design & CAD",
                labels = listOf("CNC", "Client Sign-Off"),
                checklist = listOf(
                    ChecklistItem("c1", "Cross-check site laser measurements", true),
                    ChecklistItem("c2", "Verify soft-close hinge drill specs", true),
                    ChecklistItem("c3", "Sign off BOM material yield report", false)
                ),
                loggedMinutes = 145L
            ),
            SeedTaskSpec(
                projId = proj1Ref.id,
                projName = "Modular Kitchen Batch — Tower B",
                code = "MK-B-102",
                title = "Complete CNC panel cutting & edge-banding Lot 4",
                desc = "Cut 18mm BWP plywood carcasses and apply matte slate laminate edge-banding with zero chip-out tolerance.",
                status = TaskStatus.IN_PROGRESS,
                priority = TaskPriority.HIGH,
                dueOffsetDays = 0L, // Today
                assigneeId = "roster_rajesh",
                assigneeName = "Rajesh Kulkarni",
                team = "Factory Production",
                labels = listOf("CNC", "Fabrication"),
                checklist = listOf(
                    ChecklistItem("c4", "Load calibrated 12mm compression bit", true),
                    ChecklistItem("c5", "Cut base & wall cabinet panels (48 sheets)", true),
                    ChecklistItem("c6", "Run hot-melt edge banding & corner rounding", false)
                ),
                loggedMinutes = 310L
            ),
            SeedTaskSpec(
                projId = proj1Ref.id,
                projName = "Modular Kitchen Batch — Tower B",
                code = "MK-B-103",
                title = "Pre-dispatch QA inspection & barcode pallet tagging",
                desc = "Inspect finish tolerances, verify hardware kit counts per apartment, and apply QR dispatch labels before truck loading.",
                status = TaskStatus.TODO,
                priority = TaskPriority.HIGH,
                dueOffsetDays = 2L,
                assigneeId = "roster_arjun",
                assigneeName = "Arjun Verma",
                team = "QA & Dispatch",
                labels = listOf("QA Check", "Dispatch"),
                checklist = listOf(
                    ChecklistItem("c7", "Check corner foam protection on glossy shutters", false),
                    ChecklistItem("c8", "Verify Hettich drawer channel pack counts", false)
                ),
                loggedMinutes = 0L
            ),
            SeedTaskSpec(
                projId = proj2Ref.id,
                projName = "CNC Line-2 Calibration & Tooling",
                code = "CNC-104",
                title = "Replace vacuum pump filter & test bed suction pressure",
                desc = "Prevent panel slip on small-format parts by replacing cartridge filters and logging kPa suction across all 6 zones.",
                status = TaskStatus.IN_PROGRESS,
                priority = TaskPriority.URGENT,
                dueOffsetDays = -2L, // Overdue
                assigneeId = "roster_rajesh",
                assigneeName = "Rajesh Kulkarni",
                team = "Factory Production",
                labels = listOf("CNC", "Safety"),
                checklist = listOf(
                    ChecklistItem("c9", "Lockout-tagout main breaker", true),
                    ChecklistItem("c10", "Install new OEM pleated filter", false),
                    ChecklistItem("c11", "Record zone pressure test sheet", false)
                ),
                loggedMinutes = 75L
            ),
            SeedTaskSpec(
                projId = proj2Ref.id,
                projName = "CNC Line-2 Calibration & Tooling",
                code = "CNC-105",
                title = "Order carbide V-groove & boring drill replacement kits",
                desc = "Raise PO for Q1 consumable tooling stock with approved vendor before lead time impacts Tower C schedule.",
                status = TaskStatus.TODO,
                priority = TaskPriority.MEDIUM,
                dueOffsetDays = 4L,
                assigneeId = adminUid,
                assigneeName = adminName,
                team = "Design & CAD",
                labels = listOf("Procurement"),
                checklist = listOf(
                    ChecklistItem("c12", "Compare quotes from 2 tooling suppliers", true),
                    ChecklistItem("c13", "Issue signed purchase order", false)
                ),
                loggedMinutes = 30L
            ),
            SeedTaskSpec(
                projId = proj3Ref.id,
                projName = "Skyline Corporate Fit-Out Phase 2",
                code = "SITE-106",
                title = "Install acoustic wall baffles & conference credenza — Floor 9",
                desc = "Coordinate service elevator slot with building facility team and mount 14 acoustic panels per elevation drawing.",
                status = TaskStatus.IN_PROGRESS,
                priority = TaskPriority.HIGH,
                dueOffsetDays = 1L,
                assigneeId = "roster_priya",
                assigneeName = "Priya Nair",
                team = "Site Installation",
                labels = listOf("Site Install", "Safety"),
                checklist = listOf(
                    ChecklistItem("c14", "Confirm electrical conduit clearance", true),
                    ChecklistItem("c15", "Level aluminum mounting channels", true),
                    ChecklistItem("c16", "Upload completion photos for client sign-off", false)
                ),
                loggedMinutes = 240L
            ),
            SeedTaskSpec(
                projId = proj3Ref.id,
                projName = "Skyline Corporate Fit-Out Phase 2",
                code = "SITE-107",
                title = "Client walkthrough & punch-list closure — Floor 8",
                desc = "Walk Floor 8 pods with Skyline facility manager, log any hinge adjustments, and obtain handover signature.",
                status = TaskStatus.IN_REVIEW,
                priority = TaskPriority.MEDIUM,
                dueOffsetDays = 3L,
                assigneeId = "roster_meera",
                assigneeName = "Meera Deshmukh",
                team = "Site Installation",
                labels = listOf("Client Sign-Off", "QA Check"),
                checklist = listOf(
                    ChecklistItem("c17", "Verify cable grommet alignment", true),
                    ChecklistItem("c18", "Collect signed handover certificate", false)
                ),
                loggedMinutes = 90L
            ),
            SeedTaskSpec(
                projId = proj1Ref.id,
                projName = "Modular Kitchen Batch — Tower B",
                code = "MK-B-108",
                title = "Receive & QC 120 sheets matte warm-oak HPL laminate",
                desc = "Verify batch shade consistency under daylight lamp and log into warehouse rack B-04.",
                status = TaskStatus.DONE,
                priority = TaskPriority.LOW,
                dueOffsetDays = -3L,
                assigneeId = "roster_arjun",
                assigneeName = "Arjun Verma",
                team = "QA & Dispatch",
                labels = listOf("Procurement", "QA Check"),
                checklist = listOf(
                    ChecklistItem("c19", "Check lot number uniformity", true),
                    ChecklistItem("c20", "Update inventory bin card", true)
                ),
                loggedMinutes = 60L
            ),
            SeedTaskSpec(
                projId = proj3Ref.id,
                projName = "Skyline Corporate Fit-Out Phase 2",
                code = "SITE-109",
                title = "Dispatch custom reception desk crate via flatbed truck",
                desc = "Load crated reception counter with shock-watch sensors and share live vehicle challan with site supervisor.",
                status = TaskStatus.DONE,
                priority = TaskPriority.HIGH,
                dueOffsetDays = -1L,
                assigneeId = "roster_arjun",
                assigneeName = "Arjun Verma",
                team = "QA & Dispatch",
                labels = listOf("Dispatch"),
                checklist = listOf(
                    ChecklistItem("c21", "Strap wooden crate & verify e-way bill", true),
                    ChecklistItem("c22", "Confirm safe unloading at Skyline dock", true)
                ),
                loggedMinutes = 110L
            )
        )

        val taskRefs = specs.map { db.collection("tasks").document() }
        val taskBatch = db.batch()
        specs.forEachIndexed { idx, spec ->
            taskBatch.set(
                taskRefs[idx],
                mapOf(
                    "workspaceId" to wsId,
                    "projectId" to spec.projId,
                    "projectName" to spec.projName,
                    "taskCode" to spec.code,
                    "title" to spec.title,
                    "description" to spec.desc,
                    "status" to spec.status.key,
                    "priority" to spec.priority.key,
                    "dueDateMillis" to (now + spec.dueOffsetDays * dayMs),
                    "assigneeId" to spec.assigneeId,
                    "assigneeName" to spec.assigneeName,
                    "teamName" to spec.team,
                    "labels" to spec.labels,
                    "checklist" to spec.checklist.map { it.toMap() },
                    "attachments" to emptyList<Map<String, Any>>(),
                    "loggedMinutes" to spec.loggedMinutes,
                    "createdBy" to adminUid,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        taskBatch.update(
            db.collection("workspaces").document(wsId),
            mapOf(
                "taskCounter" to (100L + specs.size),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        taskBatch.commit().await()

        // 4. Seed Comments, Audit Trail Activities & Notifications for immediate demo value
        val metaBatch = db.batch()
        val firstTaskId = taskRefs[0].id
        val secondTaskId = taskRefs[1].id

        metaBatch.set(
            db.collection("comments").document(),
            mapOf(
                "workspaceId" to wsId,
                "taskId" to firstTaskId,
                "authorId" to adminUid,
                "authorName" to adminName,
                "body" to "@Rajesh Kulkarni please hold CNC Line-1 batch until the hinge offset sign-off is locked.",
                "mentionedIds" to listOf("roster_rajesh"),
                "mentionedNames" to listOf("Rajesh Kulkarni"),
                "memberUids" to memberUids,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        metaBatch.set(
            db.collection("comments").document(),
            mapOf(
                "workspaceId" to wsId,
                "taskId" to secondTaskId,
                "authorId" to adminUid,
                "authorName" to adminName,
                "body" to "@Arjun Verma Lot 4 edge-banding wraps by 4 PM—ready for QA barcode tagging right after.",
                "mentionedIds" to listOf("roster_arjun"),
                "mentionedNames" to listOf("Arjun Verma"),
                "memberUids" to memberUids,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        specs.forEachIndexed { idx, spec ->
            metaBatch.set(
                db.collection("activities").document(),
                mapOf(
                    "workspaceId" to wsId,
                    "taskId" to taskRefs[idx].id,
                    "actorId" to adminUid,
                    "actorName" to adminName,
                    "actionType" to ActivityActionType.CREATED.key,
                    "summary" to "Created ${spec.code} (${spec.priority.label}) for ${spec.team}",
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }

        metaBatch.set(
            db.collection("notifications").document(),
            mapOf(
                "workspaceId" to wsId,
                "recipientId" to adminUid,
                "senderId" to adminUid,
                "title" to "Overdue Review: MK-B-101",
                "body" to "CAD nesting sheets for Tower B are awaiting your final sign-off.",
                "category" to NotificationCategory.DUE_SOON.key,
                "taskId" to firstTaskId,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        metaBatch.set(
            db.collection("notifications").document(),
            mapOf(
                "workspaceId" to wsId,
                "recipientId" to adminUid,
                "senderId" to adminUid,
                "title" to "Assigned: CNC-105",
                "body" to "Tooling replacement PO for Q1 carbide kits is assigned to you.",
                "category" to NotificationCategory.ASSIGNMENT.key,
                "taskId" to taskRefs[4].id,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        metaBatch.commit().await()
    }
}
