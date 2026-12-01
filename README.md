# TeleHealth

A native Android healthcare application built with **Kotlin**, **Jetpack Compose**, and **Firebase**, featuring a medical-green (`#16A34A`) and pure-white (`#FFFFFF`) clinical design system across light and dark Material 3 themes.

---

## Core Features

1. **Google Sign-In & Role-Gated Access (`AuthScreens.kt`, `Repo.kt`)**
   - Authenticates users via Jetpack `CredentialManager` + Firebase Auth (`GoogleAuthProvider`).
   - Supports Patient and Clinician/Doctor onboarding (`ProfileSetupScreen`), keeping self-registered clinician accounts unverified (`doctorVerified = false`) until reviewed.
   - Protects local cached credentials/tokens using **Android Keystore AES-256-GCM** encryption + **DataStore** (`SecurePrefs.kt`).

2. **Home Dashboard (`HomeScreen.kt`)**
   - Displays personalized greeting, quick care actions, upcoming consultation shortcut, active medication reminder summary, latest vital reading, nearby clinic preview, and Emergency SOS banner.

3. **Guided Symptom Assessment (`SymptomCheckerScreen.kt`)**
   - Multi-step non-diagnostic triage wizard evaluating symptoms, urgent red-flag warning signs, duration, and severity (1–10), with prominent non-diagnostic disclaimers and direct links to care or SOS.

4. **Clinician Directory & Appointments (`CareScreen.kt`)**
   - Filterable clinician directory (`doctors` collection, falling back to clearly badged `Demo` profiles when empty).
   - Transactional slot booking using `doctor_slots` lock documents so double-booking is prevented.
   - Appointment status management (Scheduled, In Progress, Completed, Cancelled).

5. **Video Consultations via Jitsi Meet (`VideoCall.kt`)**
   - Verifies appointment authorization and status before unlocking the consultation room (`TeleHealthConsult_<appointmentId>`).
   - Integrates Jitsi Meet (`https://meet.jit.si`) with runtime `CAMERA` + `RECORD_AUDIO` permission handling, connection state tracking, leave/complete controls, and external browser/app fallback.
   - *Toolchain Note*: Uses `Config.JITSI_SERVER_URL` via WebRTC-enabled `WebView` + external Jitsi app/browser intent instead of bundling legacy React Native `org.jitsi.react:jitsi-meet-sdk` AARs that conflict with Gradle 9.3 / AGP 9.1 / Kotlin 2.4 build plugins.

6. **Direct Care Messaging (`ChatScreens.kt`)**
   - Participant-scoped 1:1 clinician-patient conversation threads (`chats/{chatId}/messages`) with real-time Firestore snapshot updates.

7. **Medical Records Archive (`RecordsScreen.kt`)**
   - Categorized patient health archive (Lab Result, Prescription, Visit Summary, Imaging, Uploaded Document) supporting Android's zero-permission **Photo Picker** (`PickVisualMedia`) and **Document Picker** (`OpenDocument`).

8. **Vitals & Android Health Connect (`VitalsScreen.kt`, `HealthConnectManager.kt`)**
   - Real manual logging of Heart Rate (25–250 bpm) and Blood Pressure (systolic/diastolic mmHg) with validation and Canvas trend charts.
   - Read-only Android **Health Connect** integration (`HeartRateRecord`, `BloodPressureRecord`) over a 14-day lookback window with source attribution.

9. **Medication Reminders & Adherence (`RemindersScreen.kt`, `ReminderScheduler.kt`)**
   - Daily medication schedules synced to Firestore + `AlarmManager` (`setExactAndAllowWhileIdle` with `setAndAllowWhileIdle` fallback), boot restoration (`BootCompletedReceiver`), Android 13+ `POST_NOTIFICATIONS` handling, and one-tap dose adherence logging.

10. **Clinic Locator & Opt-In Geofencing (`LocatorScreen.kt`, `Geofencing.kt`)**
    - Interactive Google Maps Compose view (`GoogleMap`, `Marker`, `Circle`) with facility type filtering, search, external `geo:` directions fallback when `MAPS_API_KEY` is unconfigured, and explicit user-consented `GeofencingClient` clinic proximity alerts.

11. **Emergency SOS (`SosScreen.kt`, `SosService.kt`)**
    - Prominent SOS trigger with configurable cancellable countdown, `FusedLocationProviderClient` GPS lookup, `SmsManager` multi-contact dispatch (plus `ACTION_SENDTO` SMS composer fallback when `SEND_SMS` is denied or telephony is absent), carrier delivery tracking (`SmsDeliveryReceiver`), and clear non-911 safety disclosures.

12. **Push Notifications & Cloud Functions (`FcmService.kt`, `functions/index.js`)**
    - Dedicated Android notification channels (`Appointments`, `Medications`, `Emergency`, `Geofencing`) and Node.js Cloud Functions triggers for appointment confirmations, new chat notifications, and hourly medication follow-ups.

---

## Technology Stack & Toolchain Compatibility

