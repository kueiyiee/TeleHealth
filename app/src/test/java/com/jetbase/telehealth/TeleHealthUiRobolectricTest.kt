package com.jetbase.telehealth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.jetbase.telehealth.data.DemoFallbackCatalog
import com.jetbase.telehealth.data.EmergencyContact
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.data.UserProfile
import com.jetbase.telehealth.services.SosDeliveryState
import com.jetbase.telehealth.ui.AuthScreen
import com.jetbase.telehealth.ui.CareScreen
import com.jetbase.telehealth.ui.DeveloperSpotlightSheet
import com.jetbase.telehealth.ui.DeveloperSummaryCard
import com.jetbase.telehealth.ui.HomeScreen
import com.jetbase.telehealth.ui.ProfileSetupScreen
import com.jetbase.telehealth.ui.SosScreen
import com.jetbase.telehealth.ui.SymptomCheckerScreen
import com.jetbase.telehealth.ui.TeleHealthTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class TeleHealthUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun authScreen_rendersGoogleSignInButton() {
        composeRule.setContent {
            TeleHealthTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.onNodeWithText("Trusted Healthcare, Connected")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun homeScreen_displaysBloodGroupAndMedicalIdCard() {
        composeRule.setContent {
            TeleHealthTheme {
                HomeScreen(
                    profileState = UiState.Success(
                        UserProfile(
                            userId = "u1",
                            displayName = "Jordan Patel",
                            bloodType = "O+",
                            allergies = "Penicillin"
                        )
                    ),
                    appointmentsState = UiState.Success(emptyList()),
                    medicationsState = UiState.Success(emptyList()),
                    vitalsState = UiState.Success(emptyList()),
                    clinicsState = UiState.Success(DemoFallbackCatalog.clinics),
                    contactsState = UiState.Success(
                        listOf(
                            EmergencyContact(
                                id = "c1",
                                name = "Alex Patel",
                                relationship = "Spouse",
                                phoneNumber = "+1-555-0199",
                                primaryContact = true
                            )
                        )
                    ),
                    onNavigateToCare = {},
                    onNavigateToSymptomChecker = {},
                    onNavigateToVitals = {},
                    onNavigateToReminders = {},
                    onNavigateToRecords = {},
                    onNavigateToLocator = {},
                    onNavigateToChats = {},
                    onNavigateToSos = {},
                    onNavigateToProfile = {},
                    onJoinVideoCall = {}
                )
            }
        }
        composeRule.onNodeWithTag("home_medical_id_card").assertIsDisplayed()
        composeRule.onNodeWithText("Blood O+").assertIsDisplayed()
        composeRule.onNodeWithText("Allergy: Penicillin").assertIsDisplayed()
        composeRule.onNodeWithText("ICE: Alex Patel").assertIsDisplayed()
    }

    @Test
    fun symptomChecker_redFlagDisplaysUrgentGuidanceAndSosAction() {
        composeRule.setContent {
            TeleHealthTheme {
                SymptomCheckerScreen(
                    onBackClick = {},
                    onBookConsultation = {},
                    onOpenSos = {}
                )
            }
        }
        composeRule.onNodeWithText("Fever or chills").performScrollTo().performClick()
        composeRule.onNodeWithTag("symptom_step1_next").performScrollTo().performClick()
        composeRule.onNodeWithText("Chest pain or tightness").performScrollTo().performClick()
        composeRule.onNodeWithTag("symptom_step2_next").performScrollTo().performClick()
        composeRule.onNodeWithTag("symptom_result_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("symptom_open_sos_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sosScreen_displaysMedicalIdAndCountdownCanBeCancelled() {
        var cancelled = false
        composeRule.setContent {
            TeleHealthTheme {
                SosScreen(
                    sosState = SosDeliveryState.Countdown(4),
                    profileState = UiState.Success(
                        UserProfile(
                            userId = "u1",
                            displayName = "Jordan Patel",
                            bloodType = "A-",
                            allergies = "Peanuts"
                        )
                    ),
                    contactsState = UiState.Success(
                        listOf(
                            EmergencyContact(
                                id = "c1",
                                name = "Alex Doe",
                                relationship = "Spouse",
                                phoneNumber = "+1-555-0199",
                                primaryContact = true
                            )
                        )
                    ),
                    countdownSeconds = 5,
                    onStartSos = {},
                    onCancelSos = { cancelled = true },
                    onResetSos = {},
                    onOpenProfileContacts = {},
                    onBackClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("sos_medical_id_card").assertIsDisplayed()
        composeRule.onNodeWithText("Blood A-").assertIsDisplayed()
        composeRule.onNodeWithTag("sos_countdown_text").assertIsDisplayed()
        composeRule.onNodeWithTag("sos_cancel_button").performClick()
        composeRule.waitForIdle()
        assertTrue(cancelled)
    }

    @Test
    fun careScreen_displaysDemoCliniciansAndSwitchesTabs() {
        composeRule.setContent {
            TeleHealthTheme {
                CareScreen(
                    doctorsState = UiState.Success(DemoFallbackCatalog.doctors),
                    appointmentsState = UiState.Success(emptyList()),
                    statusMessage = null,
                    onClearStatus = {},
                    onBookAppointment = { _, _, _ -> },
                    onCancelAppointment = {},
                    onOpenChatWithDoctor = { _, _ -> },
                    onJoinVideoCall = {}
                )
            }
        }
        composeRule.onNodeWithText("Dr. Elena Rostova, MD (Demo)").assertIsDisplayed()
        composeRule.onNodeWithTag("care_tab_appointments").performClick()
        composeRule.onNodeWithText("No consultations yet").assertIsDisplayed()
    }

    @Test
    fun profileSetup_selectsBloodGroupAndShowsDoctorFields() {
        var submittedBloodType: String? = null
        composeRule.setContent {
            TeleHealthTheme {
                ProfileSetupScreen(
                    initialName = "Dr. Sam Lee",
                    onSubmit = { _, _, _, _, bloodType, _ ->
                        submittedBloodType = bloodType
                    },
                    onSignOut = {}
                )
            }
        }
        composeRule.onNodeWithTag("setup_blood_group_B+").performScrollTo().performClick()
        composeRule.onNodeWithTag("profile_setup_continue_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("B+", submittedBloodType)

        composeRule.onNodeWithTag("role_doctor_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("doctor_specialty_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("doctor_license_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun developerCardAndSpotlightSheet_displayDeveloperDetailsAndLinks() {
        composeRule.setContent {
            TeleHealthTheme {
                var showSheet by remember { mutableStateOf(false) }
                DeveloperSummaryCard(onOpenSheet = { showSheet = true })
                if (showSheet) {
                    DeveloperSpotlightSheet(onDismiss = { showSheet = false })
                }
            }
        }
        composeRule.onNodeWithTag("developer_summary_card").assertIsDisplayed()
        composeRule.onNodeWithText("Kuei Poch Kuei").assertIsDisplayed()
        composeRule.onNodeWithText("4th Year CS Student · Dilla University").assertIsDisplayed()
        composeRule.onNodeWithTag("dev_card_company_link").assertIsDisplayed()
        composeRule.onNodeWithTag("dev_card_portfolio_link").assertIsDisplayed()

        composeRule.onNodeWithTag("developer_summary_card").performClick()
        composeRule.onNodeWithTag("dev_sheet_company_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dev_sheet_portfolio_button").assertIsDisplayed()
        composeRule.onNodeWithText("www.kueiyiee.tech").assertIsDisplayed()
        composeRule.onNodeWithText("www.kuei-portfolio.vercel.app").assertIsDisplayed()
    }
}
