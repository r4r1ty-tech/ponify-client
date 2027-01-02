@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
package com.varuna.rustify.ui.spotik

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.varuna.rustify.ui.AppPlatform
import com.varuna.rustify.ui.PlatformBackHandler
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_back
import com.varuna.rustify.ui.resources.ponify_logo
import com.varuna.rustify.ui.resources.ponify_onboarding_auth_done_badge
import com.varuna.rustify.ui.resources.ponify_onboarding_continue_next
import com.varuna.rustify.ui.resources.ponify_onboarding_continue_without_server
import com.varuna.rustify.ui.resources.ponify_onboarding_feature_connect
import com.varuna.rustify.ui.resources.ponify_onboarding_feature_playlists
import com.varuna.rustify.ui.resources.ponify_onboarding_feature_sync
import com.varuna.rustify.ui.resources.ponify_onboarding_import_subtitle
import com.varuna.rustify.ui.resources.ponify_onboarding_import_title
import com.varuna.rustify.ui.resources.ponify_onboarding_imported_count_fmt
import com.varuna.rustify.ui.resources.ponify_onboarding_open_app
import com.varuna.rustify.ui.resources.ponify_onboarding_sign_in_subtitle
import com.varuna.rustify.ui.resources.ponify_onboarding_sign_in_title
import com.varuna.rustify.ui.resources.ponify_onboarding_skip
import com.varuna.rustify.ui.resources.ponify_onboarding_skip_and_open
import com.varuna.rustify.ui.resources.ponify_onboarding_step_fmt
import com.varuna.rustify.ui.resources.ponify_welcome
import com.varuna.rustify.ui.theme.SpotikShapeCache
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Full-screen two-step M3E onboarding wizard:
 * - Step 1: Sign in to Ponify server (Telegram / QR / Token) or continue offline
 * - Step 2: Transfer playlists from Spotify / Deezer / Yandex Music / CSV / Text
 */
