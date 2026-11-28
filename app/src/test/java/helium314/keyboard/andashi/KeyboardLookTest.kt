// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardLookTest {
    @Test
    fun `reads the shared glass fields from a JSONC launcher document`() {
        val document = """
            {
              // The launcher owns the other sections.
              "schemaVersion": 2,
              "appearance": {
                "glass": { "blur": 32, "tint": 0.33, "floor": 0.76, "scheme": "light", },
                "wallpaper": { "image": "home.jpg" }
              },
              "home": { "grid": { "columns": 4 } }
            }
        """.trimIndent()

        assertEquals(KeyboardLook(32f, .33f, .76f, GlassScheme.Light), KeyboardLook.parse(document))
    }

    @Test
    fun `omitted fields retain the active look`() {
        val active = KeyboardLook(32f, .33f, .76f, GlassScheme.Dark)
        assertEquals(active, KeyboardLook.parse("""{"schemaVersion":2}""", active))
        assertEquals(
            active.copy(blurDp = 0f),
            KeyboardLook.parse("""{"schemaVersion":2,"appearance":{"glass":{"blur":0}}}""", active),
        )
    }

    @Test
    fun `invalid updates preserve the last valid look`() {
        for (glass in listOf(
            """{"blur":65}""",
            """{"blur":-1}""",
            """{"tint":"0.22"}""",
            """{"floor":1.01}""",
            """{"scheme":"unknown"}""",
            """{"scheme":null}""",
            "[]",
        )) {
            assertNull(glass, KeyboardLook.parse("""{"schemaVersion":2,"appearance":{"glass":$glass}}"""))
        }
        assertNull(KeyboardLook.parse("""{"schemaVersion":99}"""))
        assertNull(KeyboardLook.parse("""{"schemaVersion":2,"appearance":null}"""))
    }

    @Test
    fun `higher floor increases opacity and unavailable blur uses an opaque keybed`() {
        val look = KeyboardLook()
        assertEquals(0xcc, look.keybedColor(dark = true, translucent = true) ushr 24)
        assertEquals(0xff, look.keybedColor(dark = true, translucent = false) ushr 24)
        assertEquals(0xff, look.copy(floor = 1f).keybedColor(dark = true, translucent = true) ushr 24)
    }

    @Test
    fun `glass scheme selects dark and light surfaces with a system fallback`() {
        assertEquals(true, KeyboardLook(scheme = GlassScheme.Dark).usesDarkSurface(systemDark = false))
        assertEquals(false, KeyboardLook(scheme = GlassScheme.Light).usesDarkSurface(systemDark = true))
        assertEquals(true, KeyboardLook().usesDarkSurface(systemDark = true))
        assertEquals(false, KeyboardLook().usesDarkSurface(systemDark = false))
    }

    @Test
    fun `the shared custom palette reaches the keybed with optional roles inherited`() {
        val document = """{"schemaVersion":2,"appearance":{"theme":{"palette":{"dark":{"surface":"#21191F","onSurface":"#F9EAF2"}}}}}"""
        val look = requireNotNull(KeyboardLook.parse(document))
        assertEquals(0xff21191f.toInt(), look.keybedColor(dark = true, translucent = false))
        assertEquals(0xfff9eaf2.toInt(), look.colors(dark = true).text)
        assertEquals(0xff4e1b36.toInt(), look.colors(dark = true).accent)
        assertEquals(look, KeyboardLook.parse("""{"schemaVersion":2}""", look))
        val cleared = KeyboardLook.parse("""{"schemaVersion":2,"appearance":{"theme":{"palette":{}}}}""", look)
        assertEquals(KeyboardLook(), cleared)
    }
}
