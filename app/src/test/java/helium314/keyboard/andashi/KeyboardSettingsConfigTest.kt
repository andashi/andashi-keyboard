// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.content.Context
import android.content.SharedPreferences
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

    @Test
    fun `failed commit restores the settings and reports failure for this upload`() {
        assertTrue(prefs.edit().putBoolean(Settings.PREF_SOUND_ON, true).commit())
        var failNextCommit = true
        val failingPrefs = object : SharedPreferences by prefs {
            override fun edit(): SharedPreferences.Editor {
                val editor = prefs.edit()
                if (!failNextCommit) return editor
                return object : SharedPreferences.Editor by editor {
                    override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
                        editor.putBoolean(key, value)
                        return this
                    }

                    override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                        editor.putString(key, value)
                        return this
                    }

                    override fun commit(): Boolean {
                        failNextCommit = false
                        // Android updates the in-memory preferences before attempting the disk write.
                        editor.apply()
                        return false
                    }
                }
            }
        }
        val upload = """{"schemaVersion":2,"keyboard":{"sound":false,"numberRow":true}}""".toByteArray()
        val before = config.config()
        assertFalse(KeyboardSettingsConfig(failingPrefs).apply(upload))
        val receipt = config.diagnostics()
        assertEquals("false", receipt.getValue("success").jsonPrimitive.content)
        assertEquals(upload.keyboardConfigSha256(), receipt.getValue("configSha256").jsonPrimitive.content)
        assertEquals("keyboard-settings-write-failed", receipt.getValue("code").jsonPrimitive.content)
        assertEquals(before, config.config())
        assertFalse(prefs.contains(Settings.PREF_SHOW_NUMBER_ROW))

        assertTrue(config.apply(upload))
        assertEquals("true", config.diagnostics().getValue("success").jsonPrimitive.content)
        assertTrue(prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, false))
    }
}
