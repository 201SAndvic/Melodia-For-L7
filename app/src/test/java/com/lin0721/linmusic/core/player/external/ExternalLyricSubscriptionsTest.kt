package com.lin0721.linmusic.core.player.external

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExternalLyricSubscriptionsTest {
    @Test fun hudNeedsLyricsButNoPositionAndEnablingBluetoothCatchesUpAfterSeek() = runTest {
        val position = MutableStateFlow(0L)
        val fetched = mutableListOf<Long>()
        val received = mutableListOf<Long>()
        val subscriptions = ExternalLyricSubscriptions(backgroundScope, position, { fetched.add(it) }, { received.add(it) })
        val hud = ExternalLyricOutputs(lyricInfo = true)
        subscriptions.update(1, ExternalLyricOutputs(), false)
        runCurrent()
        assertEquals(emptyList<Long>(), fetched)
        subscriptions.update(1, hud, false)
        runCurrent()
        subscriptions.update(1, hud, true)
        position.value = 32_000L
        runCurrent()
        assertEquals(listOf(1L), fetched)
        assertEquals(0, position.subscriptionCount.value)

        subscriptions.update(1, hud.copy(bluetooth = true), true)
        runCurrent()
        position.value = 6_000L
        runCurrent()
        subscriptions.update(1, hud, true)
        runCurrent()
        position.value = 56_000L
        runCurrent()
        assertEquals(listOf(32_000L, 6_000L), received)
        assertEquals(listOf(1L), fetched)
        assertEquals(0, position.subscriptionCount.value)
    }

    @Test fun changingTracksAndDisablingFinalOutputCancelOldWork() = runTest {
        val position = MutableStateFlow(0L)
        val started = mutableListOf<Long>()
        val stopped = mutableListOf<Long>()
        val subscriptions = ExternalLyricSubscriptions(backgroundScope, position, { id ->
            started.add(id)
            try { awaitCancellation() } finally { stopped.add(id) }
        }, {})
        val lines = ExternalLyricOutputs(superLyric = true)
        subscriptions.update(7L, lines, false)
        runCurrent()
        assertEquals(0, position.subscriptionCount.value)
        subscriptions.update(7L, lines, true)
        runCurrent()
        assertEquals(1, position.subscriptionCount.value)

        // Lyricon also reports seek and play state on a track without lyric lines.
        subscriptions.update(8L, lines.copy(lyricon = true), false)
        runCurrent()
        assertEquals(1, position.subscriptionCount.value)
        subscriptions.update(8L, ExternalLyricOutputs(), false)
        runCurrent()
        assertEquals(0, position.subscriptionCount.value)
        assertEquals(listOf(7L, 8L), stopped)
        subscriptions.update(8L, lines, false)
        runCurrent()
        assertEquals(listOf(7L, 8L, 8L), started)
    }
}
