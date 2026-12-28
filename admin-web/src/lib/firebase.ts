import { initializeApp, type FirebaseApp } from "firebase/app";
import { getAuth, GoogleAuthProvider, type Auth } from "firebase/auth";
import { getFirestore, type Firestore } from "firebase/firestore";
import { getFunctions, type Functions } from "firebase/functions";

export const FIREBASE_PROJECT_ID =
  import.meta.env.VITE_FIREBASE_PROJECT_ID || "gen-lang-client-0223173263";

export const FIREBASE_DATABASE_ID =
  import.meta.env.VITE_FIREBASE_DATABASE_ID ||
  "ai-studio-android-ceab951b-98b0-4a4a-a393-e4c9e255220d";

const FUNCTIONS_REGION =
  import.meta.env.VITE_FIREBASE_FUNCTIONS_REGION || "europe-west1";

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY || "",
  authDomain:
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ||
    `${FIREBASE_PROJECT_ID}.firebaseapp.com`,
  projectId: FIREBASE_PROJECT_ID,
  storageBucket:
    import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ||
    `${FIREBASE_PROJECT_ID}.firebasestorage.app`,
  messagingSenderId:
    import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || "310969512438",
  appId: import.meta.env.VITE_FIREBASE_APP_ID || "",
};

export const isFirebaseConfigured = Boolean(
  firebaseConfig.apiKey && firebaseConfig.appId && firebaseConfig.projectId
);

let appInstance: FirebaseApp | null = null;
let authInstance: Auth | null = null;
let dbInstance: Firestore | null = null;
let functionsInstance: Functions | null = null;

if (isFirebaseConfigured) {
  appInstance = initializeApp(firebaseConfig);
  authInstance = getAuth(appInstance);
  // IMPORTANT: Always connect to the named Firestore Enterprise database used by NABD Android.
  dbInstance = getFirestore(appInstance, FIREBASE_DATABASE_ID);
  functionsInstance = getFunctions(appInstance, FUNCTIONS_REGION);
}

export const firebaseApp = appInstance;
export const auth = authInstance;
export const db = dbInstance;
export const functions = functionsInstance;
export const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });

export function requireDb(): Firestore {
  if (!db) {
    throw new Error("إعدادات Firebase غير مكتملة. يرجى تعبئة ملف .env.local.");
  }
  return db;
}

export function requireAuth(): Auth {
  if (!auth) {
    throw new Error("إعدادات Firebase غير مكتملة. يرجى تعبئة ملف .env.local.");
  }
  return auth;
}
