const { describe, it, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "gen-lang-client-0133757115";
const DATABASE_ID = "ai-studio-android-stalktun-120a3775-bf7a-4235-b316-30c3e8d92485";
const [HOST, PORT_STR] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const PORT = Number(PORT_STR);

let testEnv;

function validMessage(overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    userId: "user_alice",
    senderName: "Alice",
    senderEmail: "alice@example.com",
    subject: "Saran fitur baru",
    message: "Halo admin, mohon tambahkan filter skin collector di galeri.",
    category: "SARAN",
    status: "TERKIRIM",
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

describe("MLFinder Contact Mail Firestore Rules", () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: HOST,
        port: PORT,
        rules: fs.readFileSync("firestore.rules", "utf8"),
      },
    });
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  after(async () => {
    await testEnv.cleanup();
  });

  it("denies unauthenticated read, list, create, and delete", async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
    const ref = anonDb.collection("users").doc("user_alice").collection("contact_messages").doc("msg_1");
    await assertFails(ref.get());
    await assertFails(anonDb.collection("users").doc("user_alice").collection("contact_messages").get());
    await assertFails(ref.set(validMessage()));
    await assertFails(ref.delete());
  });

  it("allows authenticated owner to create, get, list, and delete their own contact message", async () => {
    const aliceDb = testEnv
      .authenticatedContext("user_alice", { email: "alice@example.com" })
      .firestore(DATABASE_ID);
    const col = aliceDb.collection("users").doc("user_alice").collection("contact_messages");
    const docRef = col.doc("msg_valid_01");

    await assertSucceeds(docRef.set(validMessage()));
    const snap = await assertSucceeds(docRef.get());
    assert.equal(snap.data().subject, "Saran fitur baru");
    assert.equal(snap.data().status, "TERKIRIM");

    const listSnap = await assertSucceeds(col.get());
    assert.equal(listSnap.size, 1);

    await assertSucceeds(docRef.delete());
  });

  it("denies cross-user get, list, create, and delete", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx
        .firestore(DATABASE_ID)
        .collection("users")
        .doc("user_alice")
        .collection("contact_messages")
        .doc("msg_alice_1")
        .set(validMessage());
    });

    const bobDb = testEnv
      .authenticatedContext("user_bob", { email: "bob@example.com" })
      .firestore(DATABASE_ID);
    const aliceCol = bobDb.collection("users").doc("user_alice").collection("contact_messages");
    const aliceDoc = aliceCol.doc("msg_alice_1");

    await assertFails(aliceDoc.get());
    await assertFails(aliceCol.get());
    await assertFails(aliceCol.doc("msg_bob_spoof").set(validMessage({ userId: "user_bob", senderEmail: "bob@example.com" })));
    await assertFails(aliceDoc.delete());
  });

  it("denies updating an already-sent contact message", async () => {
    const aliceDb = testEnv
      .authenticatedContext("user_alice", { email: "alice@example.com" })
      .firestore(DATABASE_ID);
    const docRef = aliceDb.collection("users").doc("user_alice").collection("contact_messages").doc("msg_immutable");

    await assertSucceeds(docRef.set(validMessage()));
    await assertFails(docRef.update({ subject: "Edited subject" }));
    await assertFails(docRef.update({ status: "DIBACA" }));
  });

  it("rejects mismatched userId, mismatched token email, extra id field, invalid category, short/long text, and future timestamp", async () => {
    const aliceDb = testEnv
      .authenticatedContext("user_alice", { email: "alice@example.com" })
      .firestore(DATABASE_ID);
    const col = aliceDb.collection("users").doc("user_alice").collection("contact_messages");

    await assertFails(col.doc("bad_uid").set(validMessage({ userId: "user_other" })));
    await assertFails(col.doc("bad_email").set(validMessage({ senderEmail: "spoof@example.com" })));
    await assertFails(col.doc("bad_extra").set({ ...validMessage(), id: "bad_extra" }));
    await assertFails(col.doc("bad_cat").set(validMessage({ category: "SPAM" })));
    await assertFails(col.doc("bad_status").set(validMessage({ status: "DIBACA" })));
    await assertFails(col.doc("bad_subj").set(validMessage({ subject: "Hi" })));
    await assertFails(col.doc("bad_msg_short").set(validMessage({ message: "Pendek" })));
    await assertFails(col.doc("bad_msg_long").set(validMessage({ message: "A".repeat(1501) })));
    await assertFails(col.doc("bad_future").set(validMessage({ createdAt: new Date(Date.now() + 600_000) })));
    await assertFails(col.doc("bad id!").set(validMessage()));
  });

  it("denies access to undeclared root collections", async () => {
    const aliceDb = testEnv
      .authenticatedContext("user_alice", { email: "alice@example.com" })
      .firestore(DATABASE_ID);
    await assertFails(aliceDb.collection("contact_messages").doc("leak_1").set(validMessage()));
    await assertFails(aliceDb.collection("contact_messages").get());
  });
});
