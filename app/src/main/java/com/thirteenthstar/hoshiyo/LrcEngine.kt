package com.thirteenthstar.hoshiyo

import kotlin.random.Random

data class LyricNode(
    val word: String,
    val timestampMs: Long,
    val x: Float,
    val y: Float
)

object LrcEngine {
    private val lineRegex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})\](.*)""")

    fun parseLrc(rawText: String): List<LyricNode> {
        val timedWords = mutableListOf<Pair<Long, String>>()
        rawText.lines().forEach { line ->
            val match = lineRegex.find(line.trim())
            if (match != null) {
                val min = match.groupValues[1].toLong()
                val sec = match.groupValues[2].toLong()
                val fracStr = match.groupValues[3]
                val ms = if (fracStr.length == 2) fracStr.toLong() * 10 else fracStr.toLong()
                val baseMs = (min * 60_000L) + (sec * 1_000L) + ms

                val words = match.groupValues[4].trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                words.forEachIndexed { idx, w ->
                    timedWords.add((baseMs + idx * 320L) to w)
                }
            }
        }
        return buildStarMap(timedWords)
    }

    fun buildStarMap(timedWords: List<Pair<Long, String>>): List<LyricNode> {
        val rng = Random(13)
        var curX = 0f
        var curY = 0f
        return timedWords.mapIndexed { index, (timeMs, word) ->
            if (index > 0) {
                curX += rng.nextInt(240, 390).toFloat()
                curY = (curY + rng.nextInt(-190, 190)).coerceIn(-360f, 360f)
            }
            LyricNode(word = word, timestampMs = timeMs, x = curX, y = curY)
        }
    }
}
