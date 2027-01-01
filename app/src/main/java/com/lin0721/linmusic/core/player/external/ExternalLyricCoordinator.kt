package com.lin0721.linmusic.core.player.external

import android.content.Context
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.hchen.superlyricapi.SuperLyricData
import com.hchen.superlyricapi.SuperLyricHelper
import com.hchen.superlyricapi.SuperLyricLine
import com.hchen.superlyricapi.SuperLyricWord
import com.lin0721.linmusic.core.log.AppLogger
import com.lin0721.linmusic.core.player.PlayerManager
import com.lin0721.linmusic.core.player.data.PlaybackRepository
import com.lin0721.linmusic.core.player.domain.LyricLine
import com.lin0721.linmusic.core.player.domain.lineIndexAt
import com.lin0721.linmusic.core.preferences.SettingsPreferences
import com.lin0721.linmusic.core.preferences.LyricInfoOutputSettings
import com.lin0721.linmusic.core.preferences.LyricInfoLanguageMode
import com.lin0721.linmusic.feature.player.data.SongWikiSummaryRepository
import com.lin0721.linmusic.feature.player.data.languageLabels
import com.lin0721.linmusic.core.log.PerformanceMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val TAG = "ExternalLyricCoordinator"

class ExternalLyricCoordinator(
    private val context: Context,
    private val playerManager: PlayerManager,
    private val playbackRepository: PlaybackRepository,
    private val settingsPreferences: SettingsPreferences,
    private val wikiSummaryRepository: SongWikiSummaryRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lyriconAdapter = LyriconAdapter(context)

    private var languageJob: Job? = null
    private var languageSongId: Long = -1L
    private var currentLanguage = ""
    private var lyricInfoSettings = LyricInfoOutputSettings()
    private var lyricInfoSettingsReady = false
    private val lyricInfoPublication = LyricInfoPublicationState()

    private var currentSongId: Long = -1L
    private var currentLines: List<LyricLine> = emptyList()
    private var currentLyricIndex: Int = -1

    private var originalTitle: String = ""
    private var originalArtist: String = ""
    private var originalAlbum: String = ""

    private var displayedTitle: String = ""
    private var currentLyricInfoJson: String = ""

    private var outputs = ExternalLyricOutputs()
    private val subscriptions = ExternalLyricSubscriptions(
        scope, playerManager.currentPosition, ::fetchLyrics, ::handlePositionChanged
    )
    private var isShowTranslation = true

    var onMetadataChanged: (() -> Unit)? = null

    init {
        observeSettings()
        observePlayback()
    }

    private fun observeSettings() {
        scope.launch {
            settingsPreferences.lyricInfoOutputSettings.collect { value ->
                lyricInfoSettings = value
                lyricInfoSettingsReady = true
                if (outputs.lyricInfo) {
                    rebuildLyricInfo()
                    refreshLyricInfoLanguage()
                    onMetadataChanged?.invoke()
                }
            }
        }
        scope.launch {
            combine(
                settingsPreferences.superLyricEnabled, settingsPreferences.lyricInfoEnabled,
                settingsPreferences.bluetoothLyricEnabled, settingsPreferences.lyriconEnabled
            ) { superLyric, lyricInfo, bluetooth, lyricon ->
                ExternalLyricOutputs(superLyric, lyricInfo, bluetooth, lyricon)
            }.distinctUntilChanged().collect { updateOutputs(it) }
        }

        scope.launch {
            settingsPreferences.fullScreenLyricShowTranslation.distinctUntilChanged().collect { show ->
                isShowTranslation = show
                if (!playerManager.isPlaying.value) return@collect
                if (outputs.bluetooth) {
                    updateBluetoothTitleForIndex(currentLyricIndex)
                    onMetadataChanged?.invoke()
                }
                dispatchSuperLyricCurrentLine()
            }
        }
    }

    private fun updateOutputs(next: ExternalLyricOutputs) {
        val previous = outputs
        outputs = next
        val playing = playerManager.isPlaying.value
        if (next.needsLine && !previous.needsLine) {
            currentLyricIndex = currentLines.lineIndexAt(playerManager.currentPosition.value)
        }
        if (next.superLyric != previous.superLyric) {
            if (next.superLyric) {
                SuperLyricHelper.registerPublisher()
                if (playing) dispatchSuperLyricCurrentLine()
            } else SuperLyricHelper.unregisterPublisher()
        }
        if (next.lyricon != previous.lyricon) {
            lyriconAdapter.setEnabled(next.lyricon)
            if (next.lyricon && currentSongId != -1L) {
                publishLyriconSong()
                lyriconAdapter.updatePlaybackState(playing, playerManager.currentPosition.value)
            }
        }
        if (next.lyricInfo != previous.lyricInfo) {
            if (next.lyricInfo) refreshLyricInfoLanguage() else {
                languageJob?.cancel()
                languageJob = null
            }
            rebuildLyricInfo()
        }
        if (next.bluetooth != previous.bluetooth) {
            if (next.bluetooth && playing) updateBluetoothTitleForIndex(currentLyricIndex)
            else displayedTitle = originalTitle
        }
        if (next.lyricInfo != previous.lyricInfo || next.bluetooth != previous.bluetooth) {
            onMetadataChanged?.invoke()
        }
        updateSubscriptions()
    }

    private fun updateSubscriptions() {
        subscriptions.update(currentSongId, outputs, currentLines.isNotEmpty())
        PerformanceMonitor.mark("external_lyric_subscriptions",
            "songId=$currentSongId hud=${outputs.lyricInfo} bluetooth=${outputs.bluetooth} " +
                "superLyric=${outputs.superLyric} lyricon=${outputs.lyricon} position=${subscriptions.observingPosition}")
    }

    private fun publishLyriconSong() = lyriconAdapter.updateSong(
        currentSongId.toString(), originalTitle, originalArtist, playerManager.duration.value, currentLines
    )

    private fun observePlayback() {
        scope.launch {
            playerManager.currentTrack.collect { mediaItem ->
                handleTrackChanged(mediaItem)
            }
        }

        scope.launch {
            playerManager.isPlaying.collect { isPlaying ->
                handlePlayStateChanged(isPlaying)
            }
        }
    }

    private fun handleTrackChanged(mediaItem: MediaItem?) {
        val songId = mediaItem?.mediaId?.toLongOrNull() ?: -1L
        val meta = mediaItem?.mediaMetadata
        originalTitle = meta?.title?.toString() ?: ""
        originalArtist = meta?.artist?.toString() ?: ""
        originalAlbum = meta?.albumTitle?.toString() ?: ""

        if (songId != currentSongId) {
            currentSongId = songId
            displayedTitle = originalTitle
            currentLines = emptyList()
            currentLyricIndex = -1
            currentLyricInfoJson = ""
            languageJob?.cancel()
            languageJob = null
            lyricInfoPublication.beginTrack()
            currentLanguage = ""
            languageSongId = -1L
            updateSubscriptions()
        } else if (outputs.bluetooth && playerManager.isPlaying.value) {
            updateBluetoothTitleForIndex(currentLyricIndex)
        } else {
            displayedTitle = originalTitle
        }
        if (outputs.lyricInfo) rebuildLyricInfo()
        if (outputs.lyricInfo || outputs.bluetooth) onMetadataChanged?.invoke()
    }

    private suspend fun fetchLyrics(songId: Long) {
        val generation = lyricInfoPublication.generation
        playbackRepository.getLyrics(songId).collect { result ->
            result.onSuccess { lines ->
                if (!outputs.needsLyrics || currentSongId != songId ||
                    !lyricInfoPublication.acceptLyrics(generation, lines)) return@onSuccess
                currentLines = lines
                updateSubscriptions()
                if (outputs.needsLine) {
                    currentLyricIndex = lines.lineIndexAt(playerManager.currentPosition.value)
                    if (playerManager.isPlaying.value) {
                        if (outputs.bluetooth) updateBluetoothTitleForIndex(currentLyricIndex)
                        dispatchSuperLyricCurrentLine()
                    }
                }
                if (outputs.lyricInfo) {
                    refreshLyricInfoLanguage()
                    rebuildLyricInfo()
                }
                if (outputs.lyricInfo || outputs.bluetooth) onMetadataChanged?.invoke()
                if (outputs.lyricon) publishLyriconSong()
            }.onFailure {
                AppLogger.w(TAG, "外部歌词加载失败: songId=$songId", it)
            }
        }
    }

    private fun handlePlayStateChanged(isPlaying: Boolean) {
        if (!isPlaying) {
            if (outputs.superLyric) {
                val data = SuperLyricData()
                    .setTitle(originalTitle)
                    .setArtist(originalArtist)
                SuperLyricHelper.sendStop(data)
            }
            if (outputs.bluetooth && displayedTitle != originalTitle) {
                displayedTitle = originalTitle
                onMetadataChanged?.invoke()
            }
        } else {
            dispatchSuperLyricCurrentLine()
            if (outputs.bluetooth) {
                updateBluetoothTitleForIndex(currentLyricIndex)
                onMetadataChanged?.invoke()
            }
        }
        if (outputs.lyricon) {
            lyriconAdapter.updatePlaybackState(isPlaying, playerManager.currentPosition.value)
        }
    }

    private fun handlePositionChanged(positionMs: Long) {
        if (outputs.needsLine && currentLines.isNotEmpty()) {
            val newIndex = currentLines.lineIndexAt(positionMs, currentLyricIndex)
            if (newIndex != currentLyricIndex) {
                currentLyricIndex = newIndex
                if (playerManager.isPlaying.value) {
                    dispatchSuperLyricCurrentLine()
                    if (outputs.bluetooth) {
                        updateBluetoothTitleForIndex(newIndex)
                        onMetadataChanged?.invoke()
                    }
                }
            }
        }
        if (outputs.lyricon) {
            lyriconAdapter.updatePlaybackState(playerManager.isPlaying.value, positionMs)
        }
    }

    private fun updateBluetoothTitleForIndex(index: Int) {
        if (!outputs.bluetooth) {
            displayedTitle = originalTitle
            return
        }
        val line = currentLines.getOrNull(index)
        if (line != null && line.text.isNotBlank()) {
            val trans = line.translation
            displayedTitle = if (isShowTranslation && !trans.isNullOrBlank()) {
                "${line.text} (${trans})"
            } else {
                line.text
            }
        } else {
            displayedTitle = originalTitle
        }
    }

    private fun dispatchSuperLyricCurrentLine() {
        if (!outputs.superLyric || currentSongId == -1L || currentLines.isEmpty()) return
        val index = currentLyricIndex
        val line = currentLines.getOrNull(index) ?: return
        if (line.text.isBlank()) return

        val wordsArray = if (line.words.isNotEmpty()) {
            line.words.map { w ->
                val start = line.timeMs + w.startOffsetMs
                val end = start + w.durationMs
                SuperLyricWord(w.text, start, end)
            }.toTypedArray()
        } else null

        val nextLineStartTime = currentLines.getOrNull(index + 1)?.timeMs
        val lineEndTime = if (line.durationMs > 0) {
            line.timeMs + line.durationMs
        } else {
            nextLineStartTime ?: (line.timeMs + 4000L)
        }

        val lyricLine = SuperLyricLine(line.text, wordsArray, line.timeMs, lineEndTime)
        val data = SuperLyricData()
            .setTitle(originalTitle)
            .setArtist(originalArtist)
            .setAlbum(originalAlbum)
            .setLyric(lyricLine)

        if (isShowTranslation && !line.translation.isNullOrBlank()) {
            data.setTranslation(SuperLyricLine(line.translation, line.timeMs, lineEndTime))
        }
        if (!line.roma.isNullOrBlank()) {
            data.setSecondary(SuperLyricLine(line.roma, line.timeMs, lineEndTime))
        }

        SuperLyricHelper.sendLyric(data)
    }

    private fun rebuildLyricInfo() {
        if (!outputs.lyricInfo || !lyricInfoSettingsReady || currentSongId == -1L) {
            currentLyricInfoJson = ""
            return
        }
        currentLyricInfoJson = lyricInfoPublication.build(
            songName = originalTitle,
            artist = originalArtist,
            songId = currentSongId.toString(),
            album = originalAlbum,
            settings = lyricInfoSettings
        )
        PerformanceMonitor.mark("lyric_info_output", "songId=$currentSongId generation=${lyricInfoPublication.generation} pending=${lyricInfoPublication.waiting(lyricInfoSettings)} format=${lyricInfoSettings.format} mode=${lyricInfoSettings.mode} language=${currentLanguage.replace(Regex("[\\r\\n]"), " ").take(80)} inputLines=${currentLines.size} translatedLines=${currentLines.count { !it.translation.isNullOrBlank() }} outputChars=${currentLyricInfoJson.length}")
    }

    private fun refreshLyricInfoLanguage() {
        if (!outputs.lyricInfo || !lyricInfoSettingsReady || lyricInfoSettings.mode != LyricInfoLanguageMode.AUTO ||
            currentSongId == -1L || currentLines.none { !it.translation.isNullOrBlank() } ||
            currentLines.any { LyricInfoOutputPolicy.isInstrumental(it.text) } ||
            languageSongId == currentSongId || languageJob?.isActive == true) return
        val songId = currentSongId
        val generation = lyricInfoPublication.generation
        languageJob = scope.launch {
            try {
                val result = wikiSummaryRepository.get(songId)
                val language = result.getOrNull()?.languageLabels().orEmpty()
                if (!lyricInfoPublication.acceptLanguage(generation, language)) return@launch
                currentLanguage = language
                languageSongId = songId
                PerformanceMonitor.mark("lyric_info_language", "songId=$songId success=${result.isSuccess} label=${currentLanguage.replace(Regex("[\\r\\n]"), " ").take(80)}")
                rebuildLyricInfo()
                onMetadataChanged?.invoke()
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) {
                if (!lyricInfoPublication.acceptLanguage(generation, "")) return@launch
                currentLanguage = ""
                languageSongId = songId
                AppLogger.w(TAG, "语种读取失败，使用安全回退 songId=$songId", e)
                rebuildLyricInfo()
                onMetadataChanged?.invoke()
            }
        }
    }

    fun applyToMediaMetadata(builder: MediaMetadata.Builder, original: MediaMetadata, mediaId: String?): MediaMetadata {
        val sameTrack = mediaId?.toLongOrNull() == currentSongId
        // Without a Bluetooth override, the player's metadata already has the new track title;
        // the coordinator's track observer may still be processing the previous song.
        if (sameTrack && outputs.bluetooth && displayedTitle.isNotBlank()) {
            builder.setTitle(displayedTitle)
        }

        val existingExtras = original.extras
        if (outputs.lyricInfo && mediaId != null) {
            val bundle = if (existingExtras != null) Bundle(existingExtras) else Bundle()
            // Media3 can ask for the next track before the controller observes it.
            val payload = if (sameTrack && currentLyricInfoJson.isNotBlank()) currentLyricInfoJson
                else LyricInfoOutputPolicy.build("", "", mediaId, "", emptyList(), "",
                    lyricInfoSettings.copy(clearInstrumental = true))
            bundle.putString("lyricInfo", payload)
            builder.setExtras(bundle)
        } else if (existingExtras != null && existingExtras.containsKey("lyricInfo")) {
            val bundle = Bundle(existingExtras)
            bundle.remove("lyricInfo")
            builder.setExtras(bundle)
        }

        return builder.build()
    }

    fun release() {
        if (outputs.superLyric) {
            SuperLyricHelper.unregisterPublisher()
        }
        lyriconAdapter.release()
        languageJob?.cancel()
        scope.cancel()
        onMetadataChanged = null
    }
}
