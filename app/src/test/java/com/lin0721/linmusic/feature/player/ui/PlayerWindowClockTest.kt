package com.lin0721.linmusic.feature.player.ui

import com.lin0721.linmusic.core.player.LyricClockRequest
import com.lin0721.linmusic.core.player.PositionUpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlayerWindowClockTest {
    @Test fun aCoveredButStartedWindowWithdrawsWithoutStoppingTheOtherWindow() {
        val shared = PositionUpdatePolicy()
        val main = PlayerWindowClock { token, _, _, request -> shared.set(token, request) }
        val passenger = PlayerWindowClock { token, _, _, request -> shared.set(token, request) }
        listOf(main, passenger).forEachIndexed { display, window ->
            window.content(LyricClockRequest(20_000, 0, 15_000))
            window.playingLyrics(true)
            window.lifecycle(true)
            window.window(display, true)
        }
        assertEquals(2, shared.fastWindowCount(5_000))
        main.window(0, false) // e.g. opaque navigation; main activity may still be STARTED
        main.window(0, false)
        assertFalse(main.visible.value)
        assertEquals(1, shared.fastWindowCount(5_000))
        passenger.lifecycle(false)
        assertEquals(0, shared.fastWindowCount(5_000))
        main.window(0, true)
        assertEquals(1, shared.fastWindowCount(5_000))
        main.playingLyrics(false) // pause or leave overlay, with the player still visible
        assertEquals(0, shared.windowCount)
    }
}
