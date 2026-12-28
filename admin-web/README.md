# لوحة إدارة نبض — NABD Admin Dashboard

لوحة إدارة ويب مستقلة (React + TypeScript + Vite + Tailwind) مرتبطة مباشرة بمشروع Firebase الفعلي لتطبيق NABD:

- **Project ID**: `gen-lang-client-0223173263`
- **Firestore Database ID**: `ai-studio-android-ceab951b-98b0-4a4a-a393-e4c9e255220d` (Database مسمّاة وليست `(default)`)

## 1. إعداد ملف البيئة

1. افتح **Firebase Console** ← **Project Settings** ← **Your apps** ← **Add Web App**.
2. انسخ `admin-web/.env.example` إلى `admin-web/.env.local`.
3. املأ `VITE_FIREBASE_API_KEY` و `VITE_FIREBASE_APP_ID` من تطبيق الويب الذي أنشأته.

> ملاحظة: هذه القيم مخصصة للمتصفح وليست مفاتيح Admin سرية. **لا تضع أي Service Account JSON داخل `admin-web/`**.

## 2. تعيين أول مشرف أعلى (Super Admin)

قم بتحميل ملف مفتاح خدمة مؤقت من Firebase Console ← Project Settings ← Service Accounts ← Generate new private key، واحفظه خارج المستودع (لا ترفعه إلى GitHub أبداً)، ثم نفّذ:

```bash
cd functions && npm install && npm run build
cd ..
GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json node scripts/bootstrap-super-admin.mjs mohammed.sh.raheem@gmail.com
```

بعد ذلك، سجّل الخروج وأعد تسجيل الدخول في لوحة الإدارة لتحميل الصلاحية الجديدة (`role: "SUPER_ADMIN"`).

## 3. النشر على Firebase Hosting (خطة Spark المجانية)

```bash
cd admin-web && npm install && npm run build
cd ..
firebase login
firebase deploy --only hosting,firestore:indexes --project gen-lang-client-0223173263
```

> قواعد الأمان `firestore.rules` تم تحديثها واختبارها (22/22) ونشرها على قاعدة البيانات المسماة.

## 4. نشر Cloud Functions (اختياري — يتطلب خطة Blaze المدفوعة)

الوظائف الإدارية الموثوقة في `functions/` (`setAdminRole`, `setUserDisabled`, `deleteUserCompletely`, `getAuthUsersSnapshot`) جاهزة ومُجمّعة، ولا يتم نشرها إلا بعد موافقتك الصريحة على الترقية إلى خطة **Blaze** في Firebase Console:

```bash
firebase deploy --only functions --project gen-lang-client-0223173263
```
