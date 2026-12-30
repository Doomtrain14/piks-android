package com.piks.android.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.piks.android.data.api.SetupStatusResponse
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.ui.components.AnimatedPiksLogo
import com.piks.android.ui.components.piksTopBarPadding
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksSurfaceCard
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AuthScreen(
    initialServerUrl: String,
    setupStatus: SetupStatusResponse?,
    serverConnected: Boolean,
    serverConnecting: Boolean,
    serverError: String?,
    lastCheckedServerUrl: String = "",
    serverCheckLatencyMs: Long? = null,
    authSubmitting: Boolean,
    authError: String?,
    onConnectServer: (String) -> Unit,
    onLogin: (serverUrl: String, username: String, password: String) -> Unit,
    onRegister: (serverUrl: String, username: String, displayName: String, password: String) -> Unit,
    onGoogleSignIn: (serverUrl: String, idToken: String, displayName: String?) -> Unit = { _, _, _ -> },
    onAuthError: (String?) -> Unit = {},
    onSuppressNextAppLock: () -> Unit = {},
    onToggleTheme: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val initialIsCloud = SettingsStore.isCloudServerUrl(initialServerUrl)
    var hostingMode by remember(initialServerUrl) { mutableStateOf(if (initialIsCloud) "cloud" else "self_host") }
    var customServerUrl by remember(initialServerUrl) {
        mutableStateOf(if (initialIsCloud) "" else initialServerUrl)
    }
    var mode by remember { mutableStateOf("login") }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val activeServerUrl = if (hostingMode == "cloud") SettingsStore.defaultCloudUrl else customServerUrl.trim()
    val normalizedCustom = remember(customServerUrl) { SettingsStore.normalizeServerUrl(customServerUrl) }
    val activeNormalized = if (hostingMode == "cloud") SettingsStore.normalizeServerUrl(SettingsStore.defaultCloudUrl) else normalizedCustom
    val isCurrentServerChecked = serverConnected && lastCheckedServerUrl.isNotBlank() && lastCheckedServerUrl == activeNormalized
    val activeSetupStatus = if (hostingMode == "cloud" || isCurrentServerChecked || (!SettingsStore.isCloudServerUrl(initialServerUrl) && initialServerUrl == normalizedCustom)) {
        setupStatus
    } else {
        null
    }
    val needsSetup = activeSetupStatus?.needsSetup == true
    val allowRegistration = activeSetupStatus?.allowRegistration == true
    val isInviteOnly = activeSetupStatus != null && !needsSetup && !allowRegistration
    val showGoogleSignIn = !needsSetup && allowRegistration && (
        activeSetupStatus?.oauthProviders?.contains("google") == true ||
            !activeSetupStatus?.googleClientId.isNullOrBlank() ||
            hostingMode == "cloud"
    )
    val effectiveMode = when {
        needsSetup -> "register"
        !allowRegistration -> "login"
        else -> mode
    }

    LaunchedEffect(needsSetup, allowRegistration) {
        if (needsSetup) mode = "register"
        else if (!allowRegistration && mode == "register") mode = "login"
    }

    // Automatically check Piks Cloud on open or when switching back to Piks Cloud (never displays cloud URL)
    LaunchedEffect(hostingMode) {
        if (hostingMode == "cloud" && (!serverConnected || !SettingsStore.isCloudServerUrl(initialServerUrl))) {
            onConnectServer(SettingsStore.defaultCloudUrl)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        c.accent.copy(alpha = if (c.isDark) 0.18f else 0.11f),
                        Color.Transparent,
                    ),
                    radius = 900f,
                ),
            )
            .piksTopBarPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top-right theme toggle matching web AuthPage
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(38.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(c.surface.copy(alpha = 0.85f))
                .border(1.dp, c.border, RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleTheme),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (c.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                contentDescription = "Toggle theme",
                tint = c.muted,
                modifier = Modifier.size(18.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedPiksLogo(modifier = Modifier.size(66.dp), continuousPulse = authSubmitting)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "piks",
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp),
                    color = c.ink,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (needsSetup) {
                        "Create your administrator account to initialize your private vault."
                    } else {
                        "Sign in to access your private photo and video gallery."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(24.dp))

                PiksSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    padding = 20.dp,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Sanka-inspired Piks Cloud vs Self-Host selector (cloud URL is never shown)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PiksSegmentedBar(
                                options = listOf("cloud" to "Piks Cloud", "self_host" to "Self-Host"),
                                selected = hostingMode,
                                onSelect = { next ->
                                    hostingMode = next
                                    localError = null
                                    if (next == "cloud") {
                                        onConnectServer(SettingsStore.defaultCloudUrl)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (hostingMode == "cloud") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.surfaceSubtle)
                                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = if (serverConnected) Icons.Outlined.CheckCircle else Icons.Outlined.Cloud,
                                            contentDescription = null,
                                            tint = if (serverConnected) c.success else c.accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Column {
                                            Text(
                                                text = when {
                                                    serverConnecting -> "Connecting to Piks Cloud…"
                                                    serverConnected -> "Piks Cloud Ready"
                                                    else -> "Piks Cloud"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = c.ink,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = setupStatus?.freeQuotaSubtitle() ?: "Includes free encrypted storage",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.muted,
                                            )
                                        }
                                    }
                                    if (!serverConnected && !serverConnecting) {
                                        PiksSecondaryButton(
                                            text = "Retry",
                                            onClick = { onConnectServer(SettingsStore.defaultCloudUrl) },
                                        )
                                    }
                                }
                            } else {
                                PiksTextField(
                                    value = customServerUrl,
                                    onValueChange = { customServerUrl = it },
                                    label = "Self-Hosted Server URL",
                                    placeholder = "https://photos.example.com or http://10.x.x.x:8080",
                                    enabled = !authSubmitting && !serverConnecting,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        autoCorrectEnabled = false,
                                        capitalization = KeyboardCapitalization.None,
                                    ),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    when {
                                        serverConnecting -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 2.dp,
                                                    color = c.accent,
                                                )
                                                Text(
                                                    text = "Checking server…",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = c.accent,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                        isCurrentServerChecked -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.CheckCircle,
                                                    contentDescription = null,
                                                    tint = c.success,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                                val latencyLabel = serverCheckLatencyMs?.let { " · ${it} ms" } ?: ""
                                                Text(
                                                    text = "Server reachable$latencyLabel",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = c.success,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                        else -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Dns,
                                                    contentDescription = null,
                                                    tint = c.subtle,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                                Text(
                                                    text = "Tap Check Server to verify",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = c.subtle,
                                                )
                                            }
                                        }
                                    }

                                    PiksSecondaryButton(
                                        text = if (serverConnecting) "Checking…" else "Check Server",
                                        enabled = customServerUrl.isNotBlank() && !serverConnecting,
                                        onClick = {
                                            focusManager.clearFocus()
                                            localError = null
                                            onAuthError(null)
                                            onConnectServer(customServerUrl)
                                        },
                                    )
                                }

                                // Prominent confirmation card when self-hosted server check succeeds
                                if (!serverConnecting && isCurrentServerChecked) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.successSoft)
                                            .border(1.dp, c.success.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = c.success,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Column {
                                            Text(
                                                text = "Connected to Piks Server",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = c.success,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = when {
                                                    needsSetup -> "Ready for first-run administrator setup"
                                                    allowRegistration -> "Sign in or create an account below"
                                                    else -> "Invite-only server · Sign in with an existing account"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.ink.copy(alpha = 0.85f),
                                            )
                                        }
                                    }
                                }
                            }
                            if (!serverError.isNullOrBlank()) {
                                ErrorBanner(serverError)
                            }
                        }

                        // Native Google Sign-In (only enabled when public self-registration is allowed)
                        if (showGoogleSignIn) {
                            val googleClientId = activeSetupStatus?.googleClientId?.trim().orEmpty()
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (c.isDark) Color.White else c.surface)
                                        .border(
                                            1.dp,
                                            if (c.isDark) Color.White.copy(alpha = 0.16f) else c.borderStrong,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .clickable(enabled = !authSubmitting) {
                                            focusManager.clearFocus()
                                            localError = null
                                            onAuthError(null)
                                            if (googleClientId.isBlank()) {
                                                localError = "Google Sign-In is not configured on this server yet (missing GOOGLE_WEB_CLIENT_ID)."
                                                return@clickable
                                            }
                                            scope.launch {
                                                onSuppressNextAppLock()
                                                val activityContext: Context = context.findActivity() ?: context
                                                val credentialManager = CredentialManager.create(activityContext)
                                                val result = runCatching {
                                                    val signInOption = GetSignInWithGoogleOption.Builder(googleClientId).build()
                                                    val req = GetCredentialRequest.Builder()
                                                        .addCredentialOption(signInOption)
                                                        .build()
                                                    credentialManager.getCredential(activityContext, req)
                                                }.recoverCatching { firstErr ->
                                                    if (firstErr is GetCredentialCancellationException) throw firstErr
                                                    val fallbackOption = GetGoogleIdOption.Builder()
                                                        .setFilterByAuthorizedAccounts(false)
                                                        .setServerClientId(googleClientId)
                                                        .setAutoSelectEnabled(false)
                                                        .build()
                                                    val fallbackReq = GetCredentialRequest.Builder()
                                                        .addCredentialOption(fallbackOption)
                                                        .build()
                                                    credentialManager.getCredential(activityContext, fallbackReq)
                                                }
                                                result.onSuccess { resp ->
                                                    val cred = resp.credential
                                                    if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                                        val g = GoogleIdTokenCredential.createFrom(cred.data)
                                                        onGoogleSignIn(activeServerUrl, g.idToken, g.displayName)
                                                    } else {
                                                        localError = "Unexpected credential returned by Google Sign-In."
                                                    }
                                                }.onFailure { err ->
                                                    val detail = err.message.orEmpty()
                                                    localError = when {
                                                        detail.contains("16") || detail.contains("28444") ||
                                                            detail.contains("reauth", ignoreCase = true) ||
                                                            detail.contains("UNREGISTERED", ignoreCase = true) ->
                                                            "Google rejected this app (Android OAuth client / SHA-1 not registered for com.piks.android)."
                                                        err is NoCredentialException ->
                                                            "Google Sign-In unavailable on this device (ensure a Google account is signed in and SHA-1 matches)."
                                                        err is GetCredentialCancellationException ->
                                                            "Google Sign-In was cancelled."
                                                        else -> err.localizedMessage ?: "Google Sign-In failed."
                                                    }
                                                }
                                            }
                                        }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF4285F4)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "G",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                    Spacer(Modifier.size(10.dp))
                                    Text(
                                        text = "Continue with Google",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (c.isDark) Color(0xFF0F172A) else c.ink,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = c.border)
                                    Text("or with username", style = MaterialTheme.typography.labelSmall, color = c.subtle)
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = c.border)
                                }
                            }
                        }

                        if (!needsSetup && allowRegistration) {
                            PiksSegmentedBar(
                                options = listOf("login" to "Sign in", "register" to "Create account"),
                                selected = effectiveMode,
                                onSelect = {
                                    mode = it
                                    localError = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (isInviteOnly) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = c.subtle,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "This server is set to invite-only. Sign in with an existing account or contact your administrator.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                )
                            }
                        }

                        if (needsSetup) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.accentSoft)
                                    .border(1.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "First-run setup: this account receives Administrator privileges.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.accentInk,
                                )
                            }
                        }

                        PiksTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = "Username",
                            placeholder = "e.g. alex",
                            enabled = !authSubmitting,
                        )

                        if (effectiveMode == "register") {
                            PiksTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = "Display name (optional)",
                                placeholder = "Alex Rivera",
                                enabled = !authSubmitting,
                            )
                        }

                        PiksTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Password",
                            placeholder = "At least 8 characters",
                            isPassword = true,
                            enabled = !authSubmitting,
                        )

                        if (effectiveMode == "register") {
                            PiksTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = "Confirm password",
                                placeholder = "Repeat password",
                                isPassword = true,
                                enabled = !authSubmitting,
                            )
                        }

                        val displayError = localError ?: authError
                        if (!displayError.isNullOrBlank()) {
                            ErrorBanner(displayError)
                        }

                        PiksPrimaryButton(
                            text = when {
                                authSubmitting -> "Please wait…"
                                needsSetup -> "Create administrator account"
                                effectiveMode == "register" -> if (hostingMode == "cloud") "Create Piks Cloud account" else "Create account"
                                else -> if (hostingMode == "cloud") "Sign in to Piks Cloud" else "Sign in to piks"
                            },
                            loading = authSubmitting,
                            enabled = activeServerUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                localError = null
                                if (effectiveMode == "register") {
                                    if (password.length < 8) {
                                        localError = "Password must be at least 8 characters long"
                                        return@PiksPrimaryButton
                                    }
                                    if (password != confirmPassword) {
                                        localError = "Passwords do not match"
                                        return@PiksPrimaryButton
                                    }
                                    onRegister(activeServerUrl, username.trim(), displayName.trim(), password)
                                } else {
                                    onLogin(activeServerUrl, username.trim(), password)
                                }
                            },
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Subtle trust strip matching web AuthPage
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrustChip(Icons.Outlined.Shield, "Zero-Knowledge")
                    TrustChip(
                        if (hostingMode == "cloud") Icons.Outlined.Cloud else Icons.Outlined.Storage,
                        if (hostingMode == "cloud") "Piks Cloud" else "Self-Hosted",
                    )
                    TrustChip(Icons.Outlined.CloudUpload, "Auto-Backup")
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    val c = PiksThemeColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(c.dangerSoft)
            .border(1.dp, c.danger.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
            .padding(10.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = c.danger,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun TrustChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
) {
    val c = PiksThemeColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = c.subtle,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.subtle,
        )
    }
}
