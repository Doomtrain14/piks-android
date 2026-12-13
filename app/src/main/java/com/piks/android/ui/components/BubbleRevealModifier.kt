package com.piks.android.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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

/** True when the user turned system animations off (Developer options / accessibility "Remove animations"). */
@Composable
fun rememberSystemAnimationsDisabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * GPU-composited spring "bubble-grow" entrance reveal & bubble-shrink exit for grid tiles and album cards.
 * Plays on initial load (with capped wave stagger), tab switch, album entry, and scroll-in,
 * and shrinks smoothly away when `isDeleting` becomes true (delete / empty trash).
 * Automatically damps during active scrolling/flings for locked 120fps performance and
 * respects system reduced-motion (ANIMATOR_DURATION_SCALE == 0).
 */
@Composable
fun Modifier.piksBubbleReveal(
    itemKey: Any,
    revealKey: Any,
    staggerIndex: Int = 0,
    isScrolling: () -> Boolean = { false },
    isDeleting: Boolean = false,
): Modifier {
    if (rememberSystemAnimationsDisabled()) return this

    val fast = remember(itemKey, revealKey) { isScrolling() }
    val initialScale = if (fast) 0.86f else 0.62f
    val initialAlpha = if (fast) 0.25f else 0f

    val scale = remember(itemKey, revealKey) { Animatable(initialScale) }
    val alpha = remember(itemKey, revealKey) { Animatable(initialAlpha) }

    LaunchedEffect(itemKey, revealKey) {
        if (!fast && staggerIndex in 1..14) {
            delay(staggerIndex * 24L)
        }
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = if (fast) 120 else 220),
            )
        }
        scale.animateTo(
            targetValue = 1f,
            animationSpec = if (fast) {
                spring(dampingRatio = 0.85f, stiffness = 560f)
            } else {
                spring(dampingRatio = 0.64f, stiffness = 340f)
            },
        )
    }

    LaunchedEffect(isDeleting) {
        if (isDeleting) {
            launch {
                alpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                )
            }
            scale.animateTo(
                targetValue = 0.42f,
                animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
            )
        }
    }

    return this.graphicsLayer {
        val s = scale.value
        scaleX = s
        scaleY = s
        this.alpha = alpha.value
        transformOrigin = TransformOrigin.Center
    }
}
