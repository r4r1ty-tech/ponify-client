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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.LocalPlaylist
import com.varuna.rustify.bridge.effectiveCoverUrl
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.ui.LocalAppPlatform
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_albums
import com.varuna.rustify.ui.resources.ponify_albums_plural
import com.varuna.rustify.ui.resources.ponify_create
import com.varuna.rustify.ui.resources.ponify_create_playlist_title
import com.varuna.rustify.ui.resources.ponify_discover
import com.varuna.rustify.ui.resources.ponify_discover_dismiss_cta
import com.varuna.rustify.ui.resources.ponify_discover_quick_subtitle
import com.varuna.rustify.ui.resources.ponify_empty_home_recent_hint
import com.varuna.rustify.ui.resources.ponify_home
import com.varuna.rustify.ui.resources.ponify_import
import com.varuna.rustify.ui.resources.ponify_import_action
import com.varuna.rustify.ui.resources.ponify_import_playlist_title
import com.varuna.rustify.ui.resources.ponify_liked_in_manifest
import com.varuna.rustify.ui.resources.ponify_liked_title
import com.varuna.rustify.ui.resources.ponify_manifest_albums_count
import com.varuna.rustify.ui.resources.ponify_playlist_create_or_import
import com.varuna.rustify.ui.resources.ponify_playlists
import com.varuna.rustify.ui.resources.ponify_playlists_cta_body
import com.varuna.rustify.ui.resources.ponify_playlists_cta_title
import com.varuna.rustify.ui.resources.ponify_recently_added
import com.varuna.rustify.ui.resources.ponify_sync_configured_suffix
import com.varuna.rustify.ui.resources.ponify_tracks_plural
import com.varuna.rustify.ui.resources.ponify_unknown_artist
import com.varuna.rustify.ui.resources.ponify_your_mix
import com.varuna.rustify.ui.theme.SpotikShapeCache
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
private fun QuickPlayBar(
    title: String,
    subtitle: String,
    coverUrls: List<String>,
    isWide: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val collageSize: Dp = if (isWide) 72.dp else 56.dp
    val pad: Dp = if (isWide) 20.dp else 14.dp
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(pad),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickPlayCollage(coverUrls = coverUrls, size = collageSize)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                PonifyPlayShuffleButtons(
                    onPlay = onPlay,
                    onShuffle = onShuffle,
                    enabled = true,
                    height = 44.dp,
                    modifier = Modifier.width(280.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(pad),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickPlayCollage(coverUrls = coverUrls, size = collageSize)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                PonifyPlayShuffleButtons(
                    onPlay = onPlay,
                    onShuffle = onShuffle,
                    enabled = true,
                    height = 44.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun QuickPlayCollage(
    coverUrls: List<String>,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    if (coverUrls.isEmpty()) {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(size * 0.45f),
            )
        }
        return
    }
    PonifyPlaylistMosaic(
        coverUrl = null,
        coverUrls = coverUrls,
        size = size,
        corner = 16.dp,
        modifier = modifier,
    )
}

const val PONIFY_HOME_IMPORT_CTA_DISMISSED_KEY = "ponify_home_import_cta_dismissed"

@Composable
private fun PlaylistsEmptyCtaCard(
    onImport: () -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val leadingShapes = ButtonGroupDefaults.connectedLeadingButtonShapes()
    val trailingShapes = ButtonGroupDefaults.connectedTrailingButtonShapes()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(SpotikShapeCache.emptyCookie)
                        .background(colors.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = colors.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.ponify_playlists_cta_title),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(Res.string.ponify_playlists_cta_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(Res.string.ponify_discover_dismiss_cta),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                Button(
                    onClick = onImport,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    shapes = ButtonDefaults.shapes(
                        shape = leadingShapes.shape,
                        pressedShape = leadingShapes.pressedShape,
                    ),
                ) {
                    Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.ponify_import_action),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = onCreate,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    shapes = ButtonDefaults.shapes(
                        shape = trailingShapes.shape,
                        pressedShape = trailingShapes.pressedShape,
                    ),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.ponify_create),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickLink(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .ponifyPressScale(interactionSource)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun PonifyHomeScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    localPlaylists: List<LocalPlaylist>,
    player: PlayerController,
    onNavigate: (PonifyRoute) -> Unit,
    onOpenSettings: () -> Unit,
    showCompactShortcuts: Boolean = false,
    bridge: PonifyBridge = EmptyPonifyBridge,
    onOpenConnect: () -> Unit = {},
    onOpenCreatePlaylist: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val prefs = LocalAppPlatform.current.prefs()
    val scope = rememberCoroutineScope()
    var importCtaDismissed by remember(prefs) {
        mutableStateOf(prefs.getBoolean(PONIFY_HOME_IMPORT_CTA_DISMISSED_KEY, false))
    }
    val unknownArtist = stringResource(Res.string.ponify_unknown_artist)
    val albums = remember(localTracks, status.tracks, unknownArtist) {
        localAlbums(localTracks, unknownArtist, status.tracks)
    }
    val likedCount = remember(status.tracks) { status.tracks.count { it.isLiked } }
    val recent = remember(localTracks) {
        localTracks.sortedByDescending { it.addedAt ?: "" }.take(8)
    }
    val heroCovers = remember(recent, status.tracks) {
        val localUrls = recent.mapNotNull { track ->
            ponifyCoverUrl(
                track.effectiveCoverUrl(),
                ponifyArtworkForLocalTrack(track.name, track.artists.map { it.name }, status.tracks),
            )
        }
        val manifestUrls = status.tracks.mapNotNull { it.artworkUrl?.takeIf(String::isNotBlank) }
        (localUrls + manifestUrls).distinct().take(4)
    }
    val mergedPlaylists = remember(status, localPlaylists, localTracks) {
        mergePonifyPlaylists(status, localPlaylists, localTracks)
    }
    var showAddMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        // Home header: headlineMediumEmphasized + 2 compact tonal buttons (Connect, +)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (showCompactShortcuts) 16.dp else 20.dp, vertical = if (showCompactShortcuts) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.ponify_home),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            LocalPonifyDownloadIndicator.current?.invoke()
            PonifyConnectIconButton(
                bridge = bridge,
                onClick = onOpenConnect,
                buttonSize = 40.dp,
                containerColor = colors.surfaceContainerHigh,
            )
            Box {
                FilledTonalIconButton(
                    onClick = { showAddMenu = true },
                    modifier = Modifier.size(40.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(Res.string.ponify_playlist_create_or_import),
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = showAddMenu,
                    onDismissRequest = { showAddMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.ponify_create_playlist_title)) },
                        leadingIcon = { Icon(Icons.Rounded.Add, null) },
                        onClick = {
                            showAddMenu = false
                            onOpenCreatePlaylist()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.ponify_import_playlist_title)) },
                        leadingIcon = { Icon(Icons.Rounded.CloudDownload, null) },
                        onClick = {
                            showAddMenu = false
                            onNavigate(PonifyRoute.ImportPlaylist)
                        },
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 720.dp
            val isWideQuickLinks = maxWidth >= 760.dp
            val contentWidthModifier = Modifier.widthIn(max = 1120.dp).fillMaxWidth()

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Quick-Play bar ONLY when localTracks is non-empty (no "Welcome to Ponify" card!).
                if (localTracks.isNotEmpty()) {
                    item {
                        val tracksLabel = pluralStringResource(Res.plurals.ponify_tracks_plural, localTracks.size, localTracks.size)
                        val albumsLabel = pluralStringResource(Res.plurals.ponify_albums_plural, albums.size, albums.size)
                        QuickPlayBar(
                            title = stringResource(Res.string.ponify_your_mix),
                            subtitle = buildString {
                                append("$tracksLabel · $albumsLabel")
                                if (status.configured) append(stringResource(Res.string.ponify_sync_configured_suffix))
                            },
                            coverUrls = heroCovers,
                            isWide = isWide,
                            onPlay = { ponifyPlayLocalTracksSmart(bridge, scope, localTracks, 0, status.tracks, player) },
                            onShuffle = { ponifyShuffleLocalTracksSmart(bridge, scope, localTracks, status.tracks, player) },
                            modifier = contentWidthModifier,
                        )
                    }
                }

                // Always-visible Playlists section
                item {
                    Row(
                        modifier = contentWidthModifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PonifySectionTitle(
                            title = stringResource(Res.string.ponify_playlists),
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = { onNavigate(PonifyRoute.ImportPlaylist) },
                            modifier = Modifier.height(36.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(Res.string.ponify_import),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenCreatePlaylist,
                            modifier = Modifier.size(36.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colors.surfaceContainerHigh,
                                contentColor = colors.onSurface,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(Res.string.ponify_create_playlist_title),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                item {
                    val motionScheme = MaterialTheme.motionScheme
                    androidx.compose.animation.AnimatedVisibility(
                        visible = mergedPlaylists.isEmpty() && !importCtaDismissed,
                        enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
                    ) {
                        PlaylistsEmptyCtaCard(
                            onImport = { onNavigate(PonifyRoute.ImportPlaylist) },
                            onCreate = onOpenCreatePlaylist,
                            onDismiss = {
                                prefs.putBoolean(PONIFY_HOME_IMPORT_CTA_DISMISSED_KEY, true)
                                importCtaDismissed = true
                            },
                            modifier = contentWidthModifier,
                        )
                    }
                }
                if (mergedPlaylists.isNotEmpty() && isWide) {
                    item {
                        LazyRow(
                            modifier = contentWidthModifier,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(mergedPlaylists, key = { it.id }) { pl ->
                                PonifyPlaylistCard(
                                    playlist = pl,
                                    onClick = { onNavigate(PonifyRoute.PlaylistDetail(pl.id)) },
                                    modifier = Modifier.width(176.dp),
                                )
                            }
                        }
                    }
                } else if (mergedPlaylists.isNotEmpty()) {
                    item {
                        Column(
                            modifier = contentWidthModifier,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            mergedPlaylists.forEachIndexed { index, pl ->
                                PonifyPlaylistRow(
                                    playlist = pl,
                                    shape = ponifyGroupedRowShape(index, mergedPlaylists.size),
                                    onClick = { onNavigate(PonifyRoute.PlaylistDetail(pl.id)) },
                                )
                            }
                        }
                    }
                }

                // Quick links (Favorites, Albums, Discover)
                item {
                    val discoverSubtitle = stringResource(Res.string.ponify_discover_quick_subtitle)
                    if (isWideQuickLinks) {
                        Row(
                            modifier = contentWidthModifier,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuickLink(
                                icon = Icons.Rounded.Favorite,
                                title = stringResource(Res.string.ponify_liked_title),
                                subtitle = stringResource(Res.string.ponify_liked_in_manifest, likedCount),
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(PonifyRoute.Liked) },
                            )
                            QuickLink(
                                icon = Icons.Rounded.Album,
                                title = stringResource(Res.string.ponify_albums),
                                subtitle = stringResource(Res.string.ponify_manifest_albums_count, status.albums.size),
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(PonifyRoute.Albums) },
                            )
                            QuickLink(
                                icon = Icons.Rounded.Explore,
                                title = stringResource(Res.string.ponify_discover),
                                subtitle = discoverSubtitle,
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(PonifyRoute.Discover) },
                            )
                        }
                    } else {
                        Column(
                            modifier = contentWidthModifier,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            QuickLink(
                                icon = Icons.Rounded.Favorite,
                                title = stringResource(Res.string.ponify_liked_title),
                                subtitle = stringResource(Res.string.ponify_liked_in_manifest, likedCount),
                                shape = ponifyGroupedRowShape(0, 3),
                                onClick = { onNavigate(PonifyRoute.Liked) },
                            )
                            QuickLink(
                                icon = Icons.Rounded.Album,
                                title = stringResource(Res.string.ponify_albums),
                                subtitle = stringResource(Res.string.ponify_manifest_albums_count, status.albums.size),
                                shape = ponifyGroupedRowShape(1, 3),
                                onClick = { onNavigate(PonifyRoute.Albums) },
                            )
                            QuickLink(
                                icon = Icons.Rounded.Explore,
                                title = stringResource(Res.string.ponify_discover),
                                subtitle = discoverSubtitle,
                                shape = ponifyGroupedRowShape(2, 3),
                                onClick = { onNavigate(PonifyRoute.Discover) },
                            )
                        }
                    }
                }

                // Recently added (compact hint when empty, no giant void)
                item {
                    PonifySectionTitle(
                        title = stringResource(Res.string.ponify_recently_added),
                        modifier = contentWidthModifier.padding(top = 4.dp),
                    )
                }
                if (localTracks.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.surfaceContainerLow,
                            modifier = contentWidthModifier,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.ponify_empty_home_recent_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    item {
                        Column(
                            modifier = contentWidthModifier,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            recent.forEachIndexed { index, track ->
                                PonifyTrackRow(
                                    track = track,
                                    onClick = { ponifyPlayLocalTracksSmart(bridge, scope, localTracks, localTracks.indexOf(track).coerceAtLeast(0), status.tracks, player) },
                                    shape = ponifyGroupedRowShape(index, recent.size),
                                    trailing = {
                                        Text(
                                            formatPonifyDuration(track.durationMs.toLong()),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = colors.onSurfaceVariant,
                                        )
                                    },
                                    fallbackCoverUrl = ponifyArtworkForLocalTrack(track.name, track.artists.map { it.name }, status.tracks),
                                )
                            }
                        }
                    }
                }

                if (albums.isNotEmpty()) {
                    item {
                        PonifySectionTitle(
                            title = stringResource(Res.string.ponify_albums),
                            modifier = contentWidthModifier.padding(top = 4.dp),
                        )
                    }
                    item {
                        LazyRow(
                            modifier = contentWidthModifier,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(albums.take(12), key = { it.key }) { album ->
                                PonifyAlbumGridCard(
                                    album = album,
                                    onClick = { onNavigate(PonifyRoute.LocalAlbumDetail(album.key)) },
                                    modifier = Modifier.width(190.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
