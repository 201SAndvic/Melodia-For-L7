package com.lin0721.linmusic.core.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lin0721.linmusic.core.log.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "PlaybackPreferences"

// 保留旧版队列与播放模式，升级时也从这里读取上次断点。
private val Context.dataStore by preferencesDataStore(
    name = "playback_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { ex ->
        AppLogger.e(TAG, "播放偏好数据损坏，已重置为默认值", ex)
        emptyPreferences()
    }
)

private val KEY_SONG_ID = longPreferencesKey("last_song_id")

// DataStore 每次都会重写整个文件，进度单独保存以免每三秒重写长队列。
private val Context.resumeStore by preferencesDataStore(
    name = "playback_resume",
    corruptionHandler = ReplaceFileCorruptionHandler { ex ->
        AppLogger.e(TAG, "播放进度损坏，已清空断点", ex)
        preferencesOf(KEY_SONG_ID to -1L)
    }
)

data class PlaybackState(
    val songId: Long = -1,
    val title: String = "",
    val artist: String = "",
    val coverUrl: String = "",
    val lastPositionMs: Long = 0,
    val durationMs: Long = 0
)

data class QueueState(
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val playContext: String? = null
)

class PlaybackPreferences internal constructor(
    private val queueStore: DataStore<Preferences>,
    private val resumeStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.dataStore, context.resumeStore)

    companion object {
        private val KEY_TITLE = stringPreferencesKey("last_song_title")
        private val KEY_ARTIST = stringPreferencesKey("last_song_artist")
        private val KEY_COVER = stringPreferencesKey("last_song_cover")
        private val KEY_POSITION = longPreferencesKey("last_position_ms")
        private val KEY_DURATION = longPreferencesKey("last_duration_ms")
        private val KEY_PLAY_MODE = stringPreferencesKey("play_mode")
        private val KEY_QUEUE = stringPreferencesKey("play_queue")
        private val KEY_QUEUE_INDEX = intPreferencesKey("queue_index")
        private val KEY_PLAY_CONTEXT = stringPreferencesKey("play_context")
        private val json = Json { ignoreUnknownKeys = true }
    }

    val playbackState: Flow<PlaybackState> = resumeStore.data.map { current ->
        // 首次升级沿用旧断点。显式清空的 -1 也属于新记录，不能恢复旧歌。
        val prefs = if (current[KEY_SONG_ID] == null) queueStore.data.first() else current
        PlaybackState(
            songId = prefs[KEY_SONG_ID] ?: -1,
            title = prefs[KEY_TITLE] ?: "",
            artist = prefs[KEY_ARTIST] ?: "",
            coverUrl = prefs[KEY_COVER] ?: "",
            lastPositionMs = prefs[KEY_POSITION] ?: 0,
            durationMs = prefs[KEY_DURATION] ?: 0
        )
    }

    // 缺失值是首次安装/旧版本迁移的正常状态，不能在每次进度写盘时抛异常。
    val playMode: Flow<PlayMode> = queueStore.data
        .map { it[KEY_PLAY_MODE] }
        .distinctUntilChanged()
        .map(::decodeSavedPlayMode)

    suspend fun savePlaybackState(state: PlaybackState) {
        resumeStore.edit { prefs ->
            prefs[KEY_SONG_ID] = state.songId
            prefs[KEY_TITLE] = state.title
            prefs[KEY_ARTIST] = state.artist
            prefs[KEY_COVER] = state.coverUrl
            prefs[KEY_POSITION] = state.lastPositionMs
            prefs[KEY_DURATION] = state.durationMs
        }
    }

    suspend fun savePlayMode(mode: PlayMode) {
        queueStore.edit { prefs ->
            prefs[KEY_PLAY_MODE] = mode.name
        }
    }

    val queueState: Flow<QueueState> = queueStore.data.map { prefs ->
        val queueJson = prefs[KEY_QUEUE]
        val queue = if (queueJson.isNullOrBlank()) emptyList()
                    else runCatching { json.decodeFromString<List<QueueItem>>(queueJson) }
                        .onFailure { AppLogger.w(TAG, "播放队列反序列化失败", it) }
                        .getOrDefault(emptyList())
        QueueState(
            queue = queue,
            currentIndex = prefs[KEY_QUEUE_INDEX] ?: -1,
            playContext = prefs[KEY_PLAY_CONTEXT]
        )
    }.flowOn(Dispatchers.Default)

    suspend fun saveQueueState(queue: List<QueueItem>, currentIndex: Int, playContext: String?) {
        queueStore.edit { prefs ->
            prefs[KEY_QUEUE] = json.encodeToString(queue)
            prefs[KEY_QUEUE_INDEX] = currentIndex
            if (playContext != null) prefs[KEY_PLAY_CONTEXT] = playContext
            else prefs.remove(KEY_PLAY_CONTEXT)
        }
    }
}

internal fun decodeSavedPlayMode(name: String?): PlayMode =
    PlayMode.entries.firstOrNull { it.name == name } ?: PlayMode.LIST_LOOP
