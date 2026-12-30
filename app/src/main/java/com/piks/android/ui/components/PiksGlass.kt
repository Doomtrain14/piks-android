package com.piks.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.dp
import com.piks.android.ui.theme.PiksThemeColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/** Backdrop for floating chrome (translucent blurred header & Liquid Glass bottom bar). */
val LocalShellHaze = staticCompositionLocalOf<HazeState?> { null }

/** Whether iOS-style Liquid Glass bottom bar & auto-collapse are active; default false uses Material 3. */
val LocalLiquidGlassEnabled = compositionLocalOf { false }

/** Top clearance scrollable screens reserve so content starts cleanly below the translucent glass header. */
val LocalTopBarClearance = compositionLocalOf { 0.dp }

/** Bottom clearance scrollable screens reserve so the last row clears the floating Liquid Glass bottom bar. */
val LocalBottomBarClearance = compositionLocalOf { 0.dp }

/** Shared state for Sanka-style scroll-driven auto-collapse/expand of the Liquid Glass bottom bar. */
class PiksFloatingNavState {
    var minimized by mutableStateOf(false)
}

val LocalPiksFloatingNav = staticCompositionLocalOf { PiksFloatingNavState() }

/**
 * Sanka-style behaviour: finger-driven downward scroll collapses the Liquid Glass bottom bar
 * into a compact pill; upward scroll restores it. Flings and programmatic scrolls are ignored.
 */
@Composable
fun rememberPiksFloatingNavScrollConnection(state: PiksFloatingNavState): NestedScrollConnection = remember(state) {
    object : NestedScrollConnection {
        private var accumulated = 0f

        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
            if ((available.y < 0f) != (accumulated < 0f)) accumulated = 0f
            accumulated += available.y
            if (accumulated < -42f) {
                state.minimized = true
                accumulated = 0f
            } else if (accumulated > 42f) {
                state.minimized = false
                accumulated = 0f
            }
            return Offset.Zero
        }
    }
}

/** High-contrast primary ink for text/icons rendered on Liquid Glass (both light and dark). */
@Composable
fun piksGlassContentColor(darkTheme: Boolean): Color =
    if (darkTheme) Color.White.copy(alpha = 0.96f) else Color(0xFF0F172A).copy(alpha = 0.95f)

/** High-contrast secondary ink for inactive icons/labels on Liquid Glass (legible over bright light frost too). */
@Composable
fun piksGlassMutedColor(darkTheme: Boolean): Color =
    if (darkTheme) Color.White.copy(alpha = 0.78f) else Color(0xFF334155).copy(alpha = 0.88f)

/** Accent tint tuned for crisp contrast over frosted Liquid Glass in both dark and light themes. */
@Composable
fun piksGlassAccentColor(darkTheme: Boolean): Color {
    val accent = PiksThemeColors.current.accent
    return if (darkTheme) lerp(accent, Color.White, 0.16f) else lerp(accent, Color(0xFF0F172A), 0.08f)
}

/**
 * Optical Liquid Glass material for the floating bottom navigation capsule & detached AI Search orb
 * (reused from Sanka's iOS 26 Liquid Glass recipe): 15.dp blur + vibrancy saturation + sheer frost.
 */
fun piksLiquidGlassBarStyle(darkTheme: Boolean): HazeStyle {
    val vibrancy = HazeTint(Color(0xFFFF3B30).copy(alpha = if (darkTheme) 0.28f else 0.24f), BlendMode.Saturation)
    return if (darkTheme) {
        HazeStyle(
            backgroundColor = Color(0xFF1C212A),
            tints = listOf(vibrancy, HazeTint(Color.White.copy(alpha = 0.09f))),
            blurRadius = 15.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xFF272D37).copy(alpha = 0.88f)),
        )
    } else {
        HazeStyle(
            backgroundColor = Color(0xFFE8EEF8),
            tints = listOf(vibrancy, HazeTint(Color(0xFFF4F7FC).copy(alpha = 0.34f))),
            blurRadius = 15.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xFFEEF3FA).copy(alpha = 0.90f)),
        )
    }
}

