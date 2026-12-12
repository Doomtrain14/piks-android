package com.piks.android.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * GPU-composited crisp spring "bubble-grow" entrance reveal for grid tiles and album cards.
 * Plays on initial load (with capped wave stagger), tab switch, album entry, and scroll-in.
 * Automatically damps during active scrolling/flings for locked 120fps performance and
 * respects system reduced-motion (ANIMATOR_DURATION_SCALE == 0).
 */
@Composable
fun Modifier.piksBubbleReveal(
    itemKey: Any,
    revealKey: Any,
    staggerIndex: Int = 0,
    isScrolling: () -> Boolean = { false },
): Modifier {
    val context = LocalContext.current
    val animationsDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    if (animationsDisabled) return this

    val fast = remember(itemKey, revealKey) { isScrolling() }
    val initialScale = if (fast) 0.90f else 0.78f
    val initialAlpha = if (fast) 0.35f else 0f

    val scale = remember(itemKey, revealKey) { Animatable(initialScale) }
    val alpha = remember(itemKey, revealKey) { Animatable(initialAlpha) }

    LaunchedEffect(itemKey, revealKey) {
        if (!fast && staggerIndex in 1..12) {
            delay(staggerIndex * 18L)
        }
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = if (fast) 110 else 190),
            )
        }
        scale.animateTo(
            targetValue = 1f,
            animationSpec = if (fast) {
                spring(dampingRatio = 0.88f, stiffness = 620f)
            } else {
                spring(dampingRatio = 0.72f, stiffness = 410f)
            },
        )
    }

    return this.graphicsLayer {
        val s = scale.value
        scaleX = s
        scaleY = s
        this.alpha = alpha.value
        transformOrigin = TransformOrigin.Center
    }
}
