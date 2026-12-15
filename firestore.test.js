const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_patient_1";
const BOB_UID = "bob_patient_2";
const DR_UID = "dr_veronica_1";
const DATABASE_ID = "ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (!testEnv) return;
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const ts = pastDate();
    const users = [
      { uid: ALICE_UID, role: "patient", doctorVerified: false, displayName: "Alice Rivera" },
      { uid: BOB_UID, role: "patient", doctorVerified: false, displayName: "Bob Rivera" },
      { uid: DR_UID, role: "doctor", doctorVerified: true, displayName: "Dr. Veronica" },
    ];
    for (const user of users) {
      await db.collection("users").doc(user.uid).set({
        userId: user.uid,
        displayName: user.displayName,
        email: user.uid + "@example.com",
        role: user.role,
        doctorVerified: user.doctorVerified,
        accountStatus: "approved",
        approvalStatus: "approved",
        notificationsEnabled: true,
        geofencingEnabled: false,
        createdAt: ts,
        updatedAt: ts,
      });
    }
    await db.collection("doctors").doc("doc_1").set({
      doctorId: "doc_1",
      userId: DR_UID,
      fullName: "Dr. Veronica",
      specialty: "Cardiology",
      bio: "Cardiologist",
      clinicId: "clinic_1",
      clinicName: "City Clinic",
      yearsExperience: 8,
      consultationFeeUsd: 90,
      availableSlots: ["2026-12-01T10:00"],
      verified: true,
      demoData: false,
      rating: 5.0,
      createdAt: ts,
      updatedAt: ts,
    });
  });
});

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated access is denied across all private and directory collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("doctors").get());
  await assertFails(unauthDb.collection("clinics").get());
  await assertFails(unauthDb.collection("health_records").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("vitals").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("medications").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("emergency_contacts").where("userId", "==", ALICE_UID).get());
});

test("User profiles are server-created and approved users can only edit safe fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Client-created patient or doctor profiles are forbidden; registerAccount is the only creation path.
  await assertFails(aliceDb.collection("users").doc("new_user").set({
    userId: "new_user",
    displayName: "New User",
    role: "patient",
    accountStatus: "approved",
    doctorVerified: false,
  }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Clients cannot elevate role or verification state.
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    doctorVerified: true,
    updatedAt: pastDate(1000),
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    role: "doctor",
    updatedAt: pastDate(1000),
  }));

  // An approved account can update permitted profile fields.
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    bloodType: "O+",
    updatedAt: pastDate(1000),
  }));

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({
    displayName: "Hacked",
    updatedAt: pastDate(1000),
  }));
});

test("Pending accounts can read their own application but cannot access protected data", async () => {
  const pendingUid = "pending_patient_1";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(pendingUid).set({
      userId: pendingUid,
      displayName: "Pending Patient",
      role: "patient",
      accountStatus: "pending",
      approvalStatus: "pending",
      doctorVerified: false,
      notificationsEnabled: true,
      geofencingEnabled: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("accountApplications").doc(pendingUid).set({
      userId: pendingUid,
      displayName: "Pending Patient",
      role: "patient",
      status: "pending",
      submittedAt: pastDate(),
    });
  });

  const pendingDb = testEnv.authenticatedContext(pendingUid).firestore();
  await assertSucceeds(pendingDb.collection("users").doc(pendingUid).get());
  await assertSucceeds(pendingDb.collection("accountApplications").doc(pendingUid).get());
  await assertFails(pendingDb.collection("doctors").get());
  await assertFails(pendingDb.collection("appointments").get());
  await assertFails(pendingDb.collection("health_records").where("userId", "==", pendingUid).get());
  await assertFails(pendingDb.collection("vitals").where("userId", "==", pendingUid).get());
  await assertFails(pendingDb.collection("medications").where("userId", "==", pendingUid).get());
  await assertFails(pendingDb.collection("emergency_contacts").where("userId", "==", pendingUid).get());
  await assertFails(pendingDb.collection("users").doc(pendingUid).update({ accountStatus: "approved" }));
});

