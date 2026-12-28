import { useEffect, useState, useCallback, useMemo } from "react";
import {
  collection,
  deleteDoc,
  doc,
  getCountFromServer,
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
import {
  Search,
  RefreshCw,
  EyeOff,
  RotateCcw,
  Trash2,
  ExternalLink,
  Film,
  Image as ImageIcon,
  ChevronLeft,
} from "lucide-react";
import { requireDb } from "../lib/firebase";
import { canDeleteContent } from "../lib/roles";
import { logAuditEvent } from "../lib/audit";
import {
  extractFirebaseError,
  formatDate,
  formatDuration,
  safeExternalHref,
  safeImageSrc,
} from "../lib/format";
import { StatusBadge } from "../components/StatusBadge";
import { ConfirmDialog } from "../components/ConfirmDialog";
import type { AuthenticatedAdmin, VideoRecord } from "../types/admin";

const PAGE_SIZE = 24;

export function ContentPage({
  admin,
  onNotify,
}: {
  admin: AuthenticatedAdmin;
  onNotify: (type: "success" | "error" | "info", text: string) => void;
}) {
  const [items, setItems] = useState<VideoRecord[]>([]);
  const [reportCounts, setReportCounts] = useState<Record<string, number>>({});
  const [lastDoc, setLastDoc] = useState<QueryDocumentSnapshot<DocumentData> | null>(null);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);

  const [search, setSearch] = useState("");
  const [mediaFilter, setMediaFilter] = useState<string>("ALL");
  const [modFilter, setModFilter] = useState<string>("ALL");

  const [confirmDelete, setConfirmDelete] = useState<VideoRecord | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);

  const fetchPage = useCallback(
    async (append: boolean) => {
      if (append) setLoadingMore(true);
      else setLoading(true);
      try {
        const db = requireDb();
        const base = [orderBy("createdAt", "desc"), limit(PAGE_SIZE)];
        const q =
          append && lastDoc
            ? query(collection(db, "videos"), ...base, startAfter(lastDoc))
            : query(collection(db, "videos"), ...base);
        const snap = await getDocs(q);
        const rows = snap.docs.map((d) => ({
          id: d.id,
          ...(d.data() as Omit<VideoRecord, "id">),
        }));
        setItems((prev) => (append ? [...prev, ...rows] : rows));
        setLastDoc(snap.docs[snap.docs.length - 1] || null);
        setHasMore(snap.docs.length === PAGE_SIZE);

        // Fetch linked report counts in parallel (best-effort)
        const countEntries = await Promise.all(
          rows.map(async (r) => {
            try {
              const cnt = await getCountFromServer(
                query(collection(db, "reports"), where("targetId", "==", r.id))
              );
              return [r.id, cnt.data().count] as const;
            } catch {
              return [r.id, 0] as const;
            }
          })
        );
        setReportCounts((prev) => {
          const next = append ? { ...prev } : {};
          for (const [id, c] of countEntries) next[id] = c;
          return next;
        });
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
    return items.filter((v) => {
      const mType = v.mediaType || "VIDEO";
      const mod = v.moderationStatus || "ACTIVE";
      if (mediaFilter !== "ALL" && mType !== mediaFilter) return false;
      if (modFilter !== "ALL" && mod !== modFilter) return false;
      if (!q) return true;
      return (
        v.title?.toLowerCase().includes(q) ||
        v.description?.toLowerCase().includes(q) ||
        v.authorName?.toLowerCase().includes(q) ||
        v.authorUsername?.toLowerCase().includes(q) ||
        v.id.toLowerCase().includes(q)
      );
    });
  }, [items, search, mediaFilter, modFilter]);

  const setModeration = async (
    item: VideoRecord,
    status: "ACTIVE" | "HIDDEN" | "REMOVED",
    note: string
  ) => {
    setBusyId(item.id);
    try {
      const db = requireDb();
      await updateDoc(doc(db, "videos", item.id), {
        moderationStatus: status,
        moderationNote: note.slice(0, 300),
        moderatedBy: admin.uid,
        moderatedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      await logAuditEvent({
        admin,
        action: `CONTENT_${status}`,
        targetType: "VIDEO",
        targetId: item.id,
        details: `${item.title} (${note})`,
      });
      setItems((prev) =>
        prev.map((x) =>
          x.id === item.id ? { ...x, moderationStatus: status, moderationNote: note } : x
        )
      );
      onNotify(
        "success",
        status === "ACTIVE" ? "تمت استعادة المنشور." : "تم إخفاء المنشور ومراجعته."
      );
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
    } finally {
      setBusyId(null);
    }
  };

  const deleteForever = async () => {
    if (!confirmDelete) return;
    setBusyId(confirmDelete.id);
    try {
      const db = requireDb();
      // Remove comments subcollection first to avoid orphaned docs
      const commentsSnap = await getDocs(
        query(collection(db, "videos", confirmDelete.id, "comments"), limit(100))
      );
      await Promise.all(commentsSnap.docs.map((c) => deleteDoc(c.ref)));
      await deleteDoc(doc(db, "videos", confirmDelete.id));
      await logAuditEvent({
        admin,
        action: "CONTENT_DELETE",
        targetType: "VIDEO",
        targetId: confirmDelete.id,
        details: confirmDelete.title,
      });
      setItems((prev) => prev.filter((x) => x.id !== confirmDelete.id));
      onNotify("success", "تم حذف المنشور وتعليقاته نهائياً.");
      setConfirmDelete(null);
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
    } finally {
      setBusyId(null);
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
            placeholder="بحث بالعنوان، الوصف أو صاحب المحتوى..."
            className="nabd-input pr-10"
          />
        </div>
        <select
          value={mediaFilter}
          onChange={(e) => setMediaFilter(e.target.value)}
          className="nabd-input w-auto min-w-[125px]"
        >
          <option value="ALL">الكل</option>
          <option value="VIDEO">فيديو</option>
          <option value="PHOTO">صورة</option>
        </select>
        <select
          value={modFilter}
          onChange={(e) => setModFilter(e.target.value)}
          className="nabd-input w-auto min-w-[130px]"
        >
          <option value="ALL">كل الحالات</option>
          <option value="ACTIVE">نشط</option>
          <option value="HIDDEN">مخفي</option>
          <option value="REMOVED">مُزال</option>
        </select>
        <button onClick={() => void fetchPage(false)} className="nabd-btn-secondary">
          <RefreshCw className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
          تحديث
        </button>
      </div>

      {loading ? (
        <div className="nabd-card py-16 text-center text-nabd-muted">جارٍ تحميل المنشورات...</div>
      ) : filtered.length === 0 ? (
        <div className="nabd-card py-16 text-center text-nabd-muted">لا توجد منشورات مطابقة.</div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
          {filtered.map((item) => {
            const isPhoto = item.mediaType === "PHOTO";
            const imgUrl = isPhoto ? safeImageSrc(item.sourceUrl) : null;
            const mediaHref = safeExternalHref(item.sourceUrl);
            const mod = item.moderationStatus || "ACTIVE";
            const repCount = reportCounts[item.id] || 0;

            return (
              <div key={item.id} className="nabd-card overflow-hidden flex flex-col">
                <div className="h-40 bg-nabd-surfaceHigh relative flex items-center justify-center border-b border-nabd-border overflow-hidden">
                  {imgUrl ? (
                    <img src={imgUrl} alt={item.title} className="w-full h-full object-cover" />
                  ) : (
                    <div className="flex flex-col items-center gap-1.5 text-nabd-muted">
                      {isPhoto ? <ImageIcon className="w-8 h-8" /> : <Film className="w-8 h-8" />}
                      <span className="text-xs">
                        {item.sourceType === "FILE"
                          ? "ملف محلي على جهاز المستخدم"
                          : isPhoto
                            ? "صورة"
                            : `فيديو • ${formatDuration(item.durationMs)}`}
                      </span>
                    </div>
                  )}
                  <div className="absolute top-2.5 right-2.5 flex items-center gap-1.5">
                    <StatusBadge value={mod} />
                    {repCount > 0 && (
                      <span className="px-2 py-0.5 rounded-full text-xs font-bold bg-red-600 text-white">
                        {repCount} بلاغ
                      </span>
                    )}
                  </div>
                </div>

                <div className="p-4 flex-1 flex flex-col gap-2">
                  <div className="flex items-start justify-between gap-2">
                    <h4 className="font-bold text-sm line-clamp-1">{item.title}</h4>
                    {mediaHref && (
                      <a
                        href={mediaHref}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="text-nabd-muted hover:text-nabd-coral shrink-0"
                        title="فتح الرابط"
                      >
                        <ExternalLink className="w-4 h-4" />
                      </a>
                    )}
                  </div>
                  {item.description && (
                    <p className="text-xs text-nabd-muted line-clamp-2">{item.description}</p>
                  )}
                  <div className="text-xs text-nabd-muted mt-auto pt-2 border-t border-nabd-border/70 flex items-center justify-between gap-2">
                    <span className="truncate font-semibold">
                      {item.authorName} (@{item.authorUsername})
                    </span>
                    <span className="shrink-0">{formatDate(item.createdAt)}</span>
                  </div>
                  <div className="flex items-center gap-2 pt-2">
                    {mod === "ACTIVE" ? (
                      <button
                        disabled={busyId === item.id}
                        onClick={() => void setModeration(item, "HIDDEN", "إخفاء للمراجعة")}
                        className="nabd-btn-secondary flex-1 text-xs py-2"
                      >
                        <EyeOff className="w-3.5 h-3.5" />
                        إخفاء
                      </button>
                    ) : (
                      <button
                        disabled={busyId === item.id}
                        onClick={() => void setModeration(item, "ACTIVE", "استعادة المنشور")}
                        className="nabd-btn-secondary flex-1 text-xs py-2 text-emerald-500"
                      >
                        <RotateCcw className="w-3.5 h-3.5" />
                        استعادة
                      </button>
                    )}
                    {canDeleteContent(admin.role) && (
                      <button
                        disabled={busyId === item.id}
                        onClick={() => setConfirmDelete(item)}
                        className="p-2 rounded-xl border border-red-500/30 text-red-500 hover:bg-red-500/15 transition"
                        title="حذف نهائي"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {hasMore && (
        <div className="flex justify-center">
          <button onClick={() => void fetchPage(true)} disabled={loadingMore} className="nabd-btn-secondary">
            {loadingMore ? "جارٍ التحميل..." : "تحميل المزيد"}
            <ChevronLeft className="w-4 h-4" />
          </button>
        </div>
      )}

      <ConfirmDialog
        open={Boolean(confirmDelete)}
        title="حذف المنشور نهائياً"
        description={`سيتم حذف "${confirmDelete?.title}" مع جميع تعليقاته من قاعدة البيانات نهائياً.`}
        confirmLabel="حذف نهائي"
        danger
        loading={busyId === confirmDelete?.id}
        onConfirm={() => void deleteForever()}
        onCancel={() => setConfirmDelete(null)}
      />
    </div>
  );
}
