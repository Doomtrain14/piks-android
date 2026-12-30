package com.piks.android.ui.screens

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.view.HapticFeedbackConstants
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.piks.android.ui.components.PiksLogo
import com.piks.android.ui.components.PiksLogoTransformOut
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.components.piksTopBarPadding
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * Plays a gentle, crisp two-note ascending chime (~150ms) when unlocking Piks.
 * Automatically stays silent when the device ringer mode is Silent or Vibrate.
 */
fun playUnlockChime(context: Context) {
    try {
        val am = context.getSystemService(AudioManager::class.java)
        if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
    } catch (_: Exception) {
    }
    Thread(
        {
            var track: AudioTrack? = null
            try {
                val sampleRate = 24000
                val totalSamples = (sampleRate * 0.165).toInt()
                val split = (sampleRate * 0.072).toInt()
                val pcm = ShortArray(totalSamples)
                for (i in 0 until totalSamples) {
                    val isSecond = i >= split
                    val localIdx = if (isSecond) i - split else i
                    val localLen = if (isSecond) totalSamples - split else split
                    val progress = localIdx.toDouble() / localLen.coerceAtLeast(1)
                    // Smooth raised-cosine envelope prevents clicks
                    val env = sin(PI * progress).coerceAtLeast(0.0)
                    val freq = if (isSecond) 987.77 else 659.25 // E5 -> B5 gentle fifth
                    val sample = sin(2.0 * PI * freq * i / sampleRate) * env * 0.22
                    pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                track = AudioTrack(
                    attrs,
                    format,
                    pcm.size * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE,
                )
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(200)
            } catch (_: Throwable) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        },
        "piks-unlock-chime",
    ).apply {
        isDaemon = true
        start()
    }
}

/**
 * Prompt wording for what this device lets apps use. Many phones (e.g. Xiaomi) only offer
 * "convenience" face unlock, which Android reserves for the lock screen, so apps get fingerprint
 * only; Android 12+ tells us which modalities are actually usable.
 */
private fun biometricInstructions(activity: FragmentActivity): String {
    val pm = activity.packageManager
    val hasFingerprint = pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT)
    val faceUsable = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        val systemPrompt = activity.getSystemService(android.hardware.biometrics.BiometricManager::class.java)
            ?.getStrings(
                android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK,
            )
            ?.promptMessage
            ?.toString()
            .orEmpty()
        systemPrompt.contains("face", ignoreCase = true)
    } else {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
            pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FACE) && !hasFingerprint
    }
    return when {
        faceUsable && hasFingerprint -> "Look at your device to unlock with your face, or touch the fingerprint sensor."
        hasFingerprint -> "Touch the fingerprint sensor to unlock."
        faceUsable -> "Look at your device to unlock with your face."
        else -> "Use your biometrics to unlock."
    }
}

fun launchBiometricPrompt(
    activity: FragmentActivity,
    title: String = "Unlock Piks",
    subtitle: String = "Verify your identity to access your photo library",
    onSuccess: () -> Unit,
    onError: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
    /** A face or finger was seen but not recognized; the prompt stays open for another try. */
    onFailedAttempt: () -> Unit = {},
) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onDismiss()
                onSuccess()
            }

            override fun onAuthenticationFailed() {
                onFailedAttempt()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onDismiss()
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    onError(errString.toString())
                }
            }
        },
    )

    // Weak biometrics include face unlock on most phones (strong-only would leave just the fingerprint).
    // No confirm tap, so a recognized face unlocks straight away; the system falls back to the fingerprint.
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setDescription(biometricInstructions(activity))
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK,
        )
        .setConfirmationRequired(false)
        .setNegativeButtonText("Use PIN")
        .build()

    prompt.authenticate(info)
}

