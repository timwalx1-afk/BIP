package com.example

import android.content.Context
import android.content.Intent
import android.service.voice.VoiceInteractionService
import android.speech.RecognitionService
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AssistantAction
import com.example.data.model.ChatMessage
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.device.AndroidDeviceBridge
import com.example.device.BatteryTelemetry
import com.example.device.PermissionStatusSnapshot
import com.example.ui.DailyBriefState
import com.example.ui.OrbVisualPhase
import com.example.ui.PendingActionPrompt
import com.example.ui.TypingFootstepsState
import com.example.ui.screens.MainAssistantScreen
import com.example.ui.screens.PermissionsSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TextChatScreen
import com.example.ui.theme.BipTheme
import com.example.voice.VoiceSessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `manifest resolves assist intents and voice interaction assistant service`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager

        val assistActivities = pm.queryIntentActivities(Intent(Intent.ACTION_ASSIST), 0)
        assertTrue(
            "MainActivity should declare ACTION_ASSIST",
            assistActivities.any { it.activityInfo.packageName == context.packageName }
        )

        val voiceCmdActivities = pm.queryIntentActivities(Intent(Intent.ACTION_VOICE_COMMAND), 0)
        assertTrue(
            "MainActivity should declare ACTION_VOICE_COMMAND",
            voiceCmdActivities.any { it.activityInfo.packageName == context.packageName }
        )

        val visServices = pm.queryIntentServices(
            Intent(VoiceInteractionService.SERVICE_INTERFACE),
            0
        )
        assertTrue(
            "BipVoiceInteractionService should be registered",
            visServices.any { it.serviceInfo.packageName == context.packageName }
        )

        val recServices = pm.queryIntentServices(
            Intent(RecognitionService.SERVICE_INTERFACE),
            0
        )
        assertTrue(
            "BipRecognitionService should be registered",
            recServices.any { it.serviceInfo.packageName == context.packageName }
        )
    }

    @Test
    fun `device bridge builds assistant intent and handles safe action execution`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bridge = AndroidDeviceBridge(context)

        val assistIntent = bridge.createDefaultAssistantIntent()
        assertNotNull(assistIntent)

        val snapshot = bridge.getPermissionSnapshot()
        assertNotNull(snapshot)

        val invalidDial = bridge.executeAction(AssistantAction.DialPhone("", "Test"))
        assertTrue(invalidDial.isFailure)

        val searchResult = bridge.executeAction(AssistantAction.WebSearch("kotlin compose"))
        assertTrue(searchResult.isSuccess)
    }

    @Test
    fun `text chat screen shows animated footsteps and streaming typing marker while thinking`() {
        composeTestRule.setContent {
            BipTheme {
                TextChatScreen(
                    messagesState = UiState.Success(
                        listOf(ChatMessage(id = "1", role = "user", content = "What's the weather?"))
                    ),
                    streamingReply = "Today in Seattle is crisp and clear",
                    isThinking = true,
                    typingFootsteps = TypingFootstepsState(
                        active = true,
                        currentStep = "Typing weather update...",
                        trail = listOf("Understood intent", "Checked live weather"),
                        isTypingChars = true
                    ),
                    pendingAction = null,
                    suggestedMemory = null,
                    activeWeather = null,
                    activeNews = emptyList(),
                    aiError = null,
                    onSendPrompt = {},
                    onMicClick = {},
                    onSpeakText = {},
                    onNewChat = {},
                    onConfirmAction = {},
                    onCancelAction = {},
                    onAcceptMemory = {},
                    onDismissMemory = {},
                    onDismissError = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bip_typing_footsteps_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithText("Typing weather update...").assertIsDisplayed()
        composeTestRule.onNodeWithText("Checked live weather").assertIsDisplayed()
        composeTestRule.onNodeWithText("Typing here...").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_input_field").performTextInput("Check battery")
        composeTestRule.onNodeWithTag("chat_send_button").assertIsNotEnabled()
    }

    @Test
    fun `text chat screen sends typed prompt when idle`() {
        var sentPrompt = ""
        composeTestRule.setContent {
            BipTheme {
                TextChatScreen(
                    messagesState = UiState.Success(emptyList()),
                    streamingReply = "",
                    isThinking = false,
                    typingFootsteps = TypingFootstepsState(),
                    pendingAction = null,
                    suggestedMemory = null,
                    activeWeather = null,
                    activeNews = emptyList(),
                    aiError = null,
                    onSendPrompt = { sentPrompt = it },
                    onMicClick = {},
                    onSpeakText = {},
                    onNewChat = {},
                    onConfirmAction = {},
                    onCancelAction = {},
                    onAcceptMemory = {},
                    onDismissMemory = {},
                    onDismissError = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_input_field").performTextInput("Check battery")
        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Check battery", sentPrompt)
    }

    @Test
    fun `main assistant screen triggers set default assistant and action confirmation`() {
        var setDefaultClicks = 0
        var confirmedClicks = 0

        composeTestRule.setContent {
            BipTheme {
                MainAssistantScreen(
                    settings = UserSettings(displayName = "Alex"),
                    orbPhase = OrbVisualPhase.AWAITING_CONFIRMATION,
                    voiceState = VoiceSessionState.Idle,
                    dailyBrief = DailyBriefState(
                        battery = BatteryTelemetry(84, true, "USB", 31.2f),
                        calendarCount = 2,
                        motivation = "Ready for your day."
                    ),
                    typingFootsteps = TypingFootstepsState(
                        active = true,
                        currentStep = "Checking calendar...",
                        trail = listOf("Read prompt")
                    ),
                    pendingAction = PendingActionPrompt(
                        conversationId = "c1",
                        messageId = "m1",
                        action = AssistantAction.DialPhone("5550199", "Sam")
                    ),
                    suggestedMemory = null,
                    streamingReply = "",
                    latestAssistantMessage = null,
                    aiError = null,
                    statusBanner = null,
                    wakeServiceRunning = false,
                    micGranted = true,
                    isDefaultAssistant = false,
                    onOrbClick = {},
                    onQuickPrompt = {},
                    onOpenVoiceScreen = {},
                    onOpenChatScreen = {},
                    onOpenPermissions = {},
                    onSetDefaultAssistant = { setDefaultClicks++ },
                    onRefreshBrief = {},
                    onConfirmAction = { confirmedClicks++ },
                    onCancelAction = {},
                    onAcceptMemory = {},
                    onDismissMemory = {},
                    onDismissError = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_set_default_assistant_chip")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.onNodeWithTag("bip_typing_footsteps_indicator")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_action_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, setDefaultClicks)
        assertEquals(1, confirmedClicks)
    }

    @Test
    fun `settings screen renders active default assistant controls`() {
        var defaultClicked = 0
        composeTestRule.setContent {
            BipTheme {
                SettingsScreen(
                    settings = UserSettings(displayName = "Alex"),
                    userEmail = "alex@example.com",
                    availableVoices = emptyList(),
                    wakeServiceRunning = false,
                    isDefaultAssistant = true,
                    onUpdateSettings = {},
                    onPreviewVoice = {},
                    onSetDefaultAssistant = { defaultClicked++ },
                    onOpenPermissions = {},
                    onClearHistory = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Active Default").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_default_assistant_button").performClick()
        assertEquals(1, defaultClicked)
    }

    @Test
    fun `permissions setup screen renders default assistant action`() {
        var defaultClicked = 0
        composeTestRule.setContent {
            BipTheme {
                PermissionsSetupScreen(
                    permissions = PermissionStatusSnapshot(
                        microphone = true,
                        notifications = true,
                        location = false,
                        readCalendar = false,
                        writeCalendar = false,
                        notificationListener = false,
                        ignoringBatteryOptimizations = false,
                        isDefaultAssistant = false
                    ),
                    capturedNotifications = emptyList(),
                    onPermissionsUpdated = {},
                    onSetDefaultAssistant = { defaultClicked++ },
                    onOpenBatterySettings = {},
                    onOpenAppSettings = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Default Digital Assistant").assertIsDisplayed()
        composeTestRule.onNodeWithText("Set Default").performClick()
        assertEquals(1, defaultClicked)
    }
}
