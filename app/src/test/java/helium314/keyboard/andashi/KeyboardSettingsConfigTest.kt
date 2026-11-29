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
import org.robolectric.util.ReflectionHelpers
import java.io.File
import kotlin.concurrent.thread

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
        val upload = """{"schemaVersion":2,"keyboard":{"sound":false,"numberRow":true}}""".toByteArray()
        val before = config.config()
        assertFalse(KeyboardSettingsConfig(failOneCommit()).apply(upload))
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

    @Test
    fun `a split toggle during a failed upload survives the rollback`() {
        val settings = Settings.getInstance()
        val previousPrefs = ReflectionHelpers.getField<SharedPreferences?>(settings, "mPrefs")
        var pendingToggle: Thread? = null
        val failingPrefs = failOneCommit {
            val toggle = thread(name = "split-while-upload-fails") {
                settings.writeSplitKeyboardEnabled(true, false, false)
            }
            pendingToggle = toggle
            // The toggle either reaches the upload lock or finishes before rollback.
            fun waitingForUpload() = toggle.state == Thread.State.BLOCKED &&
                toggle.stackTrace.firstOrNull()?.className == Settings::class.java.name
            val deadline = System.nanoTime() + 5_000_000_000L
            while (toggle.isAlive && !waitingForUpload() && System.nanoTime() < deadline) {
                Thread.sleep(1)
            }
            assertTrue(waitingForUpload() || !toggle.isAlive)
        }
        try {
            ReflectionHelpers.setField(settings, "mPrefs", failingPrefs)
            val upload = """{"schemaVersion":2,"keyboard":{"split":{"unfolded":true}}}""".toByteArray()
            assertFalse(KeyboardSettingsConfig(failingPrefs).apply(upload))
            val toggle = checkNotNull(pendingToggle)
            toggle.join(5_000)
            assertFalse(toggle.isAlive)
            assertTrue(Settings.readSplitKeyboardEnabled(prefs, false, false))
        } finally {
            pendingToggle?.join(5_000)
            ReflectionHelpers.setField(settings, "mPrefs", previousPrefs)
        }
    }

    @Test
    fun `failed upload refreshes the keyboard using the restored preferences`() {
        val file = File.createTempFile("failed-layout-", ".json", context.cacheDir)
        file.writeText("""{"schemaVersion":2,"keyboard":{"numberRow":true}}""")

        var visibleNumberRow = false
        val interruptedSettings = KeyboardSettingsConfig(failOneCommit {
            // The IME can start another field while the optimistic preferences are in memory.
            visibleNumberRow = prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, false)
            assertTrue(visibleNumberRow)
        })
        assertFalse(interruptedSettings.applyUpload(file, 4096) {
            visibleNumberRow = prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, false)
        })
        assertFalse(visibleNumberRow)
    }

    @Test
    fun `only changed preferences refresh the keyboard on a successful upload`() {
        var refreshes = 0
        val upload = """{"schemaVersion":2,"keyboard":{"numberRow":true}}""".toByteArray()
        assertTrue(config.apply(upload) { refreshes++ })
        assertTrue(config.apply(upload) { refreshes++ })
        assertFalse(config.apply("invalid JSON".toByteArray()) { refreshes++ })
        assertEquals(1, refreshes)
    }

    private fun failOneCommit(afterInMemoryWrite: () -> Unit = {}): SharedPreferences {
        var failNextCommit = true
        return object : SharedPreferences by prefs {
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
                        afterInMemoryWrite()
                        return false
                    }
                }
            }
        }
    }
}
