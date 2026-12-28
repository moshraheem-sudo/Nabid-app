import { useEffect, useState, useCallback, useMemo } from "react";
import {
  collection,
  doc,
  getDocs,
  limit,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  startAfter,
  updateDoc,
  type QueryDocumentSnapshot,
  type DocumentData,
} from "firebase/firestore";
import { Search, RefreshCw, MessageSquare, Send, X, ChevronLeft } from "lucide-react";
import { requireDb } from "../lib/firebase";
import { logAuditEvent } from "../lib/audit";
import { ROLE_LABELS } from "../lib/roles";
import { extractFirebaseError, formatDate } from "../lib/format";
import { StatusBadge } from "../components/StatusBadge";
import type {
  AuthenticatedAdmin,
  SupportReplyRecord,
  SupportTicketRecord,
  TicketPriority,
  TicketStatus,
} from "../types/admin";

const PAGE_SIZE = 25;

export function SupportPage({
  admin,
  onNotify,
}: {
  admin: AuthenticatedAdmin;
  onNotify: (type: "success" | "error" | "info", text: string) => void;
}) {
  const [tickets, setTickets] = useState<SupportTicketRecord[]>([]);
  const [lastDoc, setLastDoc] = useState<QueryDocumentSnapshot<DocumentData> | null>(null);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<string>("ALL");
  const [priorityFilter, setPriorityFilter] = useState<string>("ALL");

  const [selected, setSelected] = useState<SupportTicketRecord | null>(null);
  const [replies, setReplies] = useState<SupportReplyRecord[]>([]);
  const [loadingReplies, setLoadingReplies] = useState(false);
  const [replyText, setReplyText] = useState("");
  const [internalNote, setInternalNote] = useState(false);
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
            ? query(collection(db, "supportTickets"), ...base, startAfter(lastDoc))
            : query(collection(db, "supportTickets"), ...base);
        const snap = await getDocs(q);
        const rows = snap.docs.map((d) => ({
          id: d.id,
          ...(d.data() as Omit<SupportTicketRecord, "id">),
        }));
        setTickets((prev) => (append ? [...prev, ...rows] : rows));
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
    return tickets.filter((t) => {
      const pr = t.priority || "NORMAL";
      if (statusFilter !== "ALL" && t.status !== statusFilter) return false;
      if (priorityFilter !== "ALL" && pr !== priorityFilter) return false;
      if (!q) return true;
      return (
        t.message?.toLowerCase().includes(q) ||
        t.category?.toLowerCase().includes(q) ||
        t.displayName?.toLowerCase().includes(q) ||
        t.userEmail?.toLowerCase().includes(q) ||
        t.userId?.toLowerCase().includes(q)
      );
    });
  }, [tickets, search, statusFilter, priorityFilter]);

  const openTicket = async (t: SupportTicketRecord) => {
    setSelected(t);
    setReplyText("");
    setInternalNote(false);
    setLoadingReplies(true);
    try {
      const db = requireDb();
      const snap = await getDocs(
        query(
          collection(db, "supportTickets", t.id, "replies"),
          orderBy("createdAt", "asc"),
          limit(100)
        )
      );
      setReplies(
        snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<SupportReplyRecord, "id">) }))
      );
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
      setReplies([]);
    } finally {
      setLoadingReplies(false);
    }
  };

  const updateTicketMeta = async (patch: {
    status?: TicketStatus;
    priority?: TicketPriority;
    assignSelf?: boolean;
  }) => {
    if (!selected) return;
    setSaving(true);
    try {
      const db = requireDb();
      const payload: Record<string, unknown> = {
        status: patch.status || selected.status,
        priority: patch.priority || selected.priority || "NORMAL",
        updatedAt: serverTimestamp(),
      };
      if (patch.assignSelf) {
        payload.assignedTo = admin.uid;
        payload.assignedToEmail = admin.email || "";
      }
      await updateDoc(doc(db, "supportTickets", selected.id), payload);
      await logAuditEvent({
        admin,
        action: "TICKET_UPDATE",
        targetType: "SUPPORT_TICKET",
        targetId: selected.id,
        details: `status=${String(payload.status)} priority=${String(payload.priority)}`,
      });
      const updated: SupportTicketRecord = {
        ...selected,
        status: payload.status as TicketStatus,
        priority: payload.priority as TicketPriority,
        assignedTo: patch.assignSelf ? admin.uid : selected.assignedTo,
        assignedToEmail: patch.assignSelf ? admin.email : selected.assignedToEmail,
      };
      setSelected(updated);
      setTickets((prev) => prev.map((x) => (x.id === selected.id ? updated : x)));
      onNotify("success", "تم تحديث التذكرة بنجاح.");
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
    } finally {
      setSaving(false);
    }
  };

  const sendReply = async () => {
    if (!selected) return;
    const body = replyText.trim();
    if (!body) return;
    setSaving(true);
    try {
      const db = requireDb();
      const ref = doc(collection(db, "supportTickets", selected.id, "replies"));
      await setDoc(ref, {
        senderId: admin.uid,
        senderName: admin.displayName.slice(0, 80),
        senderEmail: admin.email.slice(0, 320),
        senderRole: admin.role,
        body: body.slice(0, 2000),
        internalNote,
        createdAt: serverTimestamp(),
      });
      await updateDoc(doc(db, "supportTickets", selected.id), {
        status: selected.status === "OPEN" ? "IN_PROGRESS" : selected.status,
        lastReplyAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      await logAuditEvent({
        admin,
        action: internalNote ? "TICKET_INTERNAL_NOTE" : "TICKET_REPLY",
        targetType: "SUPPORT_TICKET",
        targetId: selected.id,
        details: body.slice(0, 120),
      });
      setReplies((prev) => [
        ...prev,
        {
          id: ref.id,
          senderId: admin.uid,
          senderName: admin.displayName,
          senderEmail: admin.email,
          senderRole: admin.role,
          body,
          internalNote,
        },
      ]);
      const nextStatus = selected.status === "OPEN" ? "IN_PROGRESS" : selected.status;
      setSelected({ ...selected, status: nextStatus });
      setTickets((prev) =>
        prev.map((x) => (x.id === selected.id ? { ...x, status: nextStatus } : x))
      );
      setReplyText("");
      onNotify("success", internalNote ? "تم حفظ الملاحظة الداخلية." : "تم حفظ الرد في سجل التذكرة.");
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
            placeholder="بحث بالمحتوى، التصنيف، البريد أو الاسم..."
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
          <option value="IN_PROGRESS">قيد المتابعة</option>
          <option value="RESOLVED">تم الحل</option>
          <option value="CLOSED">مغلق</option>
        </select>
        <select
          value={priorityFilter}
          onChange={(e) => setPriorityFilter(e.target.value)}
          className="nabd-input w-auto min-w-[130px]"
        >
          <option value="ALL">كل الأولويات</option>
          <option value="URGENT">عاجلة</option>
          <option value="HIGH">مرتفعة</option>
          <option value="NORMAL">عادية</option>
          <option value="LOW">منخفضة</option>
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
                <th className="py-3 px-4 font-semibold">المستخدم</th>
                <th className="py-3 px-4 font-semibold">التصنيف</th>
                <th className="py-3 px-4 font-semibold">ملخص المشكلة</th>
                <th className="py-3 px-4 font-semibold">الأولوية</th>
                <th className="py-3 px-4 font-semibold">الحالة</th>
                <th className="py-3 px-4 font-semibold">الإنشاء</th>
                <th className="py-3 px-4 font-semibold text-center">فتح</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-nabd-border/60">
              {loading ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-nabd-muted">
                    جارٍ تحميل تذاكر الدعم...
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-nabd-muted">
                    لا توجد تذاكر دعم حالياً.
                  </td>
                </tr>
              ) : (
                filtered.map((t) => (
                  <tr key={t.id} className="hover:bg-nabd-surfaceHigh/40 transition">
                    <td className="py-3 px-4">
                      <p className="font-bold">{t.displayName || "عضو نبض"}</p>
                      <p className="text-xs text-nabd-muted">{t.userEmail || t.userId.slice(0, 12)}</p>
                    </td>
                    <td className="py-3 px-4 text-xs font-semibold">{t.category}</td>
                    <td className="py-3 px-4 max-w-xs">
                      <p className="truncate text-nabd-muted">{t.message}</p>
                    </td>
                    <td className="py-3 px-4">
                      <StatusBadge value={t.priority || "NORMAL"} />
                    </td>
                    <td className="py-3 px-4">
                      <StatusBadge value={t.status} />
                    </td>
                    <td className="py-3 px-4 text-xs text-nabd-muted whitespace-nowrap">
                      {formatDate(t.createdAt)}
                    </td>
                    <td className="py-3 px-4 text-center">
                      <button
                        onClick={() => void openTicket(t)}
                        className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-nabd-surfaceHigh hover:bg-nabd-coral/15 hover:text-nabd-coral text-xs font-semibold transition"
                      >
                        <MessageSquare className="w-3.5 h-3.5" />
                        عرض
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

      {/* Ticket Drawer */}
      {selected && (
        <div className="fixed inset-0 z-40 flex justify-start bg-black/60 backdrop-blur-sm">
          <div className="w-full max-w-xl bg-nabd-surface border-l border-nabd-border h-full flex flex-col">
            <div className="p-5 border-b border-nabd-border flex items-center justify-between">
              <div>
                <h3 className="text-lg font-extrabold">{selected.category}</h3>
                <p className="text-xs text-nabd-muted">
                  {selected.displayName || "عضو نبض"} • {selected.userEmail || selected.userId}
                </p>
              </div>
              <button
                onClick={() => setSelected(null)}
                className="p-1.5 rounded-lg hover:bg-nabd-surfaceHigh text-nabd-muted"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-5 border-b border-nabd-border grid grid-cols-1 sm:grid-cols-3 gap-2.5 bg-nabd-surfaceHigh/40">
              <select
                value={selected.status}
                disabled={saving}
                onChange={(e) => void updateTicketMeta({ status: e.target.value as TicketStatus })}
                className="nabd-input text-xs py-2"
              >
                <option value="OPEN">مفتوح</option>
                <option value="IN_PROGRESS">قيد المتابعة</option>
                <option value="RESOLVED">تم الحل</option>
                <option value="CLOSED">مغلق</option>
              </select>
              <select
                value={selected.priority || "NORMAL"}
                disabled={saving}
                onChange={(e) => void updateTicketMeta({ priority: e.target.value as TicketPriority })}
                className="nabd-input text-xs py-2"
              >
                <option value="LOW">منخفضة</option>
                <option value="NORMAL">عادية</option>
                <option value="HIGH">مرتفعة</option>
                <option value="URGENT">عاجلة</option>
              </select>
              <button
                disabled={saving}
                onClick={() => void updateTicketMeta({ assignSelf: true })}
                className="nabd-btn-secondary text-xs py-2"
              >
                {selected.assignedTo === admin.uid ? "مسندة إليك" : "إسناد لي"}
              </button>
            </div>

            <div className="flex-1 overflow-y-auto p-5 space-y-4">
              {/* Original ticket message */}
              <div className="rounded-2xl bg-nabd-surfaceHigh border border-nabd-border p-4">
                <div className="flex items-center justify-between text-xs text-nabd-muted mb-2">
                  <span className="font-bold text-nabd-text">رسالة المستخدم</span>
                  <span>{formatDate(selected.createdAt)}</span>
                </div>
                <p className="text-sm leading-relaxed whitespace-pre-wrap">{selected.message}</p>
              </div>

              <p className="text-[11px] text-amber-500/90 bg-amber-500/10 border border-amber-500/25 rounded-xl px-3 py-2">
                ملاحظة: تُحفظ الردود داخل سجل التذكرة الفعلي (`supportTickets/replies`). لعرضها تلقائياً داخل تطبيق Android مستقبلاً يلزم إضافة شاشة «تذاكري» في التطبيق.
              </p>

              {/* Replies thread */}
              {loadingReplies ? (
                <p className="text-xs text-nabd-muted text-center py-4">جارٍ تحميل سجل الردود...</p>
              ) : replies.length === 0 ? (
                <p className="text-xs text-nabd-muted text-center py-4">لا توجد ردود مسجلة بعد.</p>
              ) : (
                <div className="space-y-3">
                  {replies.map((r) => (
                    <div
                      key={r.id}
                      className={`rounded-2xl p-4 border ${
                        r.internalNote
                          ? "bg-amber-500/10 border-amber-500/30"
                          : "bg-nabd-coral/10 border-nabd-coral/25"
                      }`}
                    >
                      <div className="flex items-center justify-between text-xs mb-1.5">
                        <span className="font-bold">
                          {r.senderName || r.senderEmail || r.senderId}{" "}
                          <span className="text-nabd-muted font-normal">
                            ({ROLE_LABELS[r.senderRole] || r.senderRole})
                            {r.internalNote ? " • ملاحظة داخلية" : ""}
                          </span>
                        </span>
                        <span className="text-nabd-muted">{formatDate(r.createdAt)}</span>
                      </div>
                      <p className="text-sm leading-relaxed whitespace-pre-wrap">{r.body}</p>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="p-4 border-t border-nabd-border space-y-2.5 bg-nabd-surface">
              <label className="flex items-center gap-2 text-xs text-nabd-muted cursor-pointer">
                <input
                  type="checkbox"
                  checked={internalNote}
                  onChange={(e) => setInternalNote(e.target.checked)}
                  className="accent-nabd-coral"
                />
                حفظ كملاحظة داخلية لفريق الإدارة فقط
              </label>
              <div className="flex gap-2">
                <textarea
                  value={replyText}
                  onChange={(e) => setReplyText(e.target.value)}
                  rows={2}
                  placeholder="اكتب ردك على التذكرة..."
                  className="nabd-input resize-none flex-1"
                />
                <button
                  onClick={() => void sendReply()}
                  disabled={saving || !replyText.trim()}
                  className="nabd-btn-primary px-4 self-end"
                  aria-label="إرسال الرد"
                >
                  <Send className="w-4 h-4" />
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
