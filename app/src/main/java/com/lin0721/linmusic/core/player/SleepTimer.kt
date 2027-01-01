package com.lin0721.linmusic.core.player

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// 定时停止播放：按秒倒计时，归零时回调停止
class SleepTimer(
    private val scope: CoroutineScope,
    private val elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime,
    private val onFinish: () -> Unit
) {

    private val _remaining = MutableStateFlow(0L)
    val remaining: StateFlow<Long> = _remaining.asStateFlow()

    private var job: Job? = null

    fun start(minutes: Int) {
        job?.cancel()
        if (minutes <= 0) {
            _remaining.value = 0L
            return
        }
        _remaining.value = minutes * 60 * 1000L
        val deadline = elapsedRealtimeMs() + _remaining.value
        job = scope.launch {
            while (true) {
                val remainingMs = (deadline - elapsedRealtimeMs()).coerceAtLeast(0L)
                _remaining.value = remainingMs
                if (remainingMs == 0L) {
                    onFinish()
                    break
                }
                delay(minOf(1000L, remainingMs))
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }
}
