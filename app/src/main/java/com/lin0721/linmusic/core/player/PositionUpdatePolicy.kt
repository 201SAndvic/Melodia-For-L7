package com.lin0721.linmusic.core.player

internal const val NORMAL_POSITION_INTERVAL_MS = 1_000L

/** Media times, not wall-clock deadlines: seeks can travel in either direction. */
internal data class LyricClockRequest(
    val nextLineMs: Long?,
    val wordsStartMs: Long? = null,
    val wordsEndMs: Long? = null
)

internal class PositionUpdatePolicy {
    private val windows = mutableMapOf<Any, LyricClockRequest>()
    var slowProgress: Boolean = false
    val windowCount get() = windows.size

    fun set(token: Any, request: LyricClockRequest?): Boolean =
        if (request == null) windows.remove(token) != null else windows.put(token, request) != request

    fun fastWindowCount(positionMs: Long): Int = windows.values.count {
        it.wordsStartMs != null && it.wordsEndMs != null && positionMs >= it.wordsStartMs &&
            positionMs < it.wordsEndMs
    }

    fun delayMs(positionMs: Long): Long {
        var delay = NORMAL_POSITION_INTERVAL_MS
        for (window in windows.values) {
            // 普通歌词只在即将换行时提前唤醒；过去的边界不能造成忙等。
            val next = window.nextLineMs
            if (next != null && next > positionMs) delay = minOf(delay, next - positionMs)
            val start = window.wordsStartMs ?: continue
            val end = window.wordsEndMs ?: continue
            if (end <= start || positionMs >= end) continue
            delay = if (positionMs < start) minOf(delay, start - positionMs)
                else minOf(delay, if (slowProgress) 200L else 50L, end - positionMs)
        }
        return delay
    }
}