@Composable
fun AppLockScreen(
    expectedPinLength: Int,
    biometricEnabled: Boolean,
    canUseBiometrics: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBiometricActiveChange: (Boolean) -> Unit = {},
    onUnlockStarted: () -> Unit = {},
    onUnlocked: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val activity = context as? FragmentActivity
    val showBiometric = biometricEnabled && canUseBiometrics && activity != null
    val knownLength = expectedPinLength.takeIf { it in 4..6 }
    val maxDigits = knownLength ?: 6

    var enteredPin by remember { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    var unlockedAnim by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val backdropAlpha by animateFloatAsState(
        targetValue = if (unlockedAnim) 0f else 1f,
        animationSpec = tween(durationMillis = 300, delayMillis = 270, easing = FastOutSlowInEasing),
        label = "unlockBackdropFade",
    )
    val chromeAlpha by animateFloatAsState(
        targetValue = if (unlockedAnim) 0f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "unlockChromeFade",
    )
    val chromeScale by animateFloatAsState(
        targetValue = if (unlockedAnim) 0.94f else 1f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "unlockChromeScale",
    )

    fun completeUnlock() {
        if (unlockedAnim) return
        unlockedAnim = true
        errorMsg = null
        onBiometricActiveChange(false)
        onUnlockStarted()
        playUnlockChime(context)
        scope.launch {
            delay(570L)
            enteredPin = ""
            onUnlocked()
        }
    }

    fun triggerBiometric() {
        val act = activity ?: return
        onBiometricActiveChange(true)
        launchBiometricPrompt(
            activity = act,
            onSuccess = ::completeUnlock,
            onError = { msg -> errorMsg = msg },
            onDismiss = { onBiometricActiveChange(false) },
            onFailedAttempt = { errorMsg = "Not recognized. Try again." },
        )
    }

    LaunchedEffect(showBiometric) {
        if (showBiometric) {
            triggerBiometric()
        }
    }

    fun onDigitPressed(digit: String) {
        if (verifying || unlockedAnim || enteredPin.length >= maxDigits) return
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        errorMsg = null
        val next = enteredPin + digit
        enteredPin = next

        val shouldCheckNow = when {
            knownLength != null -> next.length == knownLength
            else -> next.length in 4..6
        }
        if (shouldCheckNow) {
            verifying = true
            scope.launch {
                val ok = withContext(Dispatchers.Default) { onVerifyPin(next) }
                verifying = false
                if (ok) {
                    completeUnlock()
                } else if (knownLength != null || next.length == 6) {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    errorMsg = "Incorrect PIN"
                    enteredPin = ""
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
            .graphicsLayer { alpha = backdropAlpha }
            .background(c.canvas)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        c.accent.copy(alpha = if (c.isDark) 0.20f else 0.12f),
                        Color.Transparent,
                    ),
                    radius = 900f,
                ),
            )
            .piksTopBarPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PiksLogoTransformOut(
                transformingOut = unlockedAnim,
                modifier = Modifier.size(60.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = chromeAlpha
                        scaleX = chromeScale
                        scaleY = chromeScale
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Piks is Locked",
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.ink,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (showBiometric) {
                            "Enter your PIN or use biometrics to unlock"
                        } else {
                            "Enter your PIN to unlock"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        textAlign = TextAlign.Center,
                    )
                }

                // PIN dot indicator — always reflects exact saved PIN length (4, 5, or 6 dots)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    val displaySlots = knownLength ?: maxOf(4, minOf(6, enteredPin.length.coerceAtLeast(4)))
                    for (i in 0 until displaySlots) {
                        val filled = unlockedAnim || i < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (filled) c.accent else Color.Transparent)
                                .border(
                                    width = 2.dp,
                                    color = if (filled) c.accent else c.borderStrong,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.danger,
                        fontWeight = FontWeight.Medium,
                    )
                } else {
                    Spacer(Modifier.height(16.dp))
                }

                // Numeric PIN keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            row.forEach { digit ->
                                PinKeyButton(
                                    label = digit,
                                    onClick = { onDigitPressed(digit) },
                                )
                            }
                        }
                    }

                    // Bottom row: Biometric (or Clear) | 0 | Backspace
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showBiometric) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(c.accentSoft)
                                    .border(1.dp, c.accent.copy(alpha = 0.35f), CircleShape)
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        triggerBiometric()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Fingerprint,
                                    contentDescription = "Unlock with biometrics",
                                    tint = c.accent,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = enteredPin.isNotEmpty() && !verifying) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        enteredPin = ""
                                        errorMsg = null
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (enteredPin.isNotEmpty()) c.muted else c.subtle.copy(alpha = 0.4f),
                                )
                            }
                        }

                        PinKeyButton(
                            label = "0",
                            onClick = { onDigitPressed("0") },
                        )

                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .clickable(enabled = enteredPin.isNotEmpty() && !verifying) {
                                    if (enteredPin.isNotEmpty()) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        enteredPin = enteredPin.dropLast(1)
                                        errorMsg = null
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                contentDescription = "Backspace",
                                tint = if (enteredPin.isNotEmpty()) c.ink else c.subtle.copy(alpha = 0.4f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    label: String,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .background(c.surface)
            .border(1.dp, c.border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
            color = c.ink,
            fontWeight = FontWeight.Medium,
        )
    }
}

