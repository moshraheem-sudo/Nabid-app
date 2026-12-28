import type { AdminRole, NavSection } from "../types/admin";

export const ALL_ROLES: AdminRole[] = [
  "SUPER_ADMIN",
  "ADMIN",
  "MODERATOR",
  "SUPPORT",
];

export const ROLE_LABELS: Record<AdminRole, string> = {
  SUPER_ADMIN: "مشرف أعلى",
  ADMIN: "مشرف عام",
  MODERATOR: "مراجع محتوى",
  SUPPORT: "دعم فني",
};

export const ROLE_DESCRIPTIONS: Record<AdminRole, string> = {
  SUPER_ADMIN: "صلاحيات كاملة: إدارة المشرفين، حذف الحسابات، المستخدمين، المحتوى، البلاغات، الدعم وسجل العمليات.",
  ADMIN: "إدارة المستخدمين وتعطيلهم، إدارة المحتوى والبلاغات، تذاكر الدعم، وعرض سجل العمليات.",
  MODERATOR: "مراجعة البلاغات وإخفاء/استعادة المحتوى المخالف وحذف التعليقات فقط.",
  SUPPORT: "عرض تذاكر الدعم الفني والرد عليها وتغيير حالتها وأولويتها فقط.",
};

export const ROLE_BADGE_COLORS: Record<AdminRole, string> = {
  SUPER_ADMIN: "bg-nabd-coral/15 text-nabd-coral border-nabd-coral/35",
  ADMIN: "bg-blue-500/15 text-blue-500 border-blue-500/35",
  MODERATOR: "bg-amber-500/15 text-amber-500 border-amber-500/35",
  SUPPORT: "bg-emerald-500/15 text-emerald-500 border-emerald-500/35",
};

export function isValidAdminRole(value: unknown): value is AdminRole {
  return (
    typeof value === "string" &&
    (ALL_ROLES as string[]).includes(value)
  );
}

export function canAccessSection(role: AdminRole, section: NavSection): boolean {
  switch (section) {
    case "dashboard":
      return true;
    case "users":
      return role === "SUPER_ADMIN" || role === "ADMIN";
    case "reports":
      return role === "SUPER_ADMIN" || role === "ADMIN" || role === "MODERATOR";
    case "support":
      return role === "SUPER_ADMIN" || role === "ADMIN" || role === "SUPPORT";
    case "content":
      return role === "SUPER_ADMIN" || role === "ADMIN" || role === "MODERATOR";
    case "admins":
      return role === "SUPER_ADMIN" || role === "ADMIN";
    default:
      return false;
  }
}

export const isSuperAdmin = (role: AdminRole) => role === "SUPER_ADMIN";
export const isAdminOrHigher = (role: AdminRole) =>
  role === "SUPER_ADMIN" || role === "ADMIN";
export const canDeleteContent = (role: AdminRole) =>
  role === "SUPER_ADMIN" || role === "ADMIN";
export const canManageAdmins = (role: AdminRole) => role === "SUPER_ADMIN";
