// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class KeyboardLookStoreTest {
    @get:Rule val directory = TemporaryFolder()

    @Test
    fun `successful upload survives restart without retaining unrelated fields`() {
        val stateFile = File(directory.root, "appearance.json")
        val store = KeyboardLookStore(stateFile)
        val upload = """{"schemaVersion":2,"appearance":{"glass":{"blur":13}},"home":{"favorites":["private"]}}"""
        assertTrue(store.apply(upload.toByteArray()))
        assertFalse(stateFile.readText().contains("private"))

        val restored = KeyboardLookStore(stateFile).read()
        assertEquals(13f, restored.look.blurDp)
        assertTrue(restored.success)
        assertEquals(64, restored.configSha256?.length)
    }

    @Test
    fun `rejected input reports failure and leaves the prior look in effect`() {
        val stateFile = File(directory.root, "appearance.json")
        val store = KeyboardLookStore(stateFile)
        assertTrue(store.apply("""{"schemaVersion":2,"appearance":{"glass":{"floor":0.76}}}""".toByteArray()))
        assertFalse(store.apply("""{"schemaVersion":2,"appearance":{"glass":{"floor":7.6}}}""".toByteArray()))
        val state = KeyboardLookStore(stateFile).read()
        assertEquals(.76f, state.look.floor)
        assertFalse(state.success)
    }

    @Test
    fun `oversized upload records its own failure and keeps the prior appearance`() {
        val file = File(directory.root, "appearance.json")
        val store = KeyboardLookStore(file)
        assertTrue(store.apply("""{"schemaVersion":2,"appearance":{"glass":{"blur":13}}}""".toByteArray()))
        val upload = File(directory.root, "upload.json").apply {
            writeText("""{"schemaVersion":2,"appearance":{"glass":{"blur":9}}}""" + " ".repeat(1024))
        }

        assertFalse(store.applyUpload(upload, maxBytes = 1024))
        val state = KeyboardLookStore(file).read()
        val hash = MessageDigest.getInstance("SHA-256").digest(upload.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(13f, state.look.blurDp)
        assertFalse(state.success)
        assertEquals(hash, state.configSha256)
        assertEquals("keyboard-look-too-large", state.failureCode)
    }

    @Test
    fun `separate profiles write separate effective state`() {
        val owner = KeyboardLookStore(File(directory.newFolder(), "appearance.json"))
        val otherUser = KeyboardLookStore(File(directory.newFolder(), "appearance.json"))
        assertTrue(owner.apply("""{"schemaVersion":2,"appearance":{"glass":{"scheme":"dark"}}}""".toByteArray()))
        assertEquals(GlassScheme.Dark, owner.read().look.scheme)
        assertEquals(GlassScheme.Wallpaper, otherUser.read().look.scheme)
    }
}
