import { useState, type ReactNode } from "react";
import {
  LayoutDashboard,
  Users,
  Flag,
  LifeBuoy,
  Film,
  ShieldCheck,
  Sun,
  Moon,
  LogOut,
  Menu,
  X,
} from "lucide-react";
import type { AuthenticatedAdmin, NavSection } from "../types/admin";
import { canAccessSection, ROLE_BADGE_COLORS, ROLE_LABELS } from "../lib/roles";
import { safeImageSrc } from "../lib/format";

interface NavItem {
  id: NavSection;
  label: string;
  icon: typeof LayoutDashboard;
}

const NAV_ITEMS: NavItem[] = [
  { id: "dashboard", label: "الرئيسية", icon: LayoutDashboard },
  { id: "users", label: "المستخدمون", icon: Users },
  { id: "reports", label: "البلاغات", icon: Flag },
  { id: "support", label: "الدعم الفني", icon: LifeBuoy },
  { id: "content", label: "المحتوى", icon: Film },
  { id: "admins", label: "المشرفون والسجل", icon: ShieldCheck },
];

interface LayoutProps {
  admin: AuthenticatedAdmin;
  activeSection: NavSection;
  onSelectSection: (section: NavSection) => void;
  darkMode: boolean;
  onToggleTheme: () => void;
  onSignOut: () => void;
  children: ReactNode;
}

export function Layout({
  admin,
  activeSection,
  onSelectSection,
  darkMode,
  onToggleTheme,
  onSignOut,
  children,
}: LayoutProps) {
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const allowedItems = NAV_ITEMS.filter((item) =>
    canAccessSection(admin.role, item.id)
  );
  const avatar = safeImageSrc(admin.photoURL);

  const handleSelect = (section: NavSection) => {
    onSelectSection(section);
    setSidebarOpen(false);
  };

  return (
    <div className="min-h-screen bg-nabd-bg text-nabd-text flex">
      {/* Mobile backdrop */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-30 bg-black/60 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar (RTL right side) */}
      <aside
        className={`fixed lg:sticky top-0 right-0 z-40 h-screen w-64 bg-nabd-surface border-l border-nabd-border flex flex-col transition-transform duration-200 ${
          sidebarOpen ? "translate-x-0" : "translate-x-full lg:translate-x-0"
        }`}
      >
        <div className="h-16 px-5 border-b border-nabd-border flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-nabd-coral to-rose-700 text-white font-black text-lg flex items-center justify-center shadow shadow-nabd-coral/30">
              ن
            </div>
            <div>
              <p className="font-extrabold text-base leading-tight">
                نبض <span className="text-nabd-coral">الإدارة</span>
              </p>
              <p className="text-[11px] text-nabd-muted">NABD Control Panel</p>
            </div>
          </div>
          <button
            onClick={() => setSidebarOpen(false)}
            className="lg:hidden p-1.5 rounded-lg text-nabd-muted hover:text-nabd-text"
            aria-label="إغلاق القائمة"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <nav className="flex-1 p-3 space-y-1 overflow-y-auto">
          {allowedItems.map((item) => {
            const Icon = item.icon;
            const active = activeSection === item.id;
            return (
              <button
                key={item.id}
                onClick={() => handleSelect(item.id)}
                className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-semibold transition ${
                  active
                    ? "bg-nabd-coral text-white shadow-sm shadow-nabd-coral/25"
                    : "text-nabd-muted hover:text-nabd-text hover:bg-nabd-surfaceHigh"
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </nav>

        <div className="p-3 border-t border-nabd-border">
          <button
            onClick={onSignOut}
            className="w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-semibold text-red-400 hover:bg-red-500/10 transition"
          >
            <LogOut className="w-4 h-4" />
            <span>تسجيل الخروج</span>
          </button>
        </div>
      </aside>

      {/* Main area */}
      <div className="flex-1 min-w-0 flex flex-col">
        <header className="sticky top-0 z-20 h-16 bg-nabd-surface/90 backdrop-blur border-b border-nabd-border px-4 lg:px-7 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <button
              onClick={() => setSidebarOpen(true)}
              className="lg:hidden p-2 rounded-xl bg-nabd-surfaceHigh border border-nabd-border text-nabd-text"
              aria-label="فتح القائمة"
            >
              <Menu className="w-5 h-5" />
            </button>
            <h2 className="font-extrabold text-base lg:text-lg truncate">
              {NAV_ITEMS.find((i) => i.id === activeSection)?.label || "لوحة الإدارة"}
            </h2>
          </div>

          <div className="flex items-center gap-3 shrink-0">
            <button
              onClick={onToggleTheme}
              className="p-2 rounded-xl bg-nabd-surfaceHigh border border-nabd-border text-nabd-text hover:border-nabd-coral/50 transition"
              title={darkMode ? "التبديل إلى الوضع الفاتح" : "التبديل إلى الوضع الداكن"}
              aria-label="تبديل المظهر"
            >
              {darkMode ? <Sun className="w-4 h-4 text-amber-400" /> : <Moon className="w-4 h-4 text-slate-600" />}
            </button>

            <div className="hidden sm:flex flex-col items-end">
              <span className="text-sm font-bold leading-tight">{admin.displayName}</span>
              <span
                className={`mt-0.5 text-[11px] font-semibold px-2 py-0.5 rounded-full border ${ROLE_BADGE_COLORS[admin.role]}`}
              >
                {ROLE_LABELS[admin.role]}
              </span>
            </div>

            {avatar ? (
              <img
                src={avatar}
                alt={admin.displayName}
                className="w-9 h-9 rounded-full object-cover border border-nabd-border"
                referrerPolicy="no-referrer"
              />
            ) : (
              <div className="w-9 h-9 rounded-full bg-nabd-surfaceHigh border border-nabd-border flex items-center justify-center font-bold text-sm text-nabd-coral">
                {admin.displayName.slice(0, 1)}
              </div>
            )}
          </div>
        </header>

        <main className="flex-1 p-4 lg:p-7 max-w-[1440px] w-full mx-auto">
          {children}
        </main>
      </div>
    </div>
  );
}
