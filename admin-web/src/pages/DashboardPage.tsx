import { useEffect, useState, useCallback } from "react";
import {
  collection,
  getCountFromServer,
  getDocs,
  limit,
  orderBy,
  query,
  Timestamp,
  where,
} from "firebase/firestore";
import {
  Users,
  UserPlus,
  Activity,
  Film,
  Flag,
  Clock,
  LifeBuoy,
  RefreshCw,
} from "lucide-react";
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  XAxis,
  YAxis,
  Tooltip,
  BarChart,
  Bar,
  CartesianGrid,
} from "recharts";
import { requireDb } from "../lib/firebase";
import { canAccessSection, isAdminOrHigher } from "../lib/roles";
import { formatDate, formatNumber, extractFirebaseError } from "../lib/format";
import { StatusBadge } from "../components/StatusBadge";
import type { AuditLogRecord, AuthenticatedAdmin } from "../types/admin";

interface DashboardMetrics {
  totalUsers: number | null;
  newUsers7d: number | null;
  activeUsers7d: number | null;
  totalVideos: number | null;
  totalReports: number | null;
  pendingReports: number | null;
  openTickets: number | null;
}

interface DayBucket {
  day: string;
  users: number;
  videos: number;
}

export function DashboardPage({
  admin,
  onNotify,
}: {
  admin: AuthenticatedAdmin;
  onNotify: (type: "success" | "error" | "info", text: string) => void;
}) {
  const [metrics, setMetrics] = useState<DashboardMetrics>({
    totalUsers: null,
    newUsers7d: null,
    activeUsers7d: null,
    totalVideos: null,
    totalReports: null,
    pendingReports: null,
    openTickets: null,
  });
  const [chartData, setChartData] = useState<DayBucket[]>([]);
  const [recentLogs, setRecentLogs] = useState<AuditLogRecord[]>([]);
  const [loading, setLoading] = useState(true);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    try {
      const db = requireDb();
      const sevenDaysAgo = Timestamp.fromDate(
        new Date(Date.now() - 7 * 24 * 60 * 60 * 1000)
      );

      const nextMetrics: DashboardMetrics = {
        totalUsers: null,
        newUsers7d: null,
        activeUsers7d: null,
        totalVideos: null,
        totalReports: null,
        pendingReports: null,
        openTickets: null,
      };

      const tasks: Promise<void>[] = [];

      // Public profiles count works for all authenticated staff
      tasks.push(
        (async () => {
          const [totalSnap, newSnap, activeSnap] = await Promise.all([
            getCountFromServer(collection(db, "publicProfiles")),
            getCountFromServer(
              query(
                collection(db, "publicProfiles"),
                where("createdAt", ">=", sevenDaysAgo)
              )
            ),
            getCountFromServer(
              query(
                collection(db, "publicProfiles"),
                where("updatedAt", ">=", sevenDaysAgo)
              )
            ),
          ]);
          nextMetrics.totalUsers = totalSnap.data().count;
          nextMetrics.newUsers7d = newSnap.data().count;
          nextMetrics.activeUsers7d = activeSnap.data().count;
        })()
      );

      // Videos count
      tasks.push(
        (async () => {
          const snap = await getCountFromServer(collection(db, "videos"));
          nextMetrics.totalVideos = snap.data().count;
        })()
      );

      // Reports count (Moderator/Admin/SuperAdmin only)
      if (canAccessSection(admin.role, "reports")) {
        tasks.push(
          (async () => {
            const [allSnap, closedSnap] = await Promise.all([
              getCountFromServer(collection(db, "reports")),
              getCountFromServer(
                query(
                  collection(db, "reports"),
                  where("status", "in", ["RESOLVED", "DISMISSED"])
                )
              ),
            ]);
            const total = allSnap.data().count;
            nextMetrics.totalReports = total;
            nextMetrics.pendingReports = Math.max(0, total - closedSnap.data().count);
          })()
        );
      }

      // Support tickets count (Support/Admin/SuperAdmin only)
      if (canAccessSection(admin.role, "support")) {
        tasks.push(
          (async () => {
            const snap = await getCountFromServer(
              query(
                collection(db, "supportTickets"),
                where("status", "in", ["OPEN", "IN_PROGRESS"])
              )
            );
            nextMetrics.openTickets = snap.data().count;
          })()
        );
      }

      // Build 7-day growth buckets from real recent documents
      const buckets = new Map<string, DayBucket>();
      for (let i = 6; i >= 0; i--) {
        const d = new Date(Date.now() - i * 24 * 60 * 60 * 1000);
        const key = d.toISOString().slice(0, 10);
        const label = new Intl.DateTimeFormat("ar-IQ", {
          month: "numeric",
          day: "numeric",
        }).format(d);
        buckets.set(key, { day: label, users: 0, videos: 0 });
      }

      tasks.push(
        (async () => {
          const [profDocs, vidDocs] = await Promise.all([
            getDocs(
              query(
                collection(db, "publicProfiles"),
                orderBy("createdAt", "desc"),
                limit(200)
              )
            ),
            getDocs(
              query(
                collection(db, "videos"),
                orderBy("createdAt", "desc"),
                limit(200)
              )
            ),
          ]);
          profDocs.forEach((d) => {
            const ts = d.data().createdAt as Timestamp | undefined;
            if (!ts?.toDate) return;
            const key = ts.toDate().toISOString().slice(0, 10);
            const bucket = buckets.get(key);
            if (bucket) bucket.users += 1;
          });
          vidDocs.forEach((d) => {
            const ts = d.data().createdAt as Timestamp | undefined;
            if (!ts?.toDate) return;
            const key = ts.toDate().toISOString().slice(0, 10);
            const bucket = buckets.get(key);
            if (bucket) bucket.videos += 1;
          });
        })()
      );

      // Recent audit logs (Admin & SuperAdmin only)
      if (isAdminOrHigher(admin.role)) {
        tasks.push(
          (async () => {
            const snap = await getDocs(
              query(
                collection(db, "auditLogs"),
                orderBy("createdAt", "desc"),
                limit(8)
              )
            );
            setRecentLogs(
              snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<AuditLogRecord, "id">) }))
            );
          })()
        );
      }

      await Promise.all(tasks);
      setMetrics(nextMetrics);
      setChartData(Array.from(buckets.values()));
    } catch (err) {
      onNotify("error", extractFirebaseError(err));
    } finally {
      setLoading(false);
    }
  }, [admin.role, onNotify]);

  useEffect(() => {
    void loadDashboard();
  }, [loadDashboard]);

  const kpis = [
    {
      label: "إجمالي المستخدمين",
      value: metrics.totalUsers,
      icon: Users,
      accent: "text-blue-500 bg-blue-500/15",
      show: true,
    },
    {
      label: "مستخدمون جدد (7 أيام)",
      value: metrics.newUsers7d,
      icon: UserPlus,
      accent: "text-emerald-500 bg-emerald-500/15",
      show: true,
    },
    {
      label: "مستخدمون نشطون (7 أيام)*",
      value: metrics.activeUsers7d,
      icon: Activity,
      accent: "text-cyan-400 bg-cyan-500/15",
      show: true,
    },
    {
      label: "إجمالي المنشورات",
      value: metrics.totalVideos,
      icon: Film,
      accent: "text-nabd-coral bg-nabd-coral/15",
      show: true,
    },
    {
      label: "إجمالي البلاغات",
      value: metrics.totalReports,
      icon: Flag,
      accent: "text-rose-500 bg-rose-500/15",
      show: canAccessSection(admin.role, "reports"),
    },
    {
      label: "بلاغات قيد المراجعة",
      value: metrics.pendingReports,
      icon: Clock,
      accent: "text-amber-500 bg-amber-500/15",
      show: canAccessSection(admin.role, "reports"),
    },
    {
      label: "تذاكر الدعم المفتوحة",
      value: metrics.openTickets,
      icon: LifeBuoy,
      accent: "text-purple-400 bg-purple-500/15",
      show: canAccessSection(admin.role, "support"),
    },
  ].filter((k) => k.show);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-xl font-extrabold">نظرة عامة مباشرة</h3>
          <p className="text-xs text-nabd-muted mt-0.5">
            جميع الأرقام والمخططات تُجلب مباشرة من قاعدة Firestore الفعلية دون بيانات تجريبية.
          </p>
        </div>
        <button
          onClick={() => void loadDashboard()}
          disabled={loading}
          className="nabd-btn-secondary"
        >
          <RefreshCw className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
          تحديث
        </button>
      </div>

      {/* KPI Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {kpis.map((kpi) => {
          const Icon = kpi.icon;
          return (
            <div key={kpi.label} className="nabd-card p-5 flex items-center justify-between gap-4">
              <div>
                <p className="text-xs font-semibold text-nabd-muted mb-1">{kpi.label}</p>
                <p className="text-2xl font-extrabold text-nabd-text">
                  {loading || kpi.value === null ? "—" : formatNumber(kpi.value)}
                </p>
              </div>
              <div className={`w-11 h-11 rounded-2xl flex items-center justify-center shrink-0 ${kpi.accent}`}>
                <Icon className="w-5 h-5" />
              </div>
            </div>
          );
        })}
      </div>

      <p className="text-[11px] text-nabd-muted">
        * يُحتسب المستخدم النشط حالياً وفق تحديث الملف الشخصي (`updatedAt`) خلال آخر 7 أيام لأن تطبيق NABD لا يكتب حالياً حقل `lastActiveAt` مستقل.
      </p>

      {/* Charts */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        <div className="nabd-card p-5">
          <h4 className="font-bold text-sm mb-4">نمو المستخدمين الجدد (آخر 7 أيام)</h4>
          <div className="h-64 w-full" dir="ltr">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={chartData}>
                <defs>
                  <linearGradient id="nabdUsersGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#FE2C55" stopOpacity={0.35} />
                    <stop offset="95%" stopColor="#FE2C55" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(147,160,184,0.15)" />
                <XAxis dataKey="day" stroke="#93a0b8" fontSize={12} />
                <YAxis allowDecimals={false} stroke="#93a0b8" fontSize={12} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: "#111520",
                    borderColor: "#252d42",
                    borderRadius: "12px",
                    color: "#f3f6fc",
                  }}
                />
                <Area
                  type="monotone"
                  dataKey="users"
                  name="مستخدمون جدد"
                  stroke="#FE2C55"
                  strokeWidth={2.5}
                  fill="url(#nabdUsersGrad)"
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="nabd-card p-5">
          <h4 className="font-bold text-sm mb-4">المنشورات الجديدة (آخر 7 أيام)</h4>
          <div className="h-64 w-full" dir="ltr">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData}>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(147,160,184,0.15)" />
                <XAxis dataKey="day" stroke="#93a0b8" fontSize={12} />
                <YAxis allowDecimals={false} stroke="#93a0b8" fontSize={12} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: "#111520",
                    borderColor: "#252d42",
                    borderRadius: "12px",
                    color: "#f3f6fc",
                  }}
                />
                <Bar dataKey="videos" name="منشورات" fill="#25F4EE" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>

      {/* Recent Audit Activity */}
      {isAdminOrHigher(admin.role) && (
        <div className="nabd-card p-5">
          <h4 className="font-bold text-sm mb-4">آخر الأنشطة الإدارية</h4>
          {recentLogs.length === 0 ? (
            <p className="text-sm text-nabd-muted py-6 text-center">
              لا توجد عمليات إدارية مسجلة بعد.
            </p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="text-right text-xs text-nabd-muted border-b border-nabd-border">
                    <th className="py-2.5 px-3 font-semibold">المشرف</th>
                    <th className="py-2.5 px-3 font-semibold">العملية</th>
                    <th className="py-2.5 px-3 font-semibold">الهدف</th>
                    <th className="py-2.5 px-3 font-semibold">النتيجة</th>
                    <th className="py-2.5 px-3 font-semibold">الوقت</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-nabd-border/60">
                  {recentLogs.map((log) => (
                    <tr key={log.id} className="hover:bg-nabd-surfaceHigh/50">
                      <td className="py-2.5 px-3 font-semibold">
                        {log.actorEmail || log.actorUid}
                      </td>
                      <td className="py-2.5 px-3 font-mono text-xs">{log.action}</td>
                      <td className="py-2.5 px-3 text-nabd-muted font-mono text-xs">
                        {log.targetType}:{log.targetId.slice(0, 12)}
                      </td>
                      <td className="py-2.5 px-3">
                        <StatusBadge value={log.result} />
                      </td>
                      <td className="py-2.5 px-3 text-xs text-nabd-muted whitespace-nowrap">
                        {formatDate(log.createdAt)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
