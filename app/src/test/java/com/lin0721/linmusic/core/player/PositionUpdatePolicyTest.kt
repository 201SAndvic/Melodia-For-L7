package com.lin0721.linmusic.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionUpdatePolicyTest {
    @Test fun eachWindowCanLeaveWithoutStoppingPassengerLyrics() {
        val policy = PositionUpdatePolicy()
        val main = Any()
        val passenger = Any()
        val words = LyricClockRequest(30_000, 100, 10_000)
        assertEquals(1000L, policy.delayMs(5_000))
        policy.set(main, words)
        policy.set(passenger, words)
        assertEquals(2, policy.fastWindowCount(5_000))
        assertEquals(50L, policy.delayMs(5_000))
        policy.set(main, null)
        assertEquals(1, policy.fastWindowCount(5_000))
        assertEquals(50L, policy.delayMs(5_000))
        policy.set(passenger, null)
        assertEquals(0, policy.windowCount)
        assertEquals(1000L, policy.delayMs(5_000))
    }

    @Test fun lineOnlySleepsUntilNextLineWithoutAddingOneSecondOfLag() {
        val policy = PositionUpdatePolicy()
        policy.set("main", LyricClockRequest(2_450))
        assertEquals(1000L, policy.delayMs(1_000))
        assertEquals(450L, policy.delayMs(2_000))
        assertEquals(1L, policy.delayMs(2_449))
        assertEquals(1000L, policy.delayMs(2_450))
        assertEquals(0, policy.fastWindowCount(2_449))
    }

    @Test fun seeksAcrossWordBoundariesAndSlowModeUseActualMediaTime() {
        val policy = PositionUpdatePolicy()
        policy.set("main", LyricClockRequest(30_000, 9_500, 12_000))
        assertEquals(500L, policy.delayMs(9_000))
        policy.slowProgress = true
        assertEquals(200L, policy.delayMs(9_500))
        assertEquals(1000L, policy.delayMs(18_000))
        assertEquals(20L, policy.delayMs(11_980))
        policy.set("passenger", LyricClockRequest(11_990))
        assertEquals(10L, policy.delayMs(11_980))
    }

    @Test fun enteringIdleAndReattachingAreIdempotent() {
        val policy = PositionUpdatePolicy()
        val request = LyricClockRequest(1750)
        assertEquals(false, policy.set("display", null))
        assertEquals(true, policy.set("display", request))
        assertEquals(false, policy.set("display", request))
        assertEquals(true, policy.set("display", null))
        assertEquals(true, policy.set("display", request))
        assertEquals(150L, policy.delayMs(1600))
    }
}
