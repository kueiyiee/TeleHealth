# TeleHealth account registration and administrator approval

## Account lifecycle

1. A person authenticates with a supported Firebase provider.
2. The Android profile setup calls the trusted `registerAccount` callable function.
3. The function accepts only `patient` or `doctor`, creates a profile with `accountStatus: pending`, and writes a private application record.
4. Pending users see only the application-status screen. Firestore rules deny access to clinical and operational collections until approval.
5. An administrator reviews applications through `listPendingAccounts` and makes a decision with `reviewAccountApplication`.
6. Approval changes the server-owned account status. A doctor directory entry is published only after a doctor is approved.

A role selected in the Android client is never an authorization grant. Administrator access comes only from the Firebase Authentication custom claim `admin: true`.

## Seed the existing administrator

The seed script looks up an existing Firebase Authentication account by email. It does not create a new account and does not change the existing password.

Run from the repository root in a trusted environment with Firebase Admin application-default credentials:

```bash
cd functions
npm install
ADMIN_EMAIL="the-real-existing-admin-email" ADMIN_USERNAME="cyber.ss" node seed-admin.js
```

The administrator must sign out and sign in again to refresh the custom claims. Do not place a password or service-account key in source control.

## Enforce sign-in approval

The `enforceApprovedAccountSignIn` blocking trigger rejects subsequent sign-in attempts for pending, rejected, and suspended accounts before Firebase returns an ID token. A first-time registration is allowed to authenticate when no profile exists so the user can submit the application. This is a Firebase Authentication blocking function and therefore requires the Firebase project to be upgraded to **Firebase Authentication with Identity Platform** before the trigger can be enabled. The Android app also gates pending accounts, and Firestore rules independently deny access to protected data.

## Deploy

```bash
cd functions
npm install
cd ..
firebase deploy --only functions,firestore:rules
```

Ensure the Firebase CLI is using the same project and named Firestore database configured by the Android application. Upgrade Firebase Authentication to Identity Platform before enabling the sign-in blocking trigger.

## Existing account migration

Before deploying the new rules, run the one-time migration from a trusted environment:

```bash
cd functions
npm install
node migrate-account-status.js
```

Existing patient accounts are preserved as approved. Existing doctors are approved only when their existing `doctorVerified` flag is true; unverified doctors remain pending for administrator review.

## Callable functions

- `registerAccount`: creates patient or doctor applications.
- `listPendingAccounts`: administrator-only pending application list.
- `reviewAccountApplication`: administrator-only approve, reject, suspend, or restore action.

## Important deployment checks

- Enable the authentication providers used by the app.
- Configure the Android client to call these functions in `us-central1`.
- Deploy rules and functions only after running the account migration.
- Run Firestore Emulator tests and an Android build.
- Verify that pending/rejected/suspended accounts cannot read or write patient, appointment, chat, medical-record, vitals, medication, or emergency-contact data.
- Verify that public registration cannot assign an admin role or custom claim.
