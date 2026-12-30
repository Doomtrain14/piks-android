package com.piks.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.piks.android.ui.theme.PiksThemeColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/** Backdrop for floating chrome (translucent header & floating bottom bar) sitting above content. */
val LocalShellHaze = staticCompositionLocalOf<HazeState?> { null }

/** Whether iOS-style Liquid Glass chrome & blur are active; default false renders pure Material 3. */
val LocalLiquidGlassEnabled = compositionLocalOf { false }

/** Top clearance scrollable screens reserve so content starts cleanly below the translucent glass header. */
val LocalTopBarClearance = compositionLocalOf { 0.dp }

/** Bottom clearance scrollable screens reserve so the last row clears the floating Liquid Glass bottom bar. */
val LocalBottomBarClearance = compositionLocalOf { 0.dp }

/** High-contrast primary ink for text/icons rendered on Liquid Glass. */
@Composable
fun piksGlassContentColor(darkTheme: Boolean): Color {
    val c = PiksThemeColors.current
    return if (darkTheme && LocalLiquidGlassEnabled.current) Color.White.copy(alpha = 0.96f) else c.ink
}

/** Muted secondary ink for inactive icons/subtitles rendered on Liquid Glass. */
@Composable
fun piksGlassMutedColor(darkTheme: Boolean): Color {
    val c = PiksThemeColors.current
    return if (darkTheme && LocalLiquidGlassEnabled.current) Color.White.copy(alpha = 0.74f) else c.subtle
}

/** Accent tint lightly lifted for crisp legibility over dark frosted Liquid Glass. */
@Composable
fun piksGlassAccentColor(darkTheme: Boolean): Color {
    val accent = PiksThemeColors.current.accent
    return if (darkTheme && LocalLiquidGlassEnabled.current) lerp(accent, Color.White, 0.16f) else accent
}

/**
 * Optical Liquid Glass material for the floating bottom navigation capsule & detached AI Search orb
 * (reused from Sanka's iOS 26 Liquid Glass recipe): 15.dp blur + vibrancy saturation + sheer frost.
 */
fun piksLiquidGlassBarStyle(darkTheme: Boolean): HazeStyle {
    val vibrancy = HazeTint(Color(0xFFFF3B30).copy(alpha = if (darkTheme) 0.28f else 0.26f), BlendMode.Saturation)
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
            backgroundColor = Color(0xFFEEF3FA),
            tints = listOf(vibrancy, HazeTint(Color(0xFFF2F6FC).copy(alpha = 0.28f))),
            blurRadius = 15.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xFFEEF3FA).copy(alpha = 0.88f)),
        )
    }
}

/**
 * iOS-style translucent frosted Liquid Glass material for the top header bar:
 * 16.dp blur + subtle vibrancy so photos, album covers, and map tiles softly glow through
 * the header as you scroll underneath.
 */
fun piksLiquidGlassHeaderStyle(darkTheme: Boolean): HazeStyle {
    val vibrancy = HazeTint(Color(0xFFFF3B30).copy(alpha = if (darkTheme) 0.24f else 0.20f), BlendMode.Saturation)
    return if (darkTheme) {
        HazeStyle(
            backgroundColor = Color(0xFF141821),
            tints = listOf(vibrancy, HazeTint(Color(0xFF141821).copy(alpha = 0.42f))),
            blurRadius = 16.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xFF181C24).copy(alpha = 0.78f)),
        )
    } else {
        HazeStyle(
            backgroundColor = Color(0xFFF4F7FC),
            tints = listOf(vibrancy, HazeTint(Color.White.copy(alpha = 0.44f))),
            blurRadius = 16.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color(0xFFF6F8FC).copy(alpha = 0.80f)),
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
        0f to Color.White.copy(alpha = 0.72f),
        0.45f to Color(0xFF0F172A).copy(alpha = 0.10f),
        1f to Color(0xFF0F172A).copy(alpha = 0.16f),
    )
}

private fun glassSheen(darkTheme: Boolean): Brush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = if (darkTheme) 0.07f else 0.16f),
    0.38f to Color.Transparent,
    1f to if (darkTheme) Color.White.copy(alpha = 0.02f) else Color(0xFF0F172A).copy(alpha = 0.025f),
)

private fun glassFallbackColor(darkTheme: Boolean): Color =
    if (darkTheme) Color(0xFF282E38).copy(alpha = 0.86f) else Color(0xFFEEF3FA).copy(alpha = 0.86f)

/**
 * Elevated iOS 26 / Sanka Liquid Glass capsule for floating bottom nav pill and detached Search orb.
 */
@Composable
fun Modifier.piksLiquidGlassBar(state: HazeState?, shape: Shape, darkTheme: Boolean): Modifier {
    val shadowElev = if (darkTheme) 12.dp else 10.dp
    val ambient = Color.Black.copy(alpha = if (darkTheme) 0.46f else 0.18f)
    val spot = Color.Black.copy(alpha = if (darkTheme) 0.54f else 0.24f)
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
 * Translucent iOS-style frosted Liquid Glass header background with soft live backdrop blur.
 */
@Composable
fun Modifier.piksLiquidGlassHeader(state: HazeState?, darkTheme: Boolean): Modifier {
    val filled = if (state != null) {
        this.hazeChild(state, piksLiquidGlassHeaderStyle(darkTheme))
    } else {
        this.background(
            if (darkTheme) Color(0xFF141821).copy(alpha = 0.78f) else Color(0xFFF6F8FC).copy(alpha = 0.80f),
        )
    }
    val headerSheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (darkTheme) 0.05f else 0.18f),
        1f to Color.Transparent,
    )
    return filled.drawBehind { drawRect(headerSheen) }
}
