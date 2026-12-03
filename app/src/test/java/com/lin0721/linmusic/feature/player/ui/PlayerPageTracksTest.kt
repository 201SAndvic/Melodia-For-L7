package com.lin0721.linmusic.feature.player.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerPageTracksTest {
    @Test fun mapInForegroundCancelsOldRequestsAndReturningLoadsOnlyCurrentTrack() = runTest {
        val track = MutableStateFlow(10L)
        val pages = MutableStateFlow(1)
        val events = mutableListOf<String>()
        backgroundScope.launch {
            track.collectPlayerPageTracks(pages, { events += "reset $it" }) { id ->
                launch {
                    events += "load $id"
                    try { awaitCancellation() } finally { events += "cancel $id" }
                }
            }
        }
        runCurrent()
        pages.value = 0
        runCurrent()
        track.value = 11
        runCurrent()
        track.value = 12
        runCurrent()
        assertEquals(listOf("reset 10", "load 10", "cancel 10", "reset 11", "reset 12"), events)
        pages.value = 1
        runCurrent()
        assertEquals("load 12", events.last())
        track.value = -1
        runCurrent()
        assertEquals(listOf("cancel 12", "reset -1"), events.takeLast(2))
    }

    @Test fun returningToLoadedSongDoesNotRefetchAndRemainingDisplayStillLoadsNextTrack() = runTest {
        val track = MutableStateFlow(10L)
        val pages = MutableStateFlow(0)
        val loaded = mutableListOf<Long>()
        backgroundScope.launch {
            track.collectPlayerPageTracks(pages, {}) { id -> loaded += id }
        }
        runCurrent()
        assertEquals(emptyList<Long>(), loaded)
        pages.value = 1
        runCurrent()
        pages.value = 0
        runCurrent()
        pages.value = 2
        runCurrent()
        pages.value = 1
        runCurrent()
        assertEquals(listOf(10L), loaded)
        track.value = 11
        runCurrent()
        assertEquals(listOf(10L, 11L), loaded)
    }
}
