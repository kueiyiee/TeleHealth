# TeleHealth Run & Deployment Guide

This guide covers running **TeleHealth** in AI Studio, building locally in Android Studio, deploying Cloud Functions, seeding demo clinician/clinic records, and running automated tests.

---

## 1. Prerequisites

- **Android Studio**: Ladybug / Meerkat or newer with JDK 17+ and Android SDK Platform 36 (`minSdk 26`).
- **Node.js 20+** and **Firebase CLI** (`npm install -g firebase-tools`) for Cloud Functions, seed scripts, and Firestore emulator tests.
- **Google Account** on the emulator or physical device (Google Play Services required for Google Sign-In, Fused Location, Geofencing, and Maps).

---

## 2. Environment Secrets & Google Maps Key

The app uses the **Secrets Gradle Plugin** configured in `app/build.gradle.kts` (`propertiesFileName = ".env"`, `defaultPropertiesFileName = ".env.example"`).

- **In AI Studio**: Open the **Secrets panel** and add `MAPS_API_KEY=<your_google_maps_android_sdk_key>`.
- **Local Android Studio**: Copy `.env.example` to `.env` (gitignored) and set `MAPS_API_KEY=...`.
- **Without a Maps Key**: The **Locator** tab automatically degrades gracefully to a searchable clinic list, geofencing toggle, and external Google Maps navigation (`geo:` intents).
- **Important**: Do **not** store API keys in `local.properties`. When opening outside AI Studio in local Android Studio, Android Studio automatically manages `local.properties` solely for `sdk.dir`.

---

## 3. Running in Android Studio / Device / Emulator

1. Open the root `TeleHealth` folder in Android Studio and let Gradle sync (`google-services.json` is already present in `app/google-services.json`).
2. Ensure an Android 8.0+ (API 26+) emulator with **Google Play** system image or physical device is connected.
3. Click **Run (`app`)** or install from CLI:
   ```bash
   gradle :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   *(If running from a standard local machine with Gradle Wrapper, use `./gradlew` instead of `gradle`; in AI Studio container use `gradle`.)*

### Release APK / AAB Build
Configure signing environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` for alias `upload`), then run:
```bash
gradle :app:assembleRelease
# or Android App Bundle:
gradle :app:bundleRelease
```

---

## 4. Firebase Backend, Security Rules & Demo Seeding

- **Project ID**: `gen-lang-client-0568792357`
- **Named Firestore Database**: `ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217`

### Deploy Firestore Rules
```bash
firebase deploy --only firestore:rules --project gen-lang-client-0568792357
```

### Deploy Cloud Functions (Node.js)
```bash
cd functions
npm install
cd ..
firebase deploy --only functions --project gen-lang-client-0568792357
```
Cloud Functions (`functions/index.js`) monitor the named database (`ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217`) to send FCM notifications for:
- Confirmed appointments (`onDocumentCreated` on `appointments/{appointmentId}`)
- New care messages (`onDocumentCreated` on `chats/{chatId}/messages/{messageId}`)
- Hourly scheduled medication adherence reminders (`onSchedule`)

### Seed Demo Clinicians & Clinics
To populate Firestore with clearly labeled demonstration clinicians (`demoData: true`, `verified: false`) and sample clinics:
```bash
cd functions
npm install
# Authenticate via gcloud / GOOGLE_APPLICATION_CREDENTIALS, then:
node seed.js
```
*(When Firestore collections are empty or inaccessible before seeding, the Android app displays a clearly badged in-app demo fallback catalog.)*

---

## 5. Running Automated Tests

### Android Unit & Robolectric Compose UI Tests
```bash
gradle :app:testDebugUnitTest
```
Includes:
- `ExampleUnitTest` & `ExampleRobolectricTest`
- `TeleHealthUnitTests`: validator boundaries (vitals, medications, contacts, records, bookings, symptom triage/red flags), `ReminderScheduler` next-trigger calculation, `SosService` message formatting.
- `TeleHealthUiRobolectricTest`: Compose UI tests for Google Sign-In screen, Symptom Checker red-flag guidance, Emergency SOS countdown & cancellation, Care clinician/appointment tabs, and Profile onboarding.

### Firestore Security Rules Emulator Tests
```bash
# Terminal 1: start emulator on port 8085
firebase emulators:start --only firestore

# Terminal 2: run rules test suite
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```
Verifies all 6 zero-trust rules scenarios (unauthenticated denial, user isolation, `doctorVerified` escalation block, participant-only chat/appointment access, cross-user query isolation).
