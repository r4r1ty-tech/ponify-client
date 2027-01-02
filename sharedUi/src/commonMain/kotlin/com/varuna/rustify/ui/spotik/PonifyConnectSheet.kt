@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_close
import com.varuna.rustify.ui.resources.ponify_connect_account_not_signed_in
import com.varuna.rustify.ui.resources.ponify_connect_account_title
import com.varuna.rustify.ui.resources.ponify_connect_active
import com.varuna.rustify.ui.resources.ponify_connect_auth_error_action
import com.varuna.rustify.ui.resources.ponify_connect_brand
import com.varuna.rustify.ui.resources.ponify_connect_id_fmt
import com.varuna.rustify.ui.resources.ponify_connect_missing_body
import com.varuna.rustify.ui.resources.ponify_connect_missing_download
import com.varuna.rustify.ui.resources.ponify_connect_missing_later
import com.varuna.rustify.ui.resources.ponify_connect_missing_title
import com.varuna.rustify.ui.resources.ponify_connect_no_devices
import com.varuna.rustify.ui.resources.ponify_connect_push_error
import com.varuna.rustify.ui.resources.ponify_connect_push_idle
import com.varuna.rustify.ui.resources.ponify_connect_push_registered
import com.varuna.rustify.ui.resources.ponify_connect_sheet_title
import com.varuna.rustify.ui.resources.ponify_connect_status_offline
import com.varuna.rustify.ui.resources.ponify_connect_status_online
import com.varuna.rustify.ui.resources.ponify_connect_status_sleeping
import com.varuna.rustify.ui.resources.ponify_connect_transfer
import com.varuna.rustify.ui.resources.ponify_next
import com.varuna.rustify.ui.resources.ponify_pause
import com.varuna.rustify.ui.resources.ponify_play
import com.varuna.rustify.ui.resources.ponify_previous
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val ConnectOnlineColor = Color(0xFF2ECC71)
private val ConnectSleepingColor = Color(0xFFF39C12)

internal fun ponifyConnectDotColor(
    devices: List<PonifyConnectDevice>,
    activeId: String?,
    outlineColor: Color,
): Color {
    val activeDevice = devices.firstOrNull { it.deviceId == activeId } ?: devices.firstOrNull { it.isActive }
    val hasOnline = devices.any { it.status.equals("online", ignoreCase = true) }
    val hasSleeping = devices.any { it.status.equals("sleeping", ignoreCase = true) }
    return when {
        activeDevice?.status.equals("online", ignoreCase = true) || hasOnline -> ConnectOnlineColor
        activeDevice?.status.equals("sleeping", ignoreCase = true) || hasSleeping -> ConnectSleepingColor
        else -> outlineColor
    }
}

/** Non-clickable Connect device icon with online/sleeping/offline status dot (for clickable parent rows). */
@Composable
internal fun PonifyConnectIconGlyph(
    bridge: PonifyBridge,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 36.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val devices by bridge.connectDevices.collectAsState()
    val activeId by bridge.activeConnectDeviceId.collectAsState()
    val colors = MaterialTheme.colorScheme
    val dotColor = ponifyConnectDotColor(devices, activeId, colors.outline)
    Box(modifier = modifier.size(buttonSize)) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Devices,
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(if (buttonSize <= 36.dp) 18.dp else 20.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 5.dp, end = 5.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
    }
}

/** Compact tonal icon button for **Ponify Connect** with an online/sleeping/offline status dot. */
@Composable
internal fun PonifyConnectIconButton(
    bridge: PonifyBridge,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val devices by bridge.connectDevices.collectAsState()
    val activeId by bridge.activeConnectDeviceId.collectAsState()
    val colors = MaterialTheme.colorScheme
    val dotColor = ponifyConnectDotColor(devices, activeId, colors.outline)
    Box(modifier = modifier.size(buttonSize)) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = Modifier.size(buttonSize),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = colors.onSurface,
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.Devices,
                contentDescription = stringResource(Res.string.ponify_connect_brand),
                modifier = Modifier.size(if (buttonSize <= 36.dp) 18.dp else 20.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 5.dp, end = 5.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
    }
}

