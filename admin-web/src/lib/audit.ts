import { collection, doc, serverTimestamp, setDoc } from "firebase/firestore";
import { requireDb } from "./firebase";
import type { AuthenticatedAdmin } from "../types/admin";

interface AuditParams {
  admin: AuthenticatedAdmin;
  action: string;
  targetType: string;
  targetId: string;
  details?: string;
  result?: "SUCCESS" | "FAILURE";
}

export async function logAuditEvent({
  admin,
  action,
  targetType,
  targetId,
  details,
  result = "SUCCESS",
}: AuditParams): Promise<void> {
  try {
    const db = requireDb();
    const ref = doc(collection(db, "auditLogs"));
    const payload: Record<string, unknown> = {
      actorUid: admin.uid,
      actorRole: admin.role,
      action: action.slice(0, 80),
      targetType: targetType.slice(0, 40),
      targetId: targetId.slice(0, 128),
      result,
      createdAt: serverTimestamp(),
    };
    if (admin.email) payload.actorEmail = admin.email.slice(0, 320);
    if (details && details.trim()) payload.details = details.trim().slice(0, 500);
    await setDoc(ref, payload);
  } catch (err) {
    // Audit logging failures should be surfaced cleanly in console without leaking credentials
    console.warn("Audit log write skipped:", err instanceof Error ? err.message : "unknown error");
  }
}
