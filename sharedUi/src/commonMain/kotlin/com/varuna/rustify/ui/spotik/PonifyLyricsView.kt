package com.varuna.rustify.ui.spotik

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.varuna.rustify.ui.LocalAppServices
import com.varuna.rustify.ui.PlatformBackHandler
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.LocalFileLyrics
import com.varuna.rustify.bridge.TrackRef
import com.varuna.rustify.bridge.effectiveCoverUrl
import com.varuna.rustify.player.AudioPlayerState
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.ui.appFileOfUri
import com.varuna.rustify.ui.fullPath
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_close
import com.varuna.rustify.ui.resources.ponify_lyrics_unavailable
import com.varuna.rustify.ui.resources.ponify_next
import com.varuna.rustify.ui.resources.ponify_pause
import com.varuna.rustify.ui.resources.ponify_play
import com.varuna.rustify.ui.resources.ponify_previous
import com.varuna.rustify.ui.resources.ponify_unknown_artist
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Full-window atmospheric lyrics overlay rendered over [PonifyNowPlayingScreen].
 *
 * Displays synced LRC lines with active-line centering and tap-to-seek, plain text fallback,
 * or an empty state, alongside a compact header and bottom playback controls.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PonifyLyricsOverlay(
    visible: Boolean,
    track: FullTrack,
    state: AudioPlayerState,
    player: PlayerController,
    manifestTracks: List<PonifyTrackInfo>,
    onDismiss: () -> Unit,
    remoteSession: PonifyRemoteSession? = null,
    remoteTrackId: String? = null,
    onSeekOverride: ((Long) -> Unit)? = null,
    isRemote: Boolean = remoteSession != null,
    onRemoteCommand: ((command: String, payloadJson: String?) -> Unit)? = null,
) {
    val motionScheme = MaterialTheme.motionScheme
    PlatformBackHandler(enabled = visible) { onDismiss() }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motionScheme.defaultEffectsSpec()) + slideInVertically(motionScheme.slowSpatialSpec()) { it / 8 },
        exit = fadeOut(motionScheme.fastEffectsSpec()) + slideOutVertically(motionScheme.slowSpatialSpec()) { it / 10 },
        modifier = Modifier.fillMaxSize(),
    ) {
        val colors = MaterialTheme.colorScheme
        val bridge = LocalAppServices.current.ponifyBridge() ?: EmptyPonifyBridge

        val localLyrics = remember(track.id, visible, isRemote) {
            if (isRemote) null
            else track.id?.let { LocalFileLyrics.read(it) } ?: player.preloadedLyrics.value
        }
        val manifestTrack = remember(remoteTrackId, track.name, track.artists, manifestTracks) {
            remoteTrackId?.takeIf { it.isNotBlank() }?.let { tid ->
                manifestTracks.firstOrNull { it.id == tid }
            } ?: ponifyManifestTrackForLocal(track.name, track.artists.map { it.name }, manifestTracks)
        }
        var dbLyrics by remember(track.id, manifestTrack?.id, visible) { mutableStateOf(PonifyLyrics()) }
        val remotePosMs = if (isRemote && remoteSession != null) rememberInterpolatedRemotePositionMs(remoteSession) else 0L
        var lyricsPositionMs by remember(track.id) { mutableStateOf(player.state.value.positionMs) }

        LaunchedEffect(visible, track.id, manifestTrack?.id, isRemote) {
            if (!visible) {
                dbLyrics = PonifyLyrics()
                return@LaunchedEffect
            }
            val path = if (isRemote) null else track.id?.let { TrackRef.localUriOf(it) }?.let { appFileOfUri(it)?.fullPath }
            dbLyrics = runCatching { bridge.lyricsForTrack(manifestTrack?.id ?: remoteTrackId, path) }
                .getOrElse { PonifyLyrics() }
        }

        LaunchedEffect(visible, track.id, isRemote) {
            if (!visible || isRemote) return@LaunchedEffect
            while (true) {
                lyricsPositionMs = player.state.value.positionMs
                delay(200)
            }
        }

        val effectivePositionMs = if (isRemote && remoteSession != null) remotePosMs else lyricsPositionMs
        val effectiveIsPlaying = if (isRemote && remoteSession != null) remoteSession.state.isPlaying else state.isPlaying
        val effectiveDurationMs = if (isRemote && remoteSession != null) {
            (remoteSession.state.durationMs ?: manifestTrack?.durationMs ?: track.durationMs.toLong()).coerceAtLeast(1L)
        } else {
            if (state.durationMs > 0) state.durationMs else track.durationMs.toLong().coerceAtLeast(1L)
        }
        val display = remember(localLyrics, dbLyrics) { ponifyLyricsFor(localLyrics, dbLyrics) }
        val currentIndex = ponifyCurrentLrcLine(display.synced, effectivePositionMs)
        val coverUrl = remember(track.id, track.name, track.artists, manifestTracks) {
            ponifyCoverUrl(
                track.effectiveCoverUrl(),
                ponifyArtworkForLocalTrack(track.name, track.artists.map { it.name }, manifestTracks),
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            color = Color.Transparent,
            contentColor = colors.onSurface,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                colors.primaryContainer.copy(alpha = 0.55f),
                                colors.surfaceContainerLow,
                                colors.surface,
                            ),
                        ),
                    ),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LyricsTopBar(
                        track = track,
                        coverUrl = coverUrl,
                        onDismiss = onDismiss,
                    )

                    LyricsStage(
                        display = display,
                        currentIndex = currentIndex,
                        onSeek = { pos ->
                            if (isRemote) onSeekOverride?.invoke(pos)
                            else onSeekOverride?.invoke(pos) ?: player.seekTo(pos)
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )

                    LyricsBottomControls(
                        track = track,
                        positionMs = effectivePositionMs,
                        durationMs = effectiveDurationMs,
                        isPlaying = effectiveIsPlaying,
                        player = player,
                        isRemote = isRemote,
                        onRemoteCommand = onRemoteCommand,
                        onSeekOverride = onSeekOverride,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsTopBar(
    track: FullTrack,
    coverUrl: String?,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val artistText = track.artists.joinToString(", ") { it.name }
        .ifBlank { stringResource(Res.string.ponify_unknown_artist) }

    Row(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PonifyCover(url = coverUrl, size = 44.dp, corner = 10.dp)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleMediumEmphasized,
                lineHeight = 20.sp,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artistText,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 16.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onDismiss,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = colors.surfaceContainerHighest.copy(alpha = 0.55f),
                contentColor = colors.onSurface,
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(Res.string.ponify_close),
            )
        }
    }
}

