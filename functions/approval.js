const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { beforeUserSignedIn, HttpsError: IdentityHttpsError } = require("firebase-functions/v2/identity");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217";

const db = () => getFirestore(DATABASE_ID);
const clean = (value, max = 120) =>
  typeof value === "string" ? value.trim().slice(0, max) : "";

function requireUser(request) {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in before continuing.");
  }
  return request.auth.uid;
}

function requireAdmin(request) {
  const uid = requireUser(request);
  if (request.auth.token.admin !== true) {
    throw new HttpsError("permission-denied", "Administrator permission is required.");
  }
  return uid;
}

exports.registerAccount = onCall({ region: "us-central1", enforceAppCheck: false }, async (request) => {
  const uid = requireUser(request);
  const role = clean(request.data?.role, 20).toLowerCase();
  if (!["patient", "doctor"].includes(role)) {
    throw new HttpsError("invalid-argument", "Choose Patient or Doctor.");
  }

  const displayName = clean(request.data?.displayName, 80);
  if (displayName.length < 2) {
    throw new HttpsError("invalid-argument", "Enter your full name.");
  }

  const userRef = db().collection("users").doc(uid);
  const applicationRef = db().collection("accountApplications").doc(uid);
  const doctorRef = db().collection("doctors").doc(`doc_${uid}`);

  const [userSnap, applicationSnap] = await Promise.all([userRef.get(), applicationRef.get()]);
  if (userSnap.exists || applicationSnap.exists) {
    throw new HttpsError("already-exists", "An account application already exists for this sign-in.");
  }

  const email = clean(request.auth.token.email || "", 120).toLowerCase();
  const profile = {
    userId: uid,
    displayName,
    email,
    role,
    accountStatus: "pending",
    approvalStatus: "pending",
    doctorVerified: false,
    bloodType: clean(request.data?.bloodType, 10),
    allergies: clean(request.data?.allergies, 300),
    specialty: role === "doctor" ? clean(request.data?.specialty, 80) : "",
    licenseNumber: role === "doctor" ? clean(request.data?.licenseNumber, 60) : "",
    phone: clean(request.data?.phone, 30),
    notificationsEnabled: true,
    geofencingEnabled: false,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  };

  if (role === "doctor" && (!profile.specialty || !profile.licenseNumber)) {
    throw new HttpsError("invalid-argument", "Doctors must provide a specialty and professional licence number.");
  }

  const application = {
    userId: uid,
    email,
    displayName,
    role,
    status: "pending",
    submittedAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
    ...(role === "doctor" ? {
      specialty: profile.specialty,
      licenseNumber: profile.licenseNumber,
      qualifications: clean(request.data?.qualifications, 500),
      clinicName: clean(request.data?.clinicName, 120),
      yearsExperience: Math.max(0, Math.min(80, Number(request.data?.yearsExperience) || 0)),
      phone: profile.phone
    } : { phone: profile.phone })
  };

  const batch = db().batch();
  batch.create(userRef, profile);
  batch.create(applicationRef, application);
  await batch.commit();

  return { uid, role, accountStatus: "pending", message: "Your application has been submitted for administrator review." };
});

exports.listPendingAccounts = onCall({ region: "us-central1" }, async (request) => {
  requireAdmin(request);
  const snapshot = await db().collection("accountApplications")
    .where("status", "==", "pending")
    .orderBy("submittedAt", "asc")
    .limit(100)
    .get();

  return {
    accounts: snapshot.docs.map((doc) => {
      const value = doc.data();
      return {
        userId: value.userId || doc.id,
        displayName: value.displayName || "",
        email: value.email || "",
        role: value.role || "patient",
        specialty: value.specialty || "",
        licenseNumber: value.licenseNumber || "",
        qualifications: value.qualifications || "",
        clinicName: value.clinicName || "",
        yearsExperience: value.yearsExperience || 0,
        phone: value.phone || "",
        status: value.status || "pending"
      };
    })
  };
});