/** Compact player button displaying **Ponify Connect** and active device status indicator. */
@Composable
internal fun PonifyConnectButton(
    bridge: PonifyBridge,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val devices by bridge.connectDevices.collectAsState()
    val activeId by bridge.activeConnectDeviceId.collectAsState()
    val activeDevice = devices.firstOrNull { it.deviceId == activeId } ?: devices.firstOrNull { it.isActive }
    val dotColor = ponifyConnectDotColor(devices, activeId, MaterialTheme.colorScheme.outline)
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        shapes = ButtonDefaults.shapes(),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.Devices, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = activeDevice?.deviceName?.takeIf { it.isNotBlank() && !activeDevice.current }
                ?: stringResource(Res.string.ponify_connect_brand),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Device picker & remote control sheet for **Ponify Connect**. */
@Composable
internal fun PonifyConnectSheet(
    bridge: PonifyBridge,
    onDismiss: () -> Unit,
    status: PonifySyncStatus = PonifySyncStatus(),
    onOpenSync: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val devices by bridge.connectDevices.collectAsState()
    val activeId by bridge.activeConnectDeviceId.collectAsState()
    val remoteState by bridge.remotePlaybackState.collectAsState()
    val pushStatus by bridge.unifiedPushStatus.collectAsState()
    val connectAuthError by bridge.connectAuthError.collectAsState()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(Unit) {
        bridge.refreshConnectDevices()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 300.dp, max = 520.dp)
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Devices, null, tint = colors.primary)
                    Text(
                        text = stringResource(Res.string.ponify_connect_sheet_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { scope.launch { bridge.refreshConnectDevices() } }) {
                        Icon(Icons.Rounded.Refresh, null)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, stringResource(Res.string.ponify_close))
                    }
                }

                if (status.accountDisplayName.isNotBlank() || status.accountUserId.isNotBlank() || status.configured) {
                    val shortId = status.accountUserId.trim().let { if (it.length > 12) it.take(12) else it }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = colors.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = status.accountDisplayName.ifBlank {
                                        if (status.hasToken) stringResource(Res.string.ponify_connect_account_title)
                                        else stringResource(Res.string.ponify_connect_account_not_signed_in)
                                    },
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (shortId.isNotBlank()) {
                                    Text(
                                        text = stringResource(Res.string.ponify_connect_id_fmt, shortId),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                connectAuthError?.takeIf { it.isNotBlank() }?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.errorContainer,
                        contentColor = colors.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, null, modifier = Modifier.size(20.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (onOpenSync != null) {
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onOpenSync()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.error,
                                        contentColor = colors.onError,
                                    ),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(Res.string.ponify_connect_auth_error_action))
                                }
                            }
                        }
                    }
                }

                when (pushStatus) {
                    PonifyPushStatus.REGISTERED -> PonifyPill(
                        text = stringResource(Res.string.ponify_connect_push_registered),
                        containerColor = ConnectOnlineColor.copy(alpha = 0.16f),
                        contentColor = ConnectOnlineColor,
                    )
                    PonifyPushStatus.IDLE -> PonifyPill(
                        text = stringResource(Res.string.ponify_connect_push_idle),
                        containerColor = colors.surfaceContainerHighest,
                        contentColor = colors.onSurfaceVariant,
                    )
                    PonifyPushStatus.ERROR -> PonifyPill(
                        text = stringResource(Res.string.ponify_connect_push_error),
                        containerColor = colors.errorContainer,
                        contentColor = colors.onErrorContainer,
                    )
                    PonifyPushStatus.UNAVAILABLE -> Unit
                }

                if (devices.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(Res.string.ponify_connect_no_devices),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(devices, key = { _, d -> d.deviceId }) { idx, dev ->
                            val statusLower = dev.status.lowercase()
                            val isOnline = statusLower == "online"
                            val isSleeping = statusLower == "sleeping"
                            val isActive = dev.isActive || dev.deviceId == activeId
                            val icon = if (dev.platform.contains("android", ignoreCase = true) ||
                                dev.platform.contains("ios", ignoreCase = true)
                            ) Icons.Rounded.PhoneAndroid else Icons.Rounded.Computer
                            val statusLabel = when {
                                isOnline -> stringResource(Res.string.ponify_connect_status_online)
                                isSleeping -> stringResource(Res.string.ponify_connect_status_sleeping)
                                else -> stringResource(Res.string.ponify_connect_status_offline)
                            }
                            val statusColor = when {
                                isOnline -> ConnectOnlineColor
                                isSleeping -> ConnectSleepingColor
                                else -> colors.outline
                            }
                            Surface(
                                shape = ponifyGroupedRowShape(idx, devices.size, isActive),
                                color = if (isActive) colors.secondaryContainer else colors.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (isOnline || isSleeping || isActive) 1f else 0.58f),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box {
                                        Icon(icon, null, modifier = Modifier.size(28.dp), tint = if (isActive) colors.onSecondaryContainer else colors.onSurface)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(statusColor),
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = dev.deviceName.ifBlank { dev.deviceId },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (isSleeping) {
                                                Icon(Icons.Rounded.Bedtime, null, modifier = Modifier.size(14.dp), tint = ConnectSleepingColor)
                                            }
                                            Text(
                                                text = statusLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isSleeping) ConnectSleepingColor else colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (isActive) {
                                        PonifyPill(
                                            text = stringResource(Res.string.ponify_connect_active),
                                            containerColor = colors.primaryContainer,
                                            contentColor = colors.onPrimaryContainer,
                                        )
                                    } else if (isOnline || isSleeping) {
                                        FilledTonalButton(
                                            onClick = { scope.launch { bridge.transferPlaybackTo(dev.deviceId) } },
                                            shapes = ButtonDefaults.shapes(),
                                        ) {
                                            Text(stringResource(Res.string.ponify_connect_transfer))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Remote playback control strip for a selected remote active device.
                val remoteTarget = devices.firstOrNull { !it.current && (it.isActive || it.deviceId == activeId) }
                if (remoteTarget != null) {
                    val isRemotePlaying = remoteState?.isPlaying ?: remoteTarget.playbackState?.isPlaying ?: false
                    val remoteTitle = remoteState?.title ?: remoteTarget.playbackState?.title
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.primaryContainer.copy(alpha = 0.72f),
                        contentColor = colors.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!remoteTitle.isNullOrBlank()) {
                                Text(
                                    text = remoteTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { scope.launch { bridge.sendRemoteCommand(remoteTarget.deviceId, "prev") } }) {
                                    Icon(Icons.Rounded.SkipPrevious, stringResource(Res.string.ponify_previous))
                                }
                                FilledIconButton(
                                    onClick = { scope.launch { bridge.sendRemoteCommand(remoteTarget.deviceId, "toggle") } },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(
                                        if (isRemotePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        if (isRemotePlaying) stringResource(Res.string.ponify_pause) else stringResource(Res.string.ponify_play),
                                    )
                                }
                                IconButton(onClick = { scope.launch { bridge.sendRemoteCommand(remoteTarget.deviceId, "next") } }) {
                                    Icon(Icons.Rounded.SkipNext, stringResource(Res.string.ponify_next))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog shown on both devices when the target device did not have a transferred track locally.
 * Offers one-tap **Download** or **Not now**.
 */
@Composable
internal fun PonifyMissingTrackDialog(
    prompt: PonifyMissingTrackPrompt,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.ponify_connect_missing_title)) },
        text = {
            Text(
                stringResource(
                    Res.string.ponify_connect_missing_body,
                    prompt.title,
                    prompt.deviceName,
                ),
            )
        },
        confirmButton = {
            Button(onClick = onDownload, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.ponify_connect_missing_download))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.ponify_connect_missing_later))
            }
        },
    )
}
