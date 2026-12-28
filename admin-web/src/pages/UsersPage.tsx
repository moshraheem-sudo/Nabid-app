import { useEffect, useState, useCallback, useMemo } from "react";
import {
  collection,
  doc,
  getDocs,
  limit,
  orderBy,
  query,
  serverTimestamp,
  startAfter,
  updateDoc,
  where,
  type QueryDocumentSnapshot,
  type DocumentData,
} from "firebase/firestore";
import { httpsCallable } from "firebase/functions";
import { Search, Eye, Ban, CheckCircle2, Trash2, X, RefreshCw, ChevronLeft } from "lucide-react";
import { functions, requireDb } from "../lib/firebase";
import { isSuperAdmin } from "../lib/roles";
import { logAuditEvent } from "../lib/audit";
import { extractFirebaseError, formatDate, safeImageSrc } from "../lib/format";
import { StatusBadge } from "../components/StatusBadge";
import { ConfirmDialog } from "../components/ConfirmDialog";
import type {
  AuthenticatedAdmin,
  UserPrivateRecord,
  VideoRecord,
} from "../types/admin";

const PAGE_SIZE = 25;

export function UsersPage({
  admin,
  onNotify,
}: {
  admin: AuthenticatedAdmin;
  onNotify: (type: "success" | "error" | "info", text: string) => void;
}) {
  const [users, setUsers] = useState<UserPrivateRecord[]>([]);
  const [lastDoc, setLastDoc] = useState<QueryDocumentSnapshot<DocumentData> | null>(null);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<string>("ALL");

  const [selected, setSelected] = useState<UserPrivateRecord | null>(null);
  const [userVideos, setUserVideos] = useState<VideoRecord[]>([]);
  const [loadingVideos, setLoadingVideos] = useState(false);

  const [actionDialog, setActionDialog] = useState<{
    kind: "DISABLE" | "ENABLE" | "BAN" | "DELETE";
    user: UserPrivateRecord;
  } | null>(null);
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);

  const fetchPage = useCallback(
    async (append: boolean) => {
      if (append) setLoadingMore(true);
      else setLoading(true);
      try {
        const db = requireDb();
        const constraints = [orderBy("createdAt", "desc"), limit(PAGE_SIZE)];
        const q =
          append && lastDoc
            ? query(collection(db, "users"), ...constraints, startAfter(lastDoc))
            : query(collection(db, "users"), ...constraints);

        const snap = await getDocs(q);
        const rows = snap.docs.map((d) => ({
          id: d.id,
          ...(d.data() as Omit<UserPrivateRecord, "id">),
        }));
        setUsers((prev) => (append ? [...prev, ...rows] : rows));
        setLastDoc(snap.docs[snap.docs.length - 1] || null);
        setHasMore(snap.docs.length === PAGE_SIZE);
      } catch (err) {
        onNotify("error", extractFirebaseError(err));
      } finally {
        setLoading(false);
        setLoadingMore(false);
      }
    },
    [lastDoc, onNotify]
  );

  useEffect(() => {
    void fetchPage(false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return users.filter((u) => {
      const status = u.accountStatus || "ACTIVE";
      if (statusFilter !== "ALL" && status !== statusFilter) return false;
      if (!q) return true;
      return (
        u.displayName?.toLowerCase().includes(q) ||
        u.username?.toLowerCase().includes(q) ||
        u.email?.toLowerCase().includes(q) ||
        u.id.toLowerCase().includes(q)
      );
    });
  }, [users, search, statusFilter]);

  const openUserDetail = async (user: UserPrivateRecord) => {
    setSelected(user);
    setLoadingVideos(true);
    try {
      const db = requireDb();
      const snap = await getDocs(
        query(collection(db, "videos"), where("ownerId", "==", user.id), limit(20))
      );
      setUserVideos(
        snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<VideoRecord, "id">) }))
      );
    } catch {
      setUserVideos([]);
    } finally {
      setLoadingVideos(false);
    }
  };

  const executeAction = async () => {
    if (!actionDialog) return;
    setBusy(true);
    const { kind, user } = actionDialog;
    try {
      const db = requireDb();

      if (kind === "DELETE") {
        if (!functions) throw new Error("Cloud Functions غير مهيأة.");
        const fn = httpsCallable<{ uid: string }, { ok: boolean }>(
          functions,
          "deleteUserCompletely"
        );
        await fn({ uid: user.id });
        setUsers((prev) => prev.filter((u) => u.id !== user.id));
        if (selected?.id === user.id) setSelected(null);
        onNotify("success", `تم حذف حساب ${user.displayName} من Auth وFirestore بالكامل.`);
        setActionDialog(null);
        setReason("");
        return;
      }

      const nextStatus =
        kind === "ENABLE" ? "ACTIVE" : kind === "BAN" ? "BANNED" : "DISABLED";
      const shouldDisableAuth = nextStatus !== "ACTIVE";

      // First try trusted Cloud Function to disable/enable Firebase Auth + revoke tokens
      let authSynced = false;
      if (functions) {
        try {
          const fn = httpsCallable<
            { uid: string; disabled: boolean; accountStatus: string; reason: string },
            { ok: boolean }
          >(functions, "setUserDisabled");
          await fn({
            uid: user.id,
            disabled: shouldDisableAuth,
            accountStatus: nextStatus,
            reason: reason.trim(),
          });
          authSynced = true;
        } catch {
          // If Functions aren't deployed yet on Spark plan, fall back to Firestore moderation flag and inform admin clearly.
        }
      }

      if (!authSynced) {
        await updateDoc(doc(db, "users", user.id), {
          accountStatus: nextStatus,
          disabledReason: reason.trim().slice(0, 300),
          moderatedBy: admin.uid,
          moderatedAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
        try {
          await updateDoc(doc(db, "publicProfiles", user.id), {
            accountStatus: nextStatus,
            updatedAt: serverTimestamp(),
          });
        } catch {
          // Optional mirror
        }
        await logAuditEvent({
          admin,
          action: `USER_${nextStatus}_FLAG`,
          targetType: "USER",
          targetId: user.id,
          details: reason.trim() || "تحديث حالة الحساب في Firestore (يتطلب Blaze لمزامنة Auth)",
        });
      }

      setUsers((prev) =>
        prev.map((u) =>
          u.id === user.id ? { ...u, accountStatus: nextStatus, disabledReason: reason.trim() } : u
        )
      );
      if (selected?.id === user.id) {
        setSelected({ ...user, accountStatus: nextStatus, disabledReason: reason.trim() });
      }
      onNotify(
        authSynced ? "success" : "info",
        authSynced
          ? `تم تحديث حالة الحساب (${nextStatus}) في Firebase Auth وFirestore.`
          : `تم تحديث حالة الحساب في Firestore فقط. لمزامنة التعطيل في Firebase Auth يلزم نشر Cloud Functions (خطة Blaze).`
      );
      setActionDialog(null);
      setReason("");
    } catch (err) {
      await logAuditEvent({
        admin,
        action: `USER_${kind}_FAILED`,
        targetType: "USER",
        targetId: user.id,
        details: extractFirebaseError(err),
        result: "FAILURE",
      });
      onNotify("error", extractFirebaseError(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-5">
      {/* Toolbar */}
      <div className="nabd-card p-4 flex flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="w-4 h-4 text-nabd-muted absolute right-3.5 top-1/2 -translate-y-1/2" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="بحث بالاسم، اليوزر، البريد أو UID..."
            className="nabd-input pr-10"
          />
        </div>
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="nabd-input w-auto min-w-[140px]"
        >
          <option value="ALL">جميع الحالات</option>
          <option value="ACTIVE">نشط</option>
          <option value="DISABLED">معطّل</option>
          <option value="BANNED">محظور</option>
        </select>
        <button onClick={() => void fetchPage(false)} className="nabd-btn-secondary">
          <RefreshCw className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
          تحديث
        </button>
      </div>

      {/* Table */}
      <div className="nabd-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="text-right text-xs text-nabd-muted bg-nabd-surfaceHigh/60 border-b border-nabd-border">
                <th className="py-3 px-4 font-semibold">المستخدم</th>
                <th className="py-3 px-4 font-semibold">البريد الإلكتروني</th>
                <th className="py-3 px-4 font-semibold">UID</th>
                <th className="py-3 px-4 font-semibold">الحالة</th>
                <th className="py-3 px-4 font-semibold">تاريخ التسجيل</th>
                <th className="py-3 px-4 font-semibold text-center">الإجراءات</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-nabd-border/60">
              {loading ? (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-nabd-muted">
                    جارٍ تحميل المستخدمين...
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-nabd-muted">
                    لا توجد حسابات مطابقة.
                  </td>
                </tr>
              ) : (
                filtered.map((u) => {
                  const avatar = safeImageSrc(u.photoUrl);
                  const st = u.accountStatus || "ACTIVE";
                  return (
                    <tr key={u.id} className="hover:bg-nabd-surfaceHigh/40 transition">
                      <td className="py-3 px-4">
                        <div className="flex items-center gap-3">
                          {avatar ? (
                            <img
                              src={avatar}
                              alt={u.displayName}
                              className="w-9 h-9 rounded-full object-cover border border-nabd-border"
                            />
                          ) : (
                            <div className="w-9 h-9 rounded-full bg-nabd-surfaceHigh flex items-center justify-center font-bold text-nabd-coral">
                              {(u.displayName || "ن").slice(0, 1)}
                            </div>
                          )}
                          <div>
                            <p className="font-bold">{u.displayName || "—"}</p>
                            <p className="text-xs text-nabd-muted font-mono">@{u.username}</p>
                          </div>
                        </div>
                      </td>
                      <td className="py-3 px-4 text-xs text-nabd-muted">{u.email || "—"}</td>
                      <td className="py-3 px-4 text-xs font-mono text-nabd-muted">
                        {u.id.slice(0, 12)}…
                      </td>
                      <td className="py-3 px-4">
                        <StatusBadge value={st} />
                      </td>
                      <td className="py-3 px-4 text-xs text-nabd-muted whitespace-nowrap">
                        {formatDate(u.createdAt)}
                      </td>
                      <td className="py-3 px-4">
                        <div className="flex items-center justify-center gap-1.5">
                          <button
                            onClick={() => void openUserDetail(u)}
                            className="p-2 rounded-lg hover:bg-nabd-surfaceHigh text-blue-400"
                            title="عرض التفاصيل"
                          >
                            <Eye className="w-4 h-4" />
                          </button>
                          {st === "ACTIVE" ? (
                            <button
                              onClick={() => setActionDialog({ kind: "DISABLE", user: u })}
                              className="p-2 rounded-lg hover:bg-amber-500/15 text-amber-500"
                              title="تعطيل الحساب"
                            >
                              <Ban className="w-4 h-4" />
                            </button>
                          ) : (
                            <button
                              onClick={() => setActionDialog({ kind: "ENABLE", user: u })}
                              className="p-2 rounded-lg hover:bg-emerald-500/15 text-emerald-500"
                              title="إعادة التفعيل"
                            >
                              <CheckCircle2 className="w-4 h-4" />
                            </button>
                          )}
                          {isSuperAdmin(admin.role) && u.id !== admin.uid && (
                            <button
                              onClick={() => setActionDialog({ kind: "DELETE", user: u })}
                              className="p-2 rounded-lg hover:bg-red-500/15 text-red-500"
                              title="حذف الحساب نهائياً"
                            >
                              <Trash2 className="w-4 h-4" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        {hasMore && (
          <div className="p-4 border-t border-nabd-border flex justify-center">
            <button
              onClick={() => void fetchPage(true)}
              disabled={loadingMore}
              className="nabd-btn-secondary"
            >
              {loadingMore ? "جارٍ التحميل..." : "تحميل المزيد"}
              <ChevronLeft className="w-4 h-4" />
            </button>
          </div>
        )}
      </div>

      {/* Detail Drawer */}
      {selected && (
        <div className="fixed inset-0 z-40 flex justify-start bg-black/60 backdrop-blur-sm">
          <div className="w-full max-w-lg bg-nabd-surface border-l border-nabd-border h-full overflow-y-auto p-6 space-y-5">
            <div className="flex items-center justify-between border-b border-nabd-border pb-4">
              <h3 className="text-lg font-extrabold">ملف المستخدم</h3>
              <button
                onClick={() => setSelected(null)}
                className="p-1.5 rounded-lg hover:bg-nabd-surfaceHigh text-nabd-muted"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="flex items-center gap-4">
              {safeImageSrc(selected.photoUrl) ? (
                <img
                  src={safeImageSrc(selected.photoUrl)!}
                  alt={selected.displayName}
                  className="w-16 h-16 rounded-2xl object-cover border border-nabd-border"
                />
              ) : (
                <div className="w-16 h-16 rounded-2xl bg-nabd-surfaceHigh flex items-center justify-center text-2xl font-bold text-nabd-coral">
                  {(selected.displayName || "ن").slice(0, 1)}
                </div>
              )}
              <div>
                <h4 className="text-lg font-bold">{selected.displayName}</h4>
                <p className="text-sm text-nabd-muted font-mono">@{selected.username}</p>
                <div className="mt-1">
                  <StatusBadge value={selected.accountStatus || "ACTIVE"} />
                </div>
              </div>
            </div>

            <div className="bg-nabd-surfaceHigh rounded-xl p-4 space-y-2 text-sm border border-nabd-border">
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">UID</span>
                <span className="font-mono text-xs break-all">{selected.id}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">البريد</span>
                <span className="text-xs">{selected.email || "—"}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">تاريخ الانضمام</span>
                <span className="text-xs">{formatDate(selected.createdAt)}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">آخر تحديث</span>
                <span className="text-xs">{formatDate(selected.updatedAt)}</span>
              </div>
              {selected.bio && (
                <div className="pt-2 border-t border-nabd-border">
                  <p className="text-xs text-nabd-muted mb-1">النبذة:</p>
                  <p className="text-sm">{selected.bio}</p>
                </div>
              )}
            </div>

            <div className="flex flex-wrap gap-2">
              {selected.accountStatus !== "ACTIVE" && selected.accountStatus ? (
                <button
                  onClick={() => setActionDialog({ kind: "ENABLE", user: selected })}
                  className="nabd-btn-primary"
                >
                  إعادة تفعيل الحساب
                </button>
              ) : (
                <>
                  <button
                    onClick={() => setActionDialog({ kind: "DISABLE", user: selected })}
                    className="nabd-btn-secondary"
                  >
                    تعطيل
                  </button>
                  <button
                    onClick={() => setActionDialog({ kind: "BAN", user: selected })}
                    className="nabd-btn-danger"
                  >
                    حظر الحساب
                  </button>
                </>
              )}
            </div>

            <div>
              <h5 className="font-bold text-sm mb-3">منشورات المستخدم ({userVideos.length})</h5>
              {loadingVideos ? (
                <p className="text-xs text-nabd-muted">جارٍ التحميل...</p>
              ) : userVideos.length === 0 ? (
                <p className="text-xs text-nabd-muted">لا توجد منشورات لهذا المستخدم.</p>
              ) : (
                <div className="space-y-2">
                  {userVideos.map((v) => (
                    <div
                      key={v.id}
                      className="flex items-center justify-between gap-2 p-3 rounded-xl bg-nabd-surfaceHigh border border-nabd-border"
                    >
                      <div className="min-w-0">
                        <p className="text-sm font-semibold truncate">{v.title}</p>
                        <p className="text-xs text-nabd-muted">{formatDate(v.createdAt)}</p>
                      </div>
                      <StatusBadge value={v.moderationStatus || "ACTIVE"} />
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Reason + Confirm Dialog */}
      {actionDialog && actionDialog.kind !== "DELETE" && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4">
          <div className="nabd-card w-full max-w-md p-6 space-y-4">
            <h3 className="text-lg font-bold">
              {actionDialog.kind === "ENABLE"
                ? "إعادة تفعيل الحساب"
                : actionDialog.kind === "BAN"
                  ? "حظر الحساب"
                  : "تعطيل الحساب"}
            </h3>
            <p className="text-sm text-nabd-muted">
              المستخدم: <strong>{actionDialog.user.displayName}</strong> ({actionDialog.user.id})
            </p>
            <textarea
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              rows={3}
              placeholder="سبب الإجراء (اختياري، يُسجّل في Audit Logs)"
              className="nabd-input resize-none"
            />
            <div className="flex justify-end gap-2">
              <button
                onClick={() => {
                  setActionDialog(null);
                  setReason("");
                }}
                disabled={busy}
                className="nabd-btn-secondary"
              >
                إلغاء
              </button>
              <button
                onClick={() => void executeAction()}
                disabled={busy}
                className={actionDialog.kind === "BAN" ? "nabd-btn-danger" : "nabd-btn-primary"}
              >
                {busy ? "جارٍ التنفيذ..." : "تأكيد الإجراء"}
              </button>
            </div>
          </div>
        </div>
      )}

      <ConfirmDialog
        open={actionDialog?.kind === "DELETE"}
        title="حذف الحساب نهائياً"
        description={`سيؤدي هذا إلى حذف حساب "${actionDialog?.user.displayName}" نهائياً من Firebase Authentication وجميع بياناته ومنشوراته في Firestore دون ترك سجلات يتيمة. هل أنت متأكد؟`}
        confirmLabel="حذف نهائي"
        danger
        loading={busy}
        onConfirm={() => void executeAction()}
        onCancel={() => setActionDialog(null)}
      />
    </div>
  );
}
