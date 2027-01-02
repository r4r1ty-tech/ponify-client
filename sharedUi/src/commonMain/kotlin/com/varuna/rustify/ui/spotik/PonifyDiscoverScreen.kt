@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
package com.varuna.rustify.ui.spotik

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.varuna.rustify.ui.LocalAppPlatform
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_discover
import com.varuna.rustify.ui.resources.ponify_discover_add
import com.varuna.rustify.ui.resources.ponify_discover_add_album
import com.varuna.rustify.ui.resources.ponify_discover_add_and_download
import com.varuna.rustify.ui.resources.ponify_discover_added_album_toast_fmt
import com.varuna.rustify.ui.resources.ponify_discover_added_toast_fmt
import com.varuna.rustify.ui.resources.ponify_discover_discography
import com.varuna.rustify.ui.resources.ponify_discover_empty_body
import com.varuna.rustify.ui.resources.ponify_discover_empty_title
import com.varuna.rustify.ui.resources.ponify_discover_filter_albums
import com.varuna.rustify.ui.resources.ponify_discover_filter_all
import com.varuna.rustify.ui.resources.ponify_discover_filter_artists
import com.varuna.rustify.ui.resources.ponify_discover_filter_tracks
import com.varuna.rustify.ui.resources.ponify_discover_follow
import com.varuna.rustify.ui.resources.ponify_discover_following
import com.varuna.rustify.ui.resources.ponify_discover_following_state
import com.varuna.rustify.ui.resources.ponify_discover_in_library
import com.varuna.rustify.ui.resources.ponify_discover_in_library_ratio_fmt
import com.varuna.rustify.ui.resources.ponify_discover_missing_albums
import com.varuna.rustify.ui.resources.ponify_discover_new_releases
import com.varuna.rustify.ui.resources.ponify_discover_not_configured_body
import com.varuna.rustify.ui.resources.ponify_discover_not_configured_title
import com.varuna.rustify.ui.resources.ponify_discover_offline_banner
import com.varuna.rustify.ui.resources.ponify_discover_open_settings
import com.varuna.rustify.ui.resources.ponify_discover_reason_fmt
import com.varuna.rustify.ui.resources.ponify_discover_refresh
import com.varuna.rustify.ui.resources.ponify_discover_related
import com.varuna.rustify.ui.resources.ponify_discover_search_empty_body
import com.varuna.rustify.ui.resources.ponify_discover_search_empty_title
import com.varuna.rustify.ui.resources.ponify_discover_search_placeholder
import com.varuna.rustify.ui.resources.ponify_discover_similar_artists
import com.varuna.rustify.ui.resources.ponify_discover_top_tracks
import com.varuna.rustify.ui.resources.ponify_discover_tracks_count_fmt
import com.varuna.rustify.ui.resources.ponify_discover_type_album
import com.varuna.rustify.ui.resources.ponify_discover_type_compilation
import com.varuna.rustify.ui.resources.ponify_discover_type_ep
import com.varuna.rustify.ui.resources.ponify_discover_type_single
import com.varuna.rustify.ui.theme.SpotikShapeCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

const val PONIFY_DISCOVER_FEED_CACHE_KEY = "ponify_discover_feed_cache_v1"

private val discoverCacheJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private enum class DiscoverSearchFilter(val apiType: String) {
    ALL("all"),
    ALBUMS("album"),
    TRACKS("track"),
    ARTISTS("artist"),
}

private fun decodeCachedFeed(raw: String?): PonifyDiscoverFeed? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    return runCatching {
        discoverCacheJson.decodeFromString(PonifyDiscoverFeed.serializer(), text)
    }.getOrNull()
}

private fun encodeCachedFeed(feed: PonifyDiscoverFeed): String? =
    runCatching {
        discoverCacheJson.encodeToString(PonifyDiscoverFeed.serializer(), feed)
    }.getOrNull()

private fun discoverTrackUiKey(track: PonifyDiscoverTrack): String =
    "${track.provider}:${track.externalId}:${track.title}:${track.artists.firstOrNull().orEmpty()}"

internal fun normalizeDiscoverArtistKey(raw: String): String {
    val sb = StringBuilder(raw.length)
    var lastSpace = true
    for (ch in raw.trim().lowercase()) {
        if (ch.isLetterOrDigit()) {
            sb.append(ch)
            lastSpace = false
        } else if (!lastSpace) {
            sb.append(' ')
            lastSpace = true
        }
    }
    return sb.toString().trim()
}

private fun discoverArtistUiKey(provider: String, externalId: String, name: String, artistKey: String): String =
    normalizeDiscoverArtistKey(artistKey.ifBlank { name }).ifBlank { "$provider:$externalId" }

