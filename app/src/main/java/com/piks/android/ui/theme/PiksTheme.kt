package com.piks.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piks.android.R
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.data.prefs.ThemeMode
import kotlin.math.roundToInt

data class AccentPreset(val name: String, val hex: String)

/** Exact 8 accent presets from web frontend/src/hooks/useTheme.ts */
val PIKS_ACCENT_PRESETS: List<AccentPreset> = listOf(
    AccentPreset("Piks Blue", "#448AFF"),
    AccentPreset("Indigo", "#5C6BC0"),
    AccentPreset("Violet", "#7C3AED"),
    AccentPreset("Cyan", "#0891B2"),
    AccentPreset("Emerald", "#10B981"),
    AccentPreset("Amber", "#F59E0B"),
    AccentPreset("Coral", "#F43F5E"),
    AccentPreset("Red", "#EF4444"),
)

fun parseAccentColor(hex: String): Color {
    val clean = (SettingsStore.normalizeAccentHex(hex) ?: SettingsStore.DEFAULT_ACCENT_COLOR_HEX)
        .removePrefix("#")
    val rgb = clean.toLong(16)
    val r = ((rgb shr 16) and 0xFF).toInt()
    val g = ((rgb shr 8) and 0xFF).toInt()
    val b = (rgb and 0xFF).toInt()
    return Color(r, g, b)
}

fun mixColor(a: Color, b: Color, weightB: Float): Color {
    val wA = 1f - weightB
    val r = ((a.red * wA + b.red * weightB) * 255f).roundToInt().coerceIn(0, 255)
    val g = ((a.green * wA + b.green * weightB) * 255f).roundToInt().coerceIn(0, 255)
    val bl = ((a.blue * wA + b.blue * weightB) * 255f).roundToInt().coerceIn(0, 255)
    return Color(r, g, bl)
}

fun applyAccentToTokens(base: PiksColorTokens, accentHex: String): PiksColorTokens {
    val accent = parseAccentColor(accentHex)
    val hover = if (base.isDark) mixColor(accent, Color.White, 0.16f) else mixColor(accent, Color.Black, 0.14f)
    val ink = if (base.isDark) mixColor(accent, Color.White, 0.62f) else mixColor(accent, Color.Black, 0.32f)
    val soft = accent.copy(alpha = if (base.isDark) 0.18f else 0.12f)
    return base.copy(
        accent = accent,
        accentHover = hover,
        accentSoft = soft,
        accentInk = ink,
    )
}

@Immutable
data class PiksColorTokens(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSubtle: Color,
    val ink: Color,
    val muted: Color,
    val subtle: Color,
    val border: Color,
    val borderStrong: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val accentInk: Color,
    val danger: Color,
    val dangerSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val success: Color,
    val successSoft: Color,
)

/** Gallery Daylight (Light Mode) matching frontend/src/index.css */
val PiksLightTokens = PiksColorTokens(
    isDark = false,
    canvas = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFEEF0F5),
    ink = Color(0xFF0F131A),
    muted = Color(0xFF525B6B),
    subtle = Color(0xFF7B8496),
    border = Color(0xFF0F131A).copy(alpha = 0.085f),
    borderStrong = Color(0xFF0F131A).copy(alpha = 0.15f),
    accent = Color(0xFF448AFF),
    accentHover = Color(0xFF2979FF),
    accentSoft = Color(0xFF448AFF).copy(alpha = 0.12f),
    accentInk = Color(0xFF1E40AF),
    danger = Color(0xFFE11D48),
    dangerSoft = Color(0xFFE11D48).copy(alpha = 0.10f),
    warning = Color(0xFFD97706),
    warningSoft = Color(0xFFD97706).copy(alpha = 0.12f),
    success = Color(0xFF059669),
    successSoft = Color(0xFF059669).copy(alpha = 0.11f),
)

/** One Dark Pro (Dark Mode) matching frontend/src/index.css */
val PiksDarkTokens = PiksColorTokens(
    isDark = true,
    canvas = Color(0xFF282C34),
    surface = Color(0xFF21252B),
    surfaceRaised = Color(0xFF2C313A),
    surfaceSubtle = Color(0xFF323842),
    ink = Color(0xFFDCDFE4),
    muted = Color(0xFFABB2BF),
    subtle = Color(0xFF7F848E),
    border = Color(0xFFABB2BF).copy(alpha = 0.13f),
    borderStrong = Color(0xFFABB2BF).copy(alpha = 0.24f),
    accent = Color(0xFF448AFF),
    accentHover = Color(0xFF69A2FF),
    accentSoft = Color(0xFF448AFF).copy(alpha = 0.18f),
    accentInk = Color(0xFFBFDBFE),
    danger = Color(0xFFE06C75),
    dangerSoft = Color(0xFFE06C75).copy(alpha = 0.16f),
    warning = Color(0xFFE5C07B),
    warningSoft = Color(0xFFE5C07B).copy(alpha = 0.16f),
    success = Color(0xFF98C379),
    successSoft = Color(0xFF98C379).copy(alpha = 0.15f),
)

val LocalPiksColors = staticCompositionLocalOf { PiksDarkTokens }

@OptIn(ExperimentalTextApi::class)
val OutfitFontFamily = FontFamily(
    Font(
        resId = R.font.outfit_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.outfit_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.outfit_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.outfit_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

private val PiksTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.5.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    ),
)

private val PiksShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

@Composable
fun PiksTheme(
    themeMode: ThemeMode,
    accentColorHex: String = SettingsStore.DEFAULT_ACCENT_COLOR_HEX,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val baseTokens = if (useDark) PiksDarkTokens else PiksLightTokens
    val tokens = applyAccentToTokens(baseTokens, accentColorHex)

    val materialScheme = if (useDark) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = Color.White,
            primaryContainer = tokens.accentSoft,
            onPrimaryContainer = tokens.accentInk,
            background = tokens.canvas,
            onBackground = tokens.ink,
            surface = tokens.surface,
            onSurface = tokens.ink,
            surfaceVariant = tokens.surfaceSubtle,
            onSurfaceVariant = tokens.muted,
            outline = tokens.borderStrong,
            outlineVariant = tokens.border,
            error = tokens.danger,
            onError = Color.White,
            errorContainer = tokens.dangerSoft,
            onErrorContainer = tokens.danger,
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = Color.White,
            primaryContainer = tokens.accentSoft,
            onPrimaryContainer = tokens.accentInk,
            background = tokens.canvas,
            onBackground = tokens.ink,
            surface = tokens.surface,
            onSurface = tokens.ink,
            surfaceVariant = tokens.surfaceSubtle,
            onSurfaceVariant = tokens.muted,
            outline = tokens.borderStrong,
            outlineVariant = tokens.border,
            error = tokens.danger,
            onError = Color.White,
            errorContainer = tokens.dangerSoft,
            onErrorContainer = tokens.danger,
        )
    }

    CompositionLocalProvider(LocalPiksColors provides tokens) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = PiksTypography,
            shapes = PiksShapes,
            content = content,
        )
    }
}

object PiksThemeColors {
    val current: PiksColorTokens
        @Composable
        get() = LocalPiksColors.current
}