/**
 * Translucent frosted glass material for the top header bar (used on BOTH Material 3 and Liquid Glass):
 * 18.dp blur + subtle vibrancy + translucent tint so photos, albums, and maps visibly frost underneath
 * just like iOS.
 */
fun piksLiquidGlassHeaderStyle(darkTheme: Boolean): HazeStyle {
    val vibrancy = HazeTint(Color(0xFFFF3B30).copy(alpha = if (darkTheme) 0.24f else 0.20f), BlendMode.Saturation)
    return if (darkTheme) {
        HazeStyle(
            backgroundColor = Color(0xFF12161F),
            tints = listOf(vibrancy, HazeTint(Color(0xFF12161F).copy(alpha = 0.46f))),
            blurRadius = 18.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xFF161A23).copy(alpha = 0.80f)),
        )
    } else {
        HazeStyle(
            backgroundColor = Color(0xFFF4F7FC),
            tints = listOf(vibrancy, HazeTint(Color.White.copy(alpha = 0.48f))),
            blurRadius = 18.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xFFF6F8FC).copy(alpha = 0.82f)),
        )
    }
}

private fun liquidBarRim(darkTheme: Boolean): Brush = if (darkTheme) {
    Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.26f),
        0.5f to Color.White.copy(alpha = 0.09f),
        1f to Color.White.copy(alpha = 0.16f),
    )
} else {
    Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.78f),
        0.45f to Color(0xFF0F172A).copy(alpha = 0.12f),
        1f to Color(0xFF0F172A).copy(alpha = 0.18f),
    )
}

private fun glassSheen(darkTheme: Boolean): Brush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = if (darkTheme) 0.07f else 0.18f),
    0.38f to Color.Transparent,
    1f to if (darkTheme) Color.White.copy(alpha = 0.02f) else Color(0xFF0F172A).copy(alpha = 0.03f),
)

private fun glassFallbackColor(darkTheme: Boolean): Color =
    if (darkTheme) Color(0xFF282E38).copy(alpha = 0.88f) else Color(0xFFEEF3FA).copy(alpha = 0.88f)

/**
 * Elevated iOS 26 / Sanka Liquid Glass capsule for floating bottom nav pill and detached Search orb.
 */
@Composable
fun Modifier.piksLiquidGlassBar(state: HazeState?, shape: Shape, darkTheme: Boolean): Modifier {
    val shadowElev = if (darkTheme) 12.dp else 8.dp
    val ambient = Color.Black.copy(alpha = if (darkTheme) 0.46f else 0.16f)
    val spot = Color.Black.copy(alpha = if (darkTheme) 0.54f else 0.20f)
    val base = this
        .shadow(elevation = shadowElev, shape = shape, clip = false, ambientColor = ambient, spotColor = spot)
        .clip(shape)
    val filled = if (state != null) {
        base.hazeChild(state, piksLiquidGlassBarStyle(darkTheme))
    } else {
        base.background(glassFallbackColor(darkTheme))
    }
    val sheen = glassSheen(darkTheme)
    return filled
        .drawBehind { drawRect(sheen) }
        .border(0.75.dp, liquidBarRim(darkTheme), shape)
}

/**
 * Translucent iOS-style frosted glass header background with live backdrop blur.
 */
@Composable
fun Modifier.piksLiquidGlassHeader(state: HazeState?, darkTheme: Boolean): Modifier {
    val filled = if (state != null) {
        this.hazeChild(state, piksLiquidGlassHeaderStyle(darkTheme))
    } else {
        this.background(
            if (darkTheme) Color(0xFF141821).copy(alpha = 0.80f) else Color(0xFFF6F8FC).copy(alpha = 0.82f),
        )
    }
    val headerSheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (darkTheme) 0.05f else 0.18f),
        1f to Color.Transparent,
    )
    return filled.drawBehind { drawRect(headerSheen) }
}
