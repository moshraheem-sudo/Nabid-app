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
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastDate = (msAgo = 5000) => new Date(Date.now() - msAgo);
const futureDate = (msAhead = 60000) => new Date(Date.now() + msAhead);

function chatIdFor(a, b) {
  return [a, b].sort().join("__");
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// --- 1. Unauthenticated Denials Across All Collections ---

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const cId = chatIdFor(ALICE_UID, BOB_UID);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("interactions").get()
  );
  await assertFails(unauthDb.collection("publicProfiles").get());
  await assertFails(unauthDb.collection("videos").get());
  await assertFails(
    unauthDb.collection("videos").doc("vid_1").collection("comments").get()
  );
  await assertFails(unauthDb.collection("chats").doc(cId).get());
  await assertFails(
    unauthDb.collection("chats").doc(cId).collection("messages").doc("m_1").get()
  );
  await assertFails(
    unauthDb.collection("chats").doc(cId).collection("calls").doc("call_1").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("blocked").get()
  );
  await assertFails(unauthDb.collection("reports").doc("rep_1").get());
  await assertFails(
    unauthDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      targetType: "VIDEO",
      targetId: "demo_sea",
      reason: "إزعاج",
      createdAt: pastDate(1000),
    })
  );
});

// --- 2. /users/{userId} Private Account & PII Isolation ---

test("Private user doc: owner CRUD succeeds, list/cross-user/tampering fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "أليس",
      username: "alice_nabd",
      bio: "",
      photoUrl: "https://example.com/alice.jpg",
      autoScrollEnabled: false,
      notificationsEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read/update/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  // Valid partial profile & preference updates
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "أليس نبض",
      username: "alice.nabd",
      bio: "صانعة محتوى",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      autoScrollEnabled: true,
      notificationsEnabled: false,
      updatedAt: pastDate(500),
    })
  );

  // Reject extra keys (id, role), immutable createdAt change, future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: futureDate(),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());

  // Reject create with @DocumentId `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      id: ALICE_UID,
      userId: ALICE_UID,
      displayName: "أليس",
      username: "alice_nabd",
      autoScrollEnabled: false,
      notificationsEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

// --- 3. /users/{userId}/interactions/{videoId} ---

