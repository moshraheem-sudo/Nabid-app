import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

const DATABASE_ID =
  process.env.NABD_FIRESTORE_DATABASE_ID ||
  "ai-studio-android-ceab951b-98b0-4a4a-a393-e4c9e255220d";

const REGION = process.env.NABD_FUNCTIONS_REGION || "europe-west1";

const VALID_ROLES = ["SUPER_ADMIN", "ADMIN", "MODERATOR", "SUPPORT"] as const;
type AdminRole = (typeof VALID_ROLES)[number];

initializeApp();
const db = getFirestore(DATABASE_ID);
const auth = getAuth();

function requireRole(
  authContext: { uid: string; token: Record<string, unknown> } | undefined,
  allowed: AdminRole[]
): { uid: string; email: string; role: AdminRole } {
  if (!authContext?.uid) {
    throw new HttpsError("unauthenticated", "يجب تسجيل الدخول أولاً.");
  }
  const role = authContext.token.role;
  if (typeof role !== "string" || !(allowed as string[]).includes(role)) {
    throw new HttpsError("permission-denied", "ليس لديك صلاحية تنفيذ هذا الإجراء الإداري.");
  }
  return {
    uid: authContext.uid,
    email: typeof authContext.token.email === "string" ? authContext.token.email : "",
    role: role as AdminRole,
  };
}

async function writeAudit(params: {
  actorUid: string;
  actorEmail: string;
  actorRole: AdminRole;
  action: string;
  targetType: string;
  targetId: string;
  details: string;
  result: "SUCCESS" | "FAILURE";
}) {
  await db.collection("auditLogs").add({
    ...params,
    details: params.details.slice(0, 500),
    createdAt: FieldValue.serverTimestamp(),
  });
}

/**
 * Assign or revoke an admin role via Firebase Auth Custom Claims (SUPER_ADMIN only).
 */
