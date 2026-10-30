package com.sosapppro.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Called on the main thread. Feedback describes the current action, never a backlog. */
internal class NoticeController(
    private val host: SnackbarHostState,
    private val scope: CoroutineScope,
    private val elapsed: () -> Long,
) {
    private var showing: Job? = null
    private var foreground = false
    private val recent = mutableMapOf<String, Long>()
    private var lastBackground: Long? = null

    fun show(message: String, background: Boolean = false) {
        val now = elapsed()
        recent.entries.removeAll { now - it.value >= 60_000 }
        if (host.currentSnackbarData?.visuals?.message == message) return
        if (recent[message]?.let { now - it < if (background) 60_000 else 3_000 } == true) return
        if (background && (foreground && showing?.isActive == true ||
                lastBackground?.let { now - it < 60_000 } == true)) return
        recent[message] = now
        if (background) lastBackground = now
        foreground = !background
        showing?.cancel()
        host.currentSnackbarData?.dismiss()
        showing = scope.launch {
            host.showSnackbar(message, withDismissAction = true, duration = SnackbarDuration.Short)
        }
    }

    fun dismiss() {
        showing?.cancel()
        showing = null
        host.currentSnackbarData?.dismiss()
    }

    fun reset() {
        dismiss()
        recent.clear()
        lastBackground = null
    }
}
