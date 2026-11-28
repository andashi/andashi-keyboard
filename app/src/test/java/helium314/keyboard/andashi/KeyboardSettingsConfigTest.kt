// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.settings.Settings
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardSettingsConfigTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("keyboard-settings-test", Context.MODE_PRIVATE)
    private val config = KeyboardSettingsConfig(prefs)

    @Test
    fun `fresh config reports the upstream defaults`() {
        val actual = config.config().getValue("keyboard").jsonObject
        assertEquals("true", actual.getValue("swipe").jsonPrimitive.content)
        assertEquals("false", actual.getValue("numberRow").jsonPrimitive.content)
        assertEquals("false", actual.getValue("sound").jsonPrimitive.content)
    }

    @Test
    fun `applies each key through the same preferences as the keyboard settings UI`() {
        val upload = """
            {"schemaVersion":2,"keyboard":{
                "swipe":false,"numberRow":true,"sound":true,"vibration":true,
                "split":{"unfolded":true,"folded":false,"unfoldedLandscape":true,"foldedLandscape":false}
            }}
        """.trimIndent()
        assertTrue(config.apply(upload.toByteArray()))
        assertFalse(prefs.getBoolean(Settings.PREF_GESTURE_INPUT, true))
        assertTrue(prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, false))
        assertTrue(prefs.getBoolean(Settings.PREF_SOUND_ON, false))
        assertTrue(prefs.getBoolean(Settings.PREF_VIBRATE_ON, false))
        assertTrue(Settings.readSplitKeyboardEnabled(prefs, false, false))
        assertFalse(Settings.readSplitKeyboardEnabled(prefs, false, true))
        assertTrue(Settings.readSplitKeyboardEnabled(prefs, true, false))
        assertFalse(Settings.readSplitKeyboardEnabled(prefs, true, true))
        // Changes from the settings screen remain visible in config read-back.
        assertTrue(prefs.edit().putBoolean(Settings.PREF_VIBRATE_ON, false).commit())
        assertEquals("false", config.config().getValue("keyboard").jsonObject.getValue("vibration").jsonPrimitive.content)
    }

    @Test
    fun `partial changes retain omitted fields and invalid patches apply nothing`() {
        assertTrue(prefs.edit().putBoolean(Settings.PREF_SHOW_NUMBER_ROW, true).commit())
        assertTrue(config.apply("""{"schemaVersion":2,"keyboard":{"sound":true}}""".toByteArray()))
        val applied = config.config()
        assertTrue(prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, false))
        assertFalse(config.apply("""{"schemaVersion":2,"keyboard":{"sound":false,"split":{"folded":"false"}}}""".toByteArray()))
        assertEquals(applied, config.config())
        assertEquals("false", config.diagnostics().getValue("success").jsonPrimitive.content)
        assertEquals(64, config.diagnostics().getValue("configSha256").jsonPrimitive.content.length)
        assertFalse(config.apply("""{"schemaVersion":2,"keyboard":{"sounds":false}}""".toByteArray()))
        assertEquals(applied, config.config())
    }
}
