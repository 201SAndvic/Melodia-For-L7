package com.lin0721.linmusic.feature.player.ui

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.View
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lin0721.linmusic.core.player.LyricClockRequest
import com.lin0721.linmusic.core.player.PlayerManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest

internal val LocalPlayerWindowClock = staticCompositionLocalOf<PlayerWindowClock?> { null }

/** Window and lifecycle callbacks must withdraw the token even if Compose's frame clock is paused. */
internal class PlayerWindowClock(private val submit: (Any, Int, Boolean, LyricClockRequest?) -> Unit) {
    private var displayId = -1
    private var shown = false
    private var started = false
    private var lyricsPlaying = false
    private var request: LyricClockRequest? = null
    private var submitted: LyricClockRequest? = null
    private var reportedVisible: Boolean? = null
    val visible = MutableStateFlow(false)

    fun window(id: Int, value: Boolean) { displayId = id; shown = value; update() }
    fun lifecycle(value: Boolean) { started = value; update() }
    fun playingLyrics(value: Boolean) { lyricsPlaying = value; update() }
    fun content(value: LyricClockRequest?) { request = value; update() }

    private fun update() {
        val active = started && shown
        visible.value = active
        val needed = if (active && lyricsPlaying) request else null
        if (needed == submitted && active == reportedVisible) return
        submitted = needed
        reportedVisible = active
        submit(this, displayId, active, needed)
    }
}

@Composable
internal fun rememberPlayerWindowClock(player: PlayerManager, lyricsPlaying: Boolean): PlayerWindowClock {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val window = remember(player, lifecycle) { PlayerWindowClock(player::setLyricClockRequest) }
    DisposableEffect(window, lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            window.lifecycle(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        }
        lifecycle.addObserver(observer)
        window.lifecycle(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose { lifecycle.removeObserver(observer); window.lifecycle(false) }
    }
    SideEffect { window.playingLyrics(lyricsPlaying) }
    return window
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
internal fun <T> StateFlow<T>.collectInPlayerWindow(window: PlayerWindowClock): State<T> {
    val source = this
    val flow = remember(window, source) {
        window.visible.flatMapLatest { if (it) source else emptyFlow() }
    }
    return flow.collectAsStateWithLifecycle(initialValue = value)
}

/** Zero-size noninteractive view: API 26+ aggregated visibility, independent of window focus. */
@Composable
internal fun PlayerWindowVisibilityProbe(window: PlayerWindowClock) {
    androidx.compose.runtime.key(window) {
        AndroidView(factory = { WindowProbe(it, window) }, modifier = Modifier.size(0.dp))
    }
}

private class WindowProbe(context: Context, private val windowClock: PlayerWindowClock) : View(context),
    DisplayManager.DisplayListener {
    private val displays = context.getSystemService(DisplayManager::class.java)
    private var attachedDisplayId = -1
    private var aggregatedVisible = false

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attachedDisplayId = display?.displayId ?: -1
        aggregatedVisible = isShown && windowVisibility == VISIBLE
        displays.registerDisplayListener(this, Handler(Looper.getMainLooper()))
        publish()
    }

    override fun onDetachedFromWindow() {
        displays.unregisterDisplayListener(this)
        windowClock.window(attachedDisplayId, false)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        aggregatedVisible = isVisible
        if (isAttachedToWindow) publish()
    }

    override fun onDisplayAdded(displayId: Int) = Unit
    override fun onDisplayRemoved(displayId: Int) {
        if (displayId == attachedDisplayId) windowClock.window(displayId, false)
    }
    override fun onDisplayChanged(displayId: Int) { if (displayId == attachedDisplayId) publish() }

    private fun publish() {
        val state = display?.state
        windowClock.window(attachedDisplayId, aggregatedVisible && isShown && windowVisibility == VISIBLE &&
            (state == Display.STATE_ON || state == Display.STATE_VR || state == Display.STATE_UNKNOWN))
    }
}
