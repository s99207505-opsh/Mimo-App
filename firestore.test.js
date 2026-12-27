const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";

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

test("Unauthenticated user: denied read/write on users, conversations, and messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      customInstructions: "",
      defaultMode: "general",
      themeStyle: "obsidian",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
});

test("UserProfile: owner can create, read, and update; cross-user and shadow fields denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid Kotlin-mirrored UserProfile create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Silva",
      customInstructions: "Responda de forma clara.",
      defaultMode: "general",
      themeStyle: "obsidian",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner can read own profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice M.",
      customInstructions: "Seja concisa e use exemplos.",
      defaultMode: "coder",
      themeStyle: "cobalt",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject shadow field (isAdmin)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject listing /users
  await assertFails(aliceDb.collection("users").get());
});

test("Conversations & Messages: atomic batch create, partial updates, list queries, and strict isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_01");
  const msg1Ref = convRef.collection("messages").doc("msg_01");

  // Atomic batch mirroring ChatRepository.createConversationWithFirstMessage
  const batch = aliceDb.batch();
  batch.set(convRef, {
    userId: ALICE_UID,
    title: "Planejamento de viagem",
    preview: "Me ajude a montar um roteiro de 5 dias",
    assistantMode: "general",
    pinned: false,
    messageCount: 1,
    createdAt: created,
    updatedAt: created,
  });
  batch.set(msg1Ref, {
    userId: ALICE_UID,
    conversationId: "conv_01",
    role: "user",
    text: "Me ajude a montar um roteiro de 5 dias",
    hasAttachment: false,
    sequence: 1,
    createdAt: created,
  });
  await assertSucceeds(batch.commit());

  // Mirror Kotlin list queries
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertSucceeds(convRef.collection("messages").get());

  // Append assistant reply + update conversation metadata
  const msg2Ref = convRef.collection("messages").doc("msg_02");
  const replyBatch = aliceDb.batch();
  replyBatch.set(msg2Ref, {
    userId: ALICE_UID,
    conversationId: "conv_01",
    role: "model",
    text: "Claro! Aqui está uma sugestão completa de roteiro...",
    hasAttachment: false,
    sequence: 2,
    createdAt: new Date(Date.now() - 5000),
  });
  replyBatch.update(convRef, {
    preview: "Claro! Aqui está uma sugestão completa de roteiro...",
    messageCount: 2,
    updatedAt: new Date(Date.now() - 5000),
  });
  await assertSucceeds(replyBatch.commit());

  // Message with optional attachmentNote
  await assertSucceeds(
    convRef.collection("messages").doc("msg_03").set({
      userId: ALICE_UID,
      conversationId: "conv_01",
      role: "user",
      text: "Analise esta imagem",
      hasAttachment: true,
      attachmentNote: "Foto anexada",
      sequence: 3,
      createdAt: new Date(Date.now() - 2000),
    })
  );

  // Action updates on conversation: rename, pin, mode change
  await assertSucceeds(
    convRef.update({
      title: "Roteiro Europa",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    convRef.update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    convRef.update({
      assistantMode: "creative",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Regenerate message text update
  await assertSucceeds(
    msg2Ref.update({
      text: "Resposta regenerada com mais detalhes.",
    })
  );

  // Reject extra @DocumentId 'id' field in create payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_bad_id")
      .set({
        id: "conv_bad_id",
        userId: ALICE_UID,
        title: "Invalid",
        preview: "",
        assistantMode: "general",
        pinned: false,
        messageCount: 0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject orphaned message pointing to non-existent conversation
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("missing_conv")
      .collection("messages")
      .doc("orphan_msg")
      .set({
        userId: ALICE_UID,
        conversationId: "missing_conv",
        role: "user",
        text: "Orphaned",
        hasAttachment: false,
        sequence: 1,
        createdAt: created,
      })
  );

  // Reject cross-user access by Bob
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_01")
      .collection("messages")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_01")
      .delete()
  );

  // Owner can delete messages and conversation
  await assertSucceeds(msg1Ref.delete());
  await assertSucceeds(convRef.delete());
});
