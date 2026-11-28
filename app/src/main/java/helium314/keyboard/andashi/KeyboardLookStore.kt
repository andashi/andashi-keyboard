// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.content.Context
import android.net.Uri
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal data class KeyboardLookState(
    val look: KeyboardLook = KeyboardLook(),
    val success: Boolean = true,
    val configSha256: String? = null,
    val failureCode: String = "invalid-keyboard-look",
) {
    fun config() = buildJsonObject {
        put("schemaVersion", 2)
        put("appearance", buildJsonObject {
            put("glass", buildJsonObject {
                put("blur", look.blurDp)
                put("tint", look.tint)
                put("floor", look.floor)
                put("scheme", look.scheme.key)
            })
            put("theme", buildJsonObject {
                put("palette", Json.encodeToJsonElement(KeyboardPalette.serializer(), look.palette))
            })
        })
    }

    fun diagnostics() = buildJsonObject {
        put("success", success)
        configSha256?.let { put("configSha256", it) }
        if (!success) put("code", failureCode)
    }
}

/** Stores only the applied appearance and the outcome of the last attempted upload. */
internal class KeyboardLookStore(private val stateFile: File) {
    private var current = restore()

    @Synchronized
    fun read(): KeyboardLookState = current

    @Synchronized
    @Throws(IOException::class)
    fun applyUpload(file: File, maxBytes: Long): Boolean {
        if (file.length() <= maxBytes) return apply(file.readBytes())
        // Hash in chunks so rejected input still has a receipt without allocating its full size.
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return persist(KeyboardLookState(current.look, false, digest.digest().hex(), "keyboard-look-too-large"))
    }

    @Synchronized
    @Throws(IOException::class)
    fun apply(document: ByteArray): Boolean {
        val candidate = KeyboardLook.parse(document.decodeToString(), current.look)
        val hash = MessageDigest.getInstance("SHA-256").digest(document).hex()
        return persist(KeyboardLookState(candidate ?: current.look, candidate != null, hash))
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    private fun persist(next: KeyboardLookState): Boolean {
        val payload = buildJsonObject {
            put("config", next.config())
            put("diagnostics", next.diagnostics())
        }.toString()
        val temp = File.createTempFile("keyboard-look.", ".tmp", stateFile.parentFile)
        try {
            temp.outputStream().use { output ->
                output.write(payload.toByteArray())
                output.fd.sync()
            }
            if (!temp.renameTo(stateFile)) throw IOException("Could not replace keyboard appearance")
            current = next
            return next.success
        } finally {
            temp.delete()
        }
    }

    private fun restore(): KeyboardLookState {
        if (!stateFile.exists()) return KeyboardLookState()
        return try {
            val state = Json.parseToJsonElement(stateFile.readText()).jsonObject
            val look = KeyboardLook.parse(state.getValue("config").toString())
                ?: return KeyboardLookState(success = false)
            val report = state.getValue("diagnostics").jsonObject
            KeyboardLookState(
                look, report.getValue("success").jsonPrimitive.booleanOrNull == true,
                report["configSha256"]?.jsonPrimitive?.content,
                report["code"]?.jsonPrimitive?.content ?: "invalid-keyboard-look",
            )
        } catch (_: IOException) {
            KeyboardLookState(success = false)
        } catch (_: IllegalArgumentException) {
            KeyboardLookState(success = false)
        } catch (_: NoSuchElementException) {
            KeyboardLookState(success = false)
        }
    }

    companion object {
        private var instance: KeyboardLookStore? = null

        @Synchronized
        fun forUser(context: Context): KeyboardLookStore {
            // The input method already uses device-protected storage for direct boot.
            return instance ?: KeyboardLookStore(File(context.filesDir, "andashi-keyboard-appearance.json"))
                .also { instance = it }
        }

        fun configUri(context: Context): Uri = Uri.parse("content://${context.packageName}.state/config")
    }
}
