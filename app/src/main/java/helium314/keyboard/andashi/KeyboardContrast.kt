// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.graphics.Color
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.core.graphics.ColorUtils.calculateLuminance
import androidx.core.graphics.ColorUtils.compositeColors
import androidx.core.graphics.ColorUtils.setAlphaComponent
import helium314.keyboard.latin.utils.brightenOrDarken

internal fun KeyboardColors.withReadableLabels(requestedOpacity: Int): KeyboardColors {
    colorsAtOpacity(requestedOpacity)?.let { return it }
    colorsAtOpacity(255)?.let { return it }

    // On a middle-tone bed an opposing key tint can cross the contrast threshold.
    // Tint toward the same side as the bed so both the key and the pressed state are readable.
    val fill = if (calculateContrast(Color.BLACK, background) >= MinLabelContrast) {
        0x29ffffff
    } else {
        0x29000000
    }
    return checkNotNull(copy(key = fill, functionalKey = fill).colorsAtOpacity(255))
}

private fun KeyboardColors.colorsAtOpacity(opacity: Int): KeyboardColors? {
    val bed = setAlphaComponent(background, opacity)
    val darkest = compositeColors(bed, Color.BLACK)
    val lightest = compositeColors(bed, Color.WHITE)
    val fills = listOf(Color.TRANSPARENT, key, brightenOrDarken(key, true),
        functionalKey, brightenOrDarken(functionalKey, true))
    val backgrounds = fills.flatMap { fill ->
        listOf(compositeColors(fill, darkest), compositeColors(fill, lightest))
    }
    val text = readableForeground(text, backgrounds, MinLabelContrast) ?: return null
    val hint = hint.takeIf { worstContrast(it, backgrounds) >= MinLabelContrast } ?: text
    val actionBackgrounds = listOf(accent, brightenOrDarken(accent, true)).flatMap { fill ->
        listOf(compositeColors(fill, darkest), compositeColors(fill, lightest))
    }
    val icon = readableForeground(Color.WHITE, actionBackgrounds, MinControlContrast) ?: Color.BLACK
    val (bar, barLabel) = readableSpaceBar(listOf(darkest, lightest, background), hint) ?: return null
    return copy(text = text, hint = hint, bedOpacity = opacity, actionIcon = icon,
        spaceBar = bar, spaceBarText = barLabel)
}

private fun KeyboardColors.readableSpaceBar(beds: List<Int>, label: Int): Pair<Int, Int>? {
    val candidates = sequence {
        yield(spaceBar)
        for (alpha in listOf(64, 102, 140, 179, 217, 255)) {
            yield(setAlphaComponent(Color.WHITE, alpha))
            yield(setAlphaComponent(Color.BLACK, alpha))
        }
    }
    for (bar in candidates) {
        val pressed = brightenOrDarken(bar, true)
        val surfaces = mutableListOf<Int>()
        for (bed in beds) {
            val atRest = compositeColors(bar, bed)
            val onPress = compositeColors(pressed, bed)
            if (calculateContrast(atRest, bed) < MinControlContrast ||
                calculateContrast(onPress, bed) < MinControlContrast
            ) break
            surfaces.add(atRest)
            surfaces.add(onPress)
        }
        if (surfaces.size != beds.size * 2) continue
        val text = readableForeground(label, surfaces, MinLabelContrast) ?: continue
        return bar to text
    }
    return null
}

private fun readableForeground(preferred: Int, backgrounds: List<Int>, minimum: Double): Int? =
    listOf(preferred, Color.WHITE, Color.BLACK).firstOrNull { worstContrast(it, backgrounds) >= minimum }

private fun worstContrast(foreground: Int, backgrounds: List<Int>): Double {
    val luminance = calculateLuminance(foreground)
    // An intermediate backdrop could match the label even when the endpoints differ.
    val (darkest, lightest) = backgrounds.map(::calculateLuminance).let { it.min() to it.max() }
    if (luminance in darkest..lightest) return 1.0
    return backgrounds.minOf { calculateContrast(foreground, it) }
}

private const val MinLabelContrast = 4.5
private const val MinControlContrast = 3.0
