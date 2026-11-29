// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.roundToInt

internal enum class GlassScheme(val key: String) {
    Wallpaper("wallpaper"),
    Light("light"),
    Dark("dark"),
}

/** The keyboard consumes the cosmetic glass fields of the shared launcher document. */
internal data class KeyboardLook(
    val blurDp: Float = 24f,
    val tint: Float = .22f,
    val floor: Float = 0f,
    val scheme: GlassScheme = GlassScheme.Wallpaper,
    val palette: KeyboardPalette = KeyboardPalette(),
) {
    fun usesDarkSurface(systemDark: Boolean): Boolean = when (scheme) {
        GlassScheme.Wallpaper -> systemDark
        GlassScheme.Light -> false
        GlassScheme.Dark -> true
    }

    fun keybedColor(dark: Boolean, translucent: Boolean): Int {
        val colors = colors(dark)
        val alpha = if (translucent) colors.bedOpacity else 255
        return (alpha shl 24) or (colors.background and 0x00ffffff)
    }

    fun colors(dark: Boolean): KeyboardColors {
        val roles = (if (dark) palette.dark else palette.light) ?: PaletteRoles()
        val text = roles.onSurface.argbOr(if (dark) 0xfffdf6fa else 0xff2a1020)
        val defaultOpacity = if (dark) .96f else .92f
        val opacity = (defaultOpacity + (tint - .22f) * .5f).coerceIn(.76f, 1f)
        val requestedAlpha = ((opacity + (1f - opacity) * floor) * 255).roundToInt()
        return KeyboardColors(
            background = roles.surface.argbOr(if (dark) 0xff0a080b else 0xfff0e8ec),
            text = text,
            hint = roles.onSurfaceVariant.argbOr(if (dark) 0xb8fdf6fa else 0x9e2a1020),
            key = if (dark) 0x1affffff else 0xf5ffffff.toInt(),
            accent = roles.primary.argbOr(0xf08e4a6c),
            functionalKey = if (dark) 0x0dffffff else 0x122a1020,
            spaceBar = if (dark) 0xf0bf82a0.toInt() else 0xf08e4a6c.toInt(),
        ).withReadableLabels(requestedAlpha)
    }

    companion object {
        private val json = Json {
            allowComments = true
            allowTrailingComma = true
            ignoreUnknownKeys = true
        }

        fun parse(document: String, active: KeyboardLook = KeyboardLook()): KeyboardLook? =
            try {
                parseDocument(document, active)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        private fun parseDocument(document: String, active: KeyboardLook): KeyboardLook {
            val root = json.parseToJsonElement(document) as? JsonObject
                ?: throw IllegalArgumentException("Expected a configuration object")
            val version = root["schemaVersion"] as? JsonPrimitive
            require(version != null && !version.isString && version.intOrNull == 2)
            val appearance = root.optionalObject("appearance") ?: return active
            val glass = appearance.optionalObject("glass") ?: JsonObject(emptyMap())
            val palette = appearance.optionalObject("theme")?.optionalObject("palette")?.let {
                json.decodeFromJsonElement<KeyboardPalette>(it).validated()
            } ?: active.palette
            val scheme = glass["scheme"]?.let { element ->
                require(element is JsonPrimitive && element.isString)
                GlassScheme.entries.firstOrNull { it.key == element.content }
                    ?: throw IllegalArgumentException("Unknown glass scheme")
            } ?: active.scheme
            return KeyboardLook(
                glass.number("blur", active.blurDp, 64f),
                glass.number("tint", active.tint, 1f),
                glass.number("floor", active.floor, 1f),
                scheme, palette,
            )
        }

        private fun JsonObject.optionalObject(key: String): JsonObject? =
            get(key)?.let { it as? JsonObject ?: throw IllegalArgumentException("Expected an object") }

        private fun JsonObject.number(key: String, fallback: Float, max: Float): Float {
            val value = get(key) ?: return fallback
            require(value is JsonPrimitive && !value.isString)
            val number = value.floatOrNull
            require(number != null && number in 0f..max)
            return number
        }
    }
}

@Serializable
internal data class KeyboardPalette(val light: PaletteRoles? = null, val dark: PaletteRoles? = null) {
    fun validated(): KeyboardPalette {
        require(light?.valid() != false && dark?.valid() != false)
        return this
    }
}

@Serializable
internal data class PaletteRoles(
    val surface: String? = null,
    val onSurface: String? = null,
    val onSurfaceVariant: String? = null,
    val primary: String? = null,
) {
    fun valid(): Boolean = listOfNotNull(surface, onSurface, onSurfaceVariant, primary).all(ColorLiteral::matches)
}

internal data class KeyboardColors(
    val background: Int,
    val text: Int,
    val hint: Int,
    val key: Int,
    val accent: Int,
    val bedOpacity: Int = 255,
    val actionIcon: Int = 0xffffffff.toInt(),
    val spaceBar: Int = key,
    val spaceBarText: Int = hint,
    val functionalKey: Int = key,
)

private val ColorLiteral = Regex("^#[0-9A-Fa-f]{6}$")

private fun String?.argbOr(default: Long): Int = this
    ?.let { (0xff000000L or it.substring(1).toLong(16)).toInt() } ?: default.toInt()