export const setAdminRole = onCall({ region: REGION }, async (request) => {
  const actor = requireRole(request.auth, ["SUPER_ADMIN"]);
  const rawTarget = String(request.data?.emailOrUid || "").trim();
  const rawRole = String(request.data?.role || "").trim().toUpperCase();

  if (!rawTarget || rawTarget.length > 320) {
    throw new HttpsError("invalid-argument", "أدخل بريداً إلكترونياً أو UID صالحاً.");
  }
  if (rawRole !== "NONE" && !(VALID_ROLES as readonly string[]).includes(rawRole)) {
    throw new HttpsError("invalid-argument", "دور غير صالح.");
  }

  const targetUser = rawTarget.includes("@")
    ? await auth.getUserByEmail(rawTarget)
    : await auth.getUser(rawTarget);

  if (targetUser.uid === actor.uid && rawRole !== "SUPER_ADMIN") {
    throw new HttpsError("failed-precondition", "لا يمكنك إزالة صلاحية المشرف الأعلى من حسابك الحالي.");
  }

  const currentClaims = targetUser.customClaims || {};
  const nextClaims =
    rawRole === "NONE"
      ? { ...currentClaims, role: undefined }
      : { ...currentClaims, role: rawRole };
  if (rawRole === "NONE") delete (nextClaims as Record<string, unknown>).role;

  await auth.setCustomUserClaims(targetUser.uid, nextClaims);
  await auth.revokeRefreshTokens(targetUser.uid);

  const adminDocRef = db.collection("adminUsers").doc(targetUser.uid);
  if (rawRole === "NONE") {
    await adminDocRef.delete();
  } else {
    await adminDocRef.set(
      {
        uid: targetUser.uid,
        email: targetUser.email || "",
        displayName: targetUser.displayName || "",
        role: rawRole,
        grantedBy: actor.uid,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }

  await writeAudit({
    actorUid: actor.uid,
    actorEmail: actor.email,
    actorRole: actor.role,
    action: rawRole === "NONE" ? "ADMIN_ROLE_REVOKE" : "ADMIN_ROLE_SET",
    targetType: "ADMIN_USER",
    targetId: targetUser.uid,
    details: `${targetUser.email || targetUser.uid} -> ${rawRole}`,
    result: "SUCCESS",
  });

  return { ok: true, uid: targetUser.uid, email: targetUser.email || "" };
});

/**
 * Disable/Ban or re-enable a user in Firebase Auth + revoke active refresh tokens + sync Firestore.
 */
export const setUserDisabled = onCall({ region: REGION }, async (request) => {
  const actor = requireRole(request.auth, ["SUPER_ADMIN", "ADMIN"]);
  const uid = String(request.data?.uid || "").trim();
  const disabled = Boolean(request.data?.disabled);
  const rawStatus = String(request.data?.accountStatus || (disabled ? "DISABLED" : "ACTIVE"));
  const accountStatus = ["ACTIVE", "DISABLED", "BANNED"].includes(rawStatus)
    ? rawStatus
    : disabled
      ? "DISABLED"
      : "ACTIVE";
  const reason = String(request.data?.reason || "").trim().slice(0, 300);

  if (!uid || uid.length > 128) {
    throw new HttpsError("invalid-argument", "UID غير صالح.");
  }
  if (uid === actor.uid) {
    throw new HttpsError("failed-precondition", "لا يمكنك تعطيل حسابك الحالي.");
  }

  await auth.updateUser(uid, { disabled });
  if (disabled) {
    await auth.revokeRefreshTokens(uid);
  }

  const userRef = db.collection("users").doc(uid);
  const userSnap = await userRef.get();
  if (userSnap.exists) {
    await userRef.update({
      accountStatus,
      disabledReason: reason,
      moderatedBy: actor.uid,
      moderatedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
  }
  const pubRef = db.collection("publicProfiles").doc(uid);
  if ((await pubRef.get()).exists) {
    await pubRef.update({
      accountStatus,
      updatedAt: FieldValue.serverTimestamp(),
    });
  }

  await writeAudit({
    actorUid: actor.uid,
    actorEmail: actor.email,
    actorRole: actor.role,
    action: `USER_${accountStatus}`,
    targetType: "USER",
    targetId: uid,
    details: reason || `disabled=${disabled}`,
    result: "SUCCESS",
  });

  return { ok: true, uid, disabled, accountStatus };
});

/**
 * Permanently delete a user from Firebase Auth and recursively remove Firestore records (SUPER_ADMIN only).
 */
export const deleteUserCompletely = onCall({ region: REGION }, async (request) => {
  const actor = requireRole(request.auth, ["SUPER_ADMIN"]);
  const uid = String(request.data?.uid || "").trim();

  if (!uid || uid.length > 128) {
    throw new HttpsError("invalid-argument", "UID غير صالح.");
  }
  if (uid === actor.uid) {
    throw new HttpsError("failed-precondition", "لا يمكنك حذف حسابك الإداري الحالي.");
  }

  // Delete user's videos and nested comments
  const videosSnap = await db.collection("videos").where("ownerId", "==", uid).get();
  for (const videoDoc of videosSnap.docs) {
    await db.recursiveDelete(videoDoc.ref);
  }

  // Delete user subcollections and private doc
  await db.recursiveDelete(db.collection("users").doc(uid));

  // Delete public profile & follower mirror
  await db.collection("publicProfiles").doc(uid).delete().catch(() => undefined);
  await db.recursiveDelete(db.collection("accountStats").doc(uid)).catch(() => undefined);

  // Delete adminUsers record if present
  await db.collection("adminUsers").doc(uid).delete().catch(() => undefined);

  // Finally delete Firebase Auth user
  await auth.deleteUser(uid);

  await writeAudit({
    actorUid: actor.uid,
    actorEmail: actor.email,
    actorRole: actor.role,
    action: "USER_DELETE_PERMANENT",
    targetType: "USER",
    targetId: uid,
    details: `removedVideos=${videosSnap.size}`,
    result: "SUCCESS",
  });

  return { ok: true, uid, removedVideos: videosSnap.size };
});

/**
 * Inspect Firebase Auth status (disabled / lastSignInTime / creationTime) for a list of UIDs.
 */
export const getAuthUsersSnapshot = onCall({ region: REGION }, async (request) => {
  requireRole(request.auth, ["SUPER_ADMIN", "ADMIN"]);
  const rawUids = Array.isArray(request.data?.uids) ? request.data.uids : [];
  const uids = rawUids
    .map((x: unknown) => String(x || "").trim())
    .filter((x: string) => x.length > 0 && x.length <= 128)
    .slice(0, 100);

  if (uids.length === 0) return { users: {} };
  const result = await auth.getUsers(uids.map((uid: string) => ({ uid })));
  const users: Record<string, { disabled: boolean; lastSignInTime: string | null; creationTime: string | null }> = {};
  for (const u of result.users) {
    users[u.uid] = {
      disabled: u.disabled,
      lastSignInTime: u.metadata.lastSignInTime || null,
      creationTime: u.metadata.creationTime || null,
    };
  }
  return { users };
});
