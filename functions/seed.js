const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217";

const db = getFirestore(DATABASE_ID);

const DEMO_CLINICS = [
  {
    id: "demo_clinic_greenwood",
    name: "Greenwood Family Care Clinic (Demo)",
    facilityType: "clinic",
    address: "420 Oakridge Ave, Suite 200",
    phone: "+1-555-0101",
    latitude: 37.7749,
    longitude: -122.4194,
    hours: "Mon-Sat 08:00 - 20:00",
    geofenceRadiusMeters: 150,
    demoData: true,
  },
  {
    id: "demo_hospital_bayview",
    name: "Bayview General Medical Center (Demo)",
    facilityType: "hospital",
    address: "1100 Harbor Blvd",
    phone: "+1-555-0144",
    latitude: 37.7812,
    longitude: -122.4098,
    hours: "Open 24 Hours (Emergency & Outpatient)",
    geofenceRadiusMeters: 200,
    demoData: true,
  },
  {
    id: "demo_pharmacy_cedar",
    name: "Cedar Health Pharmacy (Demo)",
    facilityType: "pharmacy",
    address: "85 Market St, Ground Floor",
    phone: "+1-555-0199",
    latitude: 37.7897,
    longitude: -122.4014,
    hours: "Daily 07:30 - 22:00",
    geofenceRadiusMeters: 150,
    demoData: true,
  },
];

const DEMO_DOCTORS = [
  {
    doctorId: "demo_doc_elena_rostova",
    userId: "",
    fullName: "Dr. Elena Rostova, MD (Demo)",
    specialty: "Primary Care",
    bio: "Demonstration clinician profile for preventive primary care, chronic condition check-ins, and general telehealth triage.",
    clinicId: "demo_clinic_greenwood",
    clinicName: "Greenwood Family Care Clinic (Demo)",
    yearsExperience: 11,
    consultationFeeUsd: 65,
    availableSlots: [
      "2026-12-01T09:00",
      "2026-12-01T11:30",
      "2026-12-02T14:00",
      "2026-12-03T10:00",
    ],
    verified: false,
    demoData: true,
    rating: 4.9,
  },
  {
    doctorId: "demo_doc_marcus_chen",
    userId: "",
    fullName: "Dr. Marcus Chen, MD (Demo)",
    specialty: "Cardiology",
    bio: "Demonstration clinician profile focused on blood pressure management, heart rate review, and cardiovascular follow-ups.",
    clinicId: "demo_hospital_bayview",
    clinicName: "Bayview General Medical Center (Demo)",
    yearsExperience: 14,
    consultationFeeUsd: 95,
    availableSlots: [
      "2026-12-01T10:30",
      "2026-12-02T09:30",
      "2026-12-03T15:30",
    ],
    verified: false,
    demoData: true,
    rating: 4.8,
  },
  {
    doctorId: "demo_doc_amara_okafor",
    userId: "",
    fullName: "Dr. Amara Okafor, MD (Demo)",
    specialty: "Pediatrics & Family",
    bio: "Demonstration clinician profile covering family wellness, fever triage, and routine pediatric follow-ups.",
    clinicId: "demo_clinic_greenwood",
    clinicName: "Greenwood Family Care Clinic (Demo)",
    yearsExperience: 9,
    consultationFeeUsd: 70,
    availableSlots: [
      "2026-12-01T13:00",
      "2026-12-02T11:00",
      "2026-12-04T09:00",
    ],
    verified: false,
    demoData: true,
    rating: 4.9,
  },
];

async function seed() {
  const batch = db.batch();
  for (const clinic of DEMO_CLINICS) {
    const { id, ...fields } = clinic;
    batch.set(
      db.collection("clinics").doc(id),
      {
        ...fields,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }
  for (const doctor of DEMO_DOCTORS) {
    batch.set(
      db.collection("doctors").doc(doctor.doctorId),
      {
        ...doctor,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }
  await batch.commit();
  console.log(
    `Seeded ${DEMO_CLINICS.length} demo clinics and ${DEMO_DOCTORS.length} demo doctors into database ${DATABASE_ID}.`
  );
}

seed().catch((err) => {
  console.error("Seed failed:", err);
  process.exit(1);
});
