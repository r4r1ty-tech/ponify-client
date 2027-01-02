@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
package com.varuna.rustify.ui.spotik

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.LocalPlaylist
import com.varuna.rustify.bridge.effectiveCoverUrl
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_back
import com.varuna.rustify.ui.resources.ponify_back_to_library
import com.varuna.rustify.ui.resources.ponify_cancel
import com.varuna.rustify.ui.resources.ponify_create
import com.varuna.rustify.ui.resources.ponify_create_playlist_title
import com.varuna.rustify.ui.resources.ponify_delete_playlist_body
import com.varuna.rustify.ui.resources.ponify_delete_playlist_title
import com.varuna.rustify.ui.resources.ponify_download
import com.varuna.rustify.ui.resources.ponify_download_missing_fmt
import com.varuna.rustify.ui.resources.ponify_playlist_action_failed
import com.varuna.rustify.ui.resources.ponify_playlist_deleted
import com.varuna.rustify.ui.resources.ponify_playlist_delete
import com.varuna.rustify.ui.resources.ponify_playlist_empty_body
import com.varuna.rustify.ui.resources.ponify_playlist_empty_title
import com.varuna.rustify.ui.resources.ponify_playlist_local_count_fmt
import com.varuna.rustify.ui.resources.ponify_playlist_name_label
import com.varuna.rustify.ui.resources.ponify_playlist_name_placeholder
import com.varuna.rustify.ui.resources.ponify_playlist_not_available_on_device
import com.varuna.rustify.ui.resources.ponify_playlist_not_found
import com.varuna.rustify.ui.resources.ponify_playlist_remove_track
import com.varuna.rustify.ui.resources.ponify_playlist_rename
import com.varuna.rustify.ui.resources.ponify_playlist_renamed
import com.varuna.rustify.ui.resources.ponify_playlist_source_local
import com.varuna.rustify.ui.resources.ponify_playlist_source_yandex
import com.varuna.rustify.ui.resources.ponify_rename_playlist_title
import com.varuna.rustify.ui.resources.ponify_save
import com.varuna.rustify.ui.resources.ponify_tracks
import com.varuna.rustify.ui.resources.ponify_tracks_plural
import com.varuna.rustify.ui.resources.ponify_unknown_artist
import com.varuna.rustify.ui.resources.ponify_untitled
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal const val PONIFY_LOCAL_PLAYLIST_PREFIX = "local:"

internal data class PonifyUnifiedPlaylist(
    val id: String,
    val name: String,
    val sourceType: String?,
    val coverUrl: String?,
    val coverUrls: List<String>,
    val trackCount: Int,
    val presentCount: Int,
    val isLocalOnly: Boolean = false,
    val manifestPlaylist: PonifyPlaylistInfo? = null,
    val localPlaylist: LocalPlaylist? = null,
)

internal fun mergePonifyPlaylists(
    status: PonifySyncStatus,
    localPlaylists: List<LocalPlaylist>,
    localTracks: List<FullTrack>,
): List<PonifyUnifiedPlaylist> {
    val tracksById = status.tracks.associateBy { it.id }
    val manifestItems = status.playlists.map { pl ->
        val resolvedTracks = pl.trackIds.mapNotNull { tracksById[it] }
        val coverUrls = buildList {
            pl.coverUrl?.takeIf { it.isNotBlank() }?.let(::add)
            resolvedTracks.forEach { t ->
                val localMatch = localFor(t, localTracks)
                val url = ponifyCoverUrl(localMatch?.effectiveCoverUrl(), t.artworkUrl)
                if (!url.isNullOrBlank() && url !in this) add(url)
            }
        }.take(4)
        val present = if (resolvedTracks.isNotEmpty()) {
            resolvedTracks.count { it.onDevice || localFor(it, localTracks) != null }
        } else {
            pl.presentCount
        }
        val count = maxOf(pl.trackCount, pl.trackIds.size)
        PonifyUnifiedPlaylist(
            id = pl.id,
            name = pl.name,
            sourceType = pl.sourceType?.takeIf { it.isNotBlank() } ?: "ponify",
            coverUrl = pl.coverUrl?.takeIf { it.isNotBlank() },
            coverUrls = coverUrls,
            trackCount = count,
            presentCount = present.coerceAtMost(count),
            isLocalOnly = false,
            manifestPlaylist = pl,
        )
    }
    val seenNames = manifestItems.map { it.name.trim().lowercase() }.toSet()
    val localItems = localPlaylists
        .filter { it.name.trim().lowercase() !in seenNames }
        .map { lp ->
            val matched = spotifyRepoLocalPlaylistTracks(lp, localTracks)
            val coverUrls = matched.mapNotNull { t ->
                ponifyCoverUrl(
                    t.effectiveCoverUrl(),
                    ponifyArtworkForLocalTrack(t.name, t.artists.map { it.name }, status.tracks),
                )
            }.distinct().take(4)
            PonifyUnifiedPlaylist(
                id = "$PONIFY_LOCAL_PLAYLIST_PREFIX${lp.id}",
                name = lp.name,
                sourceType = "local",
                coverUrl = coverUrls.firstOrNull(),
                coverUrls = coverUrls,
                trackCount = lp.trackIds.size,
                presentCount = matched.size,
                isLocalOnly = true,
                localPlaylist = lp,
            )
        }
    return manifestItems + localItems
}