@Composable
internal fun PonifyOnboardingScreen(
    status: PonifySyncStatus,
    bridge: PonifyBridge,
    platform: AppPlatform,
    onSkip: () -> Unit,
    onCompleted: () -> Unit,
    onAuthSuccess: () -> Unit = {},
    onPlaylistImported: (PonifyPlaylistInfo) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val prefs = platform.prefs()
    val defaultDeviceId = remember(prefs) { PonifyDeviceIdentity.defaultDeviceId(prefs) }

    var step by remember { mutableIntStateOf(0) }
    var serverUrl by remember(status.serverUrl) {
        mutableStateOf(status.serverUrl.ifBlank { "https://player.r4r1ty.fun" })
    }
    var deviceId by remember(status.deviceId, defaultDeviceId) {
        mutableStateOf(status.deviceId.ifBlank { defaultDeviceId })
    }
    val autoDownload = remember(prefs) { prefs.getBoolean("ponify_auto_download", false) }
    var authCompleted by remember(status.configured, status.hasToken) {
        mutableStateOf(status.configured && status.hasToken)
    }
    var authNotice by remember { mutableStateOf<String?>(null) }
    var importedCount by remember { mutableIntStateOf(0) }

    PlatformBackHandler(enabled = true) {
        if (step > 0) step -= 1 else onSkip()
    }

    Surface(
        color = colors.surface,
        contentColor = colors.onSurface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar: brand | step capsules | Skip
            PonifyOnboardingTopBar(
                step = step,
                totalSteps = 2,
                onSkip = onSkip,
            )

            // Main step content
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState >= initialState
                    val enter = fadeIn(motionScheme.defaultEffectsSpec()) +
                        slideInHorizontally(motionScheme.defaultSpatialSpec()) { width ->
                            if (forward) width / 8 else -width / 8
                        }
                    val exit = fadeOut(motionScheme.fastEffectsSpec()) +
                        slideOutHorizontally(motionScheme.fastSpatialSpec()) { width ->
                            if (forward) -width / 12 else width / 12
                        }
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "onboardingStep",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { currentStep ->
                when (currentStep) {
                    0 -> PonifyOnboardingAuthStep(
                        bridge = bridge,
                        platform = platform,
                        serverUrl = serverUrl,
                        onServerUrlChange = { serverUrl = it },
                        deviceId = deviceId,
                        onDeviceIdChange = { deviceId = it },
                        autoDownload = autoDownload,
                        authCompleted = authCompleted,
                        authNotice = authNotice,
                        onAuthenticated = { notice ->
                            authCompleted = true
                            authNotice = notice
                            onAuthSuccess()
                            step = 1
                        },
                        onContinue = { step = 1 },
                    )
                    else -> PonifyOnboardingImportStep(
                        bridge = bridge,
                        importedCount = importedCount,
                        onBack = { step = 0 },
                        onFinish = onCompleted,
                        onImported = { playlist ->
                            importedCount += 1
                            onPlaylistImported(playlist)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PonifyOnboardingTopBar(
    step: Int,
    totalSteps: Int,
    onSkip: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Left: logo + brand
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.ponify_logo),
                contentDescription = "Ponify",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Ponify",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = colors.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }

        // Center: step capsules + tabular counter
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(totalSteps) { index ->
                    val active = index == step
                    val capsuleWidth by animateDpAsState(
                        targetValue = if (active) 28.dp else 10.dp,
                        animationSpec = motionScheme.fastSpatialSpec(),
                        label = "stepCapsuleWidth",
                    )
                    val capsuleColor by animateColorAsState(
                        targetValue = if (active) colors.primary else colors.surfaceContainerHighest,
                        animationSpec = motionScheme.fastEffectsSpec(),
                        label = "stepCapsuleColor",
                    )
                    Box(
                        modifier = Modifier
                            .width(capsuleWidth)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(capsuleColor),
                    )
                }
            }
            Text(
                text = stringResource(Res.string.ponify_onboarding_step_fmt, step + 1, totalSteps),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }

        // Right: Skip
        TextButton(
            onClick = onSkip,
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(
                text = stringResource(Res.string.ponify_onboarding_skip),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun PonifyOnboardingAuthStep(
    bridge: PonifyBridge,
    platform: AppPlatform,
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    deviceId: String,
    onDeviceIdChange: (String) -> Unit,
    autoDownload: Boolean,
    authCompleted: Boolean,
    authNotice: String?,
    onAuthenticated: suspend (String) -> Unit,
    onContinue: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthDp = with(density) { constraints.maxWidth.toDp().value }
        val isWide = widthDp >= 860f

        if (isWide) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left brand block
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(SpotikShapeCache.softBurst)
                                    .background(colors.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                            Text(
                                text = stringResource(Res.string.ponify_welcome),
                                style = MaterialTheme.typography.displaySmallEmphasized,
                                color = colors.onSurface,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                PonifyOnboardingFeatureRow(
                                    icon = Icons.Rounded.Sync,
                                    text = stringResource(Res.string.ponify_onboarding_feature_sync),
                                )
                                PonifyOnboardingFeatureRow(
                                    icon = Icons.Rounded.Devices,
                                    text = stringResource(Res.string.ponify_onboarding_feature_connect),
                                )
                                PonifyOnboardingFeatureRow(
                                    icon = Icons.Rounded.QueueMusic,
                                    text = stringResource(Res.string.ponify_onboarding_feature_playlists),
                                )
                            }
                        }

                        // Right auth card
                        Column(
                            modifier = Modifier.weight(1f).widthIn(max = 480.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AnimatedVisibility(
                                visible = authCompleted,
                                enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
                                exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
                            ) {
                                PonifyOnboardingAuthSuccessBadge(notice = authNotice)
                            }
                            PonifyAuthTabsCard(
                                bridge = bridge,
                                platform = platform,
                                serverUrl = serverUrl,
                                onServerUrlChange = onServerUrlChange,
                                deviceId = deviceId,
                                onDeviceIdChange = onDeviceIdChange,
                                autoDownload = autoDownload,
                                onAuthenticated = onAuthenticated,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (authCompleted) {
                            Button(
                                onClick = onContinue,
                                modifier = Modifier.height(50.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(Res.string.ponify_onboarding_continue_next))
                            }
                        } else {
                            OutlinedButton(
                                onClick = onContinue,
                                modifier = Modifier.height(50.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(Res.string.ponify_onboarding_continue_without_server))
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(SpotikShapeCache.softBurst)
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(Res.string.ponify_onboarding_sign_in_title),
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(Res.string.ponify_onboarding_sign_in_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                item {
                    AnimatedVisibility(
                        visible = authCompleted,
                        enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
                    ) {
                        PonifyOnboardingAuthSuccessBadge(
                            notice = authNotice,
                            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                        )
                    }
                }

                item {
                    PonifyAuthTabsCard(
                        bridge = bridge,
                        platform = platform,
                        serverUrl = serverUrl,
                        onServerUrlChange = onServerUrlChange,
                        deviceId = deviceId,
                        onDeviceIdChange = onDeviceIdChange,
                        autoDownload = autoDownload,
                        onAuthenticated = onAuthenticated,
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    )
                }

                item {
                    Box(
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(bottom = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (authCompleted) {
                            Button(
                                onClick = onContinue,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(Res.string.ponify_onboarding_continue_next))
                            }
                        } else {
                            OutlinedButton(
                                onClick = onContinue,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(Res.string.ponify_onboarding_continue_without_server))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PonifyOnboardingFeatureRow(
    icon: ImageVector,
    text: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            modifier = Modifier.size(38.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PonifyOnboardingAuthSuccessBadge(
    notice: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = notice?.takeIf { it.isNotBlank() }
                    ?: stringResource(Res.string.ponify_onboarding_auth_done_badge),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PonifyOnboardingImportStep(
    bridge: PonifyBridge,
    importedCount: Int,
    onBack: () -> Unit,
    onFinish: () -> Unit,
    onImported: (PonifyPlaylistInfo) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.ponify_onboarding_import_title),
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = colors.onSurface,
                    )
                    Text(
                        text = stringResource(Res.string.ponify_onboarding_import_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    if (importedCount > 0) {
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = CircleShape,
                            color = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ) {
                            Text(
                                text = stringResource(Res.string.ponify_onboarding_imported_count_fmt, importedCount),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            item {
                PonifyImportPlaylistContent(
                    bridge = bridge,
                    showInlineSuccess = true,
                    onImported = onImported,
                    onDone = onFinish,
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                )
            }
        }

        // Pinned bottom navigation bar
        Surface(
            color = colors.surfaceContainerLow,
            contentColor = colors.onSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = onBack,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(Res.string.ponify_back))
                    }
                    Button(
                        onClick = onFinish,
                        modifier = Modifier.height(50.dp),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            text = stringResource(
                                if (importedCount > 0) {
                                    Res.string.ponify_onboarding_open_app
                                } else {
                                    Res.string.ponify_onboarding_skip_and_open
                                },
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
