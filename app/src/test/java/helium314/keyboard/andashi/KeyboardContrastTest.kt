/* SPDX-License-Identifier: GPL-3.0-only */
package helium314.keyboard.andashi

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import helium314.keyboard.latin.utils.brightenOrDarken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardContrastTest {
    @Test
    fun `a dark surface in the light palette stays readable with and without blur`() {
        val look = KeyboardLook(scheme = GlassScheme.Light, floor = .2f, palette = KeyboardPalette(
            light = PaletteRoles(surface = "#21191F", primary = "#51B1DA"),
        ))
        assertReadable(look, dark = false)
        assertEquals(0xff21191f.toInt(), look.keybedColor(dark = false, translucent = false))
        val colors = look.colors(dark = false)
        for (accent in listOf(colors.accent, brightenOrDarken(colors.accent, true))) {
            assertTrue(ColorUtils.calculateContrast(colors.actionIcon, accent) >= 3)
        }
    }

    @Test
    fun `overrides with unreadable text fall back to readable colors on a middle gray surface`() {
        val look = KeyboardLook(tint = 0f, palette = KeyboardPalette(
            dark = PaletteRoles(surface = "#767676", onSurface = "#767676", onSurfaceVariant = "#7F7F7F"),
        ))
        assertReadable(look, dark = true)
        assertEquals(0xff767676.toInt(), look.keybedColor(dark = true, translucent = false))
    }

    @Test
    fun `both built-in looks retain their main text and support the darkest and lightest backdrops`() {
        val look = KeyboardLook()
        assertEquals(0xff28131f.toInt(), look.colors(dark = false).text)
        assertEquals(0xfffdf6fa.toInt(), look.colors(dark = true).text)
        assertReadable(look, dark = true)
        assertReadable(look, dark = false)
    }

    @Test
    fun `gray surfaces stay readable across the foreground polarity boundary`() {
        for (level in 0..255) {
            val gray = "#%02X%02X%02X".format(level, level, level)
            val roles = PaletteRoles(surface = gray, onSurface = gray, onSurfaceVariant = gray)
            val look = KeyboardLook(tint = 0f, palette = KeyboardPalette(light = roles, dark = roles))
            assertReadable(look, dark = true)
            assertReadable(look, dark = false)
            assertReadableSpaceBar(look, dark = true)
            assertReadableSpaceBar(look, dark = false)
        }
    }

    @Test
    fun `the space bar and its label stay visible against a partial palette`() {
        val look = KeyboardLook(scheme = GlassScheme.Light, floor = .2f, palette = KeyboardPalette(
            light = PaletteRoles(surface = "#21191F", primary = "#51B1DA"),
        ))
        assertReadableSpaceBar(look, dark = false)
        assertReadableSpaceBar(KeyboardLook(), dark = false)
        assertReadableSpaceBar(KeyboardLook(), dark = true)
    }

    private fun assertReadableSpaceBar(look: KeyboardLook, dark: Boolean) {
        val colors = look.colors(dark)
        for (translucent in listOf(false, true)) {
            val bed = look.keybedColor(dark, translucent)
            for (backdrop in listOf(Color.WHITE, Color.BLACK)) {
                val background = ColorUtils.compositeColors(bed, backdrop)
                for (fill in listOf(colors.spaceBar, brightenOrDarken(colors.spaceBar, true))) {
                    val surface = ColorUtils.compositeColors(fill, background)
                    assertTrue("space bar against bed", ColorUtils.calculateContrast(surface, background) >= 3)
                    assertTrue("space bar label", ColorUtils.calculateContrast(colors.spaceBarText, surface) >= 4.5)
                }
            }
        }
    }

    private fun assertReadable(look: KeyboardLook, dark: Boolean) {
        val colors = look.colors(dark)
        for (translucent in listOf(false, true)) {
            val bed = look.keybedColor(dark, translucent)
            for (backdrop in listOf(Color.WHITE, Color.BLACK)) {
                val background = ColorUtils.compositeColors(bed, backdrop)
                val fills = listOf(Color.TRANSPARENT, colors.key, brightenOrDarken(colors.key, true))
                for (fill in fills) {
                    val key = ColorUtils.compositeColors(fill, background)
                    for (label in listOf(colors.text, colors.hint)) {
                        val contrast = ColorUtils.calculateContrast(label, key)
                        assertTrue("label contrast $contrast for dark=$dark, blur=$translucent", contrast >= 4.5)
                    }
                }
            }
        }
    }
}
