const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "aliceUid12345";
const BOB_UID = "bobUid67890";
const EVE_UID = "eveUid99999";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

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

test("Unauthenticated users are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(db.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(db.collection("calls").where("memberUids", "array-contains", ALICE_UID).get());
});

test("Private user profile is strictly owner-only and rejects ghost fields & future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      handle: "alice_1234",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEtestkey",
      keyFingerprint: "AB12 CD34 EF56",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & write denied (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastDate(1000) }));

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Secure",
      handle: "alice_sec",
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost field / @DocumentId id key / future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: futureDate(),
    })
  );
});

test("Public directory profiles allow discoverable query and forbid PII fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "alice_1234",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEtestkey",
      keyFingerprint: "AB12 CD34 EF56",
      discoverable: true,
      presence: "ONLINE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject PII field (email) in public_profiles
  await assertFails(
    bobDb.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "leak@example.com",
      displayName: "Bob",
      handle: "bob_1234",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEbobkey",
      keyFingerprint: "1122 3344 5566",
      discoverable: true,
      presence: "ONLINE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Aligned query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("public_profiles").where("discoverable", "==", true).get()
  );
  await assertFails(bobDb.collection("public_profiles").get());
});

test("Conversations, encrypted messages, and immutable encrypted attachments enforce membership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const convId = `dm_${ALICE_UID}_${BOB_UID}`;
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      memberUids: [ALICE_UID, BOB_UID],
      type: "DIRECT",
      createdBy: ALICE_UID,
      verifiedByUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Third party Eve denied read & list
  await assertFails(eveDb.collection("conversations").doc(convId).get());
  await assertFails(eveDb.collection("conversations").get());

  // Aligned member list query succeeds
  await assertSucceeds(
    bobDb.collection("conversations").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Alice posts encrypted message
  const msgRef = aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      type: "TEXT",
      ciphertext: "YWJjZGVmZ2hpamtsbW5vcA==",
      iv: "MTIzNDU2Nzg5MDEy",
      status: "SENT",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can read aligned query & mark READ; cannot edit ciphertext
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      status: "READ",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      ciphertext: "dGFtcGVyZWQ=",
      updatedAt: pastDate(500),
    })
  );

  // Eve cannot read or write messages
  await assertFails(
    eveDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").get()
  );

  // Encrypted attachment is immutable after create
  const attRef = aliceDb.collection("conversations").doc(convId).collection("attachments").doc("att_1");
  await assertSucceeds(
    attRef.set({
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      ciphertext: "ZW5jcnlwdGVkX2Jsb2I=",
      iv: "MTIzNDU2Nzg5MDEy",
      mimeType: "audio/mp4",
      byteSize: 20,
      createdAt: ts,
    })
  );
  await assertFails(attRef.update({ mimeType: "text/plain" }));
  await assertFails(
    eveDb.collection("conversations").doc(convId).collection("attachments").doc("att_1").get()
  );
});

test("Calls support signaling transitions and lock terminal states", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const convId = `dm_${ALICE_UID}_${BOB_UID}`;
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      conversationId: convId,
      callerId: ALICE_UID,
      calleeId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      callType: "VOICE",
      status: "RINGING",
      safetyNumber: "1234 5678 9012",
      durationSec: 0,
      callerName: "Alice",
      calleeName: "Bob",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Eve cannot inspect call
  await assertFails(eveDb.collection("calls").doc("call_1").get());

  // Bob accepts, then ends
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "ACTIVE",
      durationSec: 0,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ENDED",
      durationSec: 42,
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock prevents reopening an ended call
  await assertFails(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ACTIVE",
      durationSec: 43,
      updatedAt: pastDate(500),
    })
  );
});
