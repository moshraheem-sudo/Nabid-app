import { useEffect, useState, useCallback } from "react";
import { collection, getDocs, limit, orderBy, query } from "firebase/firestore";
import { httpsCallable } from "firebase/functions";
import { ShieldPlus, RefreshCw, ScrollText, ShieldCheck } from "lucide-react";
import { functions, requireDb } from "../lib/firebase";
import {
  ALL_ROLES,
  canManageAdmins,
  ROLE_BADGE_COLORS,
  ROLE_DESCRIPTIONS,
  ROLE_LABELS,
} from "../lib/roles";
import { extractFirebaseError, formatDate } from "../lib/format";
import { StatusBadge } from "../components/StatusBadge";
import type {
  AdminRole,
  AdminUserRecord,
  AuditLogRecord,
  AuthenticatedAdmin,
} from "../types/admin";

export function AdminsPage({
  admin,
  onNotify,
}: {
  admin: AuthenticatedAdmin;
  onNotify: (type: "success" | "error" | "info", text: string) => void;
}) {
  const [tab, setTab] = useState<"admins" | "audit">(
    canManageAdmins(admin.role) ? "admins" : "audit"
  );
  const [admins, setAdmins] = useState<AdminUserRecord[]>([]);
  const [logs, setLogs] = useState<AuditLogRecord[]>([]);
  const [loading, setLoading] = useState(true);

  const [targetEmailOrUid, setTargetEmailOrUid] = useState("");
  const [targetRole, setTargetRole] = useState<AdminRole>("MODERATOR");
  const [submitting, setSubmitting] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const db = requireDb();
      if (canManageAdmins(admin.role)) {
        const snap = await getDocs(
          query(collection(db, "adminUsers"), limit(100))
        );
        setAdmins(
          snap.docs.map((d) => ({
            id: d.id,
            ...(d.data() as Omit<AdminUserRecord, "id">),
          }))
        );
      }
      const logsSnap = await getDocs(
        query(collection(db, "auditLogs"), orderBy("createdAt", "desc"), limit(100))
      );
      setLogs(
        logsSnap.docs.map((d) => ({
          id: d.id,
          ...(d.data() as Omit<AuditLogRecord, "id">),
        }))
      );
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
    } finally {
      setLoading(false);
    }
  }, [admin.role, onNotify]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const handleAssignRole = async (e: React.FormEvent) => {
    e.preventDefault();
    const val = targetEmailOrUid.trim();
    if (!val) return;
    setSubmitting(true);
    try {
      if (!functions) throw new Error("Cloud Functions غير مهيأة.");
      const fn = httpsCallable<
        { emailOrUid: string; role: AdminRole | "NONE" },
        { ok: boolean; uid: string; email: string }
      >(functions, "setAdminRole");
      const res = await fn({ emailOrUid: val, role: targetRole });
      onNotify(
        "success",
        `تم تعيين دور ${ROLE_LABELS[targetRole]} للحساب ${res.data.email || res.data.uid}.`
      );
      setTargetEmailOrUid("");
      await loadData();
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-2 bg-nabd-surface p-1.5 rounded-2xl border border-nabd-border">
          {canManageAdmins(admin.role) && (
            <button
              onClick={() => setTab("admins")}
              className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-sm font-bold transition ${
                tab === "admins" ? "bg-nabd-coral text-white" : "text-nabd-muted hover:text-nabd-text"
              }`}
            >
              <ShieldCheck className="w-4 h-4" />
              المشرفون والصلاحيات
            </button>
          )}
          <button
            onClick={() => setTab("audit")}
            className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-sm font-bold transition ${
              tab === "audit" ? "bg-nabd-coral text-white" : "text-nabd-muted hover:text-nabd-text"
            }`}
          >
            <ScrollText className="w-4 h-4" />
            سجل العمليات (Audit Logs)
          </button>
        </div>

        <button onClick={() => void loadData()} disabled={loading} className="nabd-btn-secondary">
          <RefreshCw className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
          تحديث
        </button>
      </div>

      {tab === "admins" && canManageAdmins(admin.role) && (
        <div className="space-y-5">
          {/* Role Matrix */}
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-3.5">
            {ALL_ROLES.map((role) => (
              <div key={role} className="nabd-card p-4 space-y-2">
                <span
                  className={`inline-flex px-2.5 py-0.5 rounded-full text-xs font-bold border ${ROLE_BADGE_COLORS[role]}`}
                >
                  {ROLE_LABELS[role]}
                </span>
                <p className="text-xs text-nabd-muted leading-relaxed">
                  {ROLE_DESCRIPTIONS[role]}
                </p>
              </div>
            ))}
          </div>

          {/* Grant Role Form (Trusted Cloud Function) */}
          <form onSubmit={handleAssignRole} className="nabd-card p-5 space-y-4">
            <div className="flex items-center gap-2">
              <ShieldPlus className="w-5 h-5 text-nabd-coral" />
              <h4 className="font-bold">منح أو تعديل صلاحية مشرف (عبر Cloud Functions)</h4>
            </div>
            <p className="text-xs text-nabd-muted leading-relaxed">
              لا يُسمح بمنح الصلاحيات من المتصفح مباشرةً؛ تُعدّل Custom Claims فقط من الخادم الموثوق (`setAdminRole`) أو عبر سكربت `scripts/bootstrap-super-admin.mjs`.
            </p>
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              <input
                value={targetEmailOrUid}
                onChange={(e) => setTargetEmailOrUid(e.target.value)}
                placeholder="البريد الإلكتروني أو UID المستخدم"
                className="nabd-input md:col-span-2"
                required
              />
              <select
                value={targetRole}
                onChange={(e) => setTargetRole(e.target.value as AdminRole)}
                className="nabd-input"
              >
                {ALL_ROLES.map((r) => (
                  <option key={r} value={r}>
                    {ROLE_LABELS[r]}
                  </option>
                ))}
              </select>
            </div>
            <button type="submit" disabled={submitting} className="nabd-btn-primary">
              {submitting ? "جارٍ التنفيذ..." : "حفظ الصلاحية"}
            </button>
          </form>

          {/* Current Admins Table */}
          <div className="nabd-card overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="text-right text-xs text-nabd-muted bg-nabd-surfaceHigh/60 border-b border-nabd-border">
                    <th className="py-3 px-4 font-semibold">الحساب</th>
                    <th className="py-3 px-4 font-semibold">UID</th>
                    <th className="py-3 px-4 font-semibold">الدور</th>
                    <th className="py-3 px-4 font-semibold">آخر تحديث</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-nabd-border/60">
                  {loading ? (
                    <tr>
                      <td colSpan={4} className="py-10 text-center text-nabd-muted">
                        جارٍ التحميل...
                      </td>
                    </tr>
                  ) : admins.length === 0 ? (
                    <tr>
                      <td colSpan={4} className="py-10 text-center text-nabd-muted">
                        لا توجد سجلات في `adminUsers` بعد. استخدم سكربت `bootstrap-super-admin.mjs` لإضافة أول مشرف أعلى.
                      </td>
                    </tr>
                  ) : (
                    admins.map((a) => (
                      <tr key={a.id} className="hover:bg-nabd-surfaceHigh/40">
                        <td className="py-3 px-4">
                          <p className="font-bold">{a.displayName || "—"}</p>
                          <p className="text-xs text-nabd-muted">{a.email || "—"}</p>
                        </td>
                        <td className="py-3 px-4 font-mono text-xs text-nabd-muted">{a.uid || a.id}</td>
                        <td className="py-3 px-4">
                          <span
                            className={`inline-flex px-2.5 py-0.5 rounded-full text-xs font-bold border ${ROLE_BADGE_COLORS[a.role]}`}
                          >
                            {ROLE_LABELS[a.role]}
                          </span>
                        </td>
                        <td className="py-3 px-4 text-xs text-nabd-muted">
                          {formatDate(a.updatedAt)}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {tab === "audit" && (
        <div className="nabd-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="text-right text-xs text-nabd-muted bg-nabd-surfaceHigh/60 border-b border-nabd-border">
                  <th className="py-3 px-4 font-semibold">المشرف</th>
                  <th className="py-3 px-4 font-semibold">الدور</th>
                  <th className="py-3 px-4 font-semibold">العملية</th>
                  <th className="py-3 px-4 font-semibold">العنصر</th>
                  <th className="py-3 px-4 font-semibold">التفاصيل</th>
                  <th className="py-3 px-4 font-semibold">النتيجة</th>
                  <th className="py-3 px-4 font-semibold">الوقت</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-nabd-border/60">
                {loading ? (
                  <tr>
                    <td colSpan={7} className="py-12 text-center text-nabd-muted">
                      جارٍ تحميل سجل العمليات...
                    </td>
                  </tr>
                ) : logs.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="py-12 text-center text-nabd-muted">
                      لا توجد عمليات مسجلة بعد.
                    </td>
                  </tr>
                ) : (
                  logs.map((l) => (
                    <tr key={l.id} className="hover:bg-nabd-surfaceHigh/40">
                      <td className="py-3 px-4 text-xs font-semibold">{l.actorEmail || l.actorUid}</td>
                      <td className="py-3 px-4 text-xs">{ROLE_LABELS[l.actorRole] || l.actorRole}</td>
                      <td className="py-3 px-4 font-mono text-xs">{l.action}</td>
                      <td className="py-3 px-4 font-mono text-xs text-nabd-muted">
                        {l.targetType}:{l.targetId.slice(0, 12)}
                      </td>
                      <td className="py-3 px-4 text-xs text-nabd-muted max-w-xs truncate">
                        {l.details || "—"}
                      </td>
                      <td className="py-3 px-4">
                        <StatusBadge value={l.result} />
                      </td>
                      <td className="py-3 px-4 text-xs text-nabd-muted whitespace-nowrap">
                        {formatDate(l.createdAt)}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
