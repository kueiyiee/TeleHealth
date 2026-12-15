// One-time, idempotent migration for existing TeleHealth accounts.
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
  let writes = 0;
  let migratedProfiles = 0;
  let verifiedDoctorsRepaired = 0;

  async function commitIfNeeded() {
    if (writes >= 400) {
      await batch.commit();
      batch = db.batch();
      writes = 0;
    }
  }

  for (const doc of snapshot.docs) {
    const user = doc.data();
    const approved = user.role === "patient" ||
      (user.role === "doctor" && user.doctorVerified === true);

    if (!user.accountStatus) {
      batch.update(doc.ref, {
        accountStatus: approved ? "approved" : "pending",
        approvalStatus: approved ? "approved" : "pending",
        updatedAt: FieldValue.serverTimestamp()
      });
      writes += 1;
      migratedProfiles += 1;
    }

    // Repair legacy doctor directory records only when the profile was already verified.
    if (user.role === "doctor" && user.doctorVerified === true) {
      const doctorId = `doc_${doc.id}`;
      const doctorRef = db.collection("doctors").doc(doctorId);
      const doctorSnap = await doctorRef.get();

      if (doctorSnap.exists) {
        batch.set(doctorRef, {
          doctorId,
          userId: doc.id,
          verified: true,
          demoData: false,
          updatedAt: FieldValue.serverTimestamp()
        }, { merge: true });
      } else {
        batch.create(doctorRef, {
          doctorId,
          userId: doc.id,
          fullName: user.displayName || "Verified clinician",
          specialty: user.specialty || "General Practice",
          bio: "",
          clinicId: "virtual-care",
          clinicName: "TeleHealth Virtual Practice",
          yearsExperience: 0,
          consultationFeeUsd: 0,
          availableSlots: [],
          verified: true,
          demoData: false,
          rating: 0,
          createdAt: user.createdAt || FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp()
        });
      }
      writes += 1;
      verifiedDoctorsRepaired += 1;
    }

    await commitIfNeeded();
  }

  if (writes) await batch.commit();
  console.log(`Migrated ${migratedProfiles} account profiles.`);
  console.log(`Verified ${verifiedDoctorsRepaired} existing physician directory records.`);
  console.log("Unverified doctors remain pending and are not published.");
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
