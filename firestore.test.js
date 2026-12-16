const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ADMIN_UID = "admin_u1";
const MANAGER_UID = "manager_u2";
const EMP_UID = "emp_u3";
const GUEST_UID = "guest_u4";
const OUTSIDER_UID = "outsider_u5";
const WS_ID = "ws_plant_1";
const PROJ_ID = "proj_kitchen_b";
const TASK_ID = "task_101";
const DONE_TASK_ID = "task_done_102";
const ALL_MEMBERS = [ADMIN_UID, MANAGER_UID, EMP_UID, GUEST_UID];

const past = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedWorkspaceWithRoles() {
  const ts = past(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("workspaces").doc(WS_ID).set({
      name: "Precision Modular Systems",
      industry: "Manufacturing & Project Execution",
      joinCode: "FG-PLANT1",
      joinEnabled: true,
      ownerId: ADMIN_UID,
      teams: ["Design & CAD", "Factory Production", "QA & Dispatch", "Site Installation"],
      memberUids: ALL_MEMBERS,
      taskCounter: 102,
      createdAt: ts,
      updatedAt: ts,
    });
    const roles = [
      [ADMIN_UID, "Admin Lead", "admin"],
      [MANAGER_UID, "Meera Manager", "manager"],
      [EMP_UID, "Rajesh CNC", "employee"],
      [GUEST_UID, "Vikram Client", "guest"],
    ];
    for (const [uid, name, role] of roles) {
      await db.collection("workspaces").doc(WS_ID).collection("members").doc(uid).set({
        workspaceId: WS_ID,
        displayName: name,
        jobTitle: role,
        teamName: "Factory Production",
        role,
        linkedAuthUid: uid,
        active: true,
        memberUids: ALL_MEMBERS,
        createdAt: ts,
        updatedAt: ts,
      });
    }
    await db.collection("projects").doc(PROJ_ID).set({
      workspaceId: WS_ID,
      name: "Modular Kitchen Batch B",
      code: "MK-B",
      clientName: "Skyline",
      teamName: "Factory Production",
      description: "36-unit batch",
      status: "active",
      accentHex: "#0D9488",
      createdBy: ADMIN_UID,
      memberUids: ALL_MEMBERS,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("tasks").doc(TASK_ID).set({
      workspaceId: WS_ID,
      projectId: PROJ_ID,
      projectName: "Modular Kitchen Batch B",
      taskCode: "MK-B-101",
      title: "CNC panel cutting Lot 4",
      description: "Cut 18mm BWP carcasses",
      status: "in_progress",
      priority: "high",
      dueDateMillis: Date.now() + 86400000,
      assigneeId: EMP_UID,
      assigneeName: "Rajesh CNC",
      teamName: "Factory Production",
      labels: ["CNC"],
      checklist: [{ itemId: "c1", text: "Load bit", done: false }],
      attachments: [],
      loggedMinutes: 60,
      createdBy: MANAGER_UID,
      memberUids: ALL_MEMBERS,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("tasks").doc(DONE_TASK_ID).set({
      workspaceId: WS_ID,
      projectId: PROJ_ID,
      projectName: "Modular Kitchen Batch B",
      taskCode: "MK-B-102",
      title: "QC laminate delivery",
      description: "Completed QC check",
      status: "done",
      priority: "low",
      dueDateMillis: Date.now() - 86400000,
      assigneeId: EMP_UID,
      assigneeName: "Rajesh CNC",
      teamName: "QA & Dispatch",
      labels: ["QA Check"],
      checklist: [],
      attachments: [],
      loggedMinutes: 45,
      createdBy: MANAGER_UID,
      memberUids: ALL_MEMBERS,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("Unauthenticated user: denied across all collections", async () => {
  await seedWorkspaceWithRoles();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("workspaces").doc(WS_ID).get());
  await assertFails(unauthDb.collection("projects").doc(PROJ_ID).get());
  await assertFails(unauthDb.collection("tasks").doc(TASK_ID).get());
  await assertFails(unauthDb.collection("tasks").get());
  await assertFails(unauthDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("notifications").get());
});

test("User profile PII isolation & schema enforcement", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const ts = past();

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "Admin Lead",
      email: "admin@plant.test",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user PII get & collection list must fail
  await assertFails(empDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(empDb.collection("users").get());

  // Ghost field & spoofed unverified admin email must fail
  await assertFails(
    empDb.collection("users").doc(EMP_UID).set({
      userId: EMP_UID,
      displayName: "Emp",
      email: "emp@plant.test",
      isVerified: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_1", {
    email: "marketing.srkmodular@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(spoofedAdminDb.collection("users").doc(ADMIN_UID).get());
});

test("Atomic workspace creation, founder admin bootstrap & restricted self-join", async () => {
  const founderDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ts = past();
  const batch = founderDb.batch();
  batch.set(founderDb.collection("workspaces").doc("ws_new"), {
    name: "SRK Modular Plant",
    industry: "Manufacturing",
    joinCode: "FG-NEW01",
    joinEnabled: true,
    ownerId: ADMIN_UID,
    teams: ["Design & CAD"],
    memberUids: [ADMIN_UID],
    taskCounter: 100,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(
    founderDb.collection("workspaces").doc("ws_new").collection("members").doc(ADMIN_UID),
    {
      workspaceId: "ws_new",
      displayName: "Founder",
      jobTitle: "Director",
      teamName: "Design & CAD",
      role: "admin",
      linkedAuthUid: ADMIN_UID,
      active: true,
      memberUids: [ADMIN_UID],
      createdAt: ts,
      updatedAt: ts,
    }
  );
  batch.set(founderDb.collection("workspaceInvites").doc("FG-NEW01"), {
    workspaceId: "ws_new",
    workspaceName: "SRK Modular Plant",
    defaultRole: "employee",
    createdBy: ADMIN_UID,
    createdAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Joiner cannot self-assign admin role
  const joinerDb = testEnv.authenticatedContext(EMP_UID).firestore();
  await assertSucceeds(joinerDb.collection("workspaceInvites").doc("FG-NEW01").get());
  await assertFails(joinerDb.collection("workspaceInvites").get());

  const badJoin = joinerDb.batch();
  badJoin.update(joinerDb.collection("workspaces").doc("ws_new"), {
    memberUids: [ADMIN_UID, EMP_UID],
    updatedAt: past(1000),
  });
  badJoin.set(
    joinerDb.collection("workspaces").doc("ws_new").collection("members").doc(EMP_UID),
    {
      workspaceId: "ws_new",
      displayName: "Attacker",
      jobTitle: "Hacker",
      teamName: "Design & CAD",
      role: "admin",
      linkedAuthUid: EMP_UID,
      active: true,
      memberUids: [EMP_UID],
      createdAt: past(1000),
      updatedAt: past(1000),
    }
  );
  await assertFails(badJoin.commit());

  // Valid self-join as employee succeeds
  const goodJoin = joinerDb.batch();
  goodJoin.update(joinerDb.collection("workspaces").doc("ws_new"), {
    memberUids: [ADMIN_UID, EMP_UID],
    updatedAt: past(1000),
  });
  goodJoin.set(
    joinerDb.collection("workspaces").doc("ws_new").collection("members").doc(EMP_UID),
    {
      workspaceId: "ws_new",
      displayName: "Rajesh",
      jobTitle: "CNC Operator",
      teamName: "Design & CAD",
      role: "employee",
      linkedAuthUid: EMP_UID,
      active: true,
      memberUids: [EMP_UID],
      createdAt: past(1000),
      updatedAt: past(1000),
    }
  );
  await assertSucceeds(goodJoin.commit());
});

test("RBAC Tier Enforcement: Manager, Employee, Guest & Outsider on Projects & Tasks", async () => {
  await seedWorkspaceWithRoles();
  const managerDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const guestDb = testEnv.authenticatedContext(GUEST_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = past(1000);

  // Manager can create project & task (without @DocumentId 'id' key)
  await assertSucceeds(
    managerDb.collection("projects").doc("proj_2").set({
      workspaceId: WS_ID,
      name: "Tower C Fitout",
      code: "TWR-C",
      clientName: "Apex",
      teamName: "Site Installation",
      description: "Site install",
      status: "active",
      accentHex: "#2563EB",
      createdBy: MANAGER_UID,
      memberUids: ALL_MEMBERS,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject extra @DocumentId 'id' field & future timestamp
  await assertFails(
    managerDb.collection("projects").doc("proj_bad").set({
      id: "proj_bad",
      workspaceId: WS_ID,
      name: "Bad",
      code: "BAD",
      clientName: "",
      teamName: "Design & CAD",
      description: "",
      status: "active",
      accentHex: "#2563EB",
      createdBy: MANAGER_UID,
      memberUids: ALL_MEMBERS,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    managerDb.collection("projects").doc("proj_future").set({
      workspaceId: WS_ID,
      name: "Future",
      code: "FUT",
      clientName: "",
      teamName: "Design & CAD",
      description: "",
      status: "active",
      accentHex: "#2563EB",
      createdBy: MANAGER_UID,
      memberUids: ALL_MEMBERS,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: ts,
    })
  );

  // Employee can update own active task status, checklist & loggedMinutes
  await assertSucceeds(
    empDb.collection("tasks").doc(TASK_ID).update({
      status: "in_review",
      loggedMinutes: 90,
      updatedAt: past(500),
    })
  );

  // Employee CANNOT change priority/assignee or mutate done task (terminal lock)
  await assertFails(
    empDb.collection("tasks").doc(TASK_ID).update({
      priority: "urgent",
      updatedAt: past(500),
    })
  );
  await assertFails(
    empDb.collection("tasks").doc(DONE_TASK_ID).update({
      status: "in_progress",
      updatedAt: past(500),
    })
  );

  // Manager CAN reopen done task
  await assertSucceeds(
    managerDb.collection("tasks").doc(DONE_TASK_ID).update({
      status: "in_review",
      updatedAt: past(500),
    })
  );

  // Employee CANNOT escalate own role
  await assertFails(
    empDb.collection("workspaces").doc(WS_ID).collection("members").doc(EMP_UID).update({
      role: "admin",
      updatedAt: past(500),
    })
  );

  // Guest can READ workspace tasks via scoped query, CANNOT mutate or comment
  await assertSucceeds(
    guestDb.collection("tasks").where("memberUids", "array-contains", GUEST_UID).get()
  );
  await assertFails(guestDb.collection("tasks").get()); // Unfiltered query rejected
  await assertFails(
    guestDb.collection("tasks").doc(TASK_ID).update({
      status: "done",
      updatedAt: past(500),
    })
  );
  await assertFails(
    guestDb.collection("comments").doc("c_guest").set({
      workspaceId: WS_ID,
      taskId: TASK_ID,
      authorId: GUEST_UID,
      authorName: "Vikram Client",
      body: "Guests cannot comment",
      mentionedIds: [],
      mentionedNames: [],
      memberUids: ALL_MEMBERS,
      createdAt: past(500),
    })
  );

  // Outsider is completely isolated
  await assertFails(outsiderDb.collection("tasks").doc(TASK_ID).get());
  await assertFails(outsiderDb.collection("projects").doc(PROJ_ID).get());
});

test("Comments, Immutable Audit Log & Per-User Notifications", async () => {
  await seedWorkspaceWithRoles();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const managerDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const ts = past(1000);

  // Employee can comment and record activity
  await assertSucceeds(
    empDb.collection("comments").doc("c_1").set({
      workspaceId: WS_ID,
      taskId: TASK_ID,
      authorId: EMP_UID,
      authorName: "Rajesh CNC",
      body: "@Meera Manager cutting finished!",
      mentionedIds: [MANAGER_UID],
      mentionedNames: ["Meera Manager"],
      memberUids: ALL_MEMBERS,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    empDb.collection("activities").doc("a_1").set({
      workspaceId: WS_ID,
      taskId: TASK_ID,
      actorId: EMP_UID,
      actorName: "Rajesh CNC",
      actionType: "commented",
      summary: "Added comment",
      memberUids: ALL_MEMBERS,
      createdAt: ts,
    })
  );

  // Audit log is strictly immutable (update always denied)
  await assertFails(
    empDb.collection("activities").doc("a_1").update({
      summary: "Tampered log",
    })
  );

  // Notification creation & recipient-only read/mark-read
  await assertSucceeds(
    empDb.collection("notifications").doc("n_1").set({
      workspaceId: WS_ID,
      recipientId: MANAGER_UID,
      senderId: EMP_UID,
      title: "Mentioned in MK-B-101",
      body: "Cutting finished!",
      category: "mention",
      taskId: TASK_ID,
      read: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    managerDb.collection("notifications").where("recipientId", "==", MANAGER_UID).get()
  );
  await assertSucceeds(
    managerDb.collection("notifications").doc("n_1").update({ read: true })
  );
  await assertFails(empDb.collection("notifications").doc("n_1").get());
  await assertFails(managerDb.collection("notifications").get());
});
