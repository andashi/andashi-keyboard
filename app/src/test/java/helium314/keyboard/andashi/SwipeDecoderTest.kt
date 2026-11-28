/* SPDX-License-Identifier: GPL-3.0-only */
package helium314.keyboard.andashi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SwipeDecoderTest {
    private val qwerty = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").flatMapIndexed { row, keys ->
        keys.mapIndexed { col, key -> key.code to SwipePoint(col + row * 0.35f, row.toFloat()) }
    }.toMap()

    private fun stroke(keys: String) = keys.map { qwerty.getValue(it.code) }
    private fun decoder(vararg words: Pair<String, Int>) =
        SwipeDecoder(Locale.GERMAN, words.map { SwipeWord(it.first, it.second) })

    @Test
    fun distinguishesRoutesThatShareEndpoints() {
        val decoder = decoder("hello" to 200, "hero" to 210, "halo" to 200, "help" to 235)
        assertEquals("hello", decoder.decode(stroke("helo"), qwerty).first().word)
        assertEquals("hero", decoder.decode(stroke("hero"), qwerty).first().word)
    }

    @Test
    fun resolvesDuplicateLettersAndMissingAccentKeys() {
        val decoder = decoder("hallo" to 220, "halo" to 110, "über" to 230, "ungenau" to 90)
        assertEquals("hallo", decoder.decode(stroke("halo"), qwerty).first().word)
        assertEquals("über", decoder.decode(stroke("uber"), qwerty).first().word)
    }

    @Test
    fun recognizesDecomposedLettersAndReturnsTheOriginalDictionaryWord() {
        val word = "u\u0308ber"
        val decoder = decoder(word to 230)
        assertEquals(word, decoder.decode(stroke("uber"), qwerty).firstOrNull()?.word)
    }

    @Test
    fun ranksAnOffsetStrokeAgainstTheActualSplitLayout() {
        val split = qwerty.mapValues { (_, point) ->
            SwipePoint(point.x + if (point.x >= 4.5f) 5f else 0f, point.y)
        }
        val path = "home".map { split.getValue(it.code) }.map { SwipePoint(it.x + 0.15f, it.y + 0.1f) }
        val decoder = decoder("home" to 210, "hole" to 212)
        assertEquals("home", decoder.decode(path, split).first().word)
        assertTrue(decoder.decode(path, qwerty).isEmpty())
    }

    @Test
    fun rejectsStationaryInputAndUnavailableLetters() {
        val decoder = decoder("hello" to 220, "ηλιο" to 220)
        assertTrue(decoder.decode(stroke("hhh"), qwerty).isEmpty())
        assertTrue(decoder.decode(stroke("zyz"), qwerty).isEmpty())
    }
}