exports.reviewAccountApplication = onCall({ region: "us-central1" }, async (request) => {
  const reviewerUid = requireAdmin(request);
  const uid = clean(request.data?.userId, 128);
  const decision = clean(request.data?.decision, 20).toLowerCase();
  const reason = clean(request.data?.reason, 500);

  if (!uid || !["approved", "rejected", "suspended", "restored"].includes(decision)) {
    throw new HttpsError("invalid-argument", "A valid user ID and review decision are required.");
  }

  const userRef = db().collection("users").doc(uid);
  const applicationRef = db().collection("accountApplications").doc(uid);
  const userSnap = await userRef.get();
  const applicationSnap = await applicationRef.get();
  if (!userSnap.exists || !applicationSnap.exists) {
    throw new HttpsError("not-found", "The account application could not be found.");
  }

  const user = userSnap.data();
  const application = applicationSnap.data();
  const previousStatus = user.accountStatus || "pending";

  if (decision === "restored" && previousStatus !== "suspended") {
    throw new HttpsError("failed-precondition", "Only suspended accounts can be restored.");
  }
  if (["approved", "rejected"].includes(decision) && application.status !== "pending") {
    throw new HttpsError("failed-precondition", "This application has already been reviewed.");
  }

  const nextStatus = decision === "restored" ? "approved" : decision;
  const batch = db().batch();
  batch.update(userRef, {
    accountStatus: nextStatus,
    approvalStatus: nextStatus,
    doctorVerified: user.role === "doctor" && nextStatus === "approved",
    approvedAt: nextStatus === "approved" ? FieldValue.serverTimestamp() : null,
    approvedBy: nextStatus === "approved" ? reviewerUid : null,
    updatedAt: FieldValue.serverTimestamp()
  });
  batch.set(applicationRef, {
    status: nextStatus,
    reviewReason: reason,
    reviewedBy: reviewerUid,
    reviewedAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  }, { merge: true });

  if (user.role === "doctor" && nextStatus === "approved") {
    const doctorId = `doc_${uid}`;
    const doctorRef = db().collection("doctors").doc(doctorId);
    batch.set(doctorRef, {
      doctorId,
      userId: uid,
      fullName: user.displayName || application.displayName || "Verified clinician",
      specialty: user.specialty || application.specialty || "General Practice",
      bio: application.qualifications || "",
      clinicId: "virtual-care",
      clinicName: application.clinicName || "TeleHealth Virtual Practice",
      yearsExperience: Number(application.yearsExperience) || 0,
      consultationFeeUsd: 0,
      availableSlots: [],
      verified: true,
      demoData: false,
      rating: 0,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });
  }

  if (user.role === "doctor" && nextStatus !== "approved") {
    batch.delete(db().collection("doctors").doc(`doc_${uid}`));
  }

  const auditRef = db().collection("accountAuditLogs").doc();
  batch.create(auditRef, {
    targetUserId: uid,
    actorUid: reviewerUid,
    action: decision,
    previousStatus,
    nextStatus,
    reason,
    createdAt: FieldValue.serverTimestamp()
  });

  await batch.commit();
  return { userId: uid, accountStatus: nextStatus };
});


// Once an account has submitted its first application, Firebase Authentication
// blocks subsequent sign-in attempts until an administrator approves it.
// A first-time sign-up has no profile yet and is allowed to reach the application
// submission screen. This trigger requires Firebase Authentication with Identity Platform.
exports.enforceApprovedAccountSignIn = beforeUserSignedIn({ region: "us-central1" }, async (event) => {
  const user = event.data;
  if (!user?.uid || user.customClaims?.admin === true) return;

  const profile = await db().collection("users").doc(user.uid).get();
  if (!profile.exists) return;

  if (profile.get("accountStatus") !== "approved") {
    throw new IdentityHttpsError(
      "permission-denied",
      "Your TeleHealth account is not approved yet. Please wait for administrator review."
    );
  }
});
