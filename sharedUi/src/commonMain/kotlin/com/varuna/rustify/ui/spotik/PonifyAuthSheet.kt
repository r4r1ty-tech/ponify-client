@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.varuna.rustify.ui.AppPlatform
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_auth_error_fmt
import com.varuna.rustify.ui.resources.ponify_auth_expired
import com.varuna.rustify.ui.resources.ponify_auth_qr_approve_btn
import com.varuna.rustify.ui.resources.ponify_auth_qr_approve_challenge
import com.varuna.rustify.ui.resources.ponify_auth_qr_approve_code
import com.varuna.rustify.ui.resources.ponify_auth_qr_approved
import com.varuna.rustify.ui.resources.ponify_auth_qr_code_label
import com.varuna.rustify.ui.resources.ponify_auth_qr_code_title
import com.varuna.rustify.ui.resources.ponify_auth_qr_mode_approve
import com.varuna.rustify.ui.resources.ponify_auth_qr_mode_login
import com.varuna.rustify.ui.resources.ponify_auth_qr_start
import com.varuna.rustify.ui.resources.ponify_auth_qr_waiting
import com.varuna.rustify.ui.resources.ponify_auth_success
import com.varuna.rustify.ui.resources.ponify_auth_tab_qr
import com.varuna.rustify.ui.resources.ponify_auth_tab_telegram
import com.varuna.rustify.ui.resources.ponify_auth_tab_token
import com.varuna.rustify.ui.resources.ponify_auth_telegram_btn
import com.varuna.rustify.ui.resources.ponify_auth_telegram_open_again
import com.varuna.rustify.ui.resources.ponify_auth_telegram_waiting
import com.varuna.rustify.ui.resources.ponify_copy_link
import com.varuna.rustify.ui.resources.ponify_device_id
import com.varuna.rustify.ui.resources.ponify_later
import com.varuna.rustify.ui.resources.ponify_link_copied
import com.varuna.rustify.ui.resources.ponify_linked_device_current
import com.varuna.rustify.ui.resources.ponify_linked_device_last_seen_fmt
import com.varuna.rustify.ui.resources.ponify_linked_device_revoke
import com.varuna.rustify.ui.resources.ponify_linked_device_revoked
import com.varuna.rustify.ui.resources.ponify_linked_devices
import com.varuna.rustify.ui.resources.ponify_linked_devices_empty
import com.varuna.rustify.ui.resources.ponify_linked_devices_refresh
import com.varuna.rustify.ui.resources.ponify_provide_token
import com.varuna.rustify.ui.resources.ponify_save_and_connect
import com.varuna.rustify.ui.resources.ponify_server
import com.varuna.rustify.ui.resources.ponify_server_token
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

enum class PonifyAuthTab { TELEGRAM, QR, TOKEN }

/** Parses `ponify://pair?c=<challengeId>&code=<pairCode>` (or `challenge`/`challenge_id`/`pair_code`). */
internal fun parsePonifyPairUri(raw: String): Pair<String, String>? {
    val trimmed = raw.trim()
    val query = trimmed.substringAfter('?', "").takeIf { it.isNotEmpty() } ?: return null
    val params = query.split('&').mapNotNull { part ->
        val eq = part.indexOf('=')
        if (eq <= 0) null else part.substring(0, eq).lowercase() to part.substring(eq + 1)
    }.toMap()
    val challengeId = (params["c"] ?: params["challenge"] ?: params["challenge_id"])?.trim().orEmpty()
    val pairCode = (params["code"] ?: params["pair_code"])?.trim()?.uppercase().orEmpty()
    if (challengeId.isEmpty() || pairCode.isEmpty()) return null
    return challengeId to pairCode
}

private enum class PonifyQrMode { LOGIN, APPROVE }

