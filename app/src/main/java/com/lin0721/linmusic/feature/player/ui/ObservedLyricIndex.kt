package com.lin0721.linmusic.feature.player.ui

import com.lin0721.linmusic.core.player.domain.LyricLine
import com.lin0721.linmusic.core.player.domain.lineIndexAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// A retained player ViewModel may outlive either display's playback page.
@OptIn(ExperimentalCoroutinesApi::class)
internal fun observedLyricIndex(
    scope: CoroutineScope,
    lyrics: Flow<List<LyricLine>>,
    position: StateFlow<Long>
): StateFlow<Int> = lyrics.distinctUntilChanged().flatMapLatest { lines ->
    if (lines.isEmpty()) return@flatMapLatest flowOf(-1)
    var index = -1
    position.map { ms ->
        index = lines.lineIndexAt(ms, index)
        index
    }.distinctUntilChanged()
}.stateIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), -1)
