package com.lin0721.linmusic.core.player

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackPreferencesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun legacyProgressIsRestoredUntilSavedOrClearedWithoutRewritingQueue() = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        val original = folder.root.resolve("playback_prefs.preferences_pb")
        val progress = folder.root.resolve("playback_resume.preferences_pb")
        try {
            val queueStore = PreferenceDataStoreFactory.create(scope = scope) { original }
            val resumeStore = PreferenceDataStoreFactory.create(scope = scope) { progress }
            val prefs = PlaybackPreferences(queueStore, resumeStore)
            val queue = List(1000) { QueueItem(it.toLong(), "Track $it", "Artist", "cover/$it") }
            prefs.saveQueueState(queue, 7, "playlist")
            prefs.savePlayMode(PlayMode.SHUFFLE)
            queueStore.edit {
                it[longPreferencesKey("last_song_id")] = 7L
                it[longPreferencesKey("last_position_ms")] = 5000L
            }
            val legacy = prefs.playbackState.first()
            assertEquals(7L, legacy.songId)
            assertEquals(5000L, legacy.lastPositionMs)
            val updated = legacy.copy(lastPositionMs = 8000L)
            prefs.savePlaybackState(updated)
            assertEquals(updated, prefs.playbackState.first())
            assertEquals(5000L, queueStore.data.first()[longPreferencesKey("last_position_ms")])
            assertTrue(progress.length() in 1L..1024L)
            println("1000 tracks: legacy=${original.length()} bytes, resume=${progress.length()} bytes")
            prefs.savePlaybackState(PlaybackState())
            assertEquals(PlaybackState(), prefs.playbackState.first())
            assertEquals(QueueState(queue, 7, "playlist"), prefs.queueState.first())
            assertEquals(PlayMode.SHUFFLE, prefs.playMode.first())
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun missingOrInvalidModeIsANormalDefaultNotAnException() {
        listOf(null, "", "unknown").forEach {
            assertEquals(PlayMode.LIST_LOOP, decodeSavedPlayMode(it))
        }
    }

    @Test
    fun validModesStillRoundTrip() {
        PlayMode.entries.forEach { assertEquals(it, decodeSavedPlayMode(it.name)) }
    }
}