/**
 * Unified Ponify authentication card with 3 sign-in methods:
 * 1. Telegram bot deep-link + auto-polling
 * 2. QR pairing (display QR + 8-char code to sign in, or approve another device)
 * 3. Manual Bearer token fallback
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifyAuthTabsCard(
    bridge: PonifyBridge,
    platform: AppPlatform,
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    deviceId: String,
    onDeviceIdChange: (String) -> Unit,
    autoDownload: Boolean,
    onAuthenticated: suspend (notice: String) -> Unit,
    onSkip: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(PonifyAuthTab.TELEGRAM) }
    var qrMode by remember { mutableStateOf(PonifyQrMode.LOGIN) }
    var manualToken by remember { mutableStateOf("") }
    var approveCode by remember { mutableStateOf("") }
    var approveChallengeId by remember { mutableStateOf("") }

    var telegramChallenge by remember { mutableStateOf<PonifyAuthTelegramStart?>(null) }
    var pairChallenge by remember { mutableStateOf<PonifyAuthPairStart?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val platformName = when (platform.kind) {
        AppPlatform.Kind.ANDROID -> "android"
        AppPlatform.Kind.DESKTOP -> "linux"
        AppPlatform.Kind.IOS -> "ios"
        AppPlatform.Kind.WEB -> "web"
    }
    val deviceName = remember(deviceId, platform.kind) {
        deviceId.ifBlank { "ponify-$platformName" }
    }
    val provideTokenText = stringResource(Res.string.ponify_provide_token)

    // Finalize login in the screen coroutine scope so clearing the challenge key never cancels saving/sync.
    val finalizeApproved: (assignedId: String, token: String, clearChallenge: () -> Unit) -> Unit =
        { assignedId, tok, clearChallenge ->
            scope.launch {
                busy = true
                val err = bridge.completeAuthLogin(serverUrl.trim(), assignedId, tok)
                if (err != null) {
                    clearChallenge()
                    isError = true
                    statusText = err.localized()
                } else {
                    val syncMsg = runCatching {
                        bridge.syncNow(
                            runFetcher = autoDownload,
                            writeM3u = platform.prefs().getBoolean("ponify_write_m3u", true),
                        )
                    }.getOrNull()
                    val okMsg = syncMsg?.localized() ?: getString(Res.string.ponify_auth_success)
                    isError = false
                    statusText = okMsg
                    onAuthenticated(okMsg)
                    clearChallenge()
                }
                busy = false
            }
        }

    // Auto-polling for active Telegram challenge.
    LaunchedEffect(telegramChallenge?.challengeId, serverUrl) {
        val challenge = telegramChallenge ?: return@LaunchedEffect
        while (telegramChallenge?.challengeId == challenge.challengeId) {
            delay(2_500L)
            val result = bridge.pollAuth(serverUrl.trim(), challenge.challengeId, challenge.pollToken)
            val poll = result.getOrNull() ?: continue
            when (poll.status.lowercase()) {
                "approved", "completed", "ok" -> {
                    val tok = poll.deviceToken
                    val assignedId = poll.deviceId?.takeIf { it.isNotBlank() } ?: deviceId
                    if (!tok.isNullOrBlank()) {
                        finalizeApproved(assignedId, tok) {
                            if (telegramChallenge?.challengeId == challenge.challengeId) {
                                telegramChallenge = null
                            }
                        }
                    }
                    break
                }
                "expired", "denied", "cancelled", "revoked" -> {
                    telegramChallenge = null
                    isError = true
                    statusText = getString(Res.string.ponify_auth_expired)
                    break
                }
            }
        }
    }

    // Auto-polling for active QR pairing challenge.
    LaunchedEffect(pairChallenge?.challengeId, serverUrl) {
        val challenge = pairChallenge ?: return@LaunchedEffect
        while (pairChallenge?.challengeId == challenge.challengeId) {
            delay(2_500L)
            val result = bridge.pollAuth(serverUrl.trim(), challenge.challengeId, challenge.pollToken)
            val poll = result.getOrNull() ?: continue
            when (poll.status.lowercase()) {
                "approved", "completed", "ok" -> {
                    val tok = poll.deviceToken
                    val assignedId = poll.deviceId?.takeIf { it.isNotBlank() } ?: deviceId
                    if (!tok.isNullOrBlank()) {
                        finalizeApproved(assignedId, tok) {
                            if (pairChallenge?.challengeId == challenge.challengeId) {
                                pairChallenge = null
                            }
                        }
                    }
                    break
                }
                "expired", "denied", "cancelled", "revoked" -> {
                    pairChallenge = null
                    isError = true
                    statusText = getString(Res.string.ponify_auth_expired)
                    break
                }
            }
        }
    }

    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                label = { Text(stringResource(Res.string.ponify_server)) },
                placeholder = { Text("https://player.r4r1ty.fun") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = deviceId,
                onValueChange = onDeviceIdChange,
                label = { Text(stringResource(Res.string.ponify_device_id)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            PonifyPillSelector(
                items = PonifyAuthTab.entries,
                selected = activeTab,
                onSelect = { activeTab = it },
                label = { tab ->
                    when (tab) {
                        PonifyAuthTab.TELEGRAM -> stringResource(Res.string.ponify_auth_tab_telegram)
                        PonifyAuthTab.QR -> stringResource(Res.string.ponify_auth_tab_qr)
                        PonifyAuthTab.TOKEN -> stringResource(Res.string.ponify_auth_tab_token)
                    }
                },
                icon = { tab ->
                    when (tab) {
                        PonifyAuthTab.TELEGRAM -> Icons.Rounded.Send
                        PonifyAuthTab.QR -> Icons.Rounded.QrCode2
                        PonifyAuthTab.TOKEN -> Icons.Rounded.Key
                    }
                },
                containerColor = colors.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            )

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { (fadeIn(tween(180)) togetherWith fadeOut(tween(110))).using(SizeTransform(clip = false)) },
            label = "authTab",
        ) { currentTab ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (currentTab) {
            PonifyAuthTab.TELEGRAM -> {
                val active = telegramChallenge
                if (active == null) {
                    val startTgInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                isError = false
                                statusText = null
                                bridge.startTelegramAuth(serverUrl.trim(), deviceId.trim(), deviceName, platformName)
                                    .onSuccess { started ->
                                        telegramChallenge = started
                                        if (!bridge.openExternalUrl(started.deepLink)) {
                                            runCatching { platform.openUrl(started.deepLink) }
                                        }
                                    }
                                    .onFailure { err ->
                                        isError = true
                                        statusText = getString(Res.string.ponify_auth_error_fmt, err.message ?: err::class.simpleName.orEmpty())
                                    }
                                busy = false
                            }
                        },
                        enabled = !busy && serverUrl.isNotBlank(),
                        interactionSource = startTgInteraction,
                        modifier = Modifier.fillMaxWidth().height(50.dp).ponifyPressScale(startTgInteraction),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        if (busy) {
                            ContainedLoadingIndicator(Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Rounded.Send, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.ponify_auth_telegram_btn))
                        }
                    }
                } else {
                    val clipboard = LocalClipboardManager.current
                    var linkCopied by remember(active.challengeId) { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ContainedLoadingIndicator(Modifier.size(22.dp))
                                Text(
                                    stringResource(Res.string.ponify_auth_telegram_waiting, active.botUsername),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            PonifyQrCodeCanvas(
                                content = active.deepLink,
                                modifier = Modifier.size(180.dp),
                            )
                            Text(
                                text = active.deepLink,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val openAgainInteraction = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = {
                                        if (!bridge.openExternalUrl(active.deepLink)) {
                                            runCatching { platform.openUrl(active.deepLink) }
                                        }
                                    },
                                    interactionSource = openAgainInteraction,
                                    modifier = Modifier.height(50.dp).ponifyPressScale(openAgainInteraction),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Icon(Icons.Rounded.OpenInNew, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(Res.string.ponify_auth_telegram_open_again))
                                }
                                val copyInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(active.deepLink))
                                        linkCopied = true
                                    },
                                    interactionSource = copyInteraction,
                                    modifier = Modifier.height(50.dp).ponifyPressScale(copyInteraction),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Icon(
                                        if (linkCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        null,
                                        Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(
                                            if (linkCopied) Res.string.ponify_link_copied else Res.string.ponify_copy_link,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            PonifyAuthTab.QR -> {
                PonifyPillSelector(
                    items = PonifyQrMode.entries,
                    selected = qrMode,
                    onSelect = { qrMode = it },
                    label = { mode ->
                        when (mode) {
                            PonifyQrMode.LOGIN -> stringResource(Res.string.ponify_auth_qr_mode_login)
                            PonifyQrMode.APPROVE -> stringResource(Res.string.ponify_auth_qr_mode_approve)
                        }
                    },
                    icon = { mode ->
                        when (mode) {
                            PonifyQrMode.LOGIN -> Icons.Rounded.QrCode2
                            PonifyQrMode.APPROVE -> Icons.Rounded.CheckCircle
                        }
                    },
                    containerColor = colors.surfaceContainerHigh,
                )

                if (qrMode == PonifyQrMode.LOGIN) {
                    val activePair = pairChallenge
                    if (activePair == null) {
                        val startPairInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    isError = false
                                    statusText = null
                                    bridge.startPairAuth(serverUrl.trim(), deviceId.trim(), deviceName, platformName)
                                        .onSuccess { pairChallenge = it }
                                        .onFailure { err ->
                                            isError = true
                                            statusText = getString(Res.string.ponify_auth_error_fmt, err.message ?: err::class.simpleName.orEmpty())
                                        }
                                    busy = false
                                }
                            },
                            enabled = !busy && serverUrl.isNotBlank(),
                            interactionSource = startPairInteraction,
                            modifier = Modifier.fillMaxWidth().height(50.dp).ponifyPressScale(startPairInteraction),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.QrCode2, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.ponify_auth_qr_start))
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PonifyQrCodeCanvas(
                                    content = activePair.qrUri,
                                    modifier = Modifier.size(200.dp),
                                )
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.ponify_auth_qr_code_title),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                    Text(
                                        text = activePair.pairCode,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp),
                                        ),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ContainedLoadingIndicator(Modifier.size(18.dp))
                                    Text(
                                        stringResource(Res.string.ponify_auth_qr_waiting),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = approveCode,
                        onValueChange = { raw ->
                            val parsed = parsePonifyPairUri(raw)
                            if (parsed != null) {
                                approveChallengeId = parsed.first
                                approveCode = parsed.second
                            } else {
                                approveCode = raw.uppercase().take(12)
                            }
                        },
                        label = { Text(stringResource(Res.string.ponify_auth_qr_approve_code)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = approveChallengeId,
                        onValueChange = { raw ->
                            val parsed = parsePonifyPairUri(raw)
                            if (parsed != null) {
                                approveChallengeId = parsed.first
                                approveCode = parsed.second
                            } else {
                                approveChallengeId = raw
                            }
                        },
                        label = { Text(stringResource(Res.string.ponify_auth_qr_approve_challenge)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val approveInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                isError = false
                                statusText = null
                                bridge.approvePairAuth(
                                    serverUrl = serverUrl.trim(),
                                    challengeId = approveChallengeId.trim(),
                                    pairCode = approveCode.trim(),
                                ).onSuccess {
                                    isError = false
                                    approveCode = ""
                                    approveChallengeId = ""
                                    statusText = getString(Res.string.ponify_auth_qr_approved)
                                }.onFailure { err ->
                                    isError = true
                                    statusText = getString(Res.string.ponify_auth_error_fmt, err.message ?: err::class.simpleName.orEmpty())
                                }
                                busy = false
                            }
                        },
                        enabled = !busy && approveCode.isNotBlank() && approveChallengeId.isNotBlank(),
                        interactionSource = approveInteraction,
                        modifier = Modifier.fillMaxWidth().height(50.dp).ponifyPressScale(approveInteraction),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.ponify_auth_qr_approve_btn))
                    }
                }
            }

            PonifyAuthTab.TOKEN -> {
                OutlinedTextField(
                    value = manualToken,
                    onValueChange = { manualToken = it },
                    label = { Text(stringResource(Res.string.ponify_server_token)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                val connectInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        scope.launch {
                            if (manualToken.isBlank()) {
                                isError = true
                                statusText = provideTokenText
                                return@launch
                            }
                            busy = true
                            val err = bridge.completeAuthLogin(serverUrl.trim(), deviceId.trim(), manualToken.trim())
                            if (err != null) {
                                isError = true
                                statusText = err.localized()
                            } else {
                                manualToken = ""
                                val syncMsg = runCatching {
                                    bridge.syncNow(
                                        runFetcher = autoDownload,
                                        writeM3u = platform.prefs().getBoolean("ponify_write_m3u", true),
                                    )
                                }.getOrNull()
                                isError = false
                                val okMsg = syncMsg?.localized() ?: getString(Res.string.ponify_auth_success)
                                statusText = okMsg
                                onAuthenticated(okMsg)
                            }
                            busy = false
                        }
                    },
                    enabled = !busy,
                    interactionSource = connectInteraction,
                    modifier = Modifier.fillMaxWidth().height(50.dp).ponifyPressScale(connectInteraction),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(Res.string.ponify_save_and_connect))
                }
            }
        }
            }
        }

        AnimatedVisibility(visible = statusText != null) {
            statusText?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isError) colors.errorContainer else colors.primaryContainer,
                    contentColor = if (isError) colors.onErrorContainer else colors.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(14.dp))
                }
            }
        }

        if (onSkip != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onSkip, enabled = !busy, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.ponify_later))
                }
            }
        }
        }
    }
}

/** Shows linked devices from the server with one-tap revocation. */
@Composable
internal fun PonifyLinkedDevicesCard(
    bridge: PonifyBridge,
    configured: Boolean,
    hasToken: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<PonifyLinkedDevice>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    val refresh: suspend () -> Unit = {
        if (configured && hasToken) {
            busy = true
            bridge.listLinkedDevices()
                .onSuccess { devices = it }
                .onFailure { notice = it.message ?: it::class.simpleName }
            busy = false
        }
    }

    LaunchedEffect(configured, hasToken) {
        if (configured && hasToken) refresh()
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Devices, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(Res.string.ponify_linked_devices),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { scope.launch { refresh() } }, enabled = !busy && configured && hasToken) {
                    Icon(Icons.Rounded.Refresh, stringResource(Res.string.ponify_linked_devices_refresh))
                }
            }

            if (busy && devices.isEmpty()) {
                ContainedLoadingIndicator(Modifier.size(24.dp).align(Alignment.CenterHorizontally))
            } else if (devices.isEmpty()) {
                Text(
                    stringResource(Res.string.ponify_linked_devices_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    devices.forEachIndexed { idx, dev ->
                        Surface(
                            shape = ponifyGroupedRowShape(idx, devices.size),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            dev.deviceName.ifBlank { dev.deviceId },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (dev.current) {
                                            PonifyPill(
                                                text = stringResource(Res.string.ponify_linked_device_current),
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                    Text(
                                        buildString {
                                            append(dev.platform)
                                            if (!dev.lastSeenAt.isNullOrBlank()) {
                                                append(" · ")
                                                append(dev.lastSeenAt)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (!dev.current && !dev.revoked) {
                                    val revokeInteraction = remember { MutableInteractionSource() }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                busy = true
                                                bridge.revokeLinkedDevice(dev.deviceId)
                                                    .onSuccess {
                                                        notice = getString(Res.string.ponify_linked_device_revoked)
                                                        refresh()
                                                    }
                                                    .onFailure { notice = it.message ?: it::class.simpleName }
                                                busy = false
                                            }
                                        },
                                        enabled = !busy,
                                        interactionSource = revokeInteraction,
                                        modifier = Modifier.height(50.dp).ponifyPressScale(revokeInteraction),
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(Res.string.ponify_linked_device_revoke))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            notice?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
