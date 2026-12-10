package com.piks.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piks.android.ui.theme.PiksThemeColors

/** Unified compact height shared across text fields, buttons, segmented bars, and adjacent controls. */
val PiksControlHeight: Dp = 42.dp

/** Exact password bullet matching iOS/Web's bold rounded dot mask. */
private val PiksPasswordTransformation = PasswordVisualTransformation(mask = '\u25CF')

/**
 * Flat Material Design 3 geometric rendering of the 4-blade Piks aperture mark.
 */
@Composable
fun PiksLogo(modifier: Modifier = Modifier.size(36.dp)) {
    Canvas(modifier = modifier) {
        val sx = size.width / 512f
        val sy = size.height / 512f
        val s = minOf(sx, sy)

        fun pt(x: Float, y: Float) = Offset(x * s, y * s)
        fun sz(w: Float, h: Float) = Size(w * s, h * s)

        // Top blade: Flat Material Coral Red
        drawRoundRect(
            color = Color(0xFFEA4335),
            topLeft = pt(40f, 40f),
            size = sz(276f, 136f),
            cornerRadius = CornerRadius(24f * s, 24f * s),
        )

        // Right blade: Flat Material Amber
        drawRoundRect(
            color = Color(0xFFFBBC04),
            topLeft = pt(336f, 40f),
            size = sz(136f, 276f),
            cornerRadius = CornerRadius(24f * s, 24f * s),
        )

        // Bottom blade: Flat Material Emerald Green
        drawRoundRect(
            color = Color(0xFF34A853),
            topLeft = pt(196f, 336f),
            size = sz(276f, 136f),
            cornerRadius = CornerRadius(24f * s, 24f * s),
        )

        // Left blade: Signature Flat Piks Blue
        drawRoundRect(
            color = Color(0xFF448AFF),
            topLeft = pt(40f, 196f),
            size = sz(136f, 276f),
            cornerRadius = CornerRadius(24f * s, 24f * s),
        )
    }
}

@Composable
fun PiksSurfaceCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    val c = PiksThemeColors.current
    Surface(
        modifier = modifier,
        color = c.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, c.border),
        shadowElevation = if (c.isDark) 0.dp else 1.dp,
    ) {
        Box(modifier = Modifier.padding(padding)) {
            content()
        }
    }
}

@Composable
fun <T> PiksSegmentedBar(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accentSelectedFor: T? = null,
    equalWidth: Boolean = false,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = modifier
            .height(PiksControlHeight)
            .clip(RoundedCornerShape(6.dp))
            .background(c.surfaceSubtle)
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val isSuccessAccent = active && accentSelectedFor != null && value == accentSelectedFor
            val bg = when {
                isSuccessAccent -> c.successSoft
                active -> c.surfaceRaised
                else -> Color.Transparent
            }
            val fg = when {
                isSuccessAccent -> c.success
                active -> c.ink
                else -> c.muted
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(if (equalWidth) Modifier.weight(1f) else Modifier)
                    .clip(RoundedCornerShape(4.dp))
                    .background(bg)
                    .then(
                        if (active) {
                            Modifier.border(
                                1.dp,
                                if (isSuccessAccent) c.success.copy(alpha = 0.3f) else c.border,
                                RoundedCornerShape(4.dp),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(value) }
                    .padding(horizontal = if (equalWidth) 4.dp else 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PiksTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "",
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val c = PiksThemeColors.current
    var showPassword by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }

    val maskedPassword = isPassword && !showPassword
    val borderColor = if (focused) c.accent else c.border
    val borderWidth = if (focused) 1.5.dp else 1.dp
    val containerColor = if (focused) c.surface else c.surfaceSubtle.copy(alpha = 0.7f)

    val textStyle = when {
        maskedPassword && value.isNotEmpty() -> MaterialTheme.typography.bodyMedium.copy(
            color = c.ink,
            fontFamily = FontFamily.SansSerif,
            fontSize = 15.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.5.sp,
            textAlign = TextAlign.Center,
        )
        isPassword -> MaterialTheme.typography.bodyMedium.copy(
            color = c.ink,
            textAlign = TextAlign.Center,
        )
        else -> MaterialTheme.typography.bodyMedium.copy(
            color = c.ink,
            textAlign = TextAlign.Start,
        )
    }

    Column(modifier = modifier) {
        if (label.isNotEmpty()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = c.muted,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 5.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (singleLine) {
                        Modifier.height(PiksControlHeight)
                    } else {
                        Modifier.heightIn(min = 84.dp)
                    },
                )
                .alpha(if (enabled) 1f else 0.55f)
                .clip(RoundedCornerShape(6.dp))
                .background(containerColor)
                .border(borderWidth, borderColor, RoundedCornerShape(6.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (singleLine) Modifier.fillMaxHeight() else Modifier)
                    .padding(
                        start = if (isPassword) 40.dp else 12.dp,
                        end = if (isPassword) 40.dp else 12.dp,
                        top = if (singleLine) 0.dp else 10.dp,
                        bottom = if (singleLine) 0.dp else 10.dp,
                    ),
                contentAlignment = when {
                    isPassword -> Alignment.Center
                    singleLine -> Alignment.CenterStart
                    else -> Alignment.TopStart
                },
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.subtle,
                        textAlign = if (isPassword) TextAlign.Center else TextAlign.Start,
                        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                    enabled = enabled,
                    singleLine = singleLine,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    visualTransformation = if (maskedPassword) {
                        PiksPasswordTransformation
                    } else {
                        VisualTransformation.None
                    },
                )
            }

            if (isPassword) {
                IconButton(
                    onClick = { showPassword = !showPassword },
                    enabled = enabled,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 3.dp)
                        .size(34.dp),
                ) {
                    Icon(
                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                        tint = c.subtle,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = c.subtle,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun PiksPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    danger: Boolean = false,
) {
    val c = PiksThemeColors.current
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(PiksControlHeight),
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) c.danger else c.accent,
            contentColor = Color.White,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = Color.White,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PiksSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = PiksThemeColors.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(PiksControlHeight),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, c.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = c.surfaceSubtle.copy(alpha = 0.5f),
            contentColor = c.ink,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PiksConfirmDialog(
    title: String,
    description: String,
    confirmLabel: String,
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        titleContentColor = c.ink,
        textContentColor = c.muted,
        shape = RoundedCornerShape(10.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(description, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.height(PiksControlHeight),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (danger) c.danger else c.accent,
                    contentColor = Color.White,
                ),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = c.muted)
            }
        },
    )
}

@Composable
fun PiksPasswordConfirmDialog(
    title: String,
    description: String,
    confirmLabel: String,
    error: String?,
    submitting: Boolean,
    onConfirm: (password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        containerColor = c.surfaceRaised,
        titleContentColor = c.ink,
        textContentColor = c.muted,
        shape = RoundedCornerShape(10.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(description, style = MaterialTheme.typography.bodyMedium)
                PiksTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Account password",
                    placeholder = "Enter password to authorize",
                    isPassword = true,
                    enabled = !submitting,
                )
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.danger,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty() && !submitting,
                modifier = Modifier.height(PiksControlHeight),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.danger,
                    contentColor = Color.White,
                ),
            ) {
                if (submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting) {
                Text("Cancel", color = c.muted)
            }
        },
    )
}
