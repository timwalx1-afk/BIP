package com.example

import com.example.data.model.ActionStatus
import com.example.data.model.AssistantAction
import com.example.data.model.BipPersonality
import com.example.data.model.MemoryCategory
import com.example.data.model.WakeWordMode
import com.example.voice.BipVoiceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `wake phrase detection matches variations and rejects unrelated speech`() {
        assertTrue(BipVoiceEngine.containsWakePhrase("Hey BIP"))
        assertTrue(BipVoiceEngine.containsWakePhrase("okay bip what time is it"))
        assertTrue(BipVoiceEngine.containsWakePhrase("Hi Vip, check the weather"))
        assertFalse(BipVoiceEngine.containsWakePhrase("Hello world how are you"))
    }

    @Test
    fun `extract trailing command strips wake phrase and punctuation`() {
        val cmd = BipVoiceEngine.extractTrailingCommand("Hey BIP, set an alarm for 7 AM!")
        assertEquals("set an alarm for 7 AM", cmd)
        assertEquals("", BipVoiceEngine.extractTrailingCommand("Hey BIP"))
    }

    @Test
    fun `sanitizeForSpeech removes markdown and replaces fenced code blocks`() {
        val raw = "**Summary:** Here is code:\n```kotlin\nval x = 1\n```\nDone!"
        val clean = BipVoiceEngine.sanitizeForSpeech(raw)
        assertFalse(clean.contains("**"))
        assertFalse(clean.contains("```"))
        assertTrue(clean.contains("Code snippet displayed on screen."))
        assertTrue(clean.contains("Summary:"))
    }

    @Test
    fun `sensitive assistant actions enforce explicit confirmation`() {
        assertTrue(AssistantAction.DialPhone("5551234", "Alex").requiresConfirmation)
        assertTrue(AssistantAction.SendSms("5551234", "Alex", "On my way").requiresConfirmation)
        assertTrue(AssistantAction.SaveMemory(MemoryCategory.PREFERENCE, "Prefers dark mode").requiresConfirmation)
        assertTrue(AssistantAction.CreateCalendarEvent("Standup", "", 30, 30).requiresConfirmation)

        assertFalse(AssistantAction.GetBattery.requiresConfirmation)
        assertFalse(AssistantAction.GetWeather("Seattle").requiresConfirmation)
    }

    @Test
    fun `model enum fallbacks resolve safely for unknown raw strings`() {
        assertEquals(BipPersonality.CONFIDENT_WARM, BipPersonality.fromRaw("UNKNOWN"))
        assertEquals(WakeWordMode.IN_APP, WakeWordMode.fromRaw(null))
        assertEquals(MemoryCategory.NOTE, MemoryCategory.fromRaw("INVALID"))
        assertEquals(ActionStatus.NONE, ActionStatus.fromRaw(""))
    }
}
