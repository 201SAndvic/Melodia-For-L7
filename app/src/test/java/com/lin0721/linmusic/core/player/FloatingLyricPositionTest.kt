package com.lin0721.linmusic.core.player

import com.lin0721.linmusic.core.player.domain.LyricLine
import com.lin0721.linmusic.core.player.domain.WordInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingLyricPositionTest {
    @Test fun draggingBackwardWhilePausedDropsLaterWords() {
        val line = LyricLine(2000, text = "一 二 三", words = listOf(
            WordInfo("一", 0, 300), WordInfo("二", 300, 300), WordInfo("三", 600, 300)
        ))
        assertEquals(5, line.highlightEnd(2600))
        assertEquals(1, line.highlightEnd(2299))
        assertEquals(3, line.highlightEnd(2300))
        assertEquals(0, line.highlightEnd(1999))
    }
}
