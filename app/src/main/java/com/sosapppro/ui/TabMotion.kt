package com.sosapppro.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** One tab per horizontal swipe; vertical scrolling and child text gestures retain priority. */
@Composable internal fun TabMotion(screen: Int, swipeEnabled: Boolean, selectTab: (Int) -> Unit,
    content: @Composable (Int) -> Unit) {
    AnimatedContent(
        targetState = screen,
        modifier = Modifier.fillMaxSize().testTag("tab-content")
            .pointerInput(screen, swipeEnabled) {
                if (!swipeEnabled) return@pointerInput
                var distance = 0f
                val threshold = maxOf(64.dp.toPx(), size.width * 0.18f)
                detectHorizontalDragGestures(
                    onDragStart = { distance = 0f },
                    onDragCancel = { distance = 0f },
                    onDragEnd = {
                        if (abs(distance) >= threshold) {
                            val next = (screen + if (distance < 0) 1 else -1).coerceIn(0, 4)
                            if (next != screen) selectTab(next)
                        }
                        distance = 0f
                    },
                    onHorizontalDrag = { change, amount -> change.consume(); distance += amount },
                )
            },
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { direction * it / 6 } +
                fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.98f)) togetherWith
                (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -direction * it / 6 } +
                    fadeOut(tween(160)) + scaleOut(tween(220), targetScale = 0.98f)) using
                SizeTransform(clip = true)
        },
        label = "main-tab-transition",
    ) { page -> content(page) }
}