@Composable
private fun discoverRecordTypeLabel(recordType: String?): String? = when (recordType?.trim()?.lowercase()) {
    "album" -> stringResource(Res.string.ponify_discover_type_album)
    "single" -> stringResource(Res.string.ponify_discover_type_single)
    "ep" -> stringResource(Res.string.ponify_discover_type_ep)
    "compilation" -> stringResource(Res.string.ponify_discover_type_compilation)
    else -> null
}

@Composable
private fun DiscoverArtwork(
    url: String?,
    size: Dp,
    shape: RoundedCornerShape,
    isArtist: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(colors.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isArtist) Icons.Rounded.Person else Icons.Rounded.Album,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(size * 0.4f),
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun DiscoverOfflineBanner(
    visible: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
        exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurfaceVariant,
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(Res.string.ponify_discover_offline_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onRetry, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(Res.string.ponify_discover_refresh),
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh
    val content = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun DiscoverAlbumCarouselCard(
    album: PonifyDiscoverAlbumSummary,
    showLibraryProgress: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val typeLabel = discoverRecordTypeLabel(album.recordType)
    val metaLine = buildString {
        if (!typeLabel.isNullOrBlank()) append(typeLabel)
        val date = album.releaseDate?.take(10).orEmpty()
        if (date.isNotEmpty()) {
            if (isNotEmpty()) append(" · ")
            append(date)
        }
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier
            .width(172.dp)
            .ponifyPressScale(interactionSource)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DiscoverArtwork(
                url = album.artworkUrl,
                size = 152.dp,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showLibraryProgress && album.trackCount > 0) {
                    val fraction = (album.inLibraryCount.toFloat() / album.trackCount.toFloat()).coerceIn(0f, 1f)
                    Spacer(Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = colors.primary,
                        trackColor = colors.surfaceContainerHighest,
                    )
                    Text(
                        text = stringResource(
                            Res.string.ponify_discover_in_library_ratio_fmt,
                            album.inLibraryCount,
                            album.trackCount,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (metaLine.isNotEmpty()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverTrackGroupedRow(
    track: PonifyDiscoverTrack,
    index: Int,
    count: Int,
    added: Boolean,
    busy: Boolean,
    showTrackNo: Boolean = false,
    onAdd: () -> Unit,
    onDownload: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = ponifyGroupedRowShape(index, count)
    Surface(
        shape = shape,
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showTrackNo) {
                Box(
                    modifier = Modifier.width(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (track.trackNo > 0) track.trackNo.toString() else "${index + 1}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            } else {
                DiscoverArtwork(
                    url = track.artworkUrl,
                    size = 44.dp,
                    shape = RoundedCornerShape(10.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = buildString {
                    val artistLine = track.artists.joinToString(", ")
                    if (artistLine.isNotEmpty()) append(artistLine)
                    if (track.durationMs > 0L) {
                        if (isNotEmpty()) append(" · ")
                        append(formatPonifyDuration(track.durationMs))
                    }
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
            } else if (added) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(Res.string.ponify_discover_in_library),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalIconButton(
                        onClick = onAdd,
                        modifier = Modifier.size(36.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(Res.string.ponify_discover_add),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onDownload,
                        modifier = Modifier.size(36.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = stringResource(Res.string.ponify_discover_add_and_download),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverArtistRow(
    artist: PonifyDiscoverArtistRef,
    index: Int,
    count: Int,
    followed: Boolean,
    followBusy: Boolean,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = ponifyGroupedRowShape(index, count),
        color = colors.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .ponifyPressScale(interactionSource)
            .clip(ponifyGroupedRowShape(index, count))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onOpen,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DiscoverArtwork(
                url = artist.pictureUrl,
                size = 46.dp,
                shape = RoundedCornerShape(23.dp),
                isArtist = true,
            )
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            FollowPillButton(
                followed = followed,
                busy = followBusy,
                onClick = onToggleFollow,
            )
        }
    }
}

@Composable
private fun FollowPillButton(
    followed: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (followed) colors.secondaryContainer else colors.primaryContainer
    val content = if (followed) colors.onSecondaryContainer else colors.onPrimaryContainer
    FilledTonalButton(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.height(36.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = container,
            contentColor = content,
        ),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = content,
            )
        } else {
            Icon(
                imageVector = if (followed) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(
                if (followed) Res.string.ponify_discover_following_state
                else Res.string.ponify_discover_follow,
            ),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SimilarArtistCard(
    artist: PonifyDiscoverSimilarArtist,
    followed: Boolean,
    followBusy: Boolean,
    addedKeys: Map<String, Boolean>,
    busyTrackKeys: Map<String, Boolean>,
    onOpenArtist: () -> Unit,
    onToggleFollow: () -> Unit,
    onAddTrack: (PonifyDiscoverTrack, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenArtist)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DiscoverArtwork(
                    url = artist.pictureUrl,
                    size = 48.dp,
                    shape = RoundedCornerShape(24.dp),
                    isArtist = true,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (artist.reasonArtist.isNotBlank()) {
                        Text(
                            text = stringResource(Res.string.ponify_discover_reason_fmt, artist.reasonArtist),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                FollowPillButton(
                    followed = followed,
                    busy = followBusy,
                    onClick = onToggleFollow,
                )
            }
            val tracks = artist.topTracks.take(3)
            if (tracks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    tracks.forEachIndexed { idx, track ->
                        val tKey = discoverTrackUiKey(track)
                        val isAdded = track.inLibrary || addedKeys[tKey] == true
                        val isBusy = busyTrackKeys[tKey] == true
                        Surface(
                            shape = ponifyGroupedRowShape(idx, tracks.size),
                            color = colors.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (track.durationMs > 0L) {
                                        Text(
                                            text = formatPonifyDuration(track.durationMs),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.primary,
                                    )
                                } else if (isAdded) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = stringResource(Res.string.ponify_discover_in_library),
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    IconButton(
                                        onClick = { onAddTrack(track, false) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = stringResource(Res.string.ponify_discover_add),
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onAddTrack(track, true) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = stringResource(Res.string.ponify_discover_add_and_download),
                                            tint = colors.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PonifyDiscoverScreen(
    status: PonifySyncStatus,
    bridge: PonifyBridge,
    onOpenAlbum: (provider: String, externalId: String) -> Unit,
    onOpenArtist: (provider: String, externalId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onReload: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalAppPlatform.current.prefs()
    val scope = rememberCoroutineScope()
    val compactPhone = LocalPonifyCompactPhone.current

    var feed by remember { mutableStateOf(decodeCachedFeed(prefs.getString(PONIFY_DISCOVER_FEED_CACHE_KEY))) }
    var loadingFeed by remember { mutableStateOf(false) }
    var pendingRefresh by remember { mutableStateOf(false) }
    var pendingRefreshForce by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(DiscoverSearchFilter.ALL) }
    var searchResult by remember { mutableStateOf<PonifyDiscoverSearchResult?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    val addedTrackKeys = remember { mutableStateMapOf<String, Boolean>() }
    val busyTrackKeys = remember { mutableStateMapOf<String, Boolean>() }
    val followedOverrides = remember { mutableStateMapOf<String, Boolean>() }
    val busyFollowKeys = remember { mutableStateMapOf<String, Boolean>() }

    fun refreshFeed(force: Boolean) {
        if (!status.configured || !status.hasToken) return
        if (loadingFeed) {
            pendingRefresh = true
            pendingRefreshForce = pendingRefreshForce || force
            return
        }
        loadingFeed = true
        scope.launch {
            var nextForce: Boolean? = force
            while (nextForce != null) {
                val curForce = nextForce
                pendingRefresh = false
                pendingRefreshForce = false
                bridge.loadDiscoverFeed(refresh = curForce).fold(
                    onSuccess = { fresh ->
                        feed = fresh
                        offline = false
                        encodeCachedFeed(fresh)?.let { prefs.putString(PONIFY_DISCOVER_FEED_CACHE_KEY, it) }
                    },
                    onFailure = {
                        offline = true
                    },
                )
                nextForce = if (pendingRefresh) pendingRefreshForce else null
            }
            loadingFeed = false
        }
    }

    LaunchedEffect(status.configured, status.hasToken) {
        if (status.configured && status.hasToken) {
            refreshFeed(force = false)
        }
    }

    LaunchedEffect(query, filter, status.configured, status.hasToken) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            searchResult = null
            searchError = null
            searching = false
            return@LaunchedEffect
        }
        if (!status.configured || !status.hasToken) return@LaunchedEffect
        searching = true
        searchError = null
        delay(350L)
        bridge.searchDiscover(trimmed, filter.apiType, 20).fold(
            onSuccess = { res ->
                searchResult = res
                offline = false
            },
            onFailure = { err ->
                searchError = err.message ?: err.javaClass.simpleName
                offline = true
            },
        )
        searching = false
    }

    fun addTrack(track: PonifyDiscoverTrack, downloadNow: Boolean) {
        val key = discoverTrackUiKey(track)
        if (busyTrackKeys[key] == true) return
        busyTrackKeys[key] = true
        scope.launch {
            bridge.addDiscoverTrackToLibrary(track, downloadNow).fold(
                onSuccess = {
                    addedTrackKeys[key] = true
                    onNotice(getString(Res.string.ponify_discover_added_toast_fmt, track.title))
                    onReload()
                },
                onFailure = { err ->
                    onNotice(err.message ?: err.javaClass.simpleName)
                },
            )
            busyTrackKeys[key] = false
        }
    }

    fun toggleFollow(ref: PonifyDiscoverArtistRef, currentlyFollowed: Boolean) {
        val key = discoverArtistUiKey(ref.provider, ref.externalId, ref.name, ref.artistKey)
        if (busyFollowKeys[key] == true) return
        busyFollowKeys[key] = true
        scope.launch {
            val result = if (currentlyFollowed) {
                bridge.unfollowArtist(key)
            } else {
                bridge.followArtist(ref)
            }
            result.fold(
                onSuccess = {
                    followedOverrides[key] = !currentlyFollowed
                    refreshFeed(force = true)
                },
                onFailure = { err ->
                    onNotice(err.message ?: err.javaClass.simpleName)
                },
            )
            busyFollowKeys[key] = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compactPhone) 16.dp else 20.dp, vertical = if (compactPhone) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.ponify_discover),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            LocalPonifyDownloadIndicator.current?.invoke()
            FilledTonalIconButton(
                onClick = { refreshFeed(force = true) },
                enabled = status.configured && status.hasToken && !loadingFeed,
                modifier = Modifier.size(40.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                ),
            ) {
                if (loadingFeed) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.primary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(Res.string.ponify_discover_refresh),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (!status.configured || !status.hasToken) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(SpotikShapeCache.emptyCookie)
                                .background(colors.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Explore,
                                contentDescription = null,
                                tint = colors.onSecondaryContainer,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Text(
                            text = stringResource(Res.string.ponify_discover_not_configured_title),
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(Res.string.ponify_discover_not_configured_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Button(
                            onClick = onOpenSettings,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.ponify_discover_open_settings))
                        }
                    }
                }
            }
            return@Column
        }

        val contentWidthModifier = Modifier.widthIn(max = 1120.dp).fillMaxWidth()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "search_bar") {
                Column(
                    modifier = contentWidthModifier,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PonifySearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(Res.string.ponify_discover_search_placeholder),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            DiscoverFilterChip(
                                label = stringResource(Res.string.ponify_discover_filter_all),
                                selected = filter == DiscoverSearchFilter.ALL,
                                onClick = { filter = DiscoverSearchFilter.ALL },
                            )
                        }
                        item {
                            DiscoverFilterChip(
                                label = stringResource(Res.string.ponify_discover_filter_albums),
                                selected = filter == DiscoverSearchFilter.ALBUMS,
                                onClick = { filter = DiscoverSearchFilter.ALBUMS },
                            )
                        }
                        item {
                            DiscoverFilterChip(
                                label = stringResource(Res.string.ponify_discover_filter_tracks),
                                selected = filter == DiscoverSearchFilter.TRACKS,
                                onClick = { filter = DiscoverSearchFilter.TRACKS },
                            )
                        }
                        item {
                            DiscoverFilterChip(
                                label = stringResource(Res.string.ponify_discover_filter_artists),
                                selected = filter == DiscoverSearchFilter.ARTISTS,
                                onClick = { filter = DiscoverSearchFilter.ARTISTS },
                            )
                        }
                    }
                }
            }

            item(key = "offline_banner") {
                DiscoverOfflineBanner(
                    visible = offline,
                    onRetry = { refreshFeed(force = true) },
                    modifier = contentWidthModifier,
                )
            }

            if (query.trim().isNotEmpty()) {
                if (searching) {
                    item(key = "search_loading") {
                        Box(
                            modifier = contentWidthModifier.padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.primary)
                        }
                    }
                } else {
                    val res = searchResult
                    val hasAny = res != null && (res.artists.isNotEmpty() || res.albums.isNotEmpty() || res.tracks.isNotEmpty())
                    if (!hasAny) {
                        item(key = "search_empty") {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = colors.surfaceContainerLow,
                                modifier = contentWidthModifier,
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.ponify_discover_search_empty_title),
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = searchError ?: stringResource(Res.string.ponify_discover_search_empty_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        if (res.albums.isNotEmpty()) {
                            item(key = "search_albums_title") {
                                PonifySectionTitle(
                                    title = stringResource(Res.string.ponify_discover_filter_albums),
                                    modifier = contentWidthModifier,
                                )
                            }
                            item(key = "search_albums_row") {
                                LazyRow(
                                    modifier = contentWidthModifier,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(res.albums, key = { idx, it -> "sa:$idx:${it.provider}:${it.externalId}" }) { _, album ->
                                        DiscoverAlbumCarouselCard(
                                            album = album,
                                            showLibraryProgress = album.inLibraryCount > 0,
                                            onClick = { onOpenAlbum(album.provider, album.externalId) },
                                        )
                                    }
                                }
                            }
                        }
                        if (res.tracks.isNotEmpty()) {
                            item(key = "search_tracks_title") {
                                PonifySectionTitle(
                                    title = stringResource(Res.string.ponify_discover_filter_tracks),
                                    modifier = contentWidthModifier,
                                )
                            }
                            item(key = "search_tracks_list") {
                                Column(
                                    modifier = contentWidthModifier,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    res.tracks.forEachIndexed { idx, track ->
                                        val key = discoverTrackUiKey(track)
                                        DiscoverTrackGroupedRow(
                                            track = track,
                                            index = idx,
                                            count = res.tracks.size,
                                            added = track.inLibrary || addedTrackKeys[key] == true,
                                            busy = busyTrackKeys[key] == true,
                                            onAdd = { addTrack(track, false) },
                                            onDownload = { addTrack(track, true) },
                                        )
                                    }
                                }
                            }
                        }
                        if (res.artists.isNotEmpty()) {
                            item(key = "search_artists_title") {
                                PonifySectionTitle(
                                    title = stringResource(Res.string.ponify_discover_filter_artists),
                                    modifier = contentWidthModifier,
                                )
                            }
                            item(key = "search_artists_list") {
                                Column(
                                    modifier = contentWidthModifier,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    res.artists.forEachIndexed { idx, artist ->
                                        val aKey = discoverArtistUiKey(artist.provider, artist.externalId, artist.name, artist.artistKey)
                                        val followed = followedOverrides[aKey] ?: artist.isFollowed
                                        DiscoverArtistRow(
                                            artist = artist,
                                            index = idx,
                                            count = res.artists.size,
                                            followed = followed,
                                            followBusy = busyFollowKeys[aKey] == true,
                                            onOpen = { onOpenArtist(artist.provider, artist.externalId) },
                                            onToggleFollow = { toggleFollow(artist, followed) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val currentFeed = feed
                val hasContent = currentFeed != null && (
                    currentFeed.newReleases.isNotEmpty() ||
                        currentFeed.missingAlbums.isNotEmpty() ||
                        currentFeed.similarArtists.isNotEmpty() ||
                        currentFeed.followedArtists.isNotEmpty()
                    )
                if (!hasContent && loadingFeed) {
                    item(key = "feed_loading") {
                        Box(
                            modifier = contentWidthModifier.padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.primary)
                        }
                    }
                } else if (!hasContent) {
                    item(key = "feed_empty") {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = colors.surfaceContainerLow,
                            modifier = contentWidthModifier,
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(SpotikShapeCache.emptyCookie)
                                        .background(colors.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Explore,
                                        contentDescription = null,
                                        tint = colors.onSecondaryContainer,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.ponify_discover_empty_title),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = colors.onSurface,
                                )
                                Text(
                                    text = stringResource(Res.string.ponify_discover_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    // 1. Fresh releases
                    if (currentFeed.newReleases.isNotEmpty()) {
                        item(key = "new_releases_title") {
                            PonifySectionTitle(
                                title = stringResource(Res.string.ponify_discover_new_releases),
                                modifier = contentWidthModifier,
                            )
                        }
                        item(key = "new_releases_row") {
                            LazyRow(
                                modifier = contentWidthModifier,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(currentFeed.newReleases, key = { idx, it -> "nr:$idx:${it.provider}:${it.externalId}" }) { _, album ->
                                    DiscoverAlbumCarouselCard(
                                        album = album,
                                        showLibraryProgress = false,
                                        onClick = { onOpenAlbum(album.provider, album.externalId) },
                                    )
                                }
                            }
                        }
                    }

                    // 2. Complete discography (missing albums)
                    if (currentFeed.missingAlbums.isNotEmpty()) {
                        item(key = "missing_albums_title") {
                            PonifySectionTitle(
                                title = stringResource(Res.string.ponify_discover_missing_albums),
                                modifier = contentWidthModifier,
                            )
                        }
                        item(key = "missing_albums_row") {
                            LazyRow(
                                modifier = contentWidthModifier,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(currentFeed.missingAlbums, key = { idx, it -> "ma:$idx:${it.provider}:${it.externalId}" }) { _, album ->
                                    DiscoverAlbumCarouselCard(
                                        album = album,
                                        showLibraryProgress = true,
                                        onClick = { onOpenAlbum(album.provider, album.externalId) },
                                    )
                                }
                            }
                        }
                    }

                    // 3. Similar artists
                    if (currentFeed.similarArtists.isNotEmpty()) {
                        item(key = "similar_artists_title") {
                            PonifySectionTitle(
                                title = stringResource(Res.string.ponify_discover_similar_artists),
                                modifier = contentWidthModifier,
                            )
                        }
                        items(
                            currentFeed.similarArtists,
                            key = { "sim:${it.provider}:${it.externalId}" },
                        ) { sim ->
                            val aKey = discoverArtistUiKey(sim.provider, sim.externalId, sim.name, sim.artistKey)
                            val ref = PonifyDiscoverArtistRef(
                                provider = sim.provider,
                                externalId = sim.externalId,
                                artistKey = sim.artistKey,
                                name = sim.name,
                                pictureUrl = sim.pictureUrl,
                            )
                            val followed = followedOverrides[aKey] ?: false
                            SimilarArtistCard(
                                artist = sim,
                                followed = followed,
                                followBusy = busyFollowKeys[aKey] == true,
                                addedKeys = addedTrackKeys,
                                busyTrackKeys = busyTrackKeys,
                                onOpenArtist = { onOpenArtist(sim.provider, sim.externalId) },
                                onToggleFollow = { toggleFollow(ref, followed) },
                                onAddTrack = { track, dl -> addTrack(track, dl) },
                                modifier = contentWidthModifier,
                            )
                        }
                    }

                    // 4. Followed artists pills
                    if (currentFeed.followedArtists.isNotEmpty()) {
                        item(key = "following_title") {
                            PonifySectionTitle(
                                title = stringResource(Res.string.ponify_discover_following),
                                modifier = contentWidthModifier,
                            )
                        }
                        item(key = "following_row") {
                            LazyRow(
                                modifier = contentWidthModifier,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(currentFeed.followedArtists, key = { idx, it -> "fol:$idx:${it.artistKey}:${it.externalId}" }) { _, artist ->
                                    val interactionSource = remember { MutableInteractionSource() }
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.surfaceContainerLow,
                                        modifier = Modifier
                                            .ponifyPressScale(interactionSource)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = interactionSource,
                                                indication = androidx.compose.material3.ripple(),
                                                onClick = { onOpenArtist(artist.provider, artist.externalId) },
                                            ),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            DiscoverArtwork(
                                                url = artist.pictureUrl,
                                                size = 34.dp,
                                                shape = RoundedCornerShape(17.dp),
                                                isArtist = true,
                                            )
                                            Text(
                                                text = artist.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifyDiscoverAlbumScreen(
    provider: String,
    externalId: String,
    bridge: PonifyBridge,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var detail by remember(provider, externalId) { mutableStateOf<PonifyDiscoverAlbumDetail?>(null) }
    var loading by remember(provider, externalId) { mutableStateOf(true) }
    var error by remember(provider, externalId) { mutableStateOf<String?>(null) }
    var addingAlbum by remember { mutableStateOf(false) }
    val addedTrackKeys = remember { mutableStateMapOf<String, Boolean>() }
    val busyTrackKeys = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(provider, externalId) {
        loading = true
        error = null
        bridge.loadDiscoverAlbum(provider, externalId).fold(
            onSuccess = { detail = it },
            onFailure = { error = it.message ?: it.javaClass.simpleName },
        )
        loading = false
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
            PonifyTopBar(title = detail?.title ?: stringResource(Res.string.ponify_discover_type_album), onBack = onBack)
        }
        val alb = detail
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
        } else if (alb == null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = error ?: stringResource(Res.string.ponify_discover_empty_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            val leadingShapes = ButtonGroupDefaults.connectedLeadingButtonShapes()
            val trailingShapes = ButtonGroupDefaults.connectedTrailingButtonShapes()
            LazyColumn(
                modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "hero") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DiscoverArtwork(
                                    url = alb.artworkUrl,
                                    size = 96.dp,
                                    shape = RoundedCornerShape(18.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = alb.title,
                                        style = MaterialTheme.typography.titleLargeEmphasized,
                                        color = colors.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = alb.artist,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val typeLabel = discoverRecordTypeLabel(alb.recordType)
                                    val meta = buildString {
                                        if (!typeLabel.isNullOrBlank()) append(typeLabel)
                                        val date = alb.releaseDate?.take(10).orEmpty()
                                        if (date.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(date)
                                        }
                                        if (isNotEmpty()) append(" · ")
                                        append(stringResource(Res.string.ponify_discover_tracks_count_fmt, alb.tracks.size))
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        if (!addingAlbum) {
                                            addingAlbum = true
                                            scope.launch {
                                                bridge.addDiscoverAlbumToLibrary(alb, downloadNow = false).fold(
                                                    onSuccess = { ids ->
                                                        alb.tracks.forEach { addedTrackKeys[discoverTrackUiKey(it)] = true }
                                                        onNotice(getString(Res.string.ponify_discover_added_album_toast_fmt, ids.size, alb.title))
                                                        onReload()
                                                    },
                                                    onFailure = { err -> onNotice(err.message ?: err.javaClass.simpleName) },
                                                )
                                                addingAlbum = false
                                            }
                                        }
                                    },
                                    enabled = !addingAlbum && alb.tracks.isNotEmpty(),
                                    shapes = ButtonDefaults.shapes(
                                        shape = leadingShapes.shape,
                                        pressedShape = leadingShapes.pressedShape,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(Res.string.ponify_discover_add_album), maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = {
                                        if (!addingAlbum) {
                                            addingAlbum = true
                                            scope.launch {
                                                bridge.addDiscoverAlbumToLibrary(alb, downloadNow = true).fold(
                                                    onSuccess = { ids ->
                                                        alb.tracks.forEach { addedTrackKeys[discoverTrackUiKey(it)] = true }
                                                        onNotice(getString(Res.string.ponify_discover_added_album_toast_fmt, ids.size, alb.title))
                                                        onReload()
                                                    },
                                                    onFailure = { err -> onNotice(err.message ?: err.javaClass.simpleName) },
                                                )
                                                addingAlbum = false
                                            }
                                        }
                                    },
                                    enabled = !addingAlbum && alb.tracks.isNotEmpty(),
                                    shapes = ButtonDefaults.shapes(
                                        shape = trailingShapes.shape,
                                        pressedShape = trailingShapes.pressedShape,
                                    ),
                                ) {
                                    if (addingAlbum) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.onPrimary,
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(Res.string.ponify_discover_add_and_download), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
                item(key = "tracks_spacer") {
                    Spacer(Modifier.height(14.dp))
                }
                itemsIndexed(alb.tracks, key = { idx, t -> "${t.provider}:${t.externalId}:$idx" }) { idx, track ->
                    val enriched = track.copy(
                        artists = track.artists.ifEmpty { listOf(alb.artist) },
                        album = track.album?.takeIf(String::isNotBlank) ?: alb.title,
                        artworkUrl = track.artworkUrl?.takeIf(String::isNotBlank) ?: alb.artworkUrl,
                    )
                    val key = discoverTrackUiKey(track)
                    DiscoverTrackGroupedRow(
                        track = enriched,
                        index = idx,
                        count = alb.tracks.size,
                        added = track.inLibrary || addedTrackKeys[key] == true,
                        busy = busyTrackKeys[key] == true,
                        showTrackNo = true,
                        onAdd = {
                            if (busyTrackKeys[key] != true) {
                                busyTrackKeys[key] = true
                                scope.launch {
                                    bridge.addDiscoverTrackToLibrary(enriched, downloadNow = false).fold(
                                        onSuccess = {
                                            addedTrackKeys[key] = true
                                            onNotice(getString(Res.string.ponify_discover_added_toast_fmt, enriched.title))
                                            onReload()
                                        },
                                        onFailure = { err -> onNotice(err.message ?: err.javaClass.simpleName) },
                                    )
                                    busyTrackKeys[key] = false
                                }
                            }
                        },
                        onDownload = {
                            if (busyTrackKeys[key] != true) {
                                busyTrackKeys[key] = true
                                scope.launch {
                                    bridge.addDiscoverTrackToLibrary(enriched, downloadNow = true).fold(
                                        onSuccess = {
                                            addedTrackKeys[key] = true
                                            onNotice(getString(Res.string.ponify_discover_added_toast_fmt, enriched.title))
                                            onReload()
                                        },
                                        onFailure = { err -> onNotice(err.message ?: err.javaClass.simpleName) },
                                    )
                                    busyTrackKeys[key] = false
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun PonifyDiscoverArtistScreen(
    provider: String,
    externalId: String,
    bridge: PonifyBridge,
    onBack: () -> Unit,
    onOpenAlbum: (provider: String, externalId: String) -> Unit,
    onOpenArtist: (provider: String, externalId: String) -> Unit,
    onReload: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var detail by remember(provider, externalId) { mutableStateOf<PonifyDiscoverArtistDetail?>(null) }
    var loading by remember(provider, externalId) { mutableStateOf(true) }
    var error by remember(provider, externalId) { mutableStateOf<String?>(null) }
    var followed by remember(provider, externalId) { mutableStateOf(false) }
    var followBusy by remember { mutableStateOf(false) }
    val addedTrackKeys = remember { mutableStateMapOf<String, Boolean>() }
    val busyTrackKeys = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(provider, externalId) {
        loading = true
        error = null
        bridge.loadDiscoverArtist(provider, externalId).fold(
            onSuccess = {
                detail = it
                followed = it.isFollowed
            },
            onFailure = { error = it.message ?: it.javaClass.simpleName },
        )
        loading = false
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.widthIn(max = 960.dp).fillMaxWidth()) {
            PonifyTopBar(title = detail?.name ?: "", onBack = onBack)
        }
        val artist = detail
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
        } else if (artist == null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = error ?: stringResource(Res.string.ponify_discover_empty_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.widthIn(max = 960.dp).fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "artist_hero") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            DiscoverArtwork(
                                url = artist.pictureUrl,
                                size = 76.dp,
                                shape = RoundedCornerShape(38.dp),
                                isArtist = true,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.headlineSmallEmphasized,
                                    color = colors.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FollowPillButton(
                                    followed = followed,
                                    busy = followBusy,
                                    onClick = {
                                        if (!followBusy) {
                                            followBusy = true
                                            scope.launch {
                                                val ref = PonifyDiscoverArtistRef(
                                                    provider = artist.provider,
                                                    externalId = artist.externalId,
                                                    artistKey = normalizeDiscoverArtistKey(artist.name),
                                                    name = artist.name,
                                                    pictureUrl = artist.pictureUrl,
                                                )
                                                val res = if (followed) {
                                                    bridge.unfollowArtist(ref.artistKey)
                                                } else {
                                                    bridge.followArtist(ref)
                                                }
                                                res.fold(
                                                    onSuccess = { followed = !followed },
                                                    onFailure = { err -> onNotice(err.message ?: err.javaClass.simpleName) },
                                                )
                                                followBusy = false
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                if (artist.topTracks.isNotEmpty()) {
                    item(key = "top_tracks_title") {
                        PonifySectionTitle(stringResource(Res.string.ponify_discover_top_tracks))
                    }
                    item(key = "top_tracks_list") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            artist.topTracks.forEachIndexed { idx, track ->
                                val key = discoverTrackUiKey(track)
                                DiscoverTrackGroupedRow(
                                    track = track,
                                    index = idx,
                                    count = artist.topTracks.size,
                                    added = track.inLibrary || addedTrackKeys[key] == true,
                                    busy = busyTrackKeys[key] == true,
                                    onAdd = {
                                        if (busyTrackKeys[key] != true) {
                                            busyTrackKeys[key] = true
                                            scope.launch {
                                                bridge.addDiscoverTrackToLibrary(track, downloadNow = false).fold(
                                                    onSuccess = {
                                                        addedTrackKeys[key] = true
                                                        onNotice(getString(Res.string.ponify_discover_added_toast_fmt, track.title))
                                                        onReload()
                                                    },
                                                    onFailure = { err -> onNotice(err.message ?: err.javaClass.simpleName) },
                                                )
                                                busyTrackKeys[key] = false
                                            }
                                        }
                                    },
                                    onDownload = {
                                        if (busyTrackKeys[key] != true) {
                                            busyTrackKeys[key] = true
                                            scope.launch {
                                                bridge.addDiscoverTrackToLibrary(track, downloadNow = true).fold(
                                                    onSuccess = {
                                                        addedTrackKeys[key] = true
                                                        onNotice(getString(Res.string.ponify_discover_added_toast_fmt, track.title))
                                                        onReload()
                                                    },
                                                    onFailure = { err -> onNotice(err.message ?: err.javaClass.simpleName) },
                                                )
                                                busyTrackKeys[key] = false
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                if (artist.albums.isNotEmpty()) {
                    item(key = "discography_title") {
                        PonifySectionTitle(stringResource(Res.string.ponify_discover_discography))
                    }
                    item(key = "discography_row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(artist.albums, key = { idx, it -> "alb:$idx:${it.provider}:${it.externalId}" }) { _, alb ->
                                DiscoverAlbumCarouselCard(
                                    album = alb,
                                    showLibraryProgress = alb.inLibraryCount > 0,
                                    onClick = { onOpenAlbum(alb.provider, alb.externalId) },
                                )
                            }
                        }
                    }
                }

                if (artist.relatedArtists.isNotEmpty()) {
                    item(key = "related_title") {
                        PonifySectionTitle(stringResource(Res.string.ponify_discover_related))
                    }
                    item(key = "related_row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(artist.relatedArtists, key = { idx, it -> "rel:$idx:${it.provider}:${it.externalId}" }) { _, rel ->
                                val interactionSource = remember { MutableInteractionSource() }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = colors.surfaceContainerLow,
                                    modifier = Modifier
                                        .width(124.dp)
                                        .ponifyPressScale(interactionSource)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable(
                                            interactionSource = interactionSource,
                                            indication = androidx.compose.material3.ripple(),
                                            onClick = { onOpenArtist(rel.provider, rel.externalId) },
                                        ),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DiscoverArtwork(
                                            url = rel.pictureUrl,
                                            size = 64.dp,
                                            shape = RoundedCornerShape(32.dp),
                                            isArtist = true,
                                        )
                                        Text(
                                            text = rel.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