| Component | Version Used | Notes |
|---|---|---|
| Gradle | `9.3.1` | Configured in `gradle-wrapper.properties` |
| Android Gradle Plugin | `9.1.1` | Built-in Kotlin + Compose compiler support |
| Kotlin | `2.4.21` | Aligned with AGP 9.1.1 |
| Compose BOM | `2024.09.00` | Material 3 (`material3`), UI, Icons Extended |
| Min SDK / Target SDK | `26` / `36` | API 26 satisfies Android 8.0+ & Health Connect SDK |
| Firebase BoM | `35.1.0` | Auth, Cloud Firestore (named DB), Messaging |
| Auth | Credential Manager `1.5.0` | `GetSignInWithGoogleOption` + `GetGoogleIdOption` |
| Maps & Location | `maps-compose` `6.4.1`, `play-services-maps` `19.0.0`, `play-services-location` `21.3.0` | Driven by `MAPS_API_KEY` via Secrets Gradle Plugin |
| Health Connect | `androidx.health.connect:connect-client` `1.1.0-rc01` | Requires Health Connect provider on API < 34 |

> **Compatibility Correction Note**: The initial prompt requested AGP `8.13.2`, Gradle `9.3.0`, Kotlin `2.2.21`, and Compose BOM `2024.06`. The build container toolchain uses **Gradle 9.3.1**, **AGP 9.1.1**, **Kotlin 2.4.21**, and **Compose BOM 2024.09.00**; these compatible versions were retained rather than downgrading Gradle/AGP, preventing build-system plugin incompatibility.

---

## Architecture & Folder Structure

```text
TeleHealth/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── .env.example
├── firebase.json
├── firebase-blueprint.json
├── firestore.rules
├── firestore.test.js
├── functions/
│   ├── index.js
│   ├── seed.js
│   └── package.json
├── README.md
├── RUN_GUIDE.md
└── app/
    ├── build.gradle.kts
    ├── google-services.json
    └── src/
        ├── test/java/...                 # Unit & Robolectric Compose UI tests
        └── main/
            ├── AndroidManifest.xml
            ├── res/
            │   ├── drawable/             # Brand cross logo, hero banner, adaptive foreground/background
            │   ├── font/                 # Local Plus Jakarta Sans, Inter, JetBrains Mono (.ttf)
            │   ├── mipmap-*/             # Adaptive launcher icons across all densities
            │   └── values/               # Colors, strings, Material 3 themes
            └── java/com/jetbase/telehealth/
                ├── MainActivity.kt
                ├── TeleHealthApp.kt
                ├── data/
                │   ├── Config.kt
                │   ├── Models.kt
                │   ├── SecurePrefs.kt
                │   └── Repo.kt
                ├── services/
                │   ├── FcmService.kt
                │   ├── Geofencing.kt
                │   └── SosService.kt
                ├── reminders/
                │   └── ReminderScheduler.kt
                ├── health/
                │   └── HealthConnectManager.kt
                └── ui/
                    ├── Navigation.kt
                    ├── Common.kt
                    ├── TeleHealthViewModel.kt
                    ├── AuthScreens.kt
                    ├── HomeScreen.kt
                    ├── SymptomCheckerScreen.kt
                    ├── CareScreen.kt
                    ├── VideoCall.kt
                    ├── ChatScreens.kt
                    ├── RecordsScreen.kt
                    ├── VitalsScreen.kt
                    ├── RemindersScreen.kt
                    ├── LocatorScreen.kt
                    ├── SosScreen.kt
                    ├── ProfileScreen.kt
                    └── DeveloperProfileSheet.kt
```

- **Strict Layering**: All Firebase Auth, Firestore, and FCM operations are isolated inside `com.jetbase.telehealth.data.Repo`. Compose UI screens consume immutable `UiState<T>` flows exposed by `TeleHealthViewModel` and never call Firebase APIs directly.
- **Named Firestore Database**: Connects explicitly to the provisioned Firestore database ID (`R.string.firestore_database_id` -> `ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217`).
- **Zero-Trust Security Rules**: `firestore.rules` enforces per-user document ownership, participant membership for appointments/chats/messages, atomic slot booking, and server-managed `doctorVerified` privileges.

---

## Configuration Requirements

1. **Google Maps API Key (Optional for map tiles)**:
   - Configure `MAPS_API_KEY` in **AI Studio Secrets** (or `.env` locally for external builds).
   - Restrict the API key in Google Cloud Console to Android apps matching package `com.aistudio.telehealth.kqzmpw` and your signing SHA-1 fingerprint.
2. **Firebase Services**:
   - `app/google-services.json` is provisioned for Firebase project `gen-lang-client-0568792357`.
   - Security rules in `firestore.rules` are verified by `firestore.test.js` and deployed.
3. **Jitsi Server**:
   - Uses `https://meet.jit.si` by default (`Config.JITSI_SERVER_URL`). Update to your organization's self-hosted Jitsi domain for production HIPAA/GDPR deployments.
4. **Health Connect**:
   - Available natively on Android 14+ (API 34+) and via the Google Health Connect app on Android 8.0–13.

---

## Developer & Author

- **Name**: **Kuei Poch Kuei**
- **Academic Background**: 4th Year Computer Science Student, **Dilla University**
- **Company Website**: [www.kueiyiee.tech](https://www.kueiyiee.tech)
- **Personal Portfolio**: [www.kuei-portfolio.vercel.app](https://kuei-portfolio.vercel.app)

