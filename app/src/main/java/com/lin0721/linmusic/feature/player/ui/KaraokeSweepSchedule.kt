package com.lin0721.linmusic.feature.player.ui

internal const val SHORT_WORD_GAP_MS = 300L
internal const val LONG_WORD_BRIDGE_MS = 60L
internal const val KARAOKE_INTERPOLATION_MS = 500L

/** Times are relative to the lyric, and a bridge only joins words on the same visual line. */
internal class KaraokeSweepSchedule(visualLines: List<List<LongRange>>) {
    private val spans: List<LongRange>

    init {
        val intervals = visualLines.flatMap { words ->
            words.mapIndexed { i, word ->
                val gap = (words.getOrNull(i + 1)?.first ?: word.last) - word.last
                val bridge = when {
                    gap <= 0 -> 0L
                    gap <= SHORT_WORD_GAP_MS -> gap
                    else -> LONG_WORD_BRIDGE_MS
                }
                word.first..(word.last + bridge).coerceAtLeast(word.first)
            }
        }.sortedBy { it.first }
        val merged = mutableListOf<LongRange>()
        for (interval in intervals) {
            val previous = merged.lastOrNull()
            if (previous != null && interval.first <= previous.last) {
                merged[merged.lastIndex] = previous.first..maxOf(previous.last, interval.last)
            } else {
                merged.add(interval)
            }
        }
        spans = merged
    }

    // Index of the most recent span starting at or before this position.
    private fun previousIndex(positionMs: Long): Int {
        val i = spans.binarySearchBy(positionMs) { it.first }
        return if (i < 0) -i - 2 else i
    }

    /** Keep the same draw state across an idle gap, even when raw samples keep arriving. */
    fun drawPosition(positionMs: Long): Long {
        val i = previousIndex(positionMs)
        return if (i < 0) (spans.firstOrNull()?.first ?: 0L) - 1L
        else minOf(positionMs, spans[i].last)
    }

    /** 0: request one frame; positive: sleep to next word; null: wait for another player sample. */
    fun nextWakeMs(positionMs: Long, remainingInterpolationMs: Long): Long? {
        if (remainingInterpolationMs <= 0L) return null
        val i = previousIndex(positionMs)
        if (i >= 0 && positionMs < spans[i].last) return 0L
        val next = spans.getOrNull(i + 1) ?: return null
        return (next.first - positionMs).takeIf { it <= remainingInterpolationMs }
    }
}
