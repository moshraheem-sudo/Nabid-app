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
  type QueryDocumentSnapshot,
  type DocumentData,
} from "firebase/firestore";
import { Search, RefreshCw, Eye, X, ChevronLeft } from "lucide-react";
import { requireDb } from "../lib/firebase";
import { logAuditEvent } from "../lib/audit";
import { extractFirebaseError, formatDate } from "../lib/format";
import { StatusBadge } from "../components/StatusBadge";
import type {
  AuthenticatedAdmin,
  ReportRecord,
  ReportStatus,
} from "../types/admin";

const PAGE_SIZE = 25;

export function ReportsPage({
  admin,
  onNotify,
}: {
  admin: AuthenticatedAdmin;
  onNotify: (type: "success" | "error" | "info", text: string) => void;
}) {
  const [reports, setReports] = useState<ReportRecord[]>([]);
  const [lastDoc, setLastDoc] = useState<QueryDocumentSnapshot<DocumentData> | null>(null);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<string>("ALL");
  const [typeFilter, setTypeFilter] = useState<string>("ALL");

  const [selected, setSelected] = useState<ReportRecord | null>(null);
  const [nextStatus, setNextStatus] = useState<ReportStatus>("IN_REVIEW");
  const [resolutionNote, setResolutionNote] = useState("");
  const [actionTaken, setActionTaken] = useState("");
  const [saving, setSaving] = useState(false);

  const fetchPage = useCallback(
    async (append: boolean) => {
      if (append) setLoadingMore(true);
      else setLoading(true);
      try {
        const db = requireDb();
        const base = [orderBy("createdAt", "desc"), limit(PAGE_SIZE)];
        const q =
          append && lastDoc
            ? query(collection(db, "reports"), ...base, startAfter(lastDoc))
            : query(collection(db, "reports"), ...base);
        const snap = await getDocs(q);
        const rows = snap.docs.map((d) => ({
          id: d.id,
          ...(d.data() as Omit<ReportRecord, "id">),
        }));
        setReports((prev) => (append ? [...prev, ...rows] : rows));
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
    return reports.filter((r) => {
      const st = r.status || "OPEN";
      if (statusFilter !== "ALL" && st !== statusFilter) return false;
      if (typeFilter !== "ALL" && r.targetType !== typeFilter) return false;
      if (!q) return true;
      return (
        r.reason?.toLowerCase().includes(q) ||
        r.targetId?.toLowerCase().includes(q) ||
        r.reporterId?.toLowerCase().includes(q) ||
        r.note?.toLowerCase().includes(q)
      );
    });
  }, [reports, search, statusFilter, typeFilter]);

  const openReport = (r: ReportRecord) => {
    setSelected(r);
    setNextStatus(r.status || "IN_REVIEW");
    setResolutionNote(r.resolutionNote || "");
    setActionTaken(r.actionTaken || "");
  };

  const saveDecision = async () => {
    if (!selected) return;
    setSaving(true);
    try {
      const db = requireDb();
      const payload: Record<string, unknown> = {
        status: nextStatus,
        reviewedBy: admin.uid,
        reviewedByEmail: admin.email || "",
        reviewedAt: serverTimestamp(),
        resolutionNote: resolutionNote.trim().slice(0, 500),
        actionTaken: actionTaken.trim().slice(0, 120),
        updatedAt: serverTimestamp(),
      };
      await updateDoc(doc(db, "reports", selected.id), payload);
      await logAuditEvent({
        admin,
        action: `REPORT_${nextStatus}`,
        targetType: "REPORT",
        targetId: selected.id,
        details: `${selected.targetType}:${selected.targetId} — ${resolutionNote.trim() || actionTaken.trim() || "تحديث حالة"}`,
      });
      setReports((prev) =>
        prev.map((r) =>
          r.id === selected.id
            ? {
                ...r,
                status: nextStatus,
                reviewedBy: admin.uid,
                reviewedByEmail: admin.email,
                resolutionNote: resolutionNote.trim(),
                actionTaken: actionTaken.trim(),
              }
            : r
        )
      );
      onNotify("success", "تم حفظ قرار البلاغ وتسجيله في سجل العمليات.");
      setSelected(null);
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="nabd-card p-4 flex flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="w-4 h-4 text-nabd-muted absolute right-3.5 top-1/2 -translate-y-1/2" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="بحث بالسبب، معرّف المُبلّغ أو الهدف..."
            className="nabd-input pr-10"
          />
        </div>
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="nabd-input w-auto min-w-[140px]"
        >
          <option value="ALL">جميع الحالات</option>
          <option value="OPEN">مفتوح</option>
          <option value="IN_REVIEW">قيد المراجعة</option>
          <option value="RESOLVED">تم الحل</option>
          <option value="DISMISSED">مرفوض</option>
        </select>
        <select
          value={typeFilter}
          onChange={(e) => setTypeFilter(e.target.value)}
          className="nabd-input w-auto min-w-[130px]"
        >
          <option value="ALL">الكل</option>
          <option value="VIDEO">محتوى / فيديو</option>
          <option value="USER">مستخدم</option>
        </select>
        <button onClick={() => void fetchPage(false)} className="nabd-btn-secondary">
          <RefreshCw className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
          تحديث
        </button>
      </div>

      <div className="nabd-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="text-right text-xs text-nabd-muted bg-nabd-surfaceHigh/60 border-b border-nabd-border">
                <th className="py-3 px-4 font-semibold">النوع</th>
                <th className="py-3 px-4 font-semibold">السبب</th>
                <th className="py-3 px-4 font-semibold">الهدف</th>
                <th className="py-3 px-4 font-semibold">صاحب البلاغ</th>
                <th className="py-3 px-4 font-semibold">الحالة</th>
                <th className="py-3 px-4 font-semibold">التاريخ</th>
                <th className="py-3 px-4 font-semibold text-center">إجراء</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-nabd-border/60">
              {loading ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-nabd-muted">
                    جارٍ تحميل البلاغات...
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-nabd-muted">
                    لا توجد بلاغات حالياً.
                  </td>
                </tr>
              ) : (
                filtered.map((r) => (
                  <tr key={r.id} className="hover:bg-nabd-surfaceHigh/40 transition">
                    <td className="py-3 px-4 text-xs font-semibold">
                      {r.targetType === "USER" ? "مستخدم" : "منشور"}
                    </td>
                    <td className="py-3 px-4 font-semibold">{r.reason}</td>
                    <td className="py-3 px-4 font-mono text-xs text-nabd-muted">
                      {r.targetId.slice(0, 14)}
                    </td>
                    <td className="py-3 px-4 font-mono text-xs text-nabd-muted">
                      {r.reporterId.slice(0, 12)}
                    </td>
                    <td className="py-3 px-4">
                      <StatusBadge value={r.status || "OPEN"} />
                    </td>
                    <td className="py-3 px-4 text-xs text-nabd-muted whitespace-nowrap">
                      {formatDate(r.createdAt)}
                    </td>
                    <td className="py-3 px-4 text-center">
                      <button
                        onClick={() => openReport(r)}
                        className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-nabd-surfaceHigh hover:bg-nabd-coral/15 hover:text-nabd-coral text-xs font-semibold transition"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        مراجعة
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        {hasMore && (
          <div className="p-4 border-t border-nabd-border flex justify-center">
            <button onClick={() => void fetchPage(true)} disabled={loadingMore} className="nabd-btn-secondary">
              {loadingMore ? "جارٍ التحميل..." : "تحميل المزيد"}
              <ChevronLeft className="w-4 h-4" />
            </button>
          </div>
        )}
      </div>

      {/* Report Triage Modal */}
      {selected && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/65 backdrop-blur-sm p-4">
          <div className="nabd-card w-full max-w-lg p-6 space-y-4 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between border-b border-nabd-border pb-3">
              <h3 className="text-lg font-extrabold">تفاصيل ومراجعة البلاغ</h3>
              <button
                onClick={() => setSelected(null)}
                className="p-1 rounded-lg hover:bg-nabd-surfaceHigh text-nabd-muted"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="bg-nabd-surfaceHigh border border-nabd-border rounded-xl p-4 space-y-2 text-sm">
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">السبب:</span>
                <span className="font-bold">{selected.reason}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">النوع:</span>
                <span>{selected.targetType === "USER" ? "مستخدم" : "منشور / فيديو"}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">معرّف الهدف:</span>
                <span className="font-mono text-xs break-all">{selected.targetId}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-nabd-muted">صاحب البلاغ:</span>
                <span className="font-mono text-xs break-all">{selected.reporterId}</span>
              </div>
              {selected.targetUserId && (
                <div className="flex justify-between gap-2">
                  <span className="text-nabd-muted">صاحب المحتوى:</span>
                  <span className="font-mono text-xs break-all">{selected.targetUserId}</span>
                </div>
              )}
              {selected.note && (
                <div className="pt-2 border-t border-nabd-border">
                  <p className="text-xs text-nabd-muted mb-1">ملاحظة المُبلّغ:</p>
                  <p>{selected.note}</p>
                </div>
              )}
              {selected.reviewedByEmail && (
                <div className="pt-2 border-t border-nabd-border text-xs text-nabd-muted">
                  آخر مراجعة بواسطة: {selected.reviewedByEmail} ({formatDate(selected.reviewedAt)})
                </div>
              )}
            </div>

            <div className="space-y-3">
              <div>
                <label className="block text-xs font-semibold text-nabd-muted mb-1.5">حالة البلاغ</label>
                <select
                  value={nextStatus}
                  onChange={(e) => setNextStatus(e.target.value as ReportStatus)}
                  className="nabd-input"
                >
                  <option value="OPEN">مفتوح</option>
                  <option value="IN_REVIEW">قيد المراجعة</option>
                  <option value="RESOLVED">تم الحل</option>
                  <option value="DISMISSED">مرفوض</option>
                </select>
              </div>
              <div>
                <label className="block text-xs font-semibold text-nabd-muted mb-1.5">الإجراء المتخذ</label>
                <input
                  value={actionTaken}
                  onChange={(e) => setActionTaken(e.target.value)}
                  placeholder="مثال: إخفاء المنشور، تحذير الحساب، لا توجد مخالفة"
                  className="nabd-input"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-nabd-muted mb-1.5">ملاحظة المشرف</label>
                <textarea
                  value={resolutionNote}
                  onChange={(e) => setResolutionNote(e.target.value)}
                  rows={3}
                  placeholder="أضف تفاصيل القرار الإداري..."
                  className="nabd-input resize-none"
                />
              </div>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button onClick={() => setSelected(null)} disabled={saving} className="nabd-btn-secondary">
                إلغاء
              </button>
              <button onClick={() => void saveDecision()} disabled={saving} className="nabd-btn-primary">
                {saving ? "جارٍ الحفظ..." : "حفظ القرار"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