@Composable
internal fun ponifyPlaylistSourceLabel(sourceType: String?): String = when (sourceType?.trim()?.lowercase()) {
    "spotify" -> "Spotify"
    "deezer" -> "Deezer"
    "yandex", "yandex_music", "ym" -> stringResource(Res.string.ponify_playlist_source_yandex)
    "local" -> stringResource(Res.string.ponify_playlist_source_local)
    else -> "Ponify"
}

@Composable
internal fun ponifyPlaylistSourceColors(sourceType: String?): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    val isLight = colors.surface.luminance() > 0.5f
    return when (sourceType?.trim()?.lowercase()) {
        "spotify" -> if (isLight) {
            Color(0xFF1DB954).copy(alpha = 0.16f) to Color(0xFF0B5D27)
        } else {
            Color(0xFF1DB954).copy(alpha = 0.18f) to Color(0xFF5FE38E)
        }
        "deezer" -> colors.tertiaryContainer to colors.onTertiaryContainer
        "yandex", "yandex_music", "ym" -> if (isLight) {
            Color(0xFFFFCC00).copy(alpha = 0.24f) to Color(0xFF5F4600)
        } else {
            Color(0xFFFFCC00).copy(alpha = 0.18f) to Color(0xFFFFD84D)
        }
        "local" -> colors.surfaceContainerHighest to colors.onSurfaceVariant
        else -> colors.primaryContainer to colors.onPrimaryContainer
    }
}

@Composable
internal fun PonifyPlaylistMosaic(
    coverUrl: String?,
    coverUrls: List<String>,
    size: Dp,
    corner: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val urls = remember(coverUrl, coverUrls) {
        if (!coverUrl.isNullOrBlank()) listOf(coverUrl)
        else coverUrls.filter { it.isNotBlank() }.distinct().take(4)
    }
    Surface(
        shape = RoundedCornerShape(corner),
        color = colors.surfaceContainerHighest,
        modifier = modifier.size(size),
    ) {
        when {
            urls.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(size * 0.42f),
                )
            }
            urls.size < 4 -> AsyncImage(
                model = urls.first(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            else -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(model = urls[0], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                    AsyncImage(model = urls[1], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(model = urls[2], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                    AsyncImage(model = urls[3], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                }
            }
        }
    }
}

/** Wide-feed / library playlist card (176 dp wide, 24 dp corner, surfaceContainerLow). */
@Composable
internal fun PonifyPlaylistCard(
    playlist: PonifyUnifiedPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(176.dp),
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val (badgeBg, badgeFg) = ponifyPlaylistSourceColors(playlist.sourceType)
    val tracksLabel = pluralStringResource(Res.plurals.ponify_tracks_plural, playlist.trackCount, playlist.trackCount)
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier
            .ponifyPressScale(interactionSource)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth()) {
                PonifyPlaylistMosaic(
                    coverUrl = playlist.coverUrl,
                    coverUrls = playlist.coverUrls,
                    size = 152.dp,
                    corner = 18.dp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playlist.name.ifBlank { stringResource(Res.string.ponify_untitled) },
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tracksLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PonifyPill(
                text = ponifyPlaylistSourceLabel(playlist.sourceType),
                containerColor = badgeBg,
                contentColor = badgeFg,
            )
        }
    }
}

/** Grouped list row for phone Home & Library playlists (`48.dp` cover, `tnum` count, Play icon). */
@Composable
internal fun PonifyPlaylistRow(
    playlist: PonifyUnifiedPlaylist,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val tracksLabel = pluralStringResource(Res.plurals.ponify_tracks_plural, playlist.trackCount, playlist.trackCount)
    val subtitle = stringResource(Res.string.ponify_playlist_local_count_fmt, tracksLabel, playlist.presentCount)
    Surface(
        shape = shape,
        color = colors.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .ponifyPressScale(interactionSource)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PonifyPlaylistMosaic(
                coverUrl = playlist.coverUrl,
                coverUrls = playlist.coverUrls,
                size = 48.dp,
                corner = 12.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playlist.name.ifBlank { stringResource(Res.string.ponify_untitled) },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** M3E AlertDialog (`28.dp`) to create an empty Ponify playlist. */
@Composable
internal fun PonifyCreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = stringResource(Res.string.ponify_create_playlist_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.ponify_playlist_name_label)) },
                placeholder = { Text(stringResource(Res.string.ponify_playlist_name_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onCreate(trimmed)
                },
                enabled = name.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(Res.string.ponify_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.ponify_cancel))
            }
        },
    )
}