test("Only verified doctor directory records are readable; clients cannot create records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const drDb = testEnv.authenticatedContext(DR_UID).firestore();

  await assertSucceeds(drDb.collection("doctors").doc("doc_1").get());
  await assertSucceeds(aliceDb.collection("doctors").where("verified", "==", true).get());
  await assertFails(aliceDb.collection("doctors").get());

  await assertFails(aliceDb.collection("doctors").doc("doc_client").set({
    doctorId: "doc_client",
    userId: ALICE_UID,
    fullName: "Self Verified",
    specialty: "Cardiology",
    bio: "Unverified",
    clinicId: "clinic_1",
    clinicName: "City Clinic",
    yearsExperience: 1,
    consultationFeeUsd: 20,
    availableSlots: [],
    verified: true,
    demoData: false,
    rating: 0,
    createdAt: pastDate(),
    updatedAt: pastDate(),
  }));
});

test("Administrator custom claim grants administrative reads; a profile role alone does not", async () => {
  const adminDb = testEnv.authenticatedContext("reviewer_1", { admin: true }).firestore();
  const fakeAdminDb = testEnv.authenticatedContext("fake_admin_1").firestore();
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("accountApplications").get());
  await assertFails(fakeAdminDb.collection("accountApplications").get());
});

test("Appointments & double-booking slot lock: atomic transaction and participant-only access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  const apptRef = aliceDb.collection("appointments").doc("appt_1");
  const slotRef = aliceDb.collection("doctor_slots").doc("doc_1_2026-12-01T10_00");

  const batch = aliceDb.batch();
  batch.set(apptRef, {
    patientId: ALICE_UID,
    patientName: "Alice",
    doctorId: "doc_1",
    doctorUserId: DR_UID,
    doctorName: "Dr. Veronica",
    specialty: "Cardiology",
    slotIso: "2026-12-01T10:00",
    slotKey: "doc_1_2026-12-01T10_00",
    reason: "Blood pressure check",
    status: "scheduled",
    meetingRoomId: "telehealth_appt_1_room",
    participantUids: [ALICE_UID, DR_UID],
    demoConsultation: false,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(slotRef, {
    doctorId: "doc_1",
    slotIso: "2026-12-01T10:00",
    appointmentId: "appt_1",
    patientId: ALICE_UID,
    status: "booked",
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Bob cannot overwrite Alice's booked slot
  const bobBatch = bobDb.batch();
  bobBatch.set(bobDb.collection("appointments").doc("appt_2"), {
    patientId: BOB_UID,
    patientName: "Bob",
    doctorId: "doc_1",
    doctorUserId: DR_UID,
    doctorName: "Dr. Veronica",
    specialty: "Cardiology",
    slotIso: "2026-12-01T10:00",
    slotKey: "doc_1_2026-12-01T10_00",
    reason: "Steal slot",
    status: "scheduled",
    meetingRoomId: "telehealth_appt_2_room",
    participantUids: [BOB_UID, DR_UID],
    demoConsultation: false,
    createdAt: ts,
    updatedAt: ts,
  });
  bobBatch.set(bobDb.collection("doctor_slots").doc("doc_1_2026-12-01T10_00"), {
    doctorId: "doc_1",
    slotIso: "2026-12-01T10:00",
    appointmentId: "appt_2",
    patientId: BOB_UID,
    status: "booked",
    createdAt: ts,
    updatedAt: ts,
  });
  await assertFails(bobBatch.commit());

  // Bob cannot read Alice's appointment
  await assertFails(bobDb.collection("appointments").doc("appt_1").get());
  await assertFails(bobDb.collection("appointments").get());

  // Alice and Doctor can query their own appointments
  await assertSucceeds(
    aliceDb.collection("appointments").where("participantUids", "array-contains", ALICE_UID).get()
  );
  const drDb = testEnv.authenticatedContext(DR_UID).firestore();
  await assertSucceeds(
    drDb.collection("appointments").where("participantUids", "array-contains", DR_UID).get()
  );
});

test("Chats and messages: restricted strictly to authorized participants", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const drDb = testEnv.authenticatedContext(DR_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alice_dr").set({
      patientId: ALICE_UID,
      doctorId: DR_UID,
      doctorName: "Dr. Veronica",
      patientName: "Alice",
      participantUids: [ALICE_UID, DR_UID],
      lastMessage: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alice_dr").collection("messages").doc("msg_1").set({
      chatId: "chat_alice_dr",
      senderId: ALICE_UID,
      senderName: "Alice",
      participantUids: [ALICE_UID, DR_UID],
      body: "Hello doctor, I uploaded my latest blood pressure reading.",
      createdAt: ts,
    })
  );

  // Doctor can read and reply
  await assertSucceeds(
    drDb.collection("chats").doc("chat_alice_dr").collection("messages").where("participantUids", "array-contains", DR_UID).get()
  );
  await assertSucceeds(
    drDb.collection("chats").doc("chat_alice_dr").collection("messages").doc("msg_2").set({
      chatId: "chat_alice_dr",
      senderId: DR_UID,
      senderName: "Dr. Veronica",
      participantUids: [ALICE_UID, DR_UID],
      body: "Thank you Alice, reviewing now.",
      createdAt: pastDate(1000),
    })
  );

  // Bob cannot read chat, read msg_1, run unfiltered message queries, query Alice's messages, or post into chat
  await assertFails(bobDb.collection("chats").doc("chat_alice_dr").get());
  await assertFails(
    bobDb.collection("chats").doc("chat_alice_dr").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    bobDb.collection("chats").doc("chat_alice_dr").collection("messages").get()
  );
  await assertFails(
    bobDb.collection("chats").doc("chat_alice_dr").collection("messages").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("chats").doc("chat_alice_dr").collection("messages").doc("msg_3").set({
      chatId: "chat_alice_dr",
      senderId: BOB_UID,
      senderName: "Bob",
      participantUids: [ALICE_UID, DR_UID],
      body: "Sneaking in",
      createdAt: pastDate(500),
    })
  );
});

