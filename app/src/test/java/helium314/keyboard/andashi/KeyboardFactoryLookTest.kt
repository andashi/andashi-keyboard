// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardFactoryLookTest {
    @Test
    fun `a fresh install starts with Andashi Hell in daytime`() {
        val context = themedContext(dark = false)
        val prefs = context.prefs()
        val colors = KeyboardTheme.getColorsForCurrentTheme(context)
        val look = KeyboardLookStore.forUser(context).read().look

        assertEquals("Andashi Hell", Defaults.PREF_THEME_COLORS.getStringResourceOrName("theme_name_", context))
        assertTrue(KeyboardTheme.getAvailableDefaultColors(prefs, false).contains(Defaults.PREF_THEME_COLORS))
        assertTrue(colors.hasKeyBorders)
        assertEquals(0xebf0e8ec.toInt(), look.keybedColor(dark = false, translucent = true))
        assertEquals(0xf5ffffff.toInt(), colors.get(ColorType.KEY_BACKGROUND))
        assertEquals(0x122a1020, colors.get(ColorType.FUNCTIONAL_KEY_BACKGROUND))
        assertEquals(0xff2a1020.toInt(), colors.get(ColorType.KEY_TEXT))
        assertEquals(0xf08e4a6c.toInt(), colors.get(ColorType.ACTION_KEY_BACKGROUND))
        assertRoseSpaceBar(colors.get(ColorType.SPACE_BAR_BACKGROUND))
        assertEquals(24f, look.blurDp)
    }

    @Test
    fun `a fresh install uses the matching Andashi look at night`() {
        val context = themedContext(dark = true)
        val prefs = context.prefs()
        val colors = KeyboardTheme.getColorsForCurrentTheme(context)
        val look = KeyboardLookStore.forUser(context).read().look

        assertEquals("Andashi Dark", Defaults.PREF_THEME_COLORS_NIGHT.getStringResourceOrName("theme_name_", context))
        assertTrue(KeyboardTheme.getAvailableDefaultColors(prefs, true).contains(Defaults.PREF_THEME_COLORS_NIGHT))
        assertTrue(colors.hasKeyBorders)
        assertEquals(0xf50a080b.toInt(), look.keybedColor(dark = true, translucent = true))
        assertEquals(0x1affffff, colors.get(ColorType.KEY_BACKGROUND))
        assertEquals(0x0dffffff, colors.get(ColorType.FUNCTIONAL_KEY_BACKGROUND))
        assertRoseSpaceBar(colors.get(ColorType.SPACE_BAR_BACKGROUND))
        assertEquals(0xfffdf6fa.toInt(), colors.get(ColorType.KEY_TEXT))
        assertEquals(0xf08e4a6c.toInt(), colors.get(ColorType.ACTION_KEY_BACKGROUND))
        assertEquals(24f, look.blurDp)
    }

    @Test
    fun `the user's explicit border preference still applies`() {
        val context = themedContext(dark = false)
        assertTrue(context.prefs().edit().putBoolean(Settings.PREF_THEME_KEY_BORDERS, false).commit())
        assertFalse(KeyboardTheme.getColorsForCurrentTheme(context).hasKeyBorders)
    }

    @Test
    fun `a selected daytime theme persists when automatic switching is disabled`() {
        val context = themedContext(dark = true)
        assertTrue(context.prefs().edit().putBoolean(Settings.PREF_THEME_DAY_NIGHT, false).commit())
        assertFalse(KeyboardTheme.isAndashiDark(context, KeyboardLook()))
        assertEquals(0xff2a1020.toInt(), KeyboardTheme.getColorsForCurrentTheme(context).get(ColorType.KEY_TEXT))
        assertTrue(KeyboardTheme.isAndashiDark(context, KeyboardLook(scheme = GlassScheme.Dark)))
    }

    @Test
    fun `the night theme preview uses night ink and bed even in daytime`() {
        val context = themedContext(dark = false)
        SettingsActivity.forceTheme = KeyboardTheme.THEME_ANDASHI_DARK
        try {
            assertTrue(KeyboardTheme.isAndashiDark(context, KeyboardLook()))
            assertEquals(0xfffdf6fa.toInt(), KeyboardTheme.getColorsForCurrentTheme(context).get(ColorType.KEY_TEXT))
        } finally {
            SettingsActivity.forceTheme = null
        }
    }

    private fun assertRoseSpaceBar(fill: Int) {
        assertTrue("The space bar should use the rose palette", Color.red(fill) > Color.green(fill) + 20)
    }

    private fun themedContext(dark: Boolean): Context {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(context.resources.configuration)
        val mode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
        return context.createConfigurationContext(config)
    }
}
