#!/usr/bin/env node
/**
 * One-time local bootstrap script to grant SUPER_ADMIN Custom Claim + /adminUsers/{uid}
 * to the initial owner account (e.g. mohammed.sh.raheem@gmail.com) in project gen-lang-client-0223173263.
 *
 * SECURITY:
 * - Run ONLY on a trusted local machine using GOOGLE_APPLICATION_CREDENTIALS pointing to a
 *   downloaded Firebase Admin Service Account JSON file.
 * - NEVER commit the Service Account JSON to Git or expose it to browsers.
 *
 * Usage:
 *   GOOGLE_APPLICATION_CREDENTIALS=./service-account.json node scripts/bootstrap-super-admin.mjs mohammed.sh.raheem@gmail.com
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const admin = require("../functions/node_modules/firebase-admin");

const DATABASE_ID = "ai-studio-android-ceab951b-98b0-4a4a-a393-e4c9e255220d";
const targetEmail = (process.argv[2] || "").trim().toLowerCase();

if (!targetEmail || !targetEmail.includes("@")) {
  console.error("Usage: GOOGLE_APPLICATION_CREDENTIALS=./service-account.json node scripts/bootstrap-super-admin.mjs <email>");
  process.exit(1);
}

if (!process.env.GOOGLE_APPLICATION_CREDENTIALS) {
  console.error("Error: Set GOOGLE_APPLICATION_CREDENTIALS to your local Service Account JSON path.");
  process.exit(1);
}

admin.initializeApp();
const auth = admin.auth();
const db = admin.firestore();
// Target the named Enterprise database used by NABD Android (not default).
db.settings({ databaseId: DATABASE_ID });

async function main() {
  const user = await auth.getUserByEmail(targetEmail);
  const existingClaims = user.customClaims || {};
  await auth.setCustomUserClaims(user.uid, { ...existingClaims, role: "SUPER_ADMIN" });
  await auth.revokeRefreshTokens(user.uid);

  await db.collection("adminUsers").doc(user.uid).set(
    {
      uid: user.uid,
      email: user.email || targetEmail,
      displayName: user.displayName || "",
      role: "SUPER_ADMIN",
      grantedBy: "bootstrap-script",
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await db.collection("auditLogs").add({
    actorUid: user.uid,
    actorEmail: user.email || targetEmail,
    actorRole: "SUPER_ADMIN",
    action: "BOOTSTRAP_SUPER_ADMIN",
    targetType: "ADMIN_USER",
    targetId: user.uid,
    details: "Initial SUPER_ADMIN custom claim assigned via local trusted script",
    result: "SUCCESS",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  console.log(`SUCCESS: Assigned SUPER_ADMIN to ${user.email} (UID: ${user.uid}) on DB ${DATABASE_ID}`);
  console.log("Ask the user to sign out and sign back in to refresh their ID token claims.");
}

main().catch((err) => {
  console.error("FAILED:", err.message);
  process.exit(1);
});
