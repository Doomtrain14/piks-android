package com.piks.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Geometric transformation animation for the flat Material Design 4-blade Piks mark (~1.35s).
 * Stage 1: Four colorful circular viewfinder dots appear around the center.
 * Stage 2: The four circles orbit (-110° -> 0°) while morphing their width, height, and
 *          corner radii directly into the 4 interlocking shutter blades of the Piks logo.
 * Stage 3: A subtle crisp settle snap locks the final mark in place (zero stray spinner).
 */
@Composable
fun AnimatedPiksLogo(
    modifier: Modifier = Modifier.size(64.dp),
    continuousPulse: Boolean = false,
) {
    val appear = remember { Animatable(0f) }
    val morph = remember { Animatable(0f) }
    val spinDeg = remember { Animatable(-110f) }
    val settleScale = remember { Animatable(0.84f) }

    LaunchedEffect(Unit) {
        // Stage 1: dots fade & scale in cleanly (0 -> 300ms)
        launch { appear.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
        launch { settleScale.animateTo(1.04f, tween(420, easing = FastOutSlowInEasing)) }
        delay(240)
        // Stage 2: smooth orbital rotation + dots-to-blades geometric morph (240ms -> 1120ms)
        launch {
            spinDeg.animateTo(
                0f,
                tween(durationMillis = 860, easing = FastOutSlowInEasing),
            )
        }
        morph.animateTo(
            1f,
            tween(durationMillis = 880, easing = FastOutSlowInEasing),
        )
        // Stage 3: crisp final lock-in settle (1120ms -> 1360ms)
        settleScale.animateTo(
            1.0f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        )
    }

    val breatheScale = if (continuousPulse) {
        val infinite = rememberInfiniteTransition(label = "piksBreathe")
        val v by infinite.animateFloat(
            initialValue = 0.985f,
            targetValue = 1.025f,
            animationSpec = infiniteRepeatable(
                animation = tween(1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breatheScale",
        )
        v
    } else {
        1f
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            alpha = appear.value.coerceIn(0f, 1f)
            val s = settleScale.value * breatheScale
            scaleX = s
            scaleY = s
            rotationZ = spinDeg.value
        },
    ) {
        val s = minOf(size.width, size.height) / 512f
        val t = morph.value.coerceIn(0f, 1f)

        fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

        // Morph corner radius from full circle (56) -> crisp Material blade corner (24)
        val corner = CornerRadius(lerp(56f, 24f, t) * s, lerp(56f, 24f, t) * s)
        val dotSize = 112f

        fun drawMorphBlade(
            color: Color,
            startCx: Float,
            startCy: Float,
            endX: Float,
            endY: Float,
            endW: Float,
            endH: Float,
        ) {
            val endCx = endX + endW * 0.5f
            val endCy = endY + endH * 0.5f
            val cx = lerp(startCx, endCx, t)
            val cy = lerp(startCy, endCy, t)
            val w = lerp(dotSize, endW, t)
            val h = lerp(dotSize, endH, t)
            drawRoundRect(
                color = color,
                topLeft = Offset((cx - w * 0.5f) * s, (cy - h * 0.5f) * s),
                size = Size(w * s, h * s),
                cornerRadius = corner,
            )
        }

        // 4 circular dots clustered around the optical axis -> morph cleanly into the 4 interlocking blades
        drawMorphBlade(Color(0xFFEA4335), 210f, 166f, 40f, 40f, 276f, 136f)
        drawMorphBlade(Color(0xFFFBBC04), 346f, 210f, 336f, 40f, 136f, 276f)
        drawMorphBlade(Color(0xFF34A853), 302f, 346f, 196f, 336f, 276f, 136f)
        drawMorphBlade(Color(0xFF448AFF), 166f, 302f, 40f, 196f, 136f, 276f)
    }
}

/**
 * Outro counterpart to AnimatedPiksLogo used on App Lock unlock.
 * At rest (transformingOut = false) renders the crisp flat 4-blade Piks mark.
 * When transformingOut becomes true, the 4 shutter blades pulse slightly, then morph back
 * into 4 circular color channels while orbiting (+120°) and expanding outward as they dissolve.
 */
@Composable
fun PiksLogoTransformOut(
    transformingOut: Boolean,
    modifier: Modifier = Modifier.size(64.dp),
) {
    val morph = remember { Animatable(0f) }
    val spinDeg = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val spread = remember { Animatable(0f) }
    val logoAlpha = remember { Animatable(1f) }

    LaunchedEffect(transformingOut) {
        if (!transformingOut) {
            morph.snapTo(0f)
            spinDeg.snapTo(0f)
            scale.snapTo(1f)
            spread.snapTo(0f)
            logoAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        // Brief anticipation pulse before transforming out
        scale.animateTo(1.12f, tween(95, easing = FastOutSlowInEasing))
        // Morph 4 blades -> 4 orbiting dots flying outward + dissolving cleanly
        launch { morph.animateTo(1f, tween(390, easing = FastOutSlowInEasing)) }
        launch { spinDeg.animateTo(120f, tween(460, easing = FastOutSlowInEasing)) }
        launch { spread.animateTo(155f, tween(450, easing = FastOutSlowInEasing)) }
        launch { scale.animateTo(1.32f, tween(440, easing = FastOutSlowInEasing)) }
        delay(200)
        logoAlpha.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            alpha = logoAlpha.value.coerceIn(0f, 1f)
            scaleX = scale.value
            scaleY = scale.value
            rotationZ = spinDeg.value
        },
    ) {
        val s = minOf(size.width, size.height) / 512f
        val t = morph.value.coerceIn(0f, 1f)
        val outOffset = spread.value

        fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

        // Morph blade corners (24) -> crisp circular dots (56)
        val corner = CornerRadius(lerp(24f, 56f, t) * s, lerp(24f, 56f, t) * s)
        val dotSize = lerp(112f, 76f, (t - 0.35f).coerceIn(0f, 1f) / 0.65f)

        fun drawUnmorphBlade(
            color: Color,
            startX: Float,
            startY: Float,
            startW: Float,
            startH: Float,
            dotCx: Float,
            dotCy: Float,
            dirX: Float,
            dirY: Float,
        ) {
            val startCx = startX + startW * 0.5f
            val startCy = startY + startH * 0.5f
            val cx = lerp(startCx, dotCx, t) + dirX * outOffset
            val cy = lerp(startCy, dotCy, t) + dirY * outOffset
            val w = lerp(startW, dotSize, t)
            val h = lerp(startH, dotSize, t)
            drawRoundRect(
                color = color,
                topLeft = Offset((cx - w * 0.5f) * s, (cy - h * 0.5f) * s),
                size = Size(w * s, h * s),
                cornerRadius = corner,
            )
        }

        drawUnmorphBlade(Color(0xFFEA4335), 40f, 40f, 276f, 136f, 210f, 166f, -0.45f, -0.89f)
        drawUnmorphBlade(Color(0xFFFBBC04), 336f, 40f, 136f, 276f, 346f, 210f, 0.89f, -0.45f)
        drawUnmorphBlade(Color(0xFF34A853), 196f, 336f, 276f, 136f, 302f, 346f, 0.45f, 0.89f)
        drawUnmorphBlade(Color(0xFF448AFF), 40f, 196f, 136f, 276f, 166f, 302f, -0.89f, 0.45f)
    }
}

/**
 * Looping splash-inspired Piks mark shown beside the search bar while uploads are active.
 * Gently breathes and rotates the 4 shutter blades without shrinking them too much.
 */
@Composable
fun UploadingPiksLogo(
    modifier: Modifier = Modifier.size(28.dp),
) {
    val infinite = rememberInfiniteTransition(label = "piksUploadLoop")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "uploadMorphPhase",
    )

    // Smooth symmetric bell curve: 0 (full blades) -> 1 (gently contracted rounded blades) -> 0
    val morphT = ((1f - kotlin.math.cos(phase * 2f * kotlin.math.PI.toFloat())) * 0.5f)
        .coerceIn(0f, 1f)
    val spinDeg = phase * 360f

    Canvas(
        modifier = modifier.graphicsLayer {
            rotationZ = spinDeg
        },
    ) {
        val s = minOf(size.width, size.height) / 512f
        fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

        val corner = CornerRadius(lerp(24f, 44f, morphT) * s, lerp(24f, 44f, morphT) * s)
        val contractedLong = 216f

        fun drawLoopBlade(
            color: Color,
            bladeX: Float,
            bladeY: Float,
            bladeW: Float,
            bladeH: Float,
            nudgeX: Float,
            nudgeY: Float,
        ) {
            val isHorizontal = bladeW > bladeH
            val bladeCx = bladeX + bladeW * 0.5f
            val bladeCy = bladeY + bladeH * 0.5f
            val cx = bladeCx + nudgeX * morphT
            val cy = bladeCy + nudgeY * morphT
            val w = if (isHorizontal) lerp(bladeW, contractedLong, morphT) else bladeW
            val h = if (isHorizontal) bladeH else lerp(bladeH, contractedLong, morphT)
            drawRoundRect(
                color = color,
                topLeft = Offset((cx - w * 0.5f) * s, (cy - h * 0.5f) * s),
                size = Size(w * s, h * s),
                cornerRadius = corner,
            )
        }

        drawLoopBlade(Color(0xFFEA4335), 40f, 40f, 276f, 136f, 16f, 14f)
        drawLoopBlade(Color(0xFFFBBC04), 336f, 40f, 136f, 276f, -14f, 16f)
        drawLoopBlade(Color(0xFF34A853), 196f, 336f, 276f, 136f, -16f, -14f)
        drawLoopBlade(Color(0xFF448AFF), 40f, 196f, 136f, 276f, 14f, -16f)
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconPhotos
 */
@Composable
fun PiksIconPhotos(
    active: Boolean,
    modifier: Modifier = Modifier.size(20.dp),
    inactiveTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val strokeColor = if (active) c.accent else (inactiveTint ?: c.muted)
    val fillColor = if (active) c.accent.copy(alpha = 0.20f) else strokeColor.copy(alpha = 0.08f)
    val sunColor = if (active) Color(0xFFFBBF24) else strokeColor.copy(alpha = 0.85f)
    val hillFill = if (active) c.accent.copy(alpha = 0.72f) else strokeColor.copy(alpha = 0.26f)

    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        drawRoundRect(
            color = fillColor,
            topLeft = Offset(3f * s, 4f * s),
            size = Size(18f * s, 16f * s),
            cornerRadius = CornerRadius(3.25f * s, 3.25f * s),
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(3f * s, 4f * s),
            size = Size(18f * s, 16f * s),
            cornerRadius = CornerRadius(3.25f * s, 3.25f * s),
            style = Stroke(width = 1.7f * s),
        )
        drawCircle(
            color = sunColor,
            radius = 1.65f * s,
            center = Offset(8.5f * s, 9.25f * s),
        )
        val hill = Path().apply {
            moveTo(3.8f * s, 17.5f * s)
            lineTo(9.2f * s, 12.4f * s)
            lineTo(14.1f * s, 15.8f * s)
            lineTo(16.7f * s, 13.8f * s)
            lineTo(20.2f * s, 17.2f * s)
            lineTo(20.2f * s, 18.8f * s)
            lineTo(3.8f * s, 18.8f * s)
            close()
        }
        drawPath(hill, color = hillFill)
        val ridge = Path().apply {
            moveTo(4.2f * s, 16.9f * s)
            lineTo(9.2f * s, 12.4f * s)
            lineTo(14.1f * s, 15.6f * s)
            lineTo(16.7f * s, 13.7f * s)
            lineTo(20.1f * s, 16.6f * s)
        }
        drawPath(
            ridge,
            color = strokeColor,
            style = Stroke(width = 1.5f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Duotone map pin icon matching Piks's bespoke icon language for Places.
 */
@Composable
fun PiksIconPlaces(
    active: Boolean,
    modifier: Modifier = Modifier.size(20.dp),
    inactiveTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val strokeColor = if (active) c.accent else (inactiveTint ?: c.muted)
    val fillColor = if (active) c.accent.copy(alpha = 0.22f) else strokeColor.copy(alpha = 0.08f)

    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        val pin = Path().apply {
            moveTo(12f * s, 21f * s)
            cubicTo(12f * s, 21f * s, 5.2f * s, 14.6f * s, 5.2f * s, 9.8f * s)
            cubicTo(5.2f * s, 6.0f * s, 8.2f * s, 3.0f * s, 12f * s, 3.0f * s)
            cubicTo(15.8f * s, 3.0f * s, 18.8f * s, 6.0f * s, 18.8f * s, 9.8f * s)
            cubicTo(18.8f * s, 14.6f * s, 12f * s, 21f * s, 12f * s, 21f * s)
            close()
        }
        drawPath(pin, color = fillColor)
        drawPath(
            pin,
            color = strokeColor,
            style = Stroke(width = 1.75f * s, join = StrokeJoin.Round),
        )
        drawCircle(
            color = if (active) strokeColor else strokeColor.copy(alpha = 0.85f),
            radius = 2.4f * s,
            center = Offset(12f * s, 9.8f * s),
            style = Stroke(width = 1.6f * s),
        )
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconFavorites
 */
@Composable
fun PiksIconFavorites(
    active: Boolean,
    modifier: Modifier = Modifier.size(20.dp),
    inactiveTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val rose = Color(0xFFF43F5E)
    val strokeColor = if (active) rose else (inactiveTint ?: c.muted)
    val fillColor = if (active) rose.copy(alpha = 0.24f) else strokeColor.copy(alpha = 0.08f)

    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        val heart = Path().apply {
            moveTo(12f * s, 19.6f * s)
            cubicTo(12f * s, 19.6f * s, 4f * s, 14.7f * s, 4f * s, 9.25f * s)
            cubicTo(4f * s, 6.55f * s, 6.1f * s, 4.5f * s, 8.65f * s, 4.5f * s)
            cubicTo(10.22f * s, 4.5f * s, 11.42f * s, 5.3f * s, 12f * s, 6.45f * s)
            cubicTo(12.58f * s, 5.3f * s, 13.78f * s, 4.5f * s, 15.35f * s, 4.5f * s)
            cubicTo(17.9f * s, 4.5f * s, 20f * s, 6.55f * s, 20f * s, 9.25f * s)
            cubicTo(20f * s, 14.7f * s, 12f * s, 19.6f * s, 12f * s, 19.6f * s)
            close()
        }
        drawPath(heart, color = fillColor)
        drawPath(
            heart,
            color = strokeColor,
            style = Stroke(width = 1.75f * s, join = StrokeJoin.Round),
        )
        val sheen = Path().apply {
            moveTo(7.5f * s, 8.3f * s)
            quadraticTo(8.3f * s, 7.0f * s, 9.6f * s, 7.0f * s)
        }
        drawPath(
            sheen,
            color = if (active) Color(0xFFFB7185) else strokeColor.copy(alpha = 0.5f),
            style = Stroke(width = 1.5f * s, cap = StrokeCap.Round),
        )
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconAlbums
 */
@Composable
fun PiksIconAlbums(
    active: Boolean,
    modifier: Modifier = Modifier.size(20.dp),
    inactiveTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val strokeColor = if (active) c.accent else (inactiveTint ?: c.muted)
    val fillColor = if (active) c.accent.copy(alpha = 0.20f) else strokeColor.copy(alpha = 0.08f)

    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        val topTab = Path().apply {
            moveTo(6.25f * s, 6.75f * s)
            lineTo(6.25f * s, 5.2f * s)
            quadraticTo(6.25f * s, 3.6f * s, 8.2f * s, 3.6f * s)
            lineTo(15.8f * s, 3.6f * s)
            quadraticTo(17.75f * s, 3.6f * s, 17.75f * s, 5.2f * s)
            lineTo(17.75f * s, 6.75f * s)
        }
        drawPath(
            topTab,
            color = strokeColor.copy(alpha = if (active) 0.8f else 0.6f),
            style = Stroke(width = 1.65f * s, cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = fillColor,
            topLeft = Offset(3.25f * s, 6.75f * s),
            size = Size(17.5f * s, 13.5f * s),
            cornerRadius = CornerRadius(3.25f * s, 3.25f * s),
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(3.25f * s, 6.75f * s),
            size = Size(17.5f * s, 13.5f * s),
            cornerRadius = CornerRadius(3.25f * s, 3.25f * s),
            style = Stroke(width = 1.7f * s),
        )
        drawRoundRect(
            color = if (active) c.accent else strokeColor.copy(alpha = 0.4f),
            topLeft = Offset(6.5f * s, 10f * s),
            size = Size(4.5f * s, 4.5f * s),
            cornerRadius = CornerRadius(1.1f * s, 1.1f * s),
        )
        val lineColor = if (active) c.accent else strokeColor.copy(alpha = 0.65f)
        drawLine(lineColor, Offset(13.25f * s, 11f * s), Offset(17.5f * s, 11f * s), 1.5f * s, StrokeCap.Round)
        drawLine(lineColor, Offset(13.25f * s, 14f * s), Offset(16.25f * s, 14f * s), 1.5f * s, StrokeCap.Round)
        drawLine(lineColor, Offset(6.5f * s, 17f * s), Offset(17.5f * s, 17f * s), 1.5f * s, StrokeCap.Round)
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconTrash
 */
@Composable
fun PiksIconTrash(
    active: Boolean,
    modifier: Modifier = Modifier.size(20.dp),
    inactiveTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val strokeColor = if (active) c.danger else (inactiveTint ?: c.muted)
    val fillColor = if (active) c.danger.copy(alpha = 0.18f) else strokeColor.copy(alpha = 0.08f)

    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(8.5f * s, 4.25f * s),
            size = Size(7f * s, 2.25f * s),
            cornerRadius = CornerRadius(1f * s, 1f * s),
            style = Stroke(width = 1.6f * s),
        )
        drawLine(strokeColor, Offset(4.5f * s, 6.5f * s), Offset(19.5f * s, 6.5f * s), 1.75f * s, StrokeCap.Round)
        val body = Path().apply {
            moveTo(6.4f * s, 6.5f * s)
            lineTo(17.6f * s, 6.5f * s)
            lineTo(16.75f * s, 18.2f * s)
            quadraticTo(16.6f * s, 20.2f * s, 14.5f * s, 20.2f * s)
            lineTo(9.5f * s, 20.2f * s)
            quadraticTo(7.4f * s, 20.2f * s, 7.25f * s, 18.2f * s)
            close()
        }
        drawPath(body, color = fillColor)
        drawPath(body, color = strokeColor, style = Stroke(width = 1.7f * s, join = StrokeJoin.Round))
        val fluteColor = if (active) c.danger else strokeColor.copy(alpha = 0.6f)
        drawLine(fluteColor, Offset(10.2f * s, 10.5f * s), Offset(10.2f * s, 16.4f * s), 1.55f * s, StrokeCap.Round)
        drawLine(fluteColor, Offset(13.8f * s, 10.5f * s), Offset(13.8f * s, 16.4f * s), 1.55f * s, StrokeCap.Round)
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconSettings (6-blade optical aperture dial)
 */
@Composable
fun PiksIconSettings(
    active: Boolean,
    modifier: Modifier = Modifier.size(20.dp),
    inactiveTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val strokeColor = if (active) c.accent else (inactiveTint ?: c.muted)
    val fillColor = if (active) c.accent.copy(alpha = 0.18f) else strokeColor.copy(alpha = 0.08f)

    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        drawCircle(color = fillColor, radius = 8.75f * s, center = Offset(12f * s, 12f * s))
        drawCircle(
            color = strokeColor,
            radius = 8.75f * s,
            center = Offset(12f * s, 12f * s),
            style = Stroke(width = 1.7f * s),
        )
        val hex = Path().apply {
            moveTo(12f * s, 8.4f * s)
            lineTo(15.1f * s, 10.2f * s)
            lineTo(15.1f * s, 13.8f * s)
            lineTo(12f * s, 15.6f * s)
            lineTo(8.9f * s, 13.8f * s)
            lineTo(8.9f * s, 10.2f * s)
            close()
        }
        if (active) drawPath(hex, color = c.accent.copy(alpha = 0.28f))
        drawPath(hex, color = strokeColor, style = Stroke(width = 1.45f * s, join = StrokeJoin.Round))

        val spokeColor = strokeColor.copy(alpha = if (active) 0.7f else 0.55f)
        drawLine(spokeColor, Offset(12f * s, 8.4f * s), Offset(14.5f * s, 3.8f * s), 1.3f * s, StrokeCap.Round)
        drawLine(spokeColor, Offset(15.1f * s, 10.2f * s), Offset(20.1f * s, 10.2f * s), 1.3f * s, StrokeCap.Round)
        drawLine(spokeColor, Offset(15.1f * s, 13.8f * s), Offset(17.6f * s, 18.4f * s), 1.3f * s, StrokeCap.Round)
        drawLine(spokeColor, Offset(12f * s, 15.6f * s), Offset(9.5f * s, 20.2f * s), 1.3f * s, StrokeCap.Round)
        drawLine(spokeColor, Offset(8.9f * s, 13.8f * s), Offset(3.9f * s, 13.8f * s), 1.3f * s, StrokeCap.Round)
        drawLine(spokeColor, Offset(8.9f * s, 10.2f * s), Offset(6.4f * s, 5.6f * s), 1.3f * s, StrokeCap.Round)
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconAdmin
 */
@Composable
fun PiksIconAdmin(
    active: Boolean,
    modifier: Modifier = Modifier.size(20.dp),
    inactiveTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val strokeColor = if (active) c.accent else (inactiveTint ?: c.muted)

    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        val r = CornerRadius(2f * s, 2f * s)
        drawRoundRect(
            color = if (active) c.accent.copy(alpha = 0.2f) else strokeColor.copy(alpha = 0.08f),
            topLeft = Offset(3.25f * s, 4.25f * s),
            size = Size(17.5f * s, 6.5f * s),
            cornerRadius = r,
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(3.25f * s, 4.25f * s),
            size = Size(17.5f * s, 6.5f * s),
            cornerRadius = r,
            style = Stroke(width = 1.7f * s),
        )
        drawRoundRect(
            color = if (active) c.accent.copy(alpha = 0.14f) else strokeColor.copy(alpha = 0.06f),
            topLeft = Offset(3.25f * s, 13.25f * s),
            size = Size(17.5f * s, 6.5f * s),
            cornerRadius = r,
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(3.25f * s, 13.25f * s),
            size = Size(17.5f * s, 6.5f * s),
            cornerRadius = r,
            style = Stroke(width = 1.7f * s),
        )
        drawCircle(color = c.success, radius = 1.2f * s, center = Offset(7.2f * s, 7.5f * s))
        drawCircle(
            color = if (active) c.accent else strokeColor.copy(alpha = 0.65f),
            radius = 1.2f * s,
            center = Offset(7.2f * s, 16.5f * s),
        )
        val lineColor = if (active) c.accent else strokeColor.copy(alpha = 0.65f)
        drawLine(lineColor, Offset(10.8f * s, 7.5f * s), Offset(17.2f * s, 7.5f * s), 1.6f * s, StrokeCap.Round)
        drawLine(lineColor, Offset(10.8f * s, 16.5f * s), Offset(17.2f * s, 16.5f * s), 1.6f * s, StrokeCap.Round)
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconVaultShield
 */
@Composable
fun PiksIconVaultShield(
    active: Boolean = true,
    modifier: Modifier = Modifier.size(19.dp),
) {
    val c = PiksThemeColors.current
    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        val shield = Path().apply {
            moveTo(12f * s, 2.8f * s)
            lineTo(19.2f * s, 5.75f * s)
            lineTo(19.2f * s, 11.6f * s)
            cubicTo(19.2f * s, 16.25f * s, 16.15f * s, 19.8f * s, 12f * s, 21.25f * s)
            cubicTo(7.85f * s, 19.8f * s, 4.8f * s, 16.25f * s, 4.8f * s, 11.6f * s)
            lineTo(4.8f * s, 5.75f * s)
            close()
        }
        drawPath(shield, color = c.success.copy(alpha = if (active) 0.24f else 0.14f))
        drawPath(shield, color = c.success, style = Stroke(width = 1.75f * s, join = StrokeJoin.Round))
        val check = Path().apply {
            moveTo(9f * s, 12.1f * s)
            lineTo(11.05f * s, 14.15f * s)
            lineTo(15.3f * s, 9.85f * s)
        }
        drawPath(check, color = c.success, style = Stroke(width = 1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconVaultLocked
 */
@Composable
fun PiksIconVaultLocked(modifier: Modifier = Modifier.size(19.dp)) {
    val c = PiksThemeColors.current
    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        val shackle = Path().apply {
            moveTo(8.25f * s, 10.25f * s)
            lineTo(8.25f * s, 7.75f * s)
            cubicTo(8.25f * s, 5.68f * s, 9.93f * s, 4f * s, 12f * s, 4f * s)
            cubicTo(14.07f * s, 4f * s, 15.75f * s, 5.68f * s, 15.75f * s, 7.75f * s)
            lineTo(15.75f * s, 10.25f * s)
        }
        drawPath(shackle, color = c.warning, style = Stroke(width = 1.8f * s, cap = StrokeCap.Round))
        drawRoundRect(
            color = c.warning.copy(alpha = 0.18f),
            topLeft = Offset(4.75f * s, 10f * s),
            size = Size(14.5f * s, 10.5f * s),
            cornerRadius = CornerRadius(2.75f * s, 2.75f * s),
        )
        drawRoundRect(
            color = c.warning,
            topLeft = Offset(4.75f * s, 10f * s),
            size = Size(14.5f * s, 10.5f * s),
            cornerRadius = CornerRadius(2.75f * s, 2.75f * s),
            style = Stroke(width = 1.75f * s),
        )
        drawCircle(color = c.warning, radius = 1.45f * s, center = Offset(12f * s, 14.4f * s))
        drawLine(c.warning, Offset(12f * s, 15.6f * s), Offset(12f * s, 17.4f * s), 1.75f * s, StrokeCap.Round)
    }
}

/**
 * Ported from web frontend/src/components/Icons.tsx: IconDriveStorage
 */
@Composable
fun PiksIconDriveStorage(modifier: Modifier = Modifier.size(16.dp)) {
    val c = PiksThemeColors.current
    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 24f
        val cloud = Path().apply {
            moveTo(6.8f * s, 18.5f * s)
            lineTo(17.4f * s, 18.5f * s)
            cubicTo(19.65f * s, 18.5f * s, 21.25f * s, 16.85f * s, 21.25f * s, 14.75f * s)
            cubicTo(21.25f * s, 12.75f * s, 19.75f * s, 11.15f * s, 17.8f * s, 10.95f * s)
            cubicTo(17.25f * s, 7.75f * s, 14.45f * s, 5.4f * s, 11.15f * s, 5.4f * s)
            cubicTo(7.7f * s, 5.4f * s, 4.85f * s, 8f * s, 4.55f * s, 11.35f * s)
            cubicTo(3.35f * s, 12f * s, 2.5f * s, 13.25f * s, 2.5f * s, 14.65f * s)
            cubicTo(2.5f * s, 16.85f * s, 4.35f * s, 18.5f * s, 6.8f * s, 18.5f * s)
            close()
        }
        drawPath(cloud, color = c.accent.copy(alpha = 0.16f))
        drawPath(cloud, color = c.accent, style = Stroke(width = 1.75f * s, join = StrokeJoin.Round))
        drawLine(c.accent, Offset(9.2f * s, 14.5f * s), Offset(14.8f * s, 14.5f * s), 1.7f * s, StrokeCap.Round)
    }
}

enum class EmptyStateKind {
    PHOTOS,
    FAVORITES,
    ALBUMS,
    TRASH,
    SEARCH,
}

/**
 * Editorial architectural empty-state artwork ported directly from web Icons.tsx: EmptyStateArtwork.
 */
@Composable
fun EmptyStateArtwork(
    kind: EmptyStateKind,
    modifier: Modifier = Modifier.size(112.dp),
) {
    val c = PiksThemeColors.current
    val glowColor = when (kind) {
        EmptyStateKind.FAVORITES -> Color(0xFFF43F5E)
        EmptyStateKind.ALBUMS -> Color(0xFF6366F1)
        EmptyStateKind.TRASH -> Color(0xFF94A3B8)
        EmptyStateKind.PHOTOS, EmptyStateKind.SEARCH -> c.accent
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(112.dp)) {
            val s = minOf(size.width, size.height) / 112f

            // Subtle ambient glow circle
            drawCircle(
                color = glowColor.copy(alpha = if (c.isDark) 0.18f else 0.12f),
                radius = 38f * s,
                center = Offset(56f * s, 56f * s),
            )

            // Viewfinder corner ticks
            val tickStroke = Stroke(width = 1.5f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val ticks = Path().apply {
                moveTo(16f * s, 27f * s); lineTo(16f * s, 19f * s); quadraticTo(16f * s, 16f * s, 19f * s, 16f * s); lineTo(27f * s, 16f * s)
                moveTo(85f * s, 16f * s); lineTo(93f * s, 16f * s); quadraticTo(96f * s, 16f * s, 96f * s, 19f * s); lineTo(96f * s, 27f * s)
                moveTo(16f * s, 85f * s); lineTo(16f * s, 93f * s); quadraticTo(16f * s, 96f * s, 19f * s, 96f * s); lineTo(27f * s, 96f * s)
                moveTo(85f * s, 96f * s); lineTo(93f * s, 96f * s); quadraticTo(96f * s, 96f * s, 96f * s, 93f * s); lineTo(96f * s, 85f * s)
            }
            drawPath(ticks, color = c.borderStrong, style = tickStroke)

            // Rotated back architectural plate
            rotate(degrees = -6f, pivot = Offset(23f * s, 27f * s)) {
                drawRoundRect(
                    color = c.surfaceSubtle,
                    topLeft = Offset(23f * s, 27f * s),
                    size = Size(58f * s, 46f * s),
                    cornerRadius = CornerRadius(10f * s, 10f * s),
                )
                drawRoundRect(
                    color = c.borderStrong,
                    topLeft = Offset(23f * s, 27f * s),
                    size = Size(58f * s, 46f * s),
                    cornerRadius = CornerRadius(10f * s, 10f * s),
                    style = Stroke(width = 1.4f * s),
                )
            }

            // Primary elevated plate
            drawRoundRect(
                color = c.surfaceRaised,
                topLeft = Offset(30f * s, 31f * s),
                size = Size(60f * s, 48f * s),
                cornerRadius = CornerRadius(10f * s, 10f * s),
            )
            drawRoundRect(
                color = c.borderStrong,
                topLeft = Offset(30f * s, 31f * s),
                size = Size(60f * s, 48f * s),
                cornerRadius = CornerRadius(10f * s, 10f * s),
                style = Stroke(width = 1.5f * s),
            )

            when (kind) {
                EmptyStateKind.PHOTOS -> {
                    drawCircle(
                        color = Color(0xFFFBBF24).copy(alpha = 0.9f),
                        radius = 5f * s,
                        center = Offset(46.5f * s, 46.5f * s),
                    )
                    val mountain = Path().apply {
                        moveTo(35f * s, 72f * s)
                        lineTo(51.8f * s, 56.2f * s)
                        lineTo(61f * s, 63.8f * s)
                        lineTo(69f * s, 57.6f * s)
                        lineTo(85f * s, 71.5f * s)
                        lineTo(85f * s, 73.5f * s)
                        lineTo(35f * s, 73.5f * s)
                        close()
                    }
                    drawPath(mountain, color = c.accent.copy(alpha = 0.78f))
                }
                EmptyStateKind.FAVORITES -> {
                    val heart = Path().apply {
                        moveTo(60f * s, 67.5f * s)
                        cubicTo(60f * s, 67.5f * s, 46.5f * s, 59.5f * s, 46.5f * s, 50.8f * s)
                        cubicTo(46.5f * s, 46.7f * s, 49.7f * s, 43.5f * s, 53.6f * s, 43.5f * s)
                        cubicTo(56.1f * s, 43.5f * s, 58.3f * s, 44.8f * s, 60f * s, 46.8f * s)
                        cubicTo(61.7f * s, 44.8f * s, 63.9f * s, 43.5f * s, 66.4f * s, 43.5f * s)
                        cubicTo(70.3f * s, 43.5f * s, 73.5f * s, 46.7f * s, 73.5f * s, 50.8f * s)
                        cubicTo(73.5f * s, 59.5f * s, 60f * s, 67.5f * s, 60f * s, 67.5f * s)
                        close()
                    }
                    drawPath(heart, color = Color(0xFFF43F5E).copy(alpha = 0.85f))
                }
                EmptyStateKind.ALBUMS -> {
                    drawRoundRect(
                        color = c.accent.copy(alpha = 0.82f),
                        topLeft = Offset(40f * s, 41f * s),
                        size = Size(17f * s, 17f * s),
                        cornerRadius = CornerRadius(4f * s, 4f * s),
                    )
                    drawRoundRect(
                        color = Color(0xFF06B6D4).copy(alpha = 0.65f),
                        topLeft = Offset(61f * s, 41f * s),
                        size = Size(19f * s, 17f * s),
                        cornerRadius = CornerRadius(4f * s, 4f * s),
                    )
                    drawRoundRect(
                        color = c.borderStrong,
                        topLeft = Offset(40f * s, 63f * s),
                        size = Size(40f * s, 5f * s),
                        cornerRadius = CornerRadius(2.5f * s, 2.5f * s),
                    )
                }
                EmptyStateKind.TRASH -> {
                    drawRoundRect(
                        color = c.danger.copy(alpha = 0.82f),
                        topLeft = Offset(48f * s, 44f * s),
                        size = Size(24f * s, 3.6f * s),
                        cornerRadius = CornerRadius(1.8f * s, 1.8f * s),
                    )
                    val bin = Path().apply {
                        moveTo(51f * s, 49.5f * s)
                        lineTo(69f * s, 49.5f * s)
                        lineTo(67.4f * s, 65.5f * s)
                        quadraticTo(67f * s, 67.1f * s, 64.7f * s, 67.1f * s)
                        lineTo(55.3f * s, 67.1f * s)
                        quadraticTo(53f * s, 67.1f * s, 52.6f * s, 65.5f * s)
                        close()
                    }
                    drawPath(bin, color = c.muted.copy(alpha = 0.5f))
                }
                EmptyStateKind.SEARCH -> {
                    drawCircle(
                        color = c.accent.copy(alpha = 0.15f),
                        radius = 9.5f * s,
                        center = Offset(57f * s, 53f * s),
                    )
                    drawCircle(
                        color = c.accent,
                        radius = 9.5f * s,
                        center = Offset(57f * s, 53f * s),
                        style = Stroke(width = 2.4f * s),
                    )
                    drawLine(
                        color = c.accent,
                        start = Offset(64f * s, 60f * s),
                        end = Offset(71f * s, 67f * s),
                        strokeWidth = 2.8f * s,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}
