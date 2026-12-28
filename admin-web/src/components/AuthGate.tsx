import { ShieldAlert, Lock, LogOut, Settings, Copy, Check } from "lucide-react";
import { useState } from "react";
import type { User } from "firebase/auth";
import { FIREBASE_DATABASE_ID, FIREBASE_PROJECT_ID } from "../lib/firebase";

export function MissingConfigScreen() {
  return (
    <div className="min-h-screen bg-nabd-bg flex items-center justify-center p-6">
      <div className="nabd-card max-w-xl w-full p-8 text-center">
        <div className="w-16 h-16 rounded-2xl bg-amber-500/15 text-amber-500 flex items-center justify-center mx-auto mb-5">
          <Settings className="w-8 h-8" />
        </div>
        <h1 className="text-2xl font-extrabold mb-2">إعدادات Firebase Web غير مكتملة</h1>
        <p className="text-sm text-nabd-muted leading-relaxed mb-6">
          لوحة إدارة <strong>نبض (NABD)</strong> مرتبطة بالمشروع الفعلي{" "}
          <code className="px-1.5 py-0.5 rounded bg-nabd-surfaceHigh text-nabd-coral text-xs">
            {FIREBASE_PROJECT_ID}
          </code>{" "}
          وقاعدة البيانات المسماة{" "}
          <code className="px-1.5 py-0.5 rounded bg-nabd-surfaceHigh text-nabd-cyan text-xs">
            {FIREBASE_DATABASE_ID}
          </code>
          .
        </p>
        <div className="text-right bg-nabd-surfaceHigh border border-nabd-border rounded-xl p-4 text-sm space-y-2 mb-4">
          <p className="font-bold text-nabd-text">خطوات التفعيل (دقيقة واحدة):</p>
          <ol className="list-decimal list-inside space-y-1.5 text-nabd-muted">
            <li>افتح Firebase Console ← Project Settings ← Your apps ← Add Web App.</li>
            <li>انسخ الملف <code className="text-xs">admin-web/.env.example</code> إلى <code className="text-xs">admin-web/.env.local</code>.</li>
            <li>أدخل قيمتَي <code className="text-xs">VITE_FIREBASE_API_KEY</code> و<code className="text-xs">VITE_FIREBASE_APP_ID</code>.</li>
            <li>أعد بناء اللوحة ونشرها عبر Firebase Hosting.</li>
          </ol>
        </div>
      </div>
    </div>
  );
}

export function LoginScreen({
  onSignIn,
  loading,
  error,
}: {
  onSignIn: () => void;
  loading: boolean;
  error: string | null;
}) {
  return (
    <div className="min-h-screen bg-nabd-bg relative overflow-hidden flex items-center justify-center p-6">
      <div className="pointer-events-none absolute -top-28 -right-28 w-80 h-80 rounded-full bg-nabd-coral/15 blur-3xl" />
      <div className="pointer-events-none absolute -bottom-28 -left-28 w-80 h-80 rounded-full bg-nabd-cyan/10 blur-3xl" />

      <div className="nabd-card relative z-10 w-full max-w-md p-8 text-center">
        <div className="w-16 h-16 rounded-2xl bg-gradient-to-br from-nabd-coral to-rose-700 text-white font-black text-3xl flex items-center justify-center mx-auto mb-4 shadow-lg shadow-nabd-coral/25">
          ن
        </div>
        <h1 className="text-2xl font-extrabold text-nabd-text mb-1">
          لوحة إدارة <span className="text-nabd-coral">نبض</span>
        </h1>
        <p className="text-sm text-nabd-muted mb-6">
          دخول مخصص للمشرفين وفريق الدعم المعتمدين عبر صلاحيات Firebase.
        </p>

        {error && (
          <div className="mb-5 rounded-xl bg-red-500/10 border border-red-500/30 p-3 text-sm text-red-400">
            {error}
          </div>
        )}

        <button
          onClick={onSignIn}
          disabled={loading}
          className="w-full flex items-center justify-center gap-3 rounded-xl bg-white hover:bg-slate-100 text-slate-900 font-bold text-sm px-5 py-3.5 shadow-md transition disabled:opacity-60"
        >
          <Lock className="w-4 h-4 text-nabd-coral" />
          {loading ? "جارٍ التحقق من الصلاحيات..." : "تسجيل الدخول بحساب Google"}
        </button>

        <div className="mt-6 pt-5 border-t border-nabd-border text-xs text-nabd-muted space-y-1">
          <p>المشروع المرتبط: <span className="font-mono">{FIREBASE_PROJECT_ID}</span></p>
          <p>الوصول محمي عبر Custom Claims وقواعد Firestore</p>
        </div>
      </div>
    </div>
  );
}

export function UnauthorizedScreen({
  user,
  onSignOut,
  onRefreshClaims,
  refreshing,
}: {
  user: User;
  onSignOut: () => void;
  onRefreshClaims: () => void;
  refreshing: boolean;
}) {
  const [copied, setCopied] = useState(false);

  const copyUid = async () => {
    try {
      await navigator.clipboard.writeText(user.uid);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard blocked
    }
  };

  return (
    <div className="min-h-screen bg-nabd-bg flex items-center justify-center p-6">
      <div className="nabd-card max-w-lg w-full p-8 text-center">
        <div className="w-16 h-16 rounded-2xl bg-red-500/15 text-red-500 flex items-center justify-center mx-auto mb-5">
          <ShieldAlert className="w-8 h-8" />
        </div>
        <h1 className="text-2xl font-extrabold text-nabd-text mb-2">غير مصرح لك بالدخول</h1>
        <p className="text-sm text-nabd-muted leading-relaxed mb-5">
          تم تسجيل الدخول بالحساب التالي، لكنه لا يمتلك دور مشرف (Custom Claim) في مشروع NABD.
        </p>

        <div className="bg-nabd-surfaceHigh border border-nabd-border rounded-xl p-4 text-right text-sm space-y-2 mb-6">
          <div className="flex items-center justify-between gap-2">
            <span className="text-nabd-muted">البريد:</span>
            <span className="font-semibold text-nabd-text ltr">{user.email || "—"}</span>
          </div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-nabd-muted">UID:</span>
            <button
              onClick={copyUid}
              className="inline-flex items-center gap-1.5 font-mono text-xs bg-nabd-surface px-2 py-1 rounded-lg border border-nabd-border hover:border-nabd-coral transition"
            >
              {copied ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Copy className="w-3.5 h-3.5" />}
              <span>{user.uid}</span>
            </button>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-center gap-3">
          <button
            onClick={onRefreshClaims}
            disabled={refreshing}
            className="nabd-btn-secondary"
          >
            {refreshing ? "جارٍ الفحص..." : "إعادة التحقق من الصلاحية"}
          </button>
          <button onClick={onSignOut} className="nabd-btn-danger">
            <LogOut className="w-4 h-4" />
            تسجيل الخروج
          </button>
        </div>
      </div>
    </div>
  );
}
