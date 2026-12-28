import { useCallback, useEffect, useState } from "react";
import {
  onAuthStateChanged,
  signInWithPopup,
  signOut,
  type User,
} from "firebase/auth";
import { auth, googleProvider, isFirebaseConfigured, requireAuth } from "./lib/firebase";
import { canAccessSection, isValidAdminRole } from "./lib/roles";
import { extractFirebaseError } from "./lib/format";
import { Layout } from "./components/Layout";
import {
  LoginScreen,
  MissingConfigScreen,
  UnauthorizedScreen,
} from "./components/AuthGate";
import { ToastContainer, type ToastMessage, type ToastType } from "./components/Toast";
import { DashboardPage } from "./pages/DashboardPage";
import { UsersPage } from "./pages/UsersPage";
import { ReportsPage } from "./pages/ReportsPage";
import { SupportPage } from "./pages/SupportPage";
import { ContentPage } from "./pages/ContentPage";
import { AdminsPage } from "./pages/AdminsPage";
import type { AuthenticatedAdmin, NavSection } from "./types/admin";

let toastSeq = 1;

export function App() {
  const [darkMode, setDarkMode] = useState(true);
  const [initializing, setInitializing] = useState(isFirebaseConfigured);
  const [fbUser, setFbUser] = useState<User | null>(null);
  const [admin, setAdmin] = useState<AuthenticatedAdmin | null>(null);
  const [authLoading, setAuthLoading] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [refreshingClaims, setRefreshingClaims] = useState(false);
  const [activeSection, setActiveSection] = useState<NavSection>("dashboard");
  const [toasts, setToasts] = useState<ToastMessage[]>([]);

  const notify = useCallback((type: ToastType, text: string) => {
    const id = toastSeq++;
    setToasts((prev) => [...prev, { id, type, text }]);
  }, []);

  const dismissToast = useCallback((id: number) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  useEffect(() => {
    const root = document.documentElement;
    if (darkMode) root.classList.add("dark");
    else root.classList.remove("dark");
  }, [darkMode]);

  const resolveAdminFromUser = useCallback(async (user: User | null, forceRefresh = false) => {
    if (!user) {
      setFbUser(null);
      setAdmin(null);
      setInitializing(false);
      return;
    }
    setFbUser(user);
    try {
      const token = await user.getIdTokenResult(forceRefresh);
      const role = token.claims.role;
      if (isValidAdminRole(role)) {
        setAdmin({
          uid: user.uid,
          email: user.email || "",
          displayName: user.displayName || user.email?.split("@")[0] || "مشرف",
          photoURL: user.photoURL || "",
          role,
        });
      } else {
        setAdmin(null);
      }
    } catch {
      setAdmin(null);
    } finally {
      setInitializing(false);
    }
  }, []);

  useEffect(() => {
    if (!isFirebaseConfigured || !auth) return;
    const unsub = onAuthStateChanged(auth, (user) => {
      void resolveAdminFromUser(user, false);
    });
    return () => unsub();
  }, [resolveAdminFromUser]);

  const handleSignIn = async () => {
    setAuthLoading(true);
    setAuthError(null);
    try {
      const cred = await signInWithPopup(requireAuth(), googleProvider);
      await resolveAdminFromUser(cred.user, true);
    } catch (err) {
      setAuthError(extractFirebaseError(err));
    } finally {
      setAuthLoading(false);
    }
  };

  const handleSignOut = async () => {
    try {
      await signOut(requireAuth());
      setAdmin(null);
      setFbUser(null);
      setActiveSection("dashboard");
    } catch (err) {
      notify("error", extractFirebaseError(err));
    }
  };

  const handleRefreshClaims = async () => {
    if (!fbUser) return;
    setRefreshingClaims(true);
    await resolveAdminFromUser(fbUser, true);
    setRefreshingClaims(false);
  };

  if (!isFirebaseConfigured) {
    return <MissingConfigScreen />;
  }

  if (initializing) {
    return (
      <div className="min-h-screen bg-nabd-bg flex items-center justify-center">
        <div className="text-center space-y-3">
          <div className="w-12 h-12 rounded-2xl bg-nabd-coral text-white font-black text-2xl flex items-center justify-center mx-auto animate-pulse">
            ن
          </div>
          <p className="text-sm text-nabd-muted">جارٍ التحقق من الجلسة والصلاحيات...</p>
        </div>
      </div>
    );
  }

  if (!fbUser) {
    return (
      <LoginScreen
        onSignIn={() => void handleSignIn()}
        loading={authLoading}
        error={authError}
      />
    );
  }

  if (!admin) {
    return (
      <UnauthorizedScreen
        user={fbUser}
        onSignOut={() => void handleSignOut()}
        onRefreshClaims={() => void handleRefreshClaims()}
        refreshing={refreshingClaims}
      />
    );
  }

  const safeSection: NavSection = canAccessSection(admin.role, activeSection)
    ? activeSection
    : "dashboard";

  return (
    <>
      <Layout
        admin={admin}
        activeSection={safeSection}
        onSelectSection={setActiveSection}
        darkMode={darkMode}
        onToggleTheme={() => setDarkMode((d) => !d)}
        onSignOut={() => void handleSignOut()}
      >
        {safeSection === "dashboard" && <DashboardPage admin={admin} onNotify={notify} />}
        {safeSection === "users" && <UsersPage admin={admin} onNotify={notify} />}
        {safeSection === "reports" && <ReportsPage admin={admin} onNotify={notify} />}
        {safeSection === "support" && <SupportPage admin={admin} onNotify={notify} />}
        {safeSection === "content" && <ContentPage admin={admin} onNotify={notify} />}
        {safeSection === "admins" && <AdminsPage admin={admin} onNotify={notify} />}
      </Layout>
      <ToastContainer toasts={toasts} onDismiss={dismissToast} />
    </>
  );
}
export default App;