test("Private health records, vitals, medications, and emergency contacts enforce owner isolation and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  // Health record
  await assertSucceeds(
    aliceDb.collection("health_records").doc("rec_1").set({
      userId: ALICE_UID,
      title: "Lipid Panel",
      recordType: "lab_result",
      providerName: "Greenwood Lab",
      source: "Patient Upload",
      summary: "Total cholesterol 175 mg/dL",
      recordedDate: "2026-11-20",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("health_records").doc("rec_1").get());
  await assertFails(bobDb.collection("health_records").where("userId", "==", ALICE_UID).get());

  // Vitals: valid vs out-of-bounds
  await assertFails(
    aliceDb.collection("vitals").doc("v_bad").set({
      userId: ALICE_UID,
      vitalType: "heart_rate",
      heartRateBpm: 999,
      source: "Manual Entry",
      measuredAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("vitals").doc("v_1").set({
      userId: ALICE_UID,
      vitalType: "blood_pressure",
      systolicMmHg: 118,
      diastolicMmHg: 76,
      source: "Manual Entry",
      measuredAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("vitals").doc("v_1").get());

  // Medications
  await assertSucceeds(
    aliceDb.collection("medications").doc("med_1").set({
      userId: ALICE_UID,
      name: "Lisinopril",
      dosage: "10 mg",
      frequency: "Once daily",
      reminderHour: 8,
      reminderMinute: 30,
      startDate: "2026-11-01",
      active: true,
      adherenceCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("medications").doc("med_1").get());

  // Emergency contacts
  await assertSucceeds(
    aliceDb.collection("emergency_contacts").doc("ec_1").set({
      userId: ALICE_UID,
      name: "Jordan Rivera",
      relationship: "Spouse",
      phoneNumber: "+15550109999",
      primaryContact: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("emergency_contacts").doc("ec_1").get());
});