@Composable
internal fun PonifyRenamePlaylistDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = stringResource(Res.string.ponify_rename_playlist_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.ponify_playlist_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onRename(trimmed)
                },
                enabled = name.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(Res.string.ponify_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.ponify_cancel))
            }
        },
    )
}

@Composable
internal fun PonifyDeletePlaylistDialog(
    playlistName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = stringResource(Res.string.ponify_delete_playlist_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.ponify_delete_playlist_body, playlistName),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(Res.string.ponify_playlist_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.ponify_cancel))
            }
        },
    )
}

private data class PlaylistTrackEntry(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val coverUrl: String?,
    val playable: FullTrack?,
    val manifestTrack: PonifyTrackInfo?,
)

@Composable
internal fun PonifyPlaylistDetailScreen(
    playlistId: String,
    status: PonifySyncStatus,
    bridge: PonifyBridge,
    localTracks: List<FullTrack>,
    localPlaylists: List<LocalPlaylist>,
    player: PlayerController,
    downloadProgress: PonifyDownloadProgress = PonifyDownloadProgress(),
    onBack: () -> Unit,
    onReload: () -> Unit,
    onDownloadTrack: (String) -> Unit,
    onDownloadPlaylist: (String) -> Unit,
    onNotice: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val remoteSession by bridge.remoteSession.collectAsState()
    val isRemote = remoteSession != null
    val colors = MaterialTheme.colorScheme
    val unknownArtist = stringResource(Res.string.ponify_unknown_artist)
    val untitled = stringResource(Res.string.ponify_untitled)
    val renamedText = stringResource(Res.string.ponify_playlist_renamed)
    val deletedText = stringResource(Res.string.ponify_playlist_deleted)
    val actionFailedText = stringResource(Res.string.ponify_playlist_action_failed)

    val merged = remember(status, localPlaylists, localTracks) {
        mergePonifyPlaylists(status, localPlaylists, localTracks)
    }
    val playlist = remember(merged, playlistId) {
        merged.firstOrNull { it.id == playlistId }
            ?: merged.firstOrNull { it.localPlaylist?.id == playlistId }
    }

    val tracksById = remember(status.tracks) { status.tracks.associateBy { it.id } }
    val entries = remember(playlist, tracksById, localTracks, unknownArtist, untitled) {
        if (playlist == null) {
            emptyList()
        } else if (playlist.manifestPlaylist != null) {
            playlist.manifestPlaylist.trackIds.mapNotNull { tid ->
                val mt = tracksById[tid] ?: return@mapNotNull null
                val playable = ponifyPlayableTrack(mt, localTracks)
                PlaylistTrackEntry(
                    id = mt.id,
                    title = mt.title.ifBlank { untitled },
                    artist = mt.artists.joinToString(", ").ifBlank { unknownArtist },
                    album = mt.album,
                    durationMs = mt.durationMs ?: 0L,
                    coverUrl = ponifyCoverUrl(playable?.effectiveCoverUrl(), mt.artworkUrl),
                    playable = playable,
                    manifestTrack = mt,
                )
            }
        } else if (playlist.localPlaylist != null) {
            spotifyRepoLocalPlaylistTracks(playlist.localPlaylist, localTracks).map { lt ->
                val fallback = ponifyArtworkForLocalTrack(lt.name, lt.artists.map { it.name }, status.tracks)
                PlaylistTrackEntry(
                    id = lt.id.orEmpty(),
                    title = lt.name.ifBlank { untitled },
                    artist = lt.artists.joinToString(", ") { it.name }.ifBlank { unknownArtist },
                    album = lt.album?.name,
                    durationMs = lt.durationMs.toLong(),
                    coverUrl = ponifyCoverUrl(lt.effectiveCoverUrl(), fallback),
                    playable = lt,
                    manifestTrack = null,
                )
            }
        } else {
            emptyList()
        }
    }

    val playableList = remember(entries) { entries.mapNotNull { it.playable } }
    val missingCount = remember(entries) { entries.count { it.playable == null && it.manifestTrack != null } }
    val canMutate = playlist?.manifestPlaylist != null

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(
                title = playlist?.name?.ifBlank { untitled } ?: "",
                onBack = onBack,
                actions = {
                    if (canMutate) {
                        IconButton(onClick = { showRenameDialog = true }) {
                            Icon(Icons.Rounded.Edit, stringResource(Res.string.ponify_playlist_rename))
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(
                                Icons.Rounded.Delete,
                                stringResource(Res.string.ponify_playlist_delete),
                                tint = colors.error,
                            )
                        }
                    }
                },
            )
            if (playlist == null) {
                PonifyEmptyState(
                    icon = Icons.Rounded.QueueMusic,
                    title = stringResource(Res.string.ponify_playlist_not_found),
                    body = stringResource(Res.string.ponify_back_to_library),
                    modifier = Modifier.weight(1f),
                )
            } else {
                val (badgeBg, badgeFg) = ponifyPlaylistSourceColors(playlist.sourceType)
                val tracksLabel = pluralStringResource(Res.plurals.ponify_tracks_plural, entries.size, entries.size)
                val countText = stringResource(Res.string.ponify_playlist_local_count_fmt, tracksLabel, playableList.size)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            val isWide = maxWidth >= 640.dp
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = colors.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(if (isWide) 20.dp else 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        PonifyPlaylistMosaic(
                                            coverUrl = playlist.coverUrl,
                                            coverUrls = playlist.coverUrls,
                                            size = 120.dp,
                                            corner = 22.dp,
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = playlist.name.ifBlank { untitled },
                                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                                color = colors.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = countText,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                                color = colors.onSurfaceVariant,
                                            )
                                            PonifyPill(
                                                text = ponifyPlaylistSourceLabel(playlist.sourceType),
                                                containerColor = badgeBg,
                                                contentColor = badgeFg,
                                            )
                                        }
                                    }
                                    PonifyPlayShuffleButtons(
                                        onPlay = {
                                            if (isRemote && playlist.manifestPlaylist != null) {
                                                val mTracks = entries.mapNotNull { it.manifestTrack }
                                                bridge.playTrackSmart(mTracks, 0, status.tracks, player)
                                            } else if (playableList.isNotEmpty()) {
                                                ponifyPlayLocalTracksSmart(bridge, scope, playableList, 0, status.tracks, player)
                                            }
                                        },
                                        onShuffle = {
                                            if (isRemote && playlist.manifestPlaylist != null) {
                                                val mTracks = entries.mapNotNull { it.manifestTrack }.shuffled()
                                                bridge.playTrackSmart(mTracks, 0, status.tracks, player)
                                            } else if (playableList.isNotEmpty()) {
                                                ponifyShuffleLocalTracksSmart(bridge, scope, playableList, status.tracks, player)
                                            }
                                        },
                                        enabled = if (isRemote) entries.any { it.manifestTrack != null } || playableList.isNotEmpty() else playableList.isNotEmpty(),
                                        height = 48.dp,
                                        modifier = Modifier.widthIn(max = 360.dp),
                                    )
                                    if (missingCount > 0 && playlist.manifestPlaylist != null) {
                                        FilledTonalButton(
                                            onClick = { onDownloadPlaylist(playlist.manifestPlaylist.id) },
                                            shapes = ButtonDefaults.shapes(),
                                        ) {
                                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(Res.string.ponify_download_missing_fmt, missingCount),
                                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        PonifySectionTitle(
                            title = stringResource(Res.string.ponify_tracks),
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    if (entries.isEmpty()) {
                        item {
                            PonifyEmptyState(
                                icon = Icons.Rounded.MusicNote,
                                title = stringResource(Res.string.ponify_playlist_empty_title),
                                body = stringResource(Res.string.ponify_playlist_empty_body),
                            )
                        }
                    } else {
                        itemsIndexed(entries, key = { idx, item -> "${item.id}_$idx" }) { index, entry ->
                            val isLocal = entry.playable != null
                            val dlItem = downloadProgress.items.firstOrNull { it.trackId == entry.id }
                                ?.takeIf { it.phase in activeDownloadPhases(downloadProgress.running) }
                            val shape = ponifyGroupedRowShape(index, entries.size)
                            Surface(
                                shape = shape,
                                color = colors.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .clickable(enabled = isLocal || (isRemote && entry.manifestTrack != null)) {
                                        if (isRemote && entry.manifestTrack != null) {
                                            val mTracks = entries.mapNotNull { it.manifestTrack }
                                            val mIdx = mTracks.indexOfFirst { it.id == entry.manifestTrack.id }.coerceAtLeast(0)
                                            bridge.playTrackSmart(mTracks, mIdx, status.tracks, player)
                                        } else {
                                            val playable = entry.playable ?: return@clickable
                                            val idx = playableList.indexOf(playable).coerceAtLeast(0)
                                            if (playableList.isNotEmpty()) ponifyPlayLocalTracksSmart(bridge, scope, playableList, idx, status.tracks, player)
                                        }
                                    }
                                    .alpha(if (isLocal) 1f else 0.72f),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    PonifyCover(entry.coverUrl, size = 48.dp, corner = 12.dp)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isLocal) colors.onSurface else colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = entry.artist,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!isLocal && dlItem == null) {
                                            Text(
                                                text = stringResource(Res.string.ponify_playlist_not_available_on_device),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    if (entry.durationMs > 0L) {
                                        Text(
                                            text = formatPonifyDuration(entry.durationMs),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    if (!isLocal) {
                                        if (dlItem != null) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else if (entry.manifestTrack != null) {
                                            IconButton(onClick = { onDownloadTrack(entry.id) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Download,
                                                    contentDescription = stringResource(Res.string.ponify_download),
                                                    tint = colors.primary,
                                                )
                                            }
                                        }
                                    }
                                    if (canMutate && playlist.manifestPlaylist != null) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = bridge.removeTrackFromPlaylist(playlist.manifestPlaylist.id, entry.id)
                                                    if (res.isSuccess) {
                                                        onReload()
                                                    } else {
                                                        onNotice(res.exceptionOrNull()?.message ?: actionFailedText)
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(Res.string.ponify_playlist_remove_track),
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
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

    if (showRenameDialog && playlist?.manifestPlaylist != null) {
        PonifyRenamePlaylistDialog(
            initialName = playlist.name,
            onDismiss = { showRenameDialog = false },
            onRename = { newName ->
                showRenameDialog = false
                scope.launch {
                    val res = bridge.renamePlaylist(playlist.manifestPlaylist.id, newName)
                    if (res.isSuccess) {
                        onNotice(renamedText)
                        onReload()
                    } else {
                        onNotice(res.exceptionOrNull()?.message ?: actionFailedText)
                    }
                }
            },
        )
    }

    if (showDeleteDialog && playlist?.manifestPlaylist != null) {
        PonifyDeletePlaylistDialog(
            playlistName = playlist.name,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                scope.launch {
                    val res = bridge.deletePlaylist(playlist.manifestPlaylist.id)
                    if (res.isSuccess) {
                        onNotice(deletedText)
                        onReload()
                        onBack()
                    } else {
                        onNotice(res.exceptionOrNull()?.message ?: actionFailedText)
                    }
                }
            },
        )
    }
}
