const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("agents").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("schedules").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("threads").get());
});

test("Cross-user access is strictly denied across all subcollections", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(BOB_UID).collection("agents").doc("agent_1").set({
      name: "Bob Buddy",
      roleCategory: "FRIEND",
      tagline: "Friendly chat partner",
      personaPrompt: "Be warm and friendly.",
      voiceStyle: "NOVA",
      colorToken: "CYAN",
      videoDefault: false,
      greeting: "Hey Bob!",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("agents").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("agents").doc("agent_1").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("agents").doc("agent_1").delete());
});

test("Owner can CRUD agents with Kotlin-mirrored payloads and rejects shadow/id fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const agentRef = aliceDb.collection("users").doc(ALICE_UID).collection("agents").doc("agent_nova");

  await assertSucceeds(
    agentRef.set({
      name: "Nova",
      roleCategory: "FRIEND",
      tagline: "Always-on best friend",
      personaPrompt: "Respond warmly and naturally in short voice-ready turns.",
      companyName: "",
      voiceStyle: "NOVA",
      colorToken: "CYAN",
      videoDefault: true,
      greeting: "Hey! Ready to talk?",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("agents").get());

  await assertSucceeds(
    agentRef.update({
      tagline: "Late-night voice companion",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("agents").doc("agent_bad").set({
      id: "agent_bad",
      name: "Bad",
      roleCategory: "FRIEND",
      tagline: "Test",
      personaPrompt: "Test",
      voiceStyle: "NOVA",
      colorToken: "CYAN",
      videoDefault: false,
      greeting: "Hi",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("agents").doc("agent_future").set({
      name: "Future",
      roleCategory: "COMPANY",
      tagline: "Test",
      personaPrompt: "Test",
      voiceStyle: "ORION",
      colorToken: "INDIGO",
      videoDefault: false,
      greeting: "Hi",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner can CRUD schedules, tasks, threads, and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const schedRef = aliceDb.collection("users").doc(ALICE_UID).collection("schedules").doc("sched_1");
  await assertSucceeds(
    schedRef.set({
      agentId: "agent_nova",
      agentName: "Nova",
      title: "Morning check-in",
      topic: "Plan today's top 3 priorities",
      hour: 8,
      minute: 30,
      daysOfWeek: [1, 2, 3, 4, 5],
      callMode: "VIDEO",
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(schedRef.update({ enabled: false, updatedAt: new Date(Date.now() - 1000) }));

  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");
  await assertSucceeds(
    taskRef.set({
      agentId: "agent_nova",
      agentName: "Nova",
      title: "Launch checklist",
      prompt: "Draft a 3-step launch checklist",
      status: "COMPLETED",
      summary: "Three clear steps to launch cleanly.",
      deliverable: "1. Verify build\n2. Share beta\n3. Collect feedback",
      steps: ["Verify build", "Share beta", "Collect feedback"],
      completedSteps: [0],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(taskRef.update({ completedSteps: [0, 1], updatedAt: new Date(Date.now() - 1000) }));

  const threadRef = aliceDb.collection("users").doc(ALICE_UID).collection("threads").doc("thread_1");
  await assertSucceeds(
    threadRef.set({
      agentId: "agent_nova",
      agentName: "Nova",
      roleCategory: "FRIEND",
      mode: "VOICE",
      title: "Morning Voice Call",
      lastMessage: "Good morning! How did you sleep?",
      durationSeconds: 120,
      messageCount: 2,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    threadRef.collection("messages").doc("msg_1").set({
      sender: "USER",
      content: "Good morning Nova!",
      hasImage: false,
      createdAt: now,
    })
  );
  await assertSucceeds(threadRef.collection("messages").get());
});
