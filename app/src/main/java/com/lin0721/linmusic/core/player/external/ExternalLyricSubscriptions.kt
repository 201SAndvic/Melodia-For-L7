package com.lin0721.linmusic.core.player.external

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal data class ExternalLyricOutputs(
    val superLyric: Boolean = false,
    val lyricInfo: Boolean = false,
    val bluetooth: Boolean = false,
    val lyricon: Boolean = false
) {
    val needsLine get() = bluetooth || superLyric
    val needsLyrics get() = needsLine || lyricInfo || lyricon
}

/** Reconcile on the main thread when a track, its lyrics, or the enabled outputs change. */
internal class ExternalLyricSubscriptions(
    private val scope: CoroutineScope,
    private val position: StateFlow<Long>,
    private val fetchLyrics: suspend (Long) -> Unit,
    private val onPosition: (Long) -> Unit
) {
    private var requestedSong: Long? = null
    private var lyricsJob: Job? = null
    private var positionJob: Job? = null
    val observingPosition: Boolean get() = positionJob != null

    fun update(songId: Long, outputs: ExternalLyricOutputs, hasLines: Boolean) {
        val song = songId.takeIf { it != -1L && outputs.needsLyrics }
        if (requestedSong != song) {
            requestedSong = song
            lyricsJob?.cancel()
            lyricsJob = song?.let { scope.launch { fetchLyrics(it) } }
        }
        // LyricInfo sends a whole track. Lyricon sends playback positions even without lyrics.
        val needsPosition = song != null && (outputs.lyricon || (outputs.needsLine && hasLines))
        if (needsPosition && positionJob == null) {
            positionJob = scope.launch { position.collect { onPosition(it) } }
        } else if (!needsPosition) {
            positionJob?.cancel()
            positionJob = null
        }
    }
}
