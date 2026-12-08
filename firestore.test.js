const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_bip_123";
const BOB_UID = "bob_bip_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot read or write any BIP collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      category: "NOTE",
      content: "Secret note",
      pinned: false,
      source: "MANUAL",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, update, list, and delete settings, conversations, messages, memories, and tasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Settings
  const settingsRef = aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("settings");
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "en-US",
      selectedVoiceName: "",
      speechRate: 1.0,
      speechPitch: 1.0,
      personality: "CONFIDENT_WARM",
      wakeWordMode: "IN_APP",
      customInstructions: "",
      notificationsEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    settingsRef.update({
      personality: "CONCISE_TECH",
      wakeWordMode: "BACKGROUND_FGS",
      updatedAt: updated,
    })
  );

  // Conversation & Message
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");
  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Morning briefing",
      preview: "Check weather and calendar",
      languageCode: "en-US",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    convRef.collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "assistant",
      content: "Good morning! Sunny and 22C today.",
      actionType: "GET_WEATHER",
      actionSummary: "Fetched live weather",
      actionStatus: "EXECUTED",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(convRef.collection("messages").get());

  // Memory
  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      category: "PREFERENCE",
      content: "Prefers dark roast espresso at 8 AM",
      pinned: true,
      source: "VOICE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    memRef.update({
      content: "Prefers dark roast espresso at 7:30 AM",
      pinned: false,
      updatedAt: updated,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("memories").get());

  // Task
  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");
  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      title: "Call design team",
      notes: "Review orb shaders",
      dueEpochMs: Date.now() + 3600000,
      completed: false,
      alarmId: 101,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    taskRef.update({
      completed: true,
      updatedAt: updated,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get());

  await assertSucceeds(memRef.delete());
});

test("Rejects ghost fields, @DocumentId id field, immutable createdAt edits, future timestamps, and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bad").set({
      id: "mem_bad",
      userId: ALICE_UID,
      category: "NOTE",
      content: "Invalid id field",
      pinned: false,
      source: "MANUAL",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_future").set({
      userId: ALICE_UID,
      category: "NOTE",
      content: "Future timestamp",
      pinned: false,
      source: "MANUAL",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: past,
    })
  );

  // Seed Alice memory, then verify Bob cannot read or mutate it and Alice cannot mutate createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_ok").set({
      userId: ALICE_UID,
      category: "NOTE",
      content: "Alice private note",
      pinned: false,
      source: "TEXT",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_ok").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_ok").update({
      content: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_ok").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