enum class PinDialogMode {
    SETUP,
    CHANGE,
    DISABLE_VERIFY,
}

@Composable
fun AppLockPinDialog(
    mode: PinDialogMode,
    onVerifyCurrentPin: (String) -> Boolean,
    onSetNewPin: (String) -> Unit,
    onDisableConfirmed: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val title = when (mode) {
        PinDialogMode.SETUP -> "Set App Lock PIN"
        PinDialogMode.CHANGE -> "Change App Lock PIN"
        PinDialogMode.DISABLE_VERIFY -> "Disable App Lock"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.accent)
                Text(title, style = MaterialTheme.typography.titleLarge, color = c.ink)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (mode == PinDialogMode.CHANGE || mode == PinDialogMode.DISABLE_VERIFY) {
                    PiksTextField(
                        value = currentPin,
                        onValueChange = {
                            currentPin = it.filter(Char::isDigit).take(6)
                            error = null
                        },
                        label = "Current PIN",
                        placeholder = "Enter current 4–6 digit PIN",
                        isPassword = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                }
                if (mode == PinDialogMode.SETUP || mode == PinDialogMode.CHANGE) {
                    PiksTextField(
                        value = newPin,
                        onValueChange = {
                            newPin = it.filter(Char::isDigit).take(6)
                            error = null
                        },
                        label = "New PIN (4–6 digits)",
                        placeholder = "e.g. 2468",
                        isPassword = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                    PiksTextField(
                        value = confirmPin,
                        onValueChange = {
                            confirmPin = it.filter(Char::isDigit).take(6)
                            error = null
                        },
                        label = "Confirm PIN",
                        placeholder = "Repeat PIN",
                        isPassword = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                }
                if (!error.isNullOrBlank()) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
                }
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = when (mode) {
                    PinDialogMode.SETUP -> "Enable Lock"
                    PinDialogMode.CHANGE -> "Save PIN"
                    PinDialogMode.DISABLE_VERIFY -> "Disable Lock"
                },
                danger = mode == PinDialogMode.DISABLE_VERIFY,
                onClick = {
                    if (mode == PinDialogMode.CHANGE || mode == PinDialogMode.DISABLE_VERIFY) {
                        if (!onVerifyCurrentPin(currentPin)) {
                            error = "Current PIN is incorrect"
                            return@PiksPrimaryButton
                        }
                    }
                    if (mode == PinDialogMode.DISABLE_VERIFY) {
                        onDisableConfirmed()
                        return@PiksPrimaryButton
                    }
                    if (newPin.length !in 4..6) {
                        error = "PIN must be 4 to 6 digits"
                        return@PiksPrimaryButton
                    }
                    if (newPin != confirmPin) {
                        error = "PINs do not match"
                        return@PiksPrimaryButton
                    }
                    onSetNewPin(newPin)
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) }
        },
    )
}
