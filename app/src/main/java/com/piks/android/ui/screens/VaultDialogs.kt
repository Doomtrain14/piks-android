package com.piks.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.launch

@Composable
fun VaultSetupDialog(
    initialRecoveryKey: String? = null,
    mandatory: Boolean = false,
    onSetupVault: suspend (passphrase: String) -> String,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recoveryKey by remember(initialRecoveryKey) { mutableStateOf(initialRecoveryKey) }
    var savedConfirmed by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    val canDismiss = !submitting && recoveryKey == null && !mandatory

    AlertDialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = c.success)
                Text(
                    text = if (recoveryKey == null) "Enable Encryption Vault" else "Save Your Recovery Key",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (recoveryKey == null) {
                    Text(
                        text = "Your Vault Passphrase derives a local Argon2id key that protects your 256-bit Master Key. Neither your server nor Google Drive can read encrypted files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    PiksTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = "Vault passphrase",
                        placeholder = "At least 10 characters recommended",
                        isPassword = true,
                        enabled = !submitting,
                    )
                    PiksTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = "Confirm vault passphrase",
                        placeholder = "Repeat vault passphrase",
                        isPassword = true,
                        enabled = !submitting,
                    )
                    if (!error.isNullOrBlank()) {
                        Text(error!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
                    }
                } else {
                    Text(
                        text = "Store this one-time Recovery Key in a password manager or offline safe. If you forget your passphrase, this is the ONLY way to recover your encrypted photos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warning,
                        fontWeight = FontWeight.Medium,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.surfaceSubtle)
                            .border(1.dp, c.borderStrong, RoundedCornerShape(6.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = recoveryKey!!,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    PiksSecondaryButton(
                        text = if (copied) "Copied to clipboard" else "Copy Recovery Key",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            clipboard.setText(AnnotatedString(recoveryKey!!))
                            copied = true
                        },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = savedConfirmed,
                            onCheckedChange = { savedConfirmed = it },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "I have safely stored my Recovery Key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.ink,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (recoveryKey == null) {
                PiksPrimaryButton(
                    text = if (submitting) "Creating Vault…" else "Create Vault",
                    loading = submitting,
                    enabled = passphrase.length >= 8 && confirm.isNotEmpty(),
                    onClick = {
                        if (passphrase != confirm) {
                            error = "Passphrases do not match"
                            return@PiksPrimaryButton
                        }
                        error = null
                        submitting = true
                        scope.launch {
                            try {
                                recoveryKey = onSetupVault(passphrase)
                            } catch (e: Exception) {
                                error = e.message ?: "Failed to initialize vault"
                            } finally {
                                submitting = false
                            }
                        }
                    },
                )
            } else {
                PiksPrimaryButton(
                    text = "Done",
                    enabled = savedConfirmed,
                    onClick = onDone,
                )
            }
        },
        dismissButton = {
            if (canDismiss) {
                TextButton(onClick = onDismiss, enabled = !submitting) {
                    Text("Cancel", color = c.muted)
                }
            }
        },
    )
}

@Composable
fun VaultUnlockDialog(
    canQuickBiometricUnlock: Boolean = false,
    canEnrollBiometricUnlock: Boolean = false,
    onUnlockWithBiometrics: () -> Unit = {},
    onUnlockWithPassphrase: suspend (passphrase: String, enableBiometrics: Boolean) -> Unit,
    onUnlockWithRecovery: suspend (recoveryKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf("passphrase") }
    var passphrase by remember { mutableStateOf("") }
    var recoveryInput by remember { mutableStateOf("") }
    var enableBiometricsAfter by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Key, contentDescription = null, tint = c.warning)
                Text("Unlock Encryption Vault", style = MaterialTheme.typography.titleLarge, color = c.ink)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (canQuickBiometricUnlock && activity != null) {
                    PiksSecondaryButton(
                        text = "Unlock with Biometrics",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            launchBiometricPrompt(
                                activity = activity,
                                title = "Unlock Encryption Vault",
                                subtitle = "Verify your identity to unlock encrypted media",
                                onSuccess = {
                                    playUnlockChime(context)
                                    onUnlockWithBiometrics()
                                },
                                onError = { msg -> error = msg },
                            )
                        },
                    )
                }
                PiksSegmentedBar(
                    options = listOf("passphrase" to "Passphrase", "recovery" to "Recovery Key"),
                    selected = mode,
                    onSelect = {
                        mode = it
                        error = null
                    },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (mode == "passphrase") {
                    PiksTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = "Vault passphrase",
                        placeholder = "Enter your vault passphrase",
                        isPassword = true,
                        enabled = !submitting,
                    )
                    if (canEnrollBiometricUnlock && !canQuickBiometricUnlock) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(
                                checked = enableBiometricsAfter,
                                onCheckedChange = { enableBiometricsAfter = it },
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Enable Biometric Vault Unlock on this device",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                } else {
                    PiksTextField(
                        value = recoveryInput,
                        onValueChange = { recoveryInput = it },
                        label = "Recovery key",
                        placeholder = "XXXX-XXXX-XXXX-…",
                        singleLine = false,
                        enabled = !submitting,
                    )
                }

                if (!error.isNullOrBlank()) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
                }
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = if (submitting) "Unlocking…" else "Unlock",
                loading = submitting,
                enabled = if (mode == "passphrase") passphrase.isNotEmpty() else recoveryInput.isNotBlank(),
                onClick = {
                    error = null
                    submitting = true
                    scope.launch {
                        try {
                            if (mode == "passphrase") {
                                onUnlockWithPassphrase(passphrase, enableBiometricsAfter && canEnrollBiometricUnlock)
                            } else {
                                onUnlockWithRecovery(recoveryInput.trim())
                            }
                        } catch (e: Exception) {
                            error = e.message ?: "Failed to unlock vault"
                        } finally {
                            submitting = false
                        }
                    }
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting) {
                Text("Cancel", color = c.muted)
            }
        },
    )
}

@Composable
fun VaultRotatePassphraseDialog(
    onRotate: suspend (newPassphrase: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val scope = rememberCoroutineScope()
    var newPass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = { Text("Change Vault Passphrase", style = MaterialTheme.typography.titleLarge, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Re-wraps your existing Master Key with a new Argon2id passphrase. Encrypted photos do not need to be re-uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                PiksTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = "New vault passphrase",
                    placeholder = "At least 8 characters",
                    isPassword = true,
                    enabled = !submitting,
                )
                PiksTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = "Confirm new passphrase",
                    placeholder = "Repeat new passphrase",
                    isPassword = true,
                    enabled = !submitting,
                )
                if (!error.isNullOrBlank()) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
                }
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = if (submitting) "Updating…" else "Update Passphrase",
                loading = submitting,
                enabled = newPass.length >= 8 && confirm.isNotEmpty(),
                onClick = {
                    if (newPass != confirm) {
                        error = "Passphrases do not match"
                        return@PiksPrimaryButton
                    }
                    error = null
                    submitting = true
                    scope.launch {
                        try {
                            onRotate(newPass)
                            onDismiss()
                        } catch (e: Exception) {
                            error = e.message ?: "Failed to rotate passphrase"
                        } finally {
                            submitting = false
                        }
                    }
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting) {
                Text("Cancel", color = c.muted)
            }
        },
    )
}
