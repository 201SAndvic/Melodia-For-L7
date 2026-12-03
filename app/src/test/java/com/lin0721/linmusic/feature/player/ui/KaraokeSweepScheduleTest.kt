package com.lin0721.linmusic.feature.player.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KaraokeSweepScheduleTest {
    private val lyric = KaraokeSweepSchedule(listOf(listOf(100L..200L, 300L..400L, 1200L..1300L)))

    @Test fun wakesAtFirstWordAndKeepsAnimatingThroughShortGap() {
        assertEquals(99L, lyric.drawPosition(-800L))
        assertNull(lyric.nextWakeMs(-800L, 500L))
        assertEquals(100L, lyric.nextWakeMs(0L, 500L))
        assertEquals(0L, lyric.nextWakeMs(250L, 500L))
    }

    @Test fun longGapFreezesAfterBridgeThenWakesAtNextWord() {
        assertEquals(0L, lyric.nextWakeMs(459L, 500L))
        assertEquals(460L, lyric.drawPosition(850L))
        assertNull(lyric.nextWakeMs(460L, 500L))
        assertEquals(350L, lyric.nextWakeMs(850L, 500L))
    }

    @Test fun tailIsFullyPaintedAndSeekBackReactivatesOnlyInsideAWord() {
        assertNull(lyric.nextWakeMs(1300L, 500L))
        assertEquals(1300L, lyric.drawPosition(90000L))
        assertEquals(150L, lyric.drawPosition(150L))
        assertEquals(0L, lyric.nextWakeMs(150L, 500L))
        assertNull(lyric.nextWakeMs(150L, 0L))
    }

    @Test fun wrappedLinesDoNotInventABridgeBetweenLines() {
        val wrapped = KaraokeSweepSchedule(listOf(listOf(0L..100L), listOf(300L..400L)))
        assertEquals(100L, wrapped.drawPosition(150L))
        assertEquals(150L, wrapped.nextWakeMs(150L, 500L))
    }

    @Test fun zeroDurationWordIsDisplayedWithoutAnAnimationLoop() {
        val instant = KaraokeSweepSchedule(listOf(listOf(100L..100L)))
        assertEquals(99L, instant.drawPosition(0L))
        assertEquals(100L, instant.nextWakeMs(0L, 500L))
        assertEquals(100L, instant.drawPosition(100L))
        assertNull(instant.nextWakeMs(100L, 500L))
    }
}
