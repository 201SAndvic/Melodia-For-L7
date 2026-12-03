package com.lin0721.linmusic.feature.player.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Invalidate the previous track immediately, but fetch this track only once a page needs it. */
internal suspend fun Flow<Long>.collectPlayerPageTracks(
    subscribers: StateFlow<Int>,
    onTrackChanged: (Long) -> Unit,
    load: suspend CoroutineScope.(Long) -> Unit
) = distinctUntilChanged().collectLatest { songId ->
    onTrackChanged(songId)
    if (songId != -1L) {
        subscribers.first { it > 0 }
        coroutineScope { load(songId) }
    }
}