test("Interactions: owner-only read/list/write/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("interactions")
    .doc("demo_sea");

  await assertSucceeds(
    ref.set({
      liked: true,
      saved: false,
      reposted: false,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(ref.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("interactions").get()
  );
  await assertSucceeds(
    ref.update({
      liked: true,
      saved: true,
      reposted: true,
      updatedAt: pastDate(500),
    })
  );

  // Cross-user denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("interactions")
      .doc("demo_sea")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("interactions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("interactions")
      .doc("demo_sea")
      .delete()
  );

  await assertSucceeds(ref.delete());
});

// --- 4. /publicProfiles/{userId} ---

test("Public profiles: signed-in search/read, owner-only write, no PII or official spoof", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_nabd",
      usernameLower: "alice_nabd",
      displayName: "أليس",
      displayNameLower: "أليس",
      bio: "مرحباً",
      photoUrl: "https://example.com/a.jpg",
      official: false,
      searchTokens: ["ali", "alic", "alice", "alice_nabd"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob can read and run search queries matching NabdFirebaseRepository
  await assertSucceeds(
    bobDb.collection("publicProfiles").doc(ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb
      .collection("publicProfiles")
      .where("searchTokens", "array-contains", "alice")
      .limit(30)
      .get()
  );
  await assertSucceeds(
    bobDb
      .collection("publicProfiles")
      .where("usernameLower", "==", "alice_nabd")
      .limit(2)
      .get()
  );

  // Bob cannot edit or delete Alice's public profile
  await assertFails(
    bobDb.collection("publicProfiles").doc(ALICE_UID).update({
      displayName: "Spoof",
      displayNameLower: "spoof",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("publicProfiles").doc(ALICE_UID).delete()
  );

  // Reject official=true spoof, email PII leak, mismatched usernameLower
  await assertFails(
    bobDb.collection("publicProfiles").doc(BOB_UID).set({
      userId: BOB_UID,
      username: "bob_nabd",
      usernameLower: "bob_nabd",
      displayName: "بوب",
      displayNameLower: "بوب",
      official: true,
      searchTokens: ["bob"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("publicProfiles").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      username: "bob_nabd",
      usernameLower: "bob_nabd",
      displayName: "بوب",
      displayNameLower: "بوب",
      official: false,
      searchTokens: ["bob"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("publicProfiles").doc(BOB_UID).set({
      userId: BOB_UID,
      username: "bob_nabd",
      usernameLower: "other",
      displayName: "بوب",
      displayNameLower: "بوب",
      official: false,
      searchTokens: ["bob"],
      createdAt: created,
      updatedAt: created,
    })
  );
});

// --- 5. /videos/{videoId} and /comments/{commentId} ---

test("Videos: owner-only create/update/delete, signed-in list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("videos").doc("user_vid_1").set({
      ownerId: ALICE_UID,
      title: "غروب البحر",
      authorName: "أليس",
      authorUsername: "alice_nabd",
      sourceType: "FILE",
      localFileName: "user_vid_1.mp4",
      mimeType: "video/mp4",
      likeCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Feed query matching NabdFirebaseRepository.observeCloudVideos
  await assertSucceeds(
    bobDb.collection("videos").orderBy("createdAt", "desc").limit(100).get()
  );
  // Owner query matching deleteAccountCompletely
  await assertSucceeds(
    aliceDb.collection("videos").where("ownerId", "==", ALICE_UID).get()
  );

  // Owner update succeeds; cross-user update/delete fail
  await assertSucceeds(
    aliceDb.collection("videos").doc("user_vid_1").update({
      title: "غروب رائع",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("videos").doc("user_vid_1").update({
      title: "Hacked",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("videos").doc("user_vid_1").delete());

  // Reject extra @DocumentId `id` field
  await assertFails(
    aliceDb.collection("videos").doc("user_vid_2").set({
      id: "user_vid_2",
      ownerId: ALICE_UID,
      title: "Extra ID",
      authorName: "أليس",
      authorUsername: "alice_nabd",
      sourceType: "FILE",
      mimeType: "video/mp4",
      likeCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner create photo with music, description, hashtags, and mentions
  await assertSucceeds(
    aliceDb.collection("videos").doc("photo_1").set({
      ownerId: ALICE_UID,
      title: "صباح القهوة",
      description: "لحظة هادئة #قهوة #سفر مع @bob_nabd",
      hashtags: ["قهوة", "سفر"],
      mentions: ["bob_nabd"],
      authorName: "أليس",
      authorUsername: "alice_nabd",
      mediaType: "PHOTO",
      sourceType: "FILE",
      localFileName: "photo_1.jpg",
      audioSourceType: "FILE",
      audioFileName: "audio_photo_1.mp3",
      audioTitle: "موسيقى صباحية",
      audioMimeType: "audio/mpeg",
      mimeType: "image/jpeg",
      likeCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Linked hashtag query succeeds
  await assertSucceeds(
    bobDb
      .collection("videos")
      .where("hashtags", "array-contains", "سفر")
      .limit(50)
      .get()
  );

  // Owner updates description, hashtags, mentions
  await assertSucceeds(
    aliceDb.collection("videos").doc("photo_1").update({
      title: "صباح هادئ",
      description: "وصف محدث #طبيعة",
      hashtags: ["طبيعة"],
      mentions: ["bob_nabd"],
      updatedAt: pastDate(300),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(aliceDb.collection("videos").doc("user_vid_1").delete());
  await assertSucceeds(aliceDb.collection("videos").doc("photo_1").delete());
});

test("Videos series: multi-part create, owner updateSeriesInfo, invalid partIndex denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("videos").doc("series_ep_1").set({
      ownerId: ALICE_UID,
      title: "حلقة - ج1",
      description: "الجزء الأول",
      authorName: "أليس",
      authorUsername: "alice_nabd",
      mediaType: "VIDEO",
      sourceType: "FILE",
      localFileName: "series_ep_1.mp4",
      mimeType: "video/mp4",
      likeCount: 0,
      seriesId: "series_demo_01",
      seriesTitle: "حلقة",
      partIndex: 1,
      totalParts: 3,
      isSeriesHead: true,
      durationMs: 180000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner can append a new episode & update totalParts on the head video
  await assertSucceeds(
    aliceDb.collection("videos").doc("series_ep_1").update({
      seriesId: "series_demo_01",
      seriesTitle: "حلقة",
      partIndex: 1,
      totalParts: 4,
      isSeriesHead: true,
      updatedAt: pastDate(400),
    })
  );

  // Cross-user cannot tamper with series info
  await assertFails(
    bobDb.collection("videos").doc("series_ep_1").update({
      totalParts: 10,
      updatedAt: pastDate(300),
    })
  );

  // Invalid partIndex (0 or >200) denied
  await assertFails(
    aliceDb.collection("videos").doc("series_bad_0").set({
      ownerId: ALICE_UID,
      title: "Bad Part",
      authorName: "أليس",
      authorUsername: "alice_nabd",
      sourceType: "FILE",
      mimeType: "video/mp4",
      likeCount: 0,
      seriesId: "series_demo_01",
      partIndex: 0,
      totalParts: 3,
      isSeriesHead: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("videos").doc("series_bad_201").set({
      ownerId: ALICE_UID,
      title: "Bad Total",
      authorName: "أليس",
      authorUsername: "alice_nabd",
      sourceType: "FILE",
      mimeType: "video/mp4",
      likeCount: 0,
      seriesId: "series_demo_01",
      partIndex: 1,
      totalParts: 201,
      isSeriesHead: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Comments: signed-in create, immutable (no update), author-only delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const commentRef = aliceDb
    .collection("videos")
    .doc("demo_sea")
    .collection("comments")
    .doc("c_1");

  await assertSucceeds(
    commentRef.set({
      videoId: "demo_sea",
      authorId: ALICE_UID,
      authorName: "أليس",
      authorUsername: "alice_nabd",
      text: "فيديو جميل جداً!",
      createdAt: pastDate(2000),
    })
  );

  await assertSucceeds(
    bobDb
      .collection("videos")
      .doc("demo_sea")
      .collection("comments")
      .orderBy("createdAt", "desc")
      .limit(100)
      .get()
  );

  // No updates allowed on comments
  await assertFails(commentRef.update({ text: "Edited" }));
  // Bob cannot delete Alice's comment
  await assertFails(
    bobDb
      .collection("videos")
      .doc("demo_sea")
      .collection("comments")
      .doc("c_1")
      .delete()
  );
  // Author can delete own comment
  await assertSucceeds(commentRef.delete());
});

// --- 6. /chats/{chatId}, /messages/{messageId}, /calls/{callId} ---

test("Chats & encrypted messages: participant-only isolation & sender-only delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const cId = chatIdFor(ALICE_UID, BOB_UID);
  const participants = [ALICE_UID, BOB_UID].sort();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).set({
      participantIds: participants,
      participantNames: { [ALICE_UID]: "أليس", [BOB_UID]: "بوب" },
      participantUsernames: { [ALICE_UID]: "alice_nabd", [BOB_UID]: "bob_nabd" },
      unreadBy: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Matching participant query succeeds; unfiltered list & non-participant fail
  await assertSucceeds(
    aliceDb
      .collection("chats")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(aliceDb.collection("chats").get());
  await assertFails(charlieDb.collection("chats").doc(cId).get());
  await assertFails(
    charlieDb
      .collection("chats")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );

  // Alice sends AES-256 encrypted message + updates chat summary
  const msgRef = aliceDb
    .collection("chats")
    .doc(cId)
    .collection("messages")
    .doc("m_1");
  await assertSucceeds(
    msgRef.set({
      chatId: cId,
      participantIds: participants,
      senderId: ALICE_UID,
      ciphertext: "BASE64_CIPHERTEXT==",
      iv: "BASE64_IV==",
      messageType: "TEXT",
      encrypted: true,
      createdAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).update({
      lastMessageCiphertext: "BASE64_CIPHERTEXT==",
      lastMessageIv: "BASE64_IV==",
      lastSenderId: ALICE_UID,
      unreadBy: [BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Bob reads messages via participantIds filter; Charlie is blocked
  await assertSucceeds(
    bobDb
      .collection("chats")
      .doc(cId)
      .collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    charlieDb
      .collection("chats")
      .doc(cId)
      .collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("chats").doc(cId).collection("messages").doc("m_1").update({
      ciphertext: "tampered",
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(cId).collection("messages").doc("m_1").delete()
  );
  // Sender Alice can delete own message
  await assertSucceeds(msgRef.delete());
});

test("Call signaling: RINGING create, valid status transitions, terminal status lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const cId = chatIdFor(ALICE_UID, BOB_UID);
  const participants = [ALICE_UID, BOB_UID].sort();
  const created = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).set({
      participantIds: participants,
      createdAt: created,
      updatedAt: created,
    })
  );

  const callRef = aliceDb
    .collection("chats")
    .doc(cId)
    .collection("calls")
    .doc("call_1");

  // Cannot create directly in ACCEPTED state
  await assertFails(
    callRef.set({
      chatId: cId,
      participantIds: participants,
      callerId: ALICE_UID,
      calleeId: BOB_UID,
      callerName: "أليس",
      callType: "VIDEO",
      status: "ACCEPTED",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid RINGING create succeeds
  await assertSucceeds(
    callRef.set({
      chatId: cId,
      participantIds: participants,
      callerId: ALICE_UID,
      calleeId: BOB_UID,
      callerName: "أليس",
      callType: "VIDEO",
      status: "RINGING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Charlie cannot read or accept
  await assertFails(
    charlieDb.collection("chats").doc(cId).collection("calls").doc("call_1").get()
  );
  await assertFails(
    charlieDb
      .collection("chats")
      .doc(cId)
      .collection("calls")
      .doc("call_1")
      .update({ status: "ACCEPTED", updatedAt: pastDate(1000) })
  );

  // Bob accepts, then ends the call
  await assertSucceeds(
    bobDb
      .collection("chats")
      .doc(cId)
      .collection("calls")
      .doc("call_1")
      .update({ status: "ACCEPTED", updatedAt: pastDate(1000) })
  );
  await assertSucceeds(
    bobDb
      .collection("chats")
      .doc(cId)
      .collection("calls")
      .doc("call_1")
      .update({ status: "ENDED", updatedAt: pastDate(500) })
  );

  // Terminal status is locked and cannot be re-opened
  await assertFails(
    aliceDb
      .collection("chats")
      .doc(cId)
      .collection("calls")
      .doc("call_1")
      .update({ status: "RINGING", updatedAt: pastDate(100) })
  );
});

// --- 7. /users/{userId}/blocked/{blockedId} ---

test("Blocked accounts: owner-only create/read/list/delete, no self-block or update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const blockRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("blocked")
    .doc(BOB_UID);

  await assertSucceeds(
    blockRef.set({
      blockedUserId: BOB_UID,
      username: "bob_nabd",
      displayName: "بوب",
      createdAt: pastDate(2000),
    })
  );
  await assertSucceeds(blockRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked").get()
  );

  // Self-block denied
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("blocked")
      .doc(ALICE_UID)
      .set({
        blockedUserId: ALICE_UID,
        username: "alice_nabd",
        displayName: "أليس",
        createdAt: pastDate(1000),
      })
  );

  // Update denied
  await assertFails(blockRef.update({ displayName: "Edited" }));

  // Cross-user read/list/delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("blocked")
      .doc(BOB_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("blocked").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("blocked")
      .doc(BOB_UID)
      .delete()
  );

  // Owner unblock (delete) succeeds
  await assertSucceeds(blockRef.delete());
});

// --- 8. /reports/{reportId} ---

test("Reports: write-only for signed-in users, no spoofed reporter, no read/update/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const repRef = aliceDb.collection("reports").doc("rep_1");

  await assertSucceeds(
    repRef.set({
      reporterId: ALICE_UID,
      targetType: "VIDEO",
      targetId: "user_vid_99",
      targetUserId: BOB_UID,
      reason: "محتوى مسيء أو كراهية",
      note: "تفاصيل إضافية",
      createdAt: pastDate(1500),
    })
  );

  // Spoofed reporterId denied
  await assertFails(
    aliceDb.collection("reports").doc("rep_2").set({
      reporterId: BOB_UID,
      targetType: "USER",
      targetId: CHARLIE_UID,
      reason: "انتحال شخصية",
      createdAt: pastDate(1000),
    })
  );

  // Invalid targetType denied
  await assertFails(
    aliceDb.collection("reports").doc("rep_3").set({
      reporterId: ALICE_UID,
      targetType: "COMMENT",
      targetId: "c_1",
      reason: "سبب آخر",
      createdAt: pastDate(1000),
    })
  );

  // Read/list/update/delete denied even for reporter
  await assertFails(repRef.get());
  await assertFails(aliceDb.collection("reports").get());
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
  await assertFails(repRef.update({ reason: "تعديل" }));
  await assertFails(repRef.delete());
});

// --- 9. /users/{userId}/following/{targetId} ---

test("Following: owner-only create/read/list/delete, supports official @nabd, denies self-follow & update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const followBobRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("following")
    .doc(BOB_UID);
  const followOfficialRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("following")
    .doc("nabd_official");

  await assertSucceeds(
    followBobRef.set({
      targetUserId: BOB_UID,
      username: "bob_nabd",
      displayName: "بوب",
      createdAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    followOfficialRef.set({
      targetUserId: "nabd_official",
      username: "nabd",
      displayName: "نبض",
      createdAt: pastDate(1500),
    })
  );
  await assertSucceeds(followBobRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("following").get()
  );

  // Self-follow denied
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("following")
      .doc(ALICE_UID)
      .set({
        targetUserId: ALICE_UID,
        username: "alice_nabd",
        displayName: "أليس",
        createdAt: pastDate(1000),
      })
  );

  // Update denied
  await assertFails(followBobRef.update({ displayName: "Edited" }));

  // Cross-user read/list/delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("following")
      .doc(BOB_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("following").get()
  );
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(
    charlieDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("following")
      .doc(BOB_UID)
      .delete()
  );

  // Owner unfollow (delete) succeeds
  await assertSucceeds(followBobRef.delete());
  await assertSucceeds(followOfficialRef.delete());
});

// --- 10. /users/{userId}/notifications/{notifId} ---

test("Notifications: cross-user create for valid actor, recipient-only read/list/mark-read/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const notifRef = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("notifications")
    .doc("n_like_1");

  // Bob notifies Alice about a LIKE
  await assertSucceeds(
    notifRef.set({
      recipientId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "بوب",
      actorUsername: "bob_nabd",
      type: "LIKE",
      videoId: "vid_1",
      videoTitle: "غروب البحر",
      read: false,
      createdAt: pastDate(1500),
    })
  );

  // Self-notification denied
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notifications")
      .doc("n_self")
      .set({
        recipientId: ALICE_UID,
        actorId: ALICE_UID,
        actorName: "أليس",
        type: "LIKE",
        read: false,
        createdAt: pastDate(1000),
      })
  );

  // Spoofed actorId denied
  await assertFails(
    charlieDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notifications")
      .doc("n_spoof")
      .set({
        recipientId: ALICE_UID,
        actorId: BOB_UID,
        actorName: "بوب",
        type: "FOLLOW",
        read: false,
        createdAt: pastDate(1000),
      })
  );

  // Cannot create already-read notification
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notifications")
      .doc("n_read")
      .set({
        recipientId: ALICE_UID,
        actorId: BOB_UID,
        actorName: "بوب",
        type: "FOLLOW",
        read: true,
        createdAt: pastDate(1000),
      })
  );

  // Alice can read, list, mark read, and delete her notifications
  const aliceNotifRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("notifications")
    .doc("n_like_1");
  await assertSucceeds(aliceNotifRef.get());
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notifications")
      .orderBy("createdAt", "desc")
      .limit(50)
      .get()
  );
  await assertSucceeds(aliceNotifRef.update({ read: true }));

  // Bob & Charlie cannot read or mark Alice's notification
  await assertFails(notifRef.get());
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).collection("notifications").get());
  await assertFails(notifRef.update({ read: true }));

  await assertSucceeds(aliceNotifRef.delete());
});

// --- 11. /supportTickets/{ticketId} ---

test("Support tickets: write-only for signed-in users with strict schema validation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const validTicket = {
    userId: ALICE_UID,
    displayName: "أليس",
    userEmail: "alice@example.com",
    category: "مشكلة تقنية",
    message: "لا يعمل الصوت عند تشغيل بعض المقاطع القصيرة.",
    status: "OPEN",
    createdAt: pastDate(1000),
  };

  // Unauthenticated denied
  await assertFails(
    unauthDb.collection("supportTickets").doc("t_unauth").set(validTicket)
  );

  // Valid create succeeds
  const ticketRef = aliceDb.collection("supportTickets").doc("t_1");
  await assertSucceeds(ticketRef.set(validTicket));

  // Spoofed userId denied
  await assertFails(
    aliceDb.collection("supportTickets").doc("t_spoof").set({
      ...validTicket,
      userId: BOB_UID,
    })
  );

  // Message too short (<5 chars) denied
  await assertFails(
    aliceDb.collection("supportTickets").doc("t_short").set({
      ...validTicket,
      message: "هلا",
    })
  );

  // Non-OPEN status denied
  await assertFails(
    aliceDb.collection("supportTickets").doc("t_status").set({
      ...validTicket,
      status: "RESOLVED",
    })
  );

  // Read/list/update/delete denied even for ticket owner
  await assertFails(ticketRef.get());
  await assertFails(aliceDb.collection("supportTickets").get());
  await assertFails(bobDb.collection("supportTickets").doc("t_1").get());
  await assertFails(ticketRef.update({ status: "CLOSED" }));
  await assertFails(ticketRef.delete());
});

// --- 12. Custom Avatar photoUrl validation ---

test("Avatar photoUrl: compact base64 JPEG data URI allowed, oversized or unsafe URI denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(8000);
  const basePrivate = {
    userId: ALICE_UID,
    displayName: "أليس",
    username: "alice_nabd",
    bio: "",
    autoScrollEnabled: false,
    notificationsEnabled: true,
    createdAt: created,
    updatedAt: created,
  };
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(basePrivate));

  // Valid compact JPEG data URI succeeds
  const validDataUri = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/";
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      photoUrl: validDataUri,
      updatedAt: pastDate(1000),
    })
  );

  // Removing photoUrl (empty string) succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      photoUrl: "",
      updatedAt: pastDate(900),
    })
  );

  // Invalid scheme denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      photoUrl: "javascript:alert(1)",
      updatedAt: pastDate(800),
    })
  );

  // Oversized data URI (>40000 chars) denied
  const hugeDataUri = "data:image/jpeg;base64," + "A".repeat(40050);
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      photoUrl: hugeDataUri,
      updatedAt: pastDate(700),
    })
  );
});

// --- 13. Encrypted Chat IMAGE messages ---

test("Chat IMAGE messages: large compressed encrypted image payload allowed up to 550KB, text capped at 4KB", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cId = `${ALICE_UID}_${BOB_UID}`;
  const participants = [ALICE_UID, BOB_UID].sort();
  const created = pastDate(9000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).set({
      participantIds: participants,
      participantNames: { [ALICE_UID]: "أليس", [BOB_UID]: "بوب" },
      participantUsernames: { [ALICE_UID]: "alice_nabd", [BOB_UID]: "bob_nabd" },
      unreadBy: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Compressed encrypted image (e.g., 120KB ciphertext) succeeds
  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).collection("messages").doc("m_img_1").set({
      chatId: cId,
      participantIds: participants,
      senderId: ALICE_UID,
      ciphertext: "IMG_CIPHER_" + "A".repeat(120000),
      iv: "BASE64_IV==",
      messageType: "IMAGE",
      encrypted: true,
      createdAt: pastDate(2000),
    })
  );

  // Oversized IMAGE (>550KB) denied
  await assertFails(
    aliceDb.collection("chats").doc(cId).collection("messages").doc("m_img_huge").set({
      chatId: cId,
      participantIds: participants,
      senderId: ALICE_UID,
      ciphertext: "A".repeat(550050),
      iv: "BASE64_IV==",
      messageType: "IMAGE",
      encrypted: true,
      createdAt: pastDate(1500),
    })
  );

  // TEXT message > 4KB still denied
  await assertFails(
    aliceDb.collection("chats").doc(cId).collection("messages").doc("m_txt_huge").set({
      chatId: cId,
      participantIds: participants,
      senderId: ALICE_UID,
      ciphertext: "A".repeat(4100),
      iv: "BASE64_IV==",
      messageType: "TEXT",
      encrypted: true,
      createdAt: pastDate(1200),
    })
  );
});

// --- 14. /accountStats/{targetId}/followers/{followerId} ---

test("AccountStats followers: signed-in count read, UID-matched follow/unfollow for @nabd & users, anti-spoof", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceFollowsNabd = aliceDb
    .collection("accountStats")
    .doc("nabd_official")
    .collection("followers")
    .doc(ALICE_UID);

  // Alice follows @nabd
  await assertSucceeds(
    aliceFollowsNabd.set({
      followerId: ALICE_UID,
      createdAt: pastDate(2000),
    })
  );

  // Bob follows @nabd
  await assertSucceeds(
    bobDb
      .collection("accountStats")
      .doc("nabd_official")
      .collection("followers")
      .doc(BOB_UID)
      .set({
        followerId: BOB_UID,
        createdAt: pastDate(1500),
      })
  );

  // Any signed-in user can list follower docs to get live count; unauthenticated denied
  await assertSucceeds(
    aliceDb.collection("accountStats").doc("nabd_official").collection("followers").get()
  );
  await assertFails(
    unauthDb.collection("accountStats").doc("nabd_official").collection("followers").get()
  );

  // Self-follow denied
  await assertFails(
    aliceDb
      .collection("accountStats")
      .doc(ALICE_UID)
      .collection("followers")
      .doc(ALICE_UID)
      .set({
        followerId: ALICE_UID,
        createdAt: pastDate(1000),
      })
  );

  // Spoofing another user's follow/delete denied
  await assertFails(
    bobDb
      .collection("accountStats")
      .doc("nabd_official")
      .collection("followers")
      .doc("fake_uid_999")
      .set({
        followerId: "fake_uid_999",
        createdAt: pastDate(1000),
      })
  );
  await assertFails(
    bobDb
      .collection("accountStats")
      .doc("nabd_official")
      .collection("followers")
      .doc(ALICE_UID)
      .delete()
  );

  // Alice unfollows @nabd
  await assertSucceeds(aliceFollowsNabd.delete());
});

// --- 15. Turn 12: blockedChats, acceptedBy, TIMED_IMAGE, VOICE, WebRTC signals, chat cleanup ---

test("BlockedChats: owner-only chat block separate from full account block", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("blockedChats").doc(BOB_UID);

  await assertSucceeds(
    ref.set({
      blockedUserId: BOB_UID,
      username: "bob",
      displayName: "Bob",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(ref.get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blockedChats").doc(BOB_UID).get());
  await assertSucceeds(ref.delete());
});

test("TimedImage & Voice & AcceptedBy & Signals & Chat Cleanup", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext("eve_uid").firestore();

  const cId = "turn12_chat_1";
  const participants = [ALICE_UID, BOB_UID];

  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).set({
      participantIds: participants,
      acceptedBy: [ALICE_UID],
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Bob accepts message request
  await assertSucceeds(
    bobDb.collection("chats").doc(cId).update({
      acceptedBy: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(4500),
    })
  );

  // Alice sends TIMED_IMAGE
  const timedRef = aliceDb.collection("chats").doc(cId).collection("messages").doc("m_timed_1");
  await assertSucceeds(
    timedRef.set({
      chatId: cId,
      participantIds: participants,
      senderId: ALICE_UID,
      ciphertext: "ENCRYPTED_PHOTO_BYTES",
      iv: "BASE64_IV==",
      messageType: "TIMED_IMAGE",
      encrypted: true,
      expiresAfterSec: 10,
      openedAtMs: 0,
      openedBy: "",
      expired: false,
      createdAt: pastDate(4000),
    })
  );

  // Bob marks timed image opened, then expires & deletes it
  const bobTimedRef = bobDb.collection("chats").doc(cId).collection("messages").doc("m_timed_1");
  await assertSucceeds(
    bobTimedRef.update({
      openedAtMs: Date.now() - 1000,
      openedBy: BOB_UID,
    })
  );
  await assertSucceeds(
    bobTimedRef.update({
      expired: true,
      ciphertext: "EXPIRED",
      iv: "EXPIRED",
    })
  );
  await assertFails(
    eveDb.collection("chats").doc(cId).collection("messages").doc("m_timed_1").delete()
  );
  await assertSucceeds(bobTimedRef.delete());

  // Alice sends VOICE note
  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).collection("messages").doc("m_voice_1").set({
      chatId: cId,
      participantIds: participants,
      senderId: ALICE_UID,
      ciphertext: "BASE64_AUDIO_AAC_BYTES",
      iv: "BASE64_IV==",
      messageType: "VOICE",
      encrypted: true,
      durationMs: 4200,
      createdAt: pastDate(3000),
    })
  );

  // WebRTC SDP / ICE signaling
  const callId = "call_rtc_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(cId).collection("calls").doc(callId).set({
      chatId: cId,
      participantIds: participants,
      callerId: ALICE_UID,
      calleeId: BOB_UID,
      callerName: "Alice",
      callType: "VIDEO",
      status: "RINGING",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  const sigRef = aliceDb
    .collection("chats").doc(cId)
    .collection("calls").doc(callId)
    .collection("signals").doc("sig_offer_1");
  await assertSucceeds(
    sigRef.set({
      chatId: cId,
      callId,
      participantIds: participants,
      senderId: ALICE_UID,
      signalType: "OFFER",
      payload: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: pastDate(1900),
    })
  );
  await assertSucceeds(
    bobDb
      .collection("chats").doc(cId)
      .collection("calls").doc(callId)
      .collection("signals")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    eveDb
      .collection("chats").doc(cId)
      .collection("calls").doc(callId)
      .collection("signals").doc("sig_offer_1")
      .get()
  );
  await assertFails(
    eveDb
      .collection("chats").doc(cId)
      .collection("calls").doc(callId)
      .collection("signals")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );

  // Delete parent chat first, then peer can clean up remaining voice message
  await assertSucceeds(aliceDb.collection("chats").doc(cId).delete());
  await assertSucceeds(
    bobDb.collection("chats").doc(cId).collection("messages").doc("m_voice_1").delete()
  );
});

// --- 16. Admin Dashboard RBAC via Custom Claims ---

test("RBAC: reports triage restricted to Moderator/Admin/SuperAdmin, blocked for Support & users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const supportDb = testEnv.authenticatedContext("sup_1", { role: "SUPPORT" }).firestore();
  const modDb = testEnv.authenticatedContext("mod_1", { role: "MODERATOR" }).firestore();
  const adminDb = testEnv.authenticatedContext("adm_1", { role: "ADMIN" }).firestore();
  const superDb = testEnv.authenticatedContext("super_1", { role: "SUPER_ADMIN" }).firestore();

  const repId = "rep_rbac_1";
  await assertSucceeds(
    aliceDb.collection("reports").doc(repId).set({
      reporterId: ALICE_UID,
      targetType: "VIDEO",
      targetId: "vid_rbac_1",
      targetUserId: BOB_UID,
      reason: "محتوى مخالف",
      note: "يرجى المراجعة",
      createdAt: pastDate(5000),
    })
  );

  // Regular user & SUPPORT cannot read or update reports
  await assertFails(aliceDb.collection("reports").get());
  await assertFails(supportDb.collection("reports").get());
  await assertFails(
    supportDb.collection("reports").doc(repId).update({
      status: "IN_REVIEW",
      reviewedBy: "sup_1",
      reviewedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // MODERATOR can read, list, and triage reports, cannot delete
  await assertSucceeds(modDb.collection("reports").get());
  await assertSucceeds(
    modDb.collection("reports").doc(repId).update({
      status: "IN_REVIEW",
      reviewedBy: "mod_1",
      reviewedByEmail: "mod@nabd.app",
      reviewedAt: pastDate(1000),
      resolutionNote: "تم استلام البلاغ",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(modDb.collection("reports").doc(repId).delete());

  // ADMIN can update, cannot delete reports
  await assertSucceeds(
    adminDb.collection("reports").doc(repId).update({
      status: "RESOLVED",
      reviewedBy: "adm_1",
      reviewedAt: pastDate(500),
      actionTaken: "HIDDEN_VIDEO",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(adminDb.collection("reports").doc(repId).delete());

  // SUPER_ADMIN can delete
  await assertSucceeds(superDb.collection("reports").doc(repId).delete());
});

test("RBAC: supportTickets & replies restricted to Support/Admin/SuperAdmin, blocked for Moderator & users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const modDb = testEnv.authenticatedContext("mod_1", { role: "MODERATOR" }).firestore();
  const supportDb = testEnv.authenticatedContext("sup_1", { role: "SUPPORT" }).firestore();
  const adminDb = testEnv.authenticatedContext("adm_1", { role: "ADMIN" }).firestore();
  const superDb = testEnv.authenticatedContext("super_1", { role: "SUPER_ADMIN" }).firestore();

  const tid = "sup_rbac_1";
  await assertSucceeds(
    aliceDb.collection("supportTickets").doc(tid).set({
      userId: ALICE_UID,
      displayName: "أليس",
      userEmail: "alice@example.com",
      category: "الحساب",
      message: "أحتاج مساعدة في استعادة الإعدادات.",
      status: "OPEN",
      createdAt: pastDate(5000),
    })
  );

  // Regular user & MODERATOR cannot read support tickets
  await assertFails(aliceDb.collection("supportTickets").get());
  await assertFails(modDb.collection("supportTickets").get());

  // SUPPORT can read, update status/priority, and post immutable reply
  await assertSucceeds(supportDb.collection("supportTickets").get());
  await assertSucceeds(
    supportDb.collection("supportTickets").doc(tid).update({
      status: "IN_PROGRESS",
      priority: "HIGH",
      assignedTo: "sup_1",
      assignedToEmail: "support@nabd.app",
      lastReplyAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  const replyRef = supportDb.collection("supportTickets").doc(tid).collection("replies").doc("r_1");
  await assertSucceeds(
    replyRef.set({
      senderId: "sup_1",
      senderName: "فريق الدعم",
      senderRole: "SUPPORT",
      body: "تمت متابعة طلبك وسيتم حله قريباً.",
      internalNote: false,
      createdAt: pastDate(1000),
    })
  );
  // Spoofed senderRole denied
  await assertFails(
    supportDb.collection("supportTickets").doc(tid).collection("replies").doc("r_spoof").set({
      senderId: "sup_1",
      senderRole: "SUPER_ADMIN",
      body: "انتحال صلاحية",
      createdAt: pastDate(900),
    })
  );
  // Reply is immutable
  await assertFails(replyRef.update({ body: "تم التعديل" }));
  await assertFails(replyRef.delete());

  // ADMIN can close, only SUPER_ADMIN can delete ticket
  await assertSucceeds(
    adminDb.collection("supportTickets").doc(tid).update({
      status: "CLOSED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(adminDb.collection("supportTickets").doc(tid).delete());
  await assertSucceeds(superDb.collection("supportTickets").doc(tid).delete());
});

test("RBAC: users moderation, videos moderation, chats privacy, adminUsers locked, auditLogs append-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const supportDb = testEnv.authenticatedContext("sup_1", { role: "SUPPORT" }).firestore();
  const modDb = testEnv.authenticatedContext("mod_1", { role: "MODERATOR" }).firestore();
  const adminDb = testEnv.authenticatedContext("adm_1", { role: "ADMIN" }).firestore();
  const superDb = testEnv.authenticatedContext("super_1", { role: "SUPER_ADMIN" }).firestore();
  const created = pastDate(10000);

  // Alice creates private profile + video + chat
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "أليس",
      username: "alice_nabd",
      autoScrollEnabled: false,
      notificationsEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_mod_1").set({
      ownerId: ALICE_UID,
      title: "تجربة",
      description: "وصف الفيديو",
      authorName: "أليس",
      authorUsername: "alice_nabd",
      sourceType: "FILE",
      mimeType: "video/mp4",
      likeCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("priv_chat_1").set({
      participantIds: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Even SUPER_ADMIN CANNOT read private E2E chats
  await assertFails(superDb.collection("chats").doc("priv_chat_1").get());
  await assertFails(superDb.collection("chats").get());

  // User cannot self-modify accountStatus or moderationStatus
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("videos").doc("vid_mod_1").update({
      moderationStatus: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );

  // SUPPORT & MODERATOR cannot list or disable /users
  await assertFails(supportDb.collection("users").get());
  await assertFails(modDb.collection("users").get());
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "DISABLED",
      disabledReason: "مخالفة السياسة",
      moderatedBy: "adm_1",
      moderatedAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );
  // ADMIN cannot delete /users, SUPER_ADMIN can
  await assertFails(adminDb.collection("users").doc(ALICE_UID).delete());

  // MODERATOR can hide/restore videos, cannot delete them
  await assertSucceeds(
    modDb.collection("videos").doc("vid_mod_1").update({
      moderationStatus: "HIDDEN",
      moderationNote: "قيد المراجعة",
      moderatedBy: "mod_1",
      moderatedAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );
  await assertFails(modDb.collection("videos").doc("vid_mod_1").delete());
  await assertSucceeds(adminDb.collection("videos").doc("vid_mod_1").delete());

  // adminUsers: client writes strictly denied even for SUPER_ADMIN
  await assertFails(
    superDb.collection("adminUsers").doc("new_adm").set({
      uid: "new_adm",
      role: "ADMIN",
    })
  );
  await assertSucceeds(superDb.collection("adminUsers").get());
  await assertFails(adminDb.collection("adminUsers").get());
  await assertFails(aliceDb.collection("adminUsers").get());

  // auditLogs: append-only for staff, readable only by Admin/SuperAdmin
  const logRef = modDb.collection("auditLogs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      actorUid: "mod_1",
      actorEmail: "mod@nabd.app",
      actorRole: "MODERATOR",
      action: "VIDEO_HIDE",
      targetType: "VIDEO",
      targetId: "vid_mod_1",
      details: "إخفاء مؤقت",
      result: "SUCCESS",
      createdAt: pastDate(300),
    })
  );
  await assertFails(modDb.collection("auditLogs").get());
  await assertFails(aliceDb.collection("auditLogs").get());
  await assertSucceeds(adminDb.collection("auditLogs").get());
  await assertFails(superDb.collection("auditLogs").doc("log_1").update({ details: "tampered" }));
  await assertFails(superDb.collection("auditLogs").doc("log_1").delete());
  await assertSucceeds(superDb.collection("users").doc(ALICE_UID).delete());
});

// --- 17. /stories/{storyId} 24h Ephemeral Stories ---

test("Stories: signed-in read/list, owner create/delete, immutable, anti-spoof & unauth denial", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const modDb = testEnv.authenticatedContext("mod_1", { role: "MODERATOR" }).firestore();
  const expiresAt = Date.now() + 24 * 60 * 60 * 1000;

  await assertFails(unauthDb.collection("stories").get());

  const validStory = {
    ownerId: ALICE_UID,
    authorName: "أليس",
    authorUsername: "alice_nabd",
    mediaType: "PHOTO",
    sourceType: "FILE",
    localFileName: "story_1.jpg",
    inlineDataUri: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
    mimeType: "image/jpeg",
    caption: "لحظة جميلة",
    expiresAtMs: expiresAt,
    createdAt: pastDate(1000),
  };

  await assertSucceeds(aliceDb.collection("stories").doc("story_1").set(validStory));
  await assertSucceeds(bobDb.collection("stories").orderBy("createdAt", "desc").limit(100).get());
  await assertSucceeds(bobDb.collection("stories").doc("story_1").get());

  // Spoofed ownerId denied
  await assertFails(
    bobDb.collection("stories").doc("story_spoof").set({
      ...validStory,
      ownerId: ALICE_UID,
    })
  );

  // Updates denied (stories are immutable)
  await assertFails(
    aliceDb.collection("stories").doc("story_1").update({ caption: "edited" })
  );

  // Cross-user delete denied
  await assertFails(bobDb.collection("stories").doc("story_1").delete());

  // Invalid inlineDataUri scheme denied
  await assertFails(
    aliceDb.collection("stories").doc("story_bad").set({
      ...validStory,
      inlineDataUri: "javascript:alert(1)",
    })
  );

  // Owner delete succeeds; Moderator can remove violating story
  await assertSucceeds(aliceDb.collection("stories").doc("story_1").delete());
  await assertSucceeds(aliceDb.collection("stories").doc("story_2").set(validStory));
  await assertSucceeds(modDb.collection("stories").doc("story_2").delete());
});

// --- 18. Followers Removal & Public Following Mirror ---

test("Followers & Following: public following mirror, remove follower by profile owner, deny third party", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastDate(5000);

  // Bob follows Alice -> creates private following doc, Alice's followers doc, Bob's public following mirror
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).set({
      targetUserId: ALICE_UID,
      username: "alice_nabd",
      displayName: "Alice",
      createdAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("accountStats").doc(ALICE_UID).collection("followers").doc(BOB_UID).set({
      followerId: BOB_UID,
      createdAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("accountStats").doc(BOB_UID).collection("following").doc(ALICE_UID).set({
      targetUserId: ALICE_UID,
      createdAt: created,
    })
  );

  // Self-follow and unauthenticated reads on public following mirror denied
  await assertFails(
    aliceDb.collection("accountStats").doc(ALICE_UID).collection("following").doc(ALICE_UID).set({
      targetUserId: ALICE_UID,
      createdAt: created,
    })
  );
  await assertFails(unauthDb.collection("accountStats").doc(BOB_UID).collection("following").get());

  // Any signed-in user (including Charlie) can read/list Bob's public following mirror
  await assertSucceeds(charlieDb.collection("accountStats").doc(BOB_UID).collection("following").get());
  await assertSucceeds(charlieDb.collection("accountStats").doc(BOB_UID).collection("following").doc(ALICE_UID).get());

  // Updates on public following mirror denied
  await assertFails(
    bobDb.collection("accountStats").doc(BOB_UID).collection("following").doc(ALICE_UID).update({
      targetUserId: CHARLIE_UID,
    })
  );

  // Third party (Charlie) CANNOT remove Bob from Alice's followers or Bob's following lists
  await assertFails(
    charlieDb.collection("accountStats").doc(ALICE_UID).collection("followers").doc(BOB_UID).delete()
  );
  await assertFails(
    charlieDb.collection("accountStats").doc(BOB_UID).collection("following").doc(ALICE_UID).delete()
  );
  await assertFails(
    charlieDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).delete()
  );

  // Target user (Alice) CAN remove Bob as her follower across all three documents
  await assertSucceeds(
    aliceDb.collection("accountStats").doc(ALICE_UID).collection("followers").doc(BOB_UID).delete()
  );
  await assertSucceeds(
    aliceDb.collection("accountStats").doc(BOB_UID).collection("following").doc(ALICE_UID).delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).delete()
  );
});

// --- Threaded Comment Replies ---

test("Comments: threaded replies allowed with valid optional fields, invalid rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_reply_test").collection("comments").doc("c_root").set({
      videoId: "vid_reply_test",
      authorId: ALICE_UID,
      authorName: "أليس",
      authorUsername: "alice_nabd",
      text: "تعليق رئيسي رائع",
      createdAt: created,
    })
  );

  // Valid reply
  await assertSucceeds(
    bobDb.collection("videos").doc("vid_reply_test").collection("comments").doc("c_reply_1").set({
      videoId: "vid_reply_test",
      authorId: BOB_UID,
      authorName: "بوب",
      authorUsername: "bob_nabd",
      parentCommentId: "c_root",
      replyToName: "أليس",
      replyToUsername: "alice_nabd",
      text: "شكراً على المشاركة الجميلة!",
      createdAt: pastDate(3000),
    })
  );

  // Spoofed authorId rejected
  await assertFails(
    bobDb.collection("videos").doc("vid_reply_test").collection("comments").doc("c_reply_spoof").set({
      videoId: "vid_reply_test",
      authorId: ALICE_UID,
      authorName: "أليس",
      parentCommentId: "c_root",
      replyToName: "أليس",
      text: "انتحال",
      createdAt: pastDate(2000),
    })
  );

  // Oversized replyToName rejected (> 40 chars)
  await assertFails(
    bobDb.collection("videos").doc("vid_reply_test").collection("comments").doc("c_reply_long").set({
      videoId: "vid_reply_test",
      authorId: BOB_UID,
      authorName: "بوب",
      parentCommentId: "c_root",
      replyToName: "أ".repeat(45),
      text: "رد طويل الاسم",
      createdAt: pastDate(2000),
    })
  );
});

// --- Cloud Sounds Library (/sounds/{soundId}) ---

test("Cloud sounds library: signed-in browse, owner create/rename/delete, useCount +1 only, invalid URIs denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(4000);
  const validAudioUri = "data:audio/mp4;base64,AAAAIGZ0eXBNNEEg";

  await assertFails(unauthDb.collection("sounds").get());
  await assertFails(unauthDb.collection("sounds").doc("snd_1").get());

  // Spoofed ownerId denied
  await assertFails(
    bobDb.collection("sounds").doc("snd_spoof").set({
      title: "صوت منتحل",
      ownerId: ALICE_UID,
      creatorName: "أليس",
      creatorUsername: "alice_nabd",
      audioDataUri: validAudioUri,
      mimeType: "audio/mp4",
      durationMs: 12000,
      useCount: 0,
      createdAt: created,
    })
  );

  // Non-zero initial useCount denied
  await assertFails(
    aliceDb.collection("sounds").doc("snd_bad_count").set({
      title: "صوت بعداد مزور",
      ownerId: ALICE_UID,
      creatorName: "أليس",
      creatorUsername: "alice_nabd",
      audioDataUri: validAudioUri,
      mimeType: "audio/mp4",
      durationMs: 12000,
      useCount: 5,
      createdAt: created,
    })
  );

  // Invalid audio URI scheme denied
  await assertFails(
    aliceDb.collection("sounds").doc("snd_bad_uri").set({
      title: "صوت برابط خاطئ",
      ownerId: ALICE_UID,
      creatorName: "أليس",
      creatorUsername: "alice_nabd",
      audioDataUri: "https://example.com/audio.mp3",
      mimeType: "audio/mp4",
      durationMs: 12000,
      useCount: 0,
      createdAt: created,
    })
  );

  // Valid create by Alice
  await assertSucceeds(
    aliceDb.collection("sounds").doc("snd_1").set({
      title: "الصوت الأصلي - أليس",
      ownerId: ALICE_UID,
      creatorName: "أليس",
      creatorUsername: "alice_nabd",
      sourceVideoId: "vid_123",
      sourceVideoTitle: "رحلة البحر",
      audioDataUri: validAudioUri,
      mimeType: "audio/mp4",
      durationMs: 15000,
      useCount: 0,
      createdAt: created,
    })
  );

  // Signed-in Bob can list & read
  await assertSucceeds(bobDb.collection("sounds").get());
  await assertSucceeds(bobDb.collection("sounds").doc("snd_1").get());

  // Bob can increment useCount by exactly +1
  await assertSucceeds(bobDb.collection("sounds").doc("snd_1").update({ useCount: 1 }));

  // Bob cannot jump useCount by >1 or rename title or delete Alice's sound
  await assertFails(bobDb.collection("sounds").doc("snd_1").update({ useCount: 10 }));
  await assertFails(bobDb.collection("sounds").doc("snd_1").update({ title: "اختراق" }));
  await assertFails(bobDb.collection("sounds").doc("snd_1").delete());

  // Owner Alice can rename title and delete
  await assertSucceeds(aliceDb.collection("sounds").doc("snd_1").update({ title: "إيقاع البحر" }));
  await assertSucceeds(aliceDb.collection("sounds").doc("snd_1").delete());
});








