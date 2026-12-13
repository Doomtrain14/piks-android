package com.piks.android.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.launch

/** Settings → Message Notifications: delivery health at a glance plus a one-tap end-to-end test. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageNotificationsSheet(
    permissionGranted: Boolean,
    batteryUnrestricted: Boolean,
    instantEnabled: Boolean,
    connected: Boolean,
    onSetInstant: (Boolean) -> Unit,
    onSendTest: suspend () -> String,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        contentColor = c.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text("Message Notifications", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(
                    text = "Alerts for shared album messages, replies & reactions",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            }

            HorizontalDivider(color = c.border)

            NotificationStatusRow(
                label = "System notifications",
                value = if (permissionGranted) "Allowed" else "Blocked",
                good = permissionGranted,
                actionLabel = if (permissionGranted) null else "Allow",
                onAction = { openAppNotificationSettings(context) },
            )
            NotificationStatusRow(
                label = "Live connection",
                value = when {
                    connected -> "Connected"
                    instantEnabled -> "Connecting…"
                    else -> "Off"
                },
                good = connected,
            )
            NotificationStatusRow(
                label = "Battery",
                value = if (batteryUnrestricted) "Unrestricted" else "Optimized",
                good = batteryUnrestricted,
                actionLabel = if (batteryUnrestricted) null else "Allow",
                onAction = { requestBatteryExemption(context) },
            )

            HorizontalDivider(color = c.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Instant delivery", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text(
                        text = if (instantEnabled) {
                            "Keeps a silent connection to your server so messages arrive instantly, even when Piks is closed."
                        } else {
                            "Off — new messages are checked about every 15 minutes while Piks is closed."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.subtle,
                    )
                }
                Switch(checked = instantEnabled, onCheckedChange = onSetInstant)
            }

            PiksPrimaryButton(
                text = "Send Test Notification",
                loading = testing,
                enabled = !testing,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    testing = true
                    testResult = null
                    scope.launch {
                        testResult = try {
                            onSendTest()
                        } finally {
                            testing = false
                        }
                    }
                },
            )
            testResult?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
        }
    }
}

@Composable
private fun NotificationStatusRow(
    label: String,
    value: String,
    good: Boolean,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val c = PiksThemeColors.current
    val tone: Color = if (good) c.success else c.warning
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tone),
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium, color = tone, fontWeight = FontWeight.SemiBold)
        if (actionLabel != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        openAppDetails(context)
    }
}

@SuppressLint("BatteryLife")
private fun requestBatteryExemption(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    } catch (_: Exception) {
        openAppDetails(context)
    }
}

private fun openAppDetails(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    } catch (_: Exception) {
    }
}
