const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");

initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-teleheal-3f3a7787-b951-4414-8ccd-42c738eec217";

function db() {
  return getFirestore(DATABASE_ID);
}

async function sendFcmToUser(userId, title, body, data = {}) {
  if (!userId) return;
  const userSnap = await db().collection("users").doc(userId).get();
  if (!userSnap.exists) return;
  const userData = userSnap.data();
  if (!userData.notificationsEnabled || !userData.fcmToken) {
    return;
  }
  try {
    await getMessaging().send({
      token: userData.fcmToken,
      notification: { title, body },
      data: Object.fromEntries(
        Object.entries(data).map(([k, v]) => [k, String(v)])
      ),
      android: {
        priority: "high",
        notification: {
          channelId: data.channelId || "telehealth_appointments",
        },
      },
    });
  } catch (err) {
    logger.warn("Failed to deliver FCM message", { userId, error: err.message });
  }
}

exports.onAppointmentCreated = onDocumentCreated(
  { document: "appointments/{appointmentId}", database: DATABASE_ID },
  async (event) => {
    const appt = event.data?.data();
    if (!appt) return;
    const appointmentId = event.params.appointmentId;
    await sendFcmToUser(
      appt.patientId,
      "Appointment Confirmed",
      `Consultation with ${appt.doctorName} scheduled for ${appt.slotIso}.`,
      {
        type: "appointment",
        appointmentId,
        channelId: "telehealth_appointments",
      }
    );
    if (appt.doctorUserId) {
      await sendFcmToUser(
        appt.doctorUserId,
        "New Consultation Booked",
        `${appt.patientName} booked a consultation for ${appt.slotIso}.`,
        {
          type: "appointment",
          appointmentId,
          channelId: "telehealth_appointments",
        }
      );
    }
  }
);

exports.onAppointmentUpdated = onDocumentUpdated(
  { document: "appointments/{appointmentId}", database: DATABASE_ID },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after || before.status === after.status) return;
    const appointmentId = event.params.appointmentId;
    const title =
      after.status === "cancelled"
        ? "Appointment Cancelled"
        : after.status === "in_progress"
        ? "Consultation Ready"
        : "Appointment Updated";
    const body = `Your consultation with ${after.doctorName} is now ${after.status}.`;
    await sendFcmToUser(after.patientId, title, body, {
      type: "appointment",
      appointmentId,
      status: after.status,
      channelId: "telehealth_appointments",
    });
  }
);

exports.onChatMessageCreated = onDocumentCreated(
  { document: "chats/{chatId}/messages/{messageId}", database: DATABASE_ID },
  async (event) => {
    const message = event.data?.data();
    if (!message) return;
    const recipients = (message.participantUids || []).filter(
      (uid) => uid && uid !== message.senderId
    );
    await Promise.all(
      recipients.map((uid) =>
        sendFcmToUser(
          uid,
          `Message from ${message.senderName}`,
          message.body.slice(0, 120),
          {
            type: "chat",
            chatId: event.params.chatId,
            channelId: "telehealth_appointments",
          }
        )
      )
    );
  }
);

exports.scheduledMedicationFollowUp = onSchedule("every 60 minutes", async () => {
  const now = new Date();
  const currentHour = now.getUTCHours();
  const snap = await db()
    .collection("medications")
    .where("active", "==", true)
    .where("reminderHour", "==", currentHour)
    .get();

  await Promise.all(
    snap.docs.map((doc) => {
      const med = doc.data();
      return sendFcmToUser(
        med.userId,
        "Medication Follow-Up Reminder",
        `Time for ${med.name} (${med.dosage}) — ${med.frequency}.`,
        {
          type: "medication",
          medicationId: doc.id,
          channelId: "telehealth_medications",
        }
      );
    })
  );
});

// Export trusted account registration and administrator review callables.
Object.assign(exports, require("./approval"));
