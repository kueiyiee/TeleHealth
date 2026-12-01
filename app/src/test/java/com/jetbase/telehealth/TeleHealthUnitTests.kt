package com.jetbase.telehealth

import android.content.Context
import android.location.Location
import androidx.test.core.app.ApplicationProvider
import com.jetbase.telehealth.data.HealthRecordType
import com.jetbase.telehealth.data.SymptomUrgency
import com.jetbase.telehealth.data.TeleHealthValidators
import com.jetbase.telehealth.data.VitalType
import com.jetbase.telehealth.reminders.ReminderScheduler
import com.jetbase.telehealth.services.SosService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TeleHealthUnitTests {

    @Test
    fun `vital validators enforce clinical bounds`() {
        assertNull(TeleHealthValidators.validateVitalInput(VitalType.HEART_RATE, 72, null, null))
        assertNotNull(TeleHealthValidators.validateVitalInput(VitalType.HEART_RATE, 20, null, null))
        assertNotNull(TeleHealthValidators.validateVitalInput(VitalType.HEART_RATE, 260, null, null))

        assertNull(TeleHealthValidators.validateVitalInput(VitalType.BLOOD_PRESSURE, null, 120, 80))
        assertNotNull(TeleHealthValidators.validateVitalInput(VitalType.BLOOD_PRESSURE, null, 80, 90))
        assertNotNull(TeleHealthValidators.validateVitalInput(VitalType.BLOOD_PRESSURE, null, 40, 35))
    }

    @Test
    fun `medication, contact, record, and booking validators enforce required fields`() {
        assertNull(
            TeleHealthValidators.validateMedicationInput("Metformin", "500 mg", "Once daily", 8, 30, "2026-11-29")
        )
        assertNotNull(
            TeleHealthValidators.validateMedicationInput("", "500 mg", "Once daily", 8, 30, "2026-11-29")
        )
        assertNotNull(
            TeleHealthValidators.validateMedicationInput("Metformin", "500 mg", "Once daily", 25, 0, "2026-11-29")
        )

        assertNull(TeleHealthValidators.validateEmergencyContact("Alex Doe", "Spouse", "+1-555-0142"))
        assertNotNull(TeleHealthValidators.validateEmergencyContact("Alex Doe", "Spouse", "12"))

        assertNull(TeleHealthValidators.validateHealthRecord("CBC Lab", "Bayview Lab", "2026-11-29", "Normal"))
        assertNotNull(TeleHealthValidators.validateHealthRecord("", "Bayview Lab", "2026-11-29", "Normal"))

        assertNull(TeleHealthValidators.validateAppointmentBooking("doc_1", "2026-12-01T09:00", "Follow-up"))
        assertNotNull(TeleHealthValidators.validateAppointmentBooking("doc_1", "2026-12-01T09:00", " "))
    }

    @Test
    fun `id builders sanitize special characters safely`() {
        val slotKey = TeleHealthValidators.buildSlotKey("doc_1", "2026-12-01T09:00")
        assertTrue(TeleHealthValidators.isValidId(slotKey))
        val chatId = TeleHealthValidators.buildChatId("userA", "doc_1")
        assertTrue(TeleHealthValidators.isValidId(chatId))
        val roomId = TeleHealthValidators.buildMeetingRoomId("appt-123")
        assertTrue(roomId.startsWith("TeleHealthConsult_"))
    }

    @Test
    fun `symptom evaluator prioritizes red flags and includes disclaimer`() {
        val emergencyResult = TeleHealthValidators.evaluateSymptoms(
            selectedSymptoms = setOf("Dizziness"),
            redFlags = setOf("Chest pain or tightness"),
            durationLabel = "Less than 24 hours",
            severity = 5
        )
        assertEquals(SymptomUrgency.EMERGENCY_CALL, emergencyResult.urgency)
        assertTrue(emergencyResult.disclaimer.contains("does not provide a medical diagnosis"))

        val mildResult = TeleHealthValidators.evaluateSymptoms(
            selectedSymptoms = setOf("Headache"),
            redFlags = emptySet(),
            durationLabel = "Less than 24 hours",
            severity = 2
        )
        assertEquals(SymptomUrgency.SELF_CARE, mildResult.urgency)

        val urgentResult = TeleHealthValidators.evaluateSymptoms(
            selectedSymptoms = setOf("Fever or chills"),
            redFlags = emptySet(),
            durationLabel = "1–3 days",
            severity = 9
        )
        assertEquals(SymptomUrgency.URGENT_CARE, urgentResult.urgency)
    }

    @Test
    fun `reminder scheduler rolls trigger to next day when time has passed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scheduler = ReminderScheduler(context)

        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 29, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val futureSameDay = scheduler.computeNextTriggerMillis(16, 30, nowCal.timeInMillis)
        assertTrue(futureSameDay > nowCal.timeInMillis)

        val futureCal = Calendar.getInstance().apply { timeInMillis = futureSameDay }
        assertEquals(29, futureCal.get(Calendar.DAY_OF_MONTH))

        val nextDayTrigger = scheduler.computeNextTriggerMillis(9, 15, nowCal.timeInMillis)
        val nextCal = Calendar.getInstance().apply { timeInMillis = nextDayTrigger }
        assertEquals(30, nextCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `sos message builder includes coordinates when available and clarifies non-911 dispatch`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sosService = SosService(context)
        val mockLoc = Location("gps").apply {
            latitude = 37.7749
            longitude = -122.4194
            accuracy = 12f
        }
        val withLocation = sosService.buildSosMessage("Jordan", mockLoc, bloodType = "O+", allergies = "Penicillin")
        assertTrue(withLocation.contains("37.7749,-122.4194"))
        assertTrue(withLocation.contains("Blood Group: O+"))
        assertTrue(withLocation.contains("Allergies: Penicillin"))
        assertTrue(withLocation.contains("NOT automatically called"))

        val withoutLocation = sosService.buildSosMessage("Jordan", null)
        assertTrue(withoutLocation.contains("Live GPS location was unavailable"))
    }
}
