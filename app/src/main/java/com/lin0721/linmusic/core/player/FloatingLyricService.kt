package com.lin0721.linmusic.core.player

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.os.IBinder
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.lin0721.linmusic.core.log.AppLogger
import com.lin0721.linmusic.core.preferences.SettingsPreferences
import com.lin0721.linmusic.core.player.domain.LyricLine
import com.lin0721.linmusic.core.player.domain.lineIndexAt
import com.lin0721.linmusic.core.player.data.PlaybackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

internal fun LyricLine.highlightEnd(positionMs: Long): Int {
    if (words.isEmpty()) return text.length
    var end = 0
    for (word in words) {
        if (timeMs + word.startOffsetMs > positionMs) break
        val start = text.indexOf(word.text, end)
        if (start < 0) return text.length
        end = start + word.text.length
    }
    return end
}

private const val TAG = "FloatingLyricService"

class FloatingLyricService : Service() {

    private val playerManager: PlayerManager by inject()
    private val settingsPreferences: SettingsPreferences by inject()
    private val playerRepository: PlaybackRepository by inject()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var lyricJob: Job? = null
    private var positionJob: Job? = null

    private var windowManager: WindowManager? = null
    private var floatingView: TextView? = null

    private var lyricLines: List<LyricLine> = emptyList()
    private var renderedThrough = -1
    private var lineIndex = -1
    private var currentSongId = -1L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupFloatingWindow()
        observePlayback()
        observeStyle()
    }

    // 监听悬浮歌词样式变化
    private fun observeStyle() {
        serviceScope.launch {
            settingsPreferences.lyricTextSize.collectLatest { size ->
                floatingView?.textSize = size.toFloat()
            }
        }
        serviceScope.launch {
            settingsPreferences.lyricTextColor.collectLatest { colorHex ->
                try {
                    floatingView?.setTextColor(Color.parseColor(colorHex))
                } catch (e: Exception) {
                    AppLogger.w(TAG, "悬浮歌词颜色值非法: $colorHex，回退白色", e)
                    floatingView?.setTextColor(Color.WHITE)
                }
            }
        }
    }

    private fun setupFloatingWindow() {
        val view = TextView(this).apply {
            text = "Melodia 悬浮歌词"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(32, 16, 32, 16)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B3000000")) // 70% 透明黑
                cornerRadius = 30f
            }
        }
        floatingView = view

        val layoutParamsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutParamsType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 120
        }

        val gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                serviceScope.launch {
                    settingsPreferences.saveShowDesktopLrc(false)
                }
                stopSelf()
                return true
            }
        })

        view.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f

            override fun onTouch(v: View?, event: MotionEvent?): Boolean {
                if (event == null) return false
                gestureDetector.onTouchEvent(event)
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - initialTouchX).toInt()
                        params.y = initialY + (event.rawY - initialTouchY).toInt()
                        windowManager?.updateViewLayout(view, params)
                        return true
                    }
                }
                return false
            }
        })

        windowManager?.addView(view, params)
    }

    private fun observePlayback() {
        serviceScope.launch {
            playerManager.currentTrack.collectLatest { mediaItem ->
                val songId = mediaItem?.mediaId?.toLongOrNull() ?: -1L
                if (songId != currentSongId) {
                    currentSongId = songId
                    lyricLines = emptyList()
                    lineIndex = -1
                    renderedThrough = -1
                    lyricJob?.cancel()
                    positionJob?.cancel()
                    if (songId != -1L) {
                        lyricJob = launch {
                            playerRepository.getLyrics(songId).collect { result ->
                                result.onSuccess { lines ->
                                    if (currentSongId != songId) return@onSuccess
                                    lyricLines = lines
                                    positionJob?.cancel()
                                    renderPosition(playerManager.currentPosition.value)
                                    if (lines.isNotEmpty()) positionJob = serviceScope.launch {
                                        playerManager.currentPosition.collect { renderPosition(it) }
                                    }
                                }.onFailure {
                                    AppLogger.w(TAG, "悬浮歌词拉取失败 songId=$songId", it)
                                }
                            }
                        }
                    }
                }
                renderPosition(playerManager.currentPosition.value)
            }
        }

    }

    private fun renderPosition(positionMs: Long) {
        val view = floatingView ?: return
        lineIndex = lyricLines.lineIndexAt(positionMs, lineIndex)
        val line = lyricLines.getOrNull(lineIndex)
        val text = line?.text ?: playerManager.currentTrack.value?.mediaMetadata?.title?.toString() ?: "Melodia 播放器"
        val end = line?.highlightEnd(positionMs) ?: text.length
        if (end == renderedThrough && android.text.TextUtils.equals(view.text, text)) return
        renderedThrough = end
        view.text = if (end >= text.length) text else SpannableString(text).apply {
            setSpan(ForegroundColorSpan(0x99FFFFFF.toInt()), end, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    override fun onDestroy() {
        lyricJob?.cancel()
        positionJob?.cancel()
        serviceScope.cancel()
        floatingView?.let {
            windowManager?.removeView(it)
            floatingView = null
        }
        super.onDestroy()
    }
}
