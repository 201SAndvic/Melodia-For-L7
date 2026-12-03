package com.lin0721.linmusic.feature.player.ui

import com.lin0721.linmusic.core.player.domain.LyricLine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObservedLyricIndexTest {
    private fun lines(vararg times: Long) =
        times.mapIndexed { index, ms -> LyricLine(timeMs = ms, text = index.toString()) }

    @Test fun closingLastPageReleasesClockAndReopeningReadsLatestPosition() = runTest {
        val lyrics = MutableStateFlow(lines(50, 100, 150))
        val position = MutableStateFlow(80L)
        val index = observedLyricIndex(backgroundScope, lyrics, position)
        fun openPage() = backgroundScope.launch { index.toList(mutableListOf()) }
        val main = openPage()
        val passenger = openPage()
        runCurrent()
        assertEquals(1, position.subscriptionCount.value)
        assertEquals(0, index.value)
        main.cancel()
        runCurrent()
        position.value = 110
        runCurrent()
        assertEquals(1, index.value)
        passenger.cancel()
        runCurrent()
        assertEquals(0, position.subscriptionCount.value)
        assertEquals(-1, index.value)
        position.value = 200
        openPage()
        runCurrent()
        assertEquals(2, index.value)
    }

    @Test fun lateLyricsAndBackwardSeekUpdateWithoutWaitingForPlayback() = runTest {
        val lyrics = MutableStateFlow(emptyList<LyricLine>())
        val position = MutableStateFlow(100L)
        val index = observedLyricIndex(backgroundScope, lyrics, position)
        backgroundScope.launch { index.toList(mutableListOf()) }
        runCurrent()
        assertEquals(0, position.subscriptionCount.value)
        lyrics.value = lines(50, 100, 100, 180)
        runCurrent()
        assertEquals(2, index.value)
        position.value = 75
        runCurrent()
        assertEquals(0, index.value)
        position.value = 0
        runCurrent()
        assertEquals(-1, index.value)
        position.value = 999
        runCurrent()
        assertEquals(3, index.value)
        lyrics.value = emptyList()
        runCurrent()
        assertEquals(-1, index.value)
        assertEquals(0, position.subscriptionCount.value)
    }
}
