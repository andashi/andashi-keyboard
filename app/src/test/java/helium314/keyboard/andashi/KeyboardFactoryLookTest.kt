// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.core.graphics.ColorUtils.compositeColors
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class KeyboardFactoryLookTest {
    @Before
    fun clearSavedPreferences() {
        assertTrue(ApplicationProvider.getApplicationContext<Context>().prefs().edit().clear().commit())
    }

    @Test
    fun `a fresh install starts with the Andashi Hell canvas palette in daytime`() {
        val context = themedContext(dark = false)
        val prefs = context.prefs()
        val colors = KeyboardTheme.getColorsForCurrentTheme(context)
        val look = KeyboardLookStore.forUser(context).read().look

        assertEquals("Andashi Hell", Defaults.PREF_THEME_COLORS.getStringResourceOrName("theme_name_", context))
        assertTrue(KeyboardTheme.getAvailableDefaultColors(prefs, false).contains(Defaults.PREF_THEME_COLORS))
        assertTrue(colors.hasKeyBorders)
        assertEquals(0xcc3a1b2e.toInt(), look.keybedColor(dark = false, translucent = true))
        assertEquals(0x29ffffff, colors.get(ColorType.KEY_BACKGROUND))
        assertEquals(0x29ffffff, colors.get(ColorType.FUNCTIONAL_KEY_BACKGROUND))
        assertEquals(0xfffdf6fa.toInt(), colors.get(ColorType.KEY_TEXT))
        assertEquals(0xff4e1b36.toInt(), colors.get(ColorType.ACTION_KEY_BACKGROUND))
        assertEquals(0xf2fdf6fa.toInt(), colors.get(ColorType.KEY_HINT_TEXT))
        assertEquals(0xffecdce4.toInt(), colors.get(ColorType.SPACE_BAR_BACKGROUND))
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
        assertEquals(0x29ffffff, KeyboardTheme.getColorsForCurrentTheme(context).get(ColorType.FUNCTIONAL_KEY_BACKGROUND))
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

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `daytime key labels are readable on the rendered keys over white`() {
        val context = themedContext(dark = false)
        val theme = ContextThemeWrapper(context, KeyboardTheme.getKeyboardTheme(context).mStyleId)
        val colors = KeyboardTheme.getColorsForCurrentTheme(context)
        val look = KeyboardLookStore.forUser(context).read().look
        val bed = compositeColors(look.keybedColor(dark = false, translucent = true), Color.WHITE)
        val attributes = theme.obtainStyledAttributes(null, R.styleable.KeyboardView,
            R.attr.keyboardViewStyle, R.style.KeyboardView)
        try {
            for (fill in listOf(ColorType.KEY_BACKGROUND, ColorType.FUNCTIONAL_KEY_BACKGROUND)) {
                val drawable = colors.selectAndColorDrawable(attributes, fill)
                val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
                for (pressed in listOf(false, true)) {
                    bitmap.eraseColor(bed)
                    drawable.state = if (pressed) intArrayOf(android.R.attr.state_pressed) else intArrayOf()
                    drawable.setBounds(0, 0, bitmap.width, bitmap.height)
                    drawable.draw(Canvas(bitmap))
                    val background = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                    for (label in listOf(ColorType.KEY_TEXT, ColorType.KEY_HINT_TEXT)) {
                        val ratio = calculateContrast(colors.get(label), background)
                        assertTrue("$label on $fill (pressed=$pressed) has contrast $ratio", ratio >= 4.5)
                    }
                }
            }
        } finally {
            attributes.recycle()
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
