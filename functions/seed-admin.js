// Grants administrator claims to an EXISTING Firebase Authentication account.
// It deliberately does not create an account or change its password.
const { initializeApp, applicationDefault } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

initializeApp({ credential: applicationDefault() });

async function main() {
  const email = (process.env.ADMIN_EMAIL || "kueiyiee@gmail.com").trim().toLowerCase();
  const username = (process.env.ADMIN_USERNAME || "TeleHealth Administrator").trim();
  const databaseId = process.env.FIRESTORE_DATABASE_ID ||
    "ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217";

  if (!email) throw new Error("Set ADMIN_EMAIL to the real, existing administrator email.");
  const auth = getAuth();
  const user = await auth.getUserByEmail(email);
  const existingClaims = user.customClaims || {};

  await auth.setCustomUserClaims(user.uid, {
    ...existingClaims,
    admin: true,
    role: "admin"
  });

  const db = getFirestore(databaseId);
  await db.collection("users").doc(user.uid).set({
    userId: user.uid,
    displayName: username,
    email: user.email,
    role: "admin",
    accountStatus: "approved",
    approvalStatus: "approved",
    doctorVerified: false,
    notificationsEnabled: true,
    geofencingEnabled: false,
    updatedAt: FieldValue.serverTimestamp()
  }, { merge: true });

  console.log(`Administrator claims assigned to existing account ${user.email} (${user.uid}).`);
  console.log("Existing password was not read, changed, or written. Sign out and sign in again to refresh claims.");
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
