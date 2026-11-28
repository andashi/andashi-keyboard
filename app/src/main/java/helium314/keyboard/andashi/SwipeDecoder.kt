/* SPDX-License-Identifier: GPL-3.0-only */
package helium314.keyboard.andashi

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

data class SwipePoint(val x: Float, val y: Float) {
    fun distanceTo(other: SwipePoint): Float {
        val dx = x - other.x
        val dy = y - other.y
        return sqrt(dx * dx + dy * dy)
    }
}

data class SwipeWord(val word: String, val frequency: Int)

/** Ranks dictionary words by the shape and position of a one-word swipe. Coordinates are in key widths. */
class SwipeDecoder(private val locale: Locale, words: List<SwipeWord>) {
    data class Match(val word: String, val cost: Float)

    private data class Letter(val code: Int, val base: Int)
    private data class Entry(val word: SwipeWord, val letters: List<Letter>)
    private data class Endpoints(val first: Int, val last: Int)

    private val byEndpoints = buildMap<Endpoints, MutableList<Entry>> {
        val letterCache = HashMap<Int, Letter>()
        wordLoop@ for (word in words) {
            val lower = Normalizer.normalize(word.word.lowercase(locale), Normalizer.Form.NFC)
            val letters = ArrayList<Letter>(lower.length)
            var offset = 0
            while (offset < lower.length) {
                val code = lower.codePointAt(offset)
                offset += Character.charCount(code)
                if (Character.isLetter(code)) {
                    letters.add(letterCache.getOrPut(code) { Letter(code, baseLetter(code)) })
                } else if (code != '\''.code && code != '’'.code && code != '-'.code) {
                    continue@wordLoop
                }
            }
            if (letters.size < 2) continue
            getOrPut(Endpoints(letters.first().base, letters.last().base), ::mutableListOf)
                .add(Entry(word, letters))
        }
    }

    fun decode(stroke: List<SwipePoint>, keys: Map<Int, SwipePoint>): List<Match> {
        if (stroke.size < 2) return emptyList()
        val length = pathLength(stroke)
        if (length < MIN_STROKE_LENGTH) return emptyList()
        val sampledStroke = resample(stroke, length)
        val starts = nearbyKeys(stroke.first(), keys)
        val ends = nearbyKeys(stroke.last(), keys)
        val matches = ArrayList<Match>()
        for (start in starts) {
            for (end in ends) {
                for (entry in byEndpoints[Endpoints(start, end)].orEmpty()) {
                    val path = pathFor(entry, keys) ?: continue
                    val candidateLength = pathLength(path)
                    if (candidateLength == 0f) continue
                    val endpointCost = 0.8f * (stroke.first().distanceTo(path.first()) +
                        stroke.last().distanceTo(path.last()))
                    val lengthCost = 1.4f * abs(length - candidateLength) / maxOf(length, candidateLength)
                    val sampledPath = resample(path, candidateLength)
                    var shapeCost = 0f
                    for (i in sampledStroke.indices) {
                        shapeCost += sampledStroke[i].distanceTo(sampledPath[i])
                    }
                    val spatialCost = endpointCost + lengthCost + shapeCost / SAMPLE_COUNT
                    if (spatialCost > MAX_SPATIAL_COST) continue
                    val cost = spatialCost - entry.word.frequency * 0.002f + path.size * 0.012f
                    matches.add(Match(entry.word.word, cost))
                }
            }
        }
        return matches.sortedBy(Match::cost).take(MAX_MATCHES)
    }

    private fun pathFor(entry: Entry, keys: Map<Int, SwipePoint>): List<SwipePoint>? {
        val path = ArrayList<SwipePoint>(entry.letters.size)
        for (letter in entry.letters) {
            val point = keys[letter.code] ?: keys[letter.base] ?: return null
            if (path.lastOrNull() != point) path.add(point)
        }
        return path
    }

    private fun nearbyKeys(point: SwipePoint, keys: Map<Int, SwipePoint>): Set<Int> {
        val closest = keys.entries.map { it.key to point.distanceTo(it.value) }.sortedBy { it.second }
        return closest.take(4).takeWhile { it.second <= ENDPOINT_RADIUS }.mapTo(mutableSetOf()) {
            baseLetter(it.first)
        }
    }

    private fun baseLetter(code: Int): Int = Normalizer.normalize(
        String(Character.toChars(code)), Normalizer.Form.NFD
    ).codePointAt(0)

    private fun pathLength(points: List<SwipePoint>): Float {
        var length = 0f
        for (i in 1 until points.size) length += points[i - 1].distanceTo(points[i])
        return length
    }

    private fun resample(points: List<SwipePoint>, length: Float): List<SwipePoint> {
        var segment = 1
        var segmentStart = 0f
        var segmentLength = points[0].distanceTo(points[1])
        return List(SAMPLE_COUNT) { sample ->
            val distance = length * sample / (SAMPLE_COUNT - 1)
            while (segment < points.lastIndex && distance >= segmentStart + segmentLength) {
                segmentStart += segmentLength
                segment++
                segmentLength = points[segment - 1].distanceTo(points[segment])
            }
            val fraction = if (segmentLength > 0f) ((distance - segmentStart) / segmentLength).coerceIn(0f, 1f) else 0f
            val from = points[segment - 1]
            val to = points[segment]
            SwipePoint(from.x + (to.x - from.x) * fraction, from.y + (to.y - from.y) * fraction)
        }
    }

    private companion object {
        const val SAMPLE_COUNT = 20
        const val MAX_MATCHES = 20
        const val ENDPOINT_RADIUS = 1.25f
        const val MIN_STROKE_LENGTH = 0.65f
        const val MAX_SPATIAL_COST = 2.3f
    }
}