@Composable
private fun LyricsStage(
    display: PonifyLyricsDisplay,
    currentIndex: Int,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    if (display.isEmpty) {
        Box(modifier = modifier.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.widthIn(max = 440.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(56.dp),
                )
                Text(
                    text = stringResource(Res.string.ponify_lyrics_unavailable),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val wide = maxWidth >= 600.dp
        val viewportHeightPx = with(density) { maxHeight.roundToPx() }
        val edgeFadeModifier = Modifier.verticalEdgeFade()

        if (display.synced.isNotEmpty()) {
            val listState = rememberLazyListState()
            val halfPad = (maxHeight / 2 - 36.dp).coerceAtLeast(32.dp)
            val halfPadPx = with(density) { halfPad.roundToPx() }
            val estimatedHalfLinePx = with(density) { 28.dp.roundToPx() }

            LaunchedEffect(currentIndex, display.synced, viewportHeightPx) {
                if (viewportHeightPx <= 0) return@LaunchedEffect
                if (currentIndex < 0) {
                    listState.animateScrollToItem(index = 0, scrollOffset = 0)
                } else {
                    val halfLinePx = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == currentIndex }
                        ?.size?.div(2)
                        ?: estimatedHalfLinePx
                    val targetTopInViewport = viewportHeightPx / 2 - halfLinePx
                    val scrollOffset = halfPadPx - targetTopInViewport
                    listState.animateScrollToItem(
                        index = currentIndex,
                        scrollOffset = scrollOffset,
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .then(edgeFadeModifier),
                contentPadding = PaddingValues(
                    top = halfPad,
                    bottom = halfPad,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(
                    items = display.synced,
                    key = { index, line -> "${line.timeMs}-$index" },
                ) { index, line ->
                    SyncedLyricLine(
                        text = line.text,
                        isActive = index == currentIndex,
                        isPast = currentIndex >= 0 && index < currentIndex,
                        wide = wide,
                        onClick = { onSeek(line.timeMs) },
                    )
                }
            }
        } else {
            val plain = display.plain.orEmpty()
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .then(edgeFadeModifier)
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 24.dp, vertical = 40.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                plain.lines().forEach { line ->
                    if (line.isBlank()) {
                        Spacer(Modifier.height(10.dp))
                    } else {
                        Text(
                            text = line,
                            fontSize = if (wide) 22.sp else 20.sp,
                            lineHeight = if (wide) 34.sp else 32.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface.copy(alpha = 0.9f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SyncedLyricLine(
    text: String,
    isActive: Boolean,
    isPast: Boolean,
    wide: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val targetColor = when {
        isActive -> colors.onSurface
        isPast -> colors.onSurface.copy(alpha = 0.38f)
        else -> colors.onSurface.copy(alpha = 0.58f)
    }
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = motionScheme.defaultEffectsSpec(),
        label = "lyricColor",
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isActive) 1.0f else 0.93f,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "lyricScale",
    )

    val fontSize = if (wide) 28.sp else 23.sp
    val lineHeight = if (wide) 38.sp else 32.sp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Bold,
            color = animatedColor,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsBottomControls(
    track: FullTrack,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    player: PlayerController,
    isRemote: Boolean = false,
    onRemoteCommand: ((command: String, payloadJson: String?) -> Unit)? = null,
    onSeekOverride: ((Long) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val duration = durationMs.coerceAtLeast(1L)
    var draggingMs by remember(track.id, isRemote) { mutableStateOf<Long?>(null) }
    val shownPosition = (draggingMs ?: positionMs).coerceIn(0L, duration)

    Column(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Slider(
            value = (shownPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
            onValueChange = { fraction ->
                draggingMs = (fraction * duration).toLong().coerceIn(0L, duration)
            },
            onValueChangeFinished = {
                draggingMs?.let { pos ->
                    if (isRemote) onSeekOverride?.invoke(pos)
                    else onSeekOverride?.invoke(pos) ?: player.seekTo(pos)
                }
                draggingMs = null
            },
            colors = SliderDefaults.colors(
                thumbColor = colors.onSurface,
                activeTrackColor = colors.onSurface,
                inactiveTrackColor = colors.onSurface.copy(alpha = 0.22f),
            ),
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatPonifyDuration(shownPosition),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant,
            )
            Text(
                text = formatPonifyDuration(duration),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (isRemote) onRemoteCommand?.invoke("prev", null)
                    else player.skipToPrevious()
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(Res.string.ponify_previous),
                    tint = colors.onSurface,
                    modifier = Modifier.size(30.dp),
                )
            }

            Spacer(Modifier.size(16.dp))

            val playCorner by animateDpAsState(
                targetValue = if (isPlaying) 18.dp else 27.dp,
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "lyricsPlayCorner",
            )
            FilledIconButton(
                onClick = {
                    if (isRemote) onRemoteCommand?.invoke("toggle", null)
                    else player.togglePlayPause()
                },
                modifier = Modifier.size(54.dp),
                shape = RoundedCornerShape(playCorner),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colors.onSurface,
                    contentColor = colors.surface,
                ),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) {
                        stringResource(Res.string.ponify_pause)
                    } else {
                        stringResource(Res.string.ponify_play)
                    },
                    modifier = Modifier.size(30.dp),
                )
            }

            Spacer(Modifier.size(16.dp))

            IconButton(
                onClick = {
                    if (isRemote) onRemoteCommand?.invoke("next", null)
                    else player.skipToNext()
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(Res.string.ponify_next),
                    tint = colors.onSurface,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

private fun Modifier.verticalEdgeFade(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fadePx = (48.dp.toPx()).coerceAtMost(size.height * 0.25f)
        if (fadePx > 0f && size.height > fadePx * 2f) {
            val topFraction = (fadePx / size.height).coerceIn(0f, 0.45f)
            val bottomFraction = (1f - topFraction).coerceIn(0.55f, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    topFraction to Color.Black,
                    bottomFraction to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }
