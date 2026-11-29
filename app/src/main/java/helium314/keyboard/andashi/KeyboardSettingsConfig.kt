// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.File

/** Translates the public keyboard document into the preferences used by the settings screen. */
internal class KeyboardSettingsConfig(private val prefs: SharedPreferences) {
    fun config(): JsonObject = synchronized(prefs) {
        buildJsonObject {
            put("schemaVersion", SchemaVersion)
            put("keyboard", buildJsonObject {
                for ((name, setting) in typing) put(name, setting.read(prefs))
                put("split", buildJsonObject {
                    for ((name, setting) in split) put(name, setting.read(prefs))
                })
            })
        }
    }

    fun diagnostics(): JsonObject = synchronized(prefs) {
        prefs.getString(Receipt, null)?.let { json.parseToJsonElement(it) as JsonObject }
            ?: buildJsonObject { put("success", true) }
    }

    fun applyUpload(file: File, maxBytes: Long, onChanged: () -> Unit): Boolean =
        if (file.length() <= maxBytes) apply(file.readBytes(), onChanged)
        else persist(emptyMap(), file.keyboardConfigSha256(), "keyboard-settings-too-large", onChanged)

    fun apply(bytes: ByteArray, onChanged: () -> Unit = {}): Boolean {
        val changes = try {
            parse(bytes.decodeToString())
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: NoSuchElementException) {
            null
        }
        val hash = bytes.keyboardConfigSha256()
        return if (changes == null) persist(emptyMap(), hash, "invalid-keyboard-settings", onChanged)
        else persist(changes, hash, null, onChanged)
    }

    private fun persist(
        changes: Map<BooleanSetting, Boolean>,
        hash: String,
        error: String?,
        onChanged: () -> Unit,
    ): Boolean {
        val needsRefresh: Boolean
        val applied = synchronized(prefs) {
            val previous = prefs.all
            needsRefresh = changes.any { (setting, value) ->
                value != (previous[setting.preference] as? Boolean ?: setting.default)
            }
            val editor = prefs.edit()
            for ((setting, value) in changes) editor.putBoolean(setting.preference, value)
            if (editor.putString(Receipt, receipt(hash, error)).commit()) return@synchronized error == null

            // A failed commit can still publish the pending values in memory.
            val rollback = prefs.edit()
            for (setting in changes.keys) {
                val oldValue = previous[setting.preference] as? Boolean
                if (oldValue == null) rollback.remove(setting.preference)
                else rollback.putBoolean(setting.preference, oldValue)
            }
            rollback.putString(Receipt, receipt(hash, error ?: "keyboard-settings-write-failed")).apply()
            false
        }
        // The IME may have rendered staged values while the disk write was pending.
        if (needsRefresh) onChanged()
        return applied
    }

    private fun receipt(hash: String, error: String?) = buildJsonObject {
        put("success", error == null)
        put("configSha256", hash)
        error?.let { put("code", it) }
    }.toString()

    private fun parse(document: String): Map<BooleanSetting, Boolean> {
        val root = json.parseToJsonElement(document) as? JsonObject ?: throw IllegalArgumentException("Expected an object")
        val version = root["schemaVersion"] as? JsonPrimitive
        require(version != null && !version.isString && version.intOrNull == SchemaVersion)
        require(root.keys.all { it == "schemaVersion" || it == "keyboard" })
        val settings = root["keyboard"] as? JsonObject ?: throw IllegalArgumentException("Expected keyboard settings")
        return buildMap {
            for ((name, value) in settings) {
                if (name == "split") {
                    require(value is JsonObject)
                    for ((posture, enabled) in value) put(split.getValue(posture), enabled.booleanValue())
                } else {
                    put(typing.getValue(name), value.booleanValue())
                }
            }
        }
    }

    private data class BooleanSetting(val preference: String, val default: Boolean) {
        fun read(prefs: SharedPreferences) = prefs.getBoolean(preference, default)
    }

    companion object {
        private const val SchemaVersion = 2
        const val Receipt = "andashi_keyboard_settings_receipt"
        private val json = Json {
            allowComments = true
            allowTrailingComma = true
        }
        private val typing = mapOf(
            "swipe" to BooleanSetting(Settings.PREF_GESTURE_INPUT, Defaults.PREF_GESTURE_INPUT),
            "numberRow" to BooleanSetting(Settings.PREF_SHOW_NUMBER_ROW, Defaults.PREF_SHOW_NUMBER_ROW),
            "sound" to BooleanSetting(Settings.PREF_SOUND_ON, Defaults.PREF_SOUND_ON),
            "vibration" to BooleanSetting(Settings.PREF_VIBRATE_ON, Defaults.PREF_VIBRATE_ON),
        )
        private val split = listOf(
            "unfolded" to Settings.PREF_ENABLE_SPLIT_KEYBOARD,
            "folded" to Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED,
            "unfoldedLandscape" to Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE,
            "foldedLandscape" to Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE,
        ).associate { (name, pref) -> name to BooleanSetting(pref, Defaults.PREF_ENABLE_SPLIT_KEYBOARD) }

        fun configUri(context: Context): Uri = Uri.parse("content://${context.packageName}.state/keyboard")
    }
}

private fun JsonElement.booleanValue(): Boolean {
    require(this is JsonPrimitive && !isString)
    return requireNotNull(booleanOrNull)
}
