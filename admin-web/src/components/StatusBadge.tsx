const STATUS_MAP: Record<string, { label: string; cls: string }> = {
  // Reports
  OPEN: { label: "مفتوح", cls: "bg-nabd-coral/15 text-nabd-coral border-nabd-coral/35" },
  IN_REVIEW: { label: "قيد المراجعة", cls: "bg-amber-500/15 text-amber-500 border-amber-500/35" },
  RESOLVED: { label: "تم الحل", cls: "bg-emerald-500/15 text-emerald-500 border-emerald-500/35" },
  DISMISSED: { label: "مرفوض", cls: "bg-slate-500/15 text-slate-400 border-slate-500/35" },
  // Tickets
  IN_PROGRESS: { label: "قيد المتابعة", cls: "bg-blue-500/15 text-blue-500 border-blue-500/35" },
  CLOSED: { label: "مغلق", cls: "bg-slate-500/15 text-slate-400 border-slate-500/35" },
  // Priorities
  LOW: { label: "منخفضة", cls: "bg-slate-500/15 text-slate-400 border-slate-500/30" },
  NORMAL: { label: "عادية", cls: "bg-blue-500/15 text-blue-500 border-blue-500/30" },
  HIGH: { label: "مرتفعة", cls: "bg-amber-500/15 text-amber-500 border-amber-500/30" },
  URGENT: { label: "عاجلة", cls: "bg-red-500/15 text-red-500 border-red-500/35" },
  // Accounts & Content
  ACTIVE: { label: "نشط", cls: "bg-emerald-500/15 text-emerald-500 border-emerald-500/35" },
  DISABLED: { label: "معطّل", cls: "bg-amber-500/15 text-amber-500 border-amber-500/35" },
  BANNED: { label: "محظور", cls: "bg-red-500/15 text-red-500 border-red-500/35" },
  HIDDEN: { label: "مخفي", cls: "bg-amber-500/15 text-amber-500 border-amber-500/35" },
  REMOVED: { label: "مُزال", cls: "bg-red-500/15 text-red-500 border-red-500/35" },
  // Audit results
  SUCCESS: { label: "نجاح", cls: "bg-emerald-500/15 text-emerald-500 border-emerald-500/35" },
  FAILURE: { label: "فشل", cls: "bg-red-500/15 text-red-500 border-red-500/35" },
};

export function StatusBadge({ value }: { value?: string }) {
  const key = (value || "ACTIVE").toUpperCase();
  const cfg = STATUS_MAP[key] || {
    label: value || "—",
    cls: "bg-slate-500/15 text-slate-400 border-slate-500/30",
  };
  return (
    <span
      className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold border whitespace-nowrap ${cfg.cls}`}
    >
      {cfg.label}
    </span>
  );
}
