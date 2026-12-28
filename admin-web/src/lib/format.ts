import type { Timestamp } from "firebase/firestore";

export function formatDate(ts?: Timestamp | null): string {
  if (!ts) return "—";
  try {
    const date = typeof ts.toDate === "function" ? ts.toDate() : new Date(ts as unknown as number);
    if (Number.isNaN(date.getTime())) return "—";
    return new Intl.DateTimeFormat("ar-IQ", {
      year: "numeric",
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    }).format(date);
  } catch {
    return "—";
  }
}

export function formatShortDate(ts?: Timestamp | null): string {
  if (!ts) return "—";
  try {
    const date = typeof ts.toDate === "function" ? ts.toDate() : new Date(ts as unknown as number);
    if (Number.isNaN(date.getTime())) return "—";
    return new Intl.DateTimeFormat("ar-IQ", {
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).format(date);
  } catch {
    return "—";
  }
}

export function formatNumber(value: number | undefined | null): string {
  return new Intl.NumberFormat("ar-IQ").format(value ?? 0);
}

/**
 * Validate external/media URLs to prevent javascript:/unsafe data: URI injection.
 */
export function safeImageSrc(url?: string | null): string | null {
  if (!url) return null;
  const trimmed = url.trim();
  if (!trimmed) return null;
  if (/^data:image\/(jpeg|jpg|png|webp);base64,[A-Za-z0-9+/=]+$/i.test(trimmed)) {
    return trimmed;
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol === "https:" || parsed.protocol === "http:") {
      return parsed.toString();
    }
  } catch {
    return null;
  }
  return null;
}

export function safeExternalHref(url?: string | null): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url.trim());
    if (parsed.protocol === "https:" || parsed.protocol === "http:") {
      return parsed.toString();
    }
  } catch {
    return null;
  }
  return null;
}

export function formatDuration(ms?: number): string {
  if (!ms || ms <= 0) return "—";
  const totalSec = Math.round(ms / 1000);
  const mins = Math.floor(totalSec / 60);
  const secs = totalSec % 60;
  return `${mins}:${secs.toString().padStart(2, "0")}`;
}

export function extractFirebaseError(err: unknown): string {
  const anyErr = err as { code?: string; message?: string };
  if (anyErr?.code === "permission-denied" || anyErr?.code === "functions/permission-denied") {
    return "ليس لديك صلاحية تنفيذ هذا الإجراء.";
  }
  if (anyErr?.code === "functions/unauthenticated") {
    return "انتهت جلسة تسجيل الدخول، يرجى إعادة الدخول.";
  }
  if (anyErr?.code === "functions/not-found" || anyErr?.code === "functions/unavailable") {
    return "وظيفة الخادم غير منشورة حالياً. يتطلب نشر Cloud Functions ترقية الخطة إلى Blaze وتثبيت Functions.";
  }
  if (anyErr?.code === "functions/internal") {
    return "حدث خطأ داخلي في الخادم أو لم يتم نشر Cloud Functions بعد.";
  }
  return anyErr?.message || "حدث خطأ غير متوقع، حاول مجدداً.";
}
