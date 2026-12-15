// One-time migration for existing TeleHealth accounts.
// Patients are preserved as approved. Doctors are approved only if already verified.
const { initializeApp, applicationDefault } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

initializeApp({ credential: applicationDefault() });

async function main() {
  const databaseId = process.env.FIRESTORE_DATABASE_ID ||
    "ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217";
  const db = getFirestore(databaseId);
  const snapshot = await db.collection("users").get();
  let batch = db.batch();
  let pending = 0;
  let migrated = 0;

  for (const doc of snapshot.docs) {
    const user = doc.data();
    if (user.accountStatus) continue;
    const approved = user.role === "patient" || (user.role === "doctor" && user.doctorVerified === true);
    batch.update(doc.ref, {
      accountStatus: approved ? "approved" : "pending",
      approvalStatus: approved ? "approved" : "pending",
      updatedAt: FieldValue.serverTimestamp()
    });
    pending++;
    migrated++;
    if (pending === 400) {
      await batch.commit();
      batch = db.batch();
      pending = 0;
    }
  }
  if (pending) await batch.commit();
  console.log(`Migrated ${migrated} profiles. Unverified doctors remain pending.`);
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
