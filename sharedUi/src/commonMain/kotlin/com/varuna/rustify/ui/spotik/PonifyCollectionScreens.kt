@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import com.varuna.rustify.ui.resources.ponify_add_favorite
import com.varuna.rustify.ui.resources.ponify_advanced
import com.varuna.rustify.ui.resources.ponify_album
import com.varuna.rustify.ui.resources.ponify_album_not_found
import com.varuna.rustify.ui.resources.ponify_album_present_of
import com.varuna.rustify.ui.resources.ponify_albums
import com.varuna.rustify.ui.resources.ponify_all
import com.varuna.rustify.ui.resources.ponify_amoled
import com.varuna.rustify.ui.resources.ponify_amoled_desc
import com.varuna.rustify.ui.resources.ponify_appearance_and_language
import com.varuna.rustify.ui.resources.ponify_appearance_desc
import com.varuna.rustify.ui.resources.ponify_artists
import com.varuna.rustify.ui.resources.ponify_auto_download
import com.varuna.rustify.ui.resources.ponify_auto_download_desc
import com.varuna.rustify.ui.resources.ponify_auto_sync
import com.varuna.rustify.ui.resources.ponify_auto_sync_desc
import com.varuna.rustify.ui.resources.ponify_auto_sync_fmt
import com.varuna.rustify.ui.resources.ponify_back
import com.varuna.rustify.ui.resources.ponify_back_to_albums
import com.varuna.rustify.ui.resources.ponify_back_to_library
import com.varuna.rustify.ui.resources.ponify_cancel
import com.varuna.rustify.ui.resources.ponify_clear_token
import com.varuna.rustify.ui.resources.ponify_close
import com.varuna.rustify.ui.resources.ponify_collapse
import com.varuna.rustify.ui.resources.ponify_colors_theme
import com.varuna.rustify.ui.resources.ponify_complete
import com.varuna.rustify.ui.resources.ponify_connect_ponify
import com.varuna.rustify.ui.resources.ponify_connect_server_token
import com.varuna.rustify.ui.resources.ponify_connected
import com.varuna.rustify.ui.resources.ponify_cursor
import com.varuna.rustify.ui.resources.ponify_default_preset
import com.varuna.rustify.ui.resources.ponify_device_id
import com.varuna.rustify.ui.resources.ponify_diagnostics_logs
import com.varuna.rustify.ui.resources.ponify_download
import com.varuna.rustify.ui.resources.ponify_download_album
import com.varuna.rustify.ui.resources.ponify_download_error
import com.varuna.rustify.ui.resources.ponify_download_cancel
import com.varuna.rustify.ui.resources.ponify_download_err_cancelled
import com.varuna.rustify.ui.resources.ponify_download_err_manual
import com.varuna.rustify.ui.resources.ponify_download_err_qbit
import com.varuna.rustify.ui.resources.ponify_download_err_soulseek
import com.varuna.rustify.ui.resources.ponify_download_err_unknown
import com.varuna.rustify.ui.resources.ponify_download_err_youtube
import com.varuna.rustify.ui.resources.ponify_download_progress_count
import com.varuna.rustify.ui.resources.ponify_download_progress_stats
import com.varuna.rustify.ui.resources.ponify_download_progress_title
import com.varuna.rustify.ui.resources.ponify_download_summary
import com.varuna.rustify.ui.resources.ponify_download_missing_fmt
import com.varuna.rustify.ui.resources.ponify_download_queue
import com.varuna.rustify.ui.resources.ponify_download_queue_empty
import com.varuna.rustify.ui.resources.ponify_downloads_desc
import com.varuna.rustify.ui.resources.ponify_downloads_memory
import com.varuna.rustify.ui.resources.ponify_empty_library_body
import com.varuna.rustify.ui.resources.ponify_empty_library_not_configured
import com.varuna.rustify.ui.resources.ponify_empty_local_albums_body
import com.varuna.rustify.ui.resources.ponify_favorites
import com.varuna.rustify.ui.resources.ponify_files_fmt
import com.varuna.rustify.ui.resources.ponify_from_cover
import com.varuna.rustify.ui.resources.ponify_hero_tag
import com.varuna.rustify.ui.resources.ponify_home
import com.varuna.rustify.ui.resources.ponify_home_stats_fmt
import com.varuna.rustify.ui.resources.ponify_idle
import com.varuna.rustify.ui.resources.ponify_in_favorites
import com.varuna.rustify.ui.resources.ponify_in_liked
import com.varuna.rustify.ui.resources.ponify_language
import com.varuna.rustify.ui.resources.ponify_last_sync
import com.varuna.rustify.ui.resources.ponify_later
import com.varuna.rustify.ui.resources.ponify_library
import com.varuna.rustify.ui.resources.ponify_library_title
import com.varuna.rustify.ui.resources.ponify_liked_count_fmt
import com.varuna.rustify.ui.resources.ponify_liked_downloaded_chip_fmt
import com.varuna.rustify.ui.resources.ponify_liked_downloaded_empty_body
import com.varuna.rustify.ui.resources.ponify_liked_downloaded_empty_title
import com.varuna.rustify.ui.resources.ponify_liked_downloaded_fmt
import com.varuna.rustify.ui.resources.ponify_liked_in_manifest
import com.varuna.rustify.ui.resources.ponify_liked_short
import com.varuna.rustify.ui.resources.ponify_liked_title
import com.varuna.rustify.ui.resources.ponify_show_all
import com.varuna.rustify.ui.resources.ponify_sort_label
import com.varuna.rustify.ui.resources.ponify_listen
import com.varuna.rustify.ui.resources.ponify_local_albums
import com.varuna.rustify.ui.resources.ponify_local_tracks
import com.varuna.rustify.ui.resources.ponify_lyrics_short
import com.varuna.rustify.ui.resources.ponify_m3u_folder
import com.varuna.rustify.ui.resources.ponify_manifest_albums
import com.varuna.rustify.ui.resources.ponify_manifest_albums_count
import com.varuna.rustify.ui.resources.ponify_manual
import com.varuna.rustify.ui.resources.ponify_next
import com.varuna.rustify.ui.resources.ponify_no_albums_body
import com.varuna.rustify.ui.resources.ponify_no_albums_title
import com.varuna.rustify.ui.resources.ponify_no_artists_title
import com.varuna.rustify.ui.resources.ponify_no_favorites_body
import com.varuna.rustify.ui.resources.ponify_no_favorites_title
import com.varuna.rustify.ui.resources.ponify_no_file
import com.varuna.rustify.ui.resources.ponify_no_liked_body
import com.varuna.rustify.ui.resources.ponify_no_liked_title
import com.varuna.rustify.ui.resources.ponify_no_local_music_title
import com.varuna.rustify.ui.resources.ponify_no_playlists_body
import com.varuna.rustify.ui.resources.ponify_no_playlists_title
import com.varuna.rustify.ui.resources.ponify_no_tracks_title
import com.varuna.rustify.ui.resources.ponify_not_written_yet
import com.varuna.rustify.ui.resources.ponify_nothing_found_body
import com.varuna.rustify.ui.resources.ponify_nothing_found_title
import com.varuna.rustify.ui.resources.ponify_nothing_playing_body
import com.varuna.rustify.ui.resources.ponify_nothing_playing_title
import com.varuna.rustify.ui.resources.ponify_now_playing
import com.varuna.rustify.ui.resources.ponify_on_device
import com.varuna.rustify.ui.resources.ponify_onboarding_body
import com.varuna.rustify.ui.resources.ponify_pause
import com.varuna.rustify.ui.resources.ponify_phase
import com.varuna.rustify.ui.resources.ponify_play
import com.varuna.rustify.ui.resources.ponify_playback
import com.varuna.rustify.ui.resources.ponify_playback_desc
import com.varuna.rustify.ui.resources.ponify_playlists
import com.varuna.rustify.ui.resources.ponify_ponify_manifest
import com.varuna.rustify.ui.resources.ponify_ponify_server
import com.varuna.rustify.ui.resources.ponify_ponify_token
import com.varuna.rustify.ui.resources.ponify_previous
import com.varuna.rustify.ui.resources.ponify_provide_token
import com.varuna.rustify.ui.resources.ponify_queue
import com.varuna.rustify.ui.resources.ponify_queue_empty
import com.varuna.rustify.ui.resources.ponify_recently_added
import com.varuna.rustify.ui.resources.ponify_repeat
import com.varuna.rustify.ui.resources.ponify_retry
import com.varuna.rustify.ui.resources.ponify_russian
import com.varuna.rustify.ui.resources.ponify_save
import com.varuna.rustify.ui.resources.ponify_save_and_connect
import com.varuna.rustify.ui.resources.ponify_search
import com.varuna.rustify.ui.resources.ponify_search_empty_body
import com.varuna.rustify.ui.resources.ponify_search_empty_title
import com.varuna.rustify.ui.resources.ponify_search_library
import com.varuna.rustify.ui.resources.ponify_search_liked
import com.varuna.rustify.ui.resources.ponify_search_placeholder
import com.varuna.rustify.ui.resources.ponify_search_settings
import com.varuna.rustify.ui.resources.ponify_server
import com.varuna.rustify.ui.resources.ponify_server_fmt
import com.varuna.rustify.ui.resources.ponify_server_token
import com.varuna.rustify.ui.resources.ponify_settings
import com.varuna.rustify.ui.resources.ponify_shuffle
import com.varuna.rustify.ui.resources.ponify_sort_newest
import com.varuna.rustify.ui.resources.ponify_sort_oldest
import com.varuna.rustify.ui.resources.ponify_sort_title
import com.varuna.rustify.ui.resources.ponify_sort_top
import com.varuna.rustify.ui.resources.ponify_sound
import com.varuna.rustify.ui.resources.ponify_sound_desc
import com.varuna.rustify.ui.resources.ponify_sources
import com.varuna.rustify.ui.resources.ponify_sources_desc
import com.varuna.rustify.ui.resources.ponify_status
import com.varuna.rustify.ui.resources.ponify_sync
import com.varuna.rustify.ui.resources.ponify_sync_configured_suffix
import com.varuna.rustify.ui.resources.ponify_sync_default_desc
import com.varuna.rustify.ui.resources.ponify_sync_now
import com.varuna.rustify.ui.resources.ponify_sync_title
import com.varuna.rustify.ui.resources.ponify_syncing
import com.varuna.rustify.ui.resources.ponify_system
import com.varuna.rustify.ui.resources.ponify_test_connection
import com.varuna.rustify.ui.resources.ponify_theme
import com.varuna.rustify.ui.resources.ponify_token_cleared
import com.varuna.rustify.ui.resources.ponify_token_missing
import com.varuna.rustify.ui.resources.ponify_token_saved_file
import com.varuna.rustify.ui.resources.ponify_token_saved_last4_fmt
import com.varuna.rustify.ui.resources.ponify_token_saved_masked
import com.varuna.rustify.ui.resources.ponify_tracks
import com.varuna.rustify.ui.resources.ponify_tracks_count
import com.varuna.rustify.ui.resources.ponify_tracks_plural
import com.varuna.rustify.ui.resources.ponify_liked_summary_fmt
import org.jetbrains.compose.resources.pluralStringResource
import com.varuna.rustify.ui.resources.ponify_unknown_artist
import com.varuna.rustify.ui.resources.ponify_untitled
import com.varuna.rustify.ui.resources.ponify_welcome
import com.varuna.rustify.ui.resources.ponify_write_m3u
import com.varuna.rustify.ui.resources.ponify_write_m3u_desc
import com.varuna.rustify.ui.resources.ponify_your_mix
import com.varuna.rustify.ui.resources.ponify_album_v1_notice
import com.varuna.rustify.ui.resources.ponify_theme_system
import com.varuna.rustify.ui.resources.ponify_theme_light
import com.varuna.rustify.ui.resources.ponify_theme_dark
import com.varuna.rustify.ui.resources.ponify_preset_ocean
import com.varuna.rustify.ui.resources.ponify_preset_mint
import com.varuna.rustify.ui.resources.ponify_preset_forest
import com.varuna.rustify.ui.resources.ponify_preset_amber
import com.varuna.rustify.ui.resources.ponify_preset_sunset
import com.varuna.rustify.ui.resources.ponify_preset_rose
import com.varuna.rustify.ui.resources.ponify_preset_lavender
import com.varuna.rustify.ui.resources.ponify_preset_graphite
import com.varuna.rustify.ui.resources.ponify_pending_ops
import com.varuna.rustify.ui.resources.ponify_wanted
import com.varuna.rustify.ui.resources.ponify_quality_ask
import com.varuna.rustify.ui.resources.ponify_create
import com.varuna.rustify.ui.resources.ponify_import_action
import com.varuna.rustify.ui.resources.ponify_quality_available_sources
import com.varuna.rustify.ui.resources.ponify_quality_best
import com.varuna.rustify.ui.resources.ponify_quality_best_desc
import com.varuna.rustify.ui.resources.ponify_quality_dialog_title
import com.varuna.rustify.ui.resources.ponify_quality_lossless
import com.varuna.rustify.ui.resources.ponify_quality_lossless_desc
import com.varuna.rustify.ui.resources.ponify_quality_lossy
import com.varuna.rustify.ui.resources.ponify_quality_lossy_desc
import com.varuna.rustify.ui.resources.ponify_quality_remember
import com.varuna.rustify.ui.resources.ponify_quality_setting_desc
import com.varuna.rustify.ui.resources.ponify_quality_setting_title
import com.varuna.rustify.ui.resources.ponify_quality_start_download

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.window.Dialog
import com.varuna.rustify.ui.screens.SettingsScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import coil3.compose.AsyncImage
import com.varuna.rustify.bridge.effectiveCoverUrl
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.LocalAlbums
import com.varuna.rustify.bridge.SpotifyRepository
import com.varuna.rustify.platform.SpotikMode
import com.varuna.rustify.player.AudioPlayerState
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.player.RepeatMode
import com.varuna.rustify.ui.AppServices
import com.varuna.rustify.ui.AppShell
import com.varuna.rustify.ui.LocalAppPlatform
import com.varuna.rustify.ui.LocalAppServices
import com.varuna.rustify.ui.ShellHost
import com.varuna.rustify.ui.isLandscape
import com.varuna.rustify.ui.theme.Look
import com.varuna.rustify.ui.theme.RustifySwitch
import com.varuna.rustify.ui.theme.SpotikShapeCache
import com.varuna.rustify.ui.theme.SpotikSymbol
import com.varuna.rustify.ui.theme.SpotikSymbols
import com.varuna.rustify.ui.theme.SpotikTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.nav_home
import com.varuna.rustify.ui.resources.nav_library
import com.varuna.rustify.ui.resources.nav_search
import com.varuna.rustify.ui.resources.settings_title


@Composable
internal fun PonifySearchScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    player: PlayerController,
    downloadProgress: PonifyDownloadProgress = PonifyDownloadProgress(),
    onOpenLocalAlbum: (String) -> Unit,
    onOpenManifestAlbum: (String) -> Unit,
    onDownloadTrack: (String) -> Unit,
) {
    val bridge = LocalAppServices.current.ponifyBridge() ?: EmptyPonifyBridge
    val remoteSession by bridge.remoteSession.collectAsState()
    val isRemote = remoteSession != null
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PonifyFilter.ALL) }
    com.varuna.rustify.ui.PlatformBackHandler(enabled = query.isNotEmpty()) { query = "" }
    val filters = listOf(PonifyFilter.ALL, PonifyFilter.TRACKS, PonifyFilter.ALBUMS, PonifyFilter.ARTISTS)
    val q = query.trim().lowercase()
    val localHits = if (q.isBlank()) emptyList() else localTracks.filter { t ->
        t.name.lowercase().contains(q) || t.artists.any { it.name.lowercase().contains(q) } || (t.album?.name.orEmpty()).lowercase().contains(q)
    }
    val manifestHits = if (q.isBlank()) emptyList() else status.tracks.filter { t ->
        t.title.lowercase().contains(q) || t.artists.any { it.lowercase().contains(q) } || t.album.orEmpty().lowercase().contains(q)
    }.filter { mt -> localHits.none { it.name.equals(mt.title, ignoreCase = true) } }.take(20)
    val localAlbumHits = if (q.isBlank()) emptyList() else localAlbums(localTracks, stringResource(Res.string.ponify_unknown_artist), status.tracks).filter { a ->
        a.name.lowercase().contains(q) || a.artist.lowercase().contains(q)
    }
    val manifestAlbumHits = if (q.isBlank()) emptyList() else status.albums.filter { a ->
        a.title.lowercase().contains(q) || a.artist.lowercase().contains(q)
    }
    val localArtistHits = if (q.isBlank()) emptyList() else localTracks
        .flatMap { t -> t.artists.map { it.name } }
        .filter { it.isNotBlank() && it.lowercase().contains(q) }
        .distinct()
        .take(20)
    val hasAny = localHits.isNotEmpty() || manifestHits.isNotEmpty() || localAlbumHits.isNotEmpty() ||
        manifestAlbumHits.isNotEmpty() || localArtistHits.isNotEmpty()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(title = stringResource(Res.string.ponify_search))
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PonifySearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(Res.string.ponify_search_placeholder),
                    modifier = Modifier.widthIn(max = 560.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label(), style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }
        }
        when {
            q.isBlank() -> PonifyEmptyState(
                icon = Icons.Rounded.Search,
                title = stringResource(Res.string.ponify_search_empty_title),
                body = stringResource(Res.string.ponify_search_empty_body),
                modifier = Modifier.weight(1f),
            )
            !hasAny -> PonifyEmptyState(
                icon = Icons.Rounded.Search,
                title = stringResource(Res.string.ponify_nothing_found_title),
                body = stringResource(Res.string.ponify_nothing_found_body),
                modifier = Modifier.weight(1f),
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (filter == PonifyFilter.ALL || filter == PonifyFilter.TRACKS) {
                    if (localHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_local_tracks), Modifier.padding(top = 8.dp, bottom = 4.dp)) }
                    itemsIndexed(localHits, key = { i, t -> t.id ?: "l$i" }) { i, t ->
                        PonifyTrackRow(
                            track = t,
                            onClick = { ponifyPlayLocalTracksSmart(bridge, scope, localHits, i, status.tracks, player) },
                            shape = ponifyGroupedRowShape(i, localHits.size),
                            trailing = {
                                Text(
                                    formatPonifyDuration(t.durationMs.toLong()),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            fallbackCoverUrl = ponifyArtworkForLocalTrack(t.name, t.artists.map { it.name }, status.tracks),
                        )
                    }
                    if (manifestHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_ponify_manifest), Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                    itemsIndexed(manifestHits, key = { _, it -> it.id }) { i, t ->
                        val playable = ponifyPlayableTrack(t, localTracks)
                        val wanted = status.wanted.firstOrNull { it.trackId == t.id }
                        val trackItem = downloadProgress.items.firstOrNull { it.trackId == t.id }
                        val downloadItem = trackItem?.takeIf { it.phase in activeDownloadPhases(downloadProgress.running) }
                        val isError = !t.onDevice && (
                            wanted?.state == "failed" || wanted?.state == "needs_manual" ||
                                trackItem?.phase == PonifyDownloadItemPhase.FAILED ||
                                trackItem?.phase == PonifyDownloadItemPhase.NEEDS_MANUAL
                            )
                        val errorRaw = wanted?.lastError ?: trackItem?.error
                        Surface(
                            shape = ponifyGroupedRowShape(i, manifestHits.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = playable != null || isRemote) {
                                if (isRemote) {
                                    bridge.playTrackSmart(manifestHits, i, status.tracks, player)
                                } else {
                                    playable?.let { track ->
                                        val list = manifestHits.mapNotNull { ponifyPlayableTrack(it, localTracks) }
                                        val idx = list.indexOf(track).coerceAtLeast(0)
                                        if (list.isNotEmpty()) player.loadPlaylist(list, idx)
                                    }
                                }
                            },
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PonifyCover(t.artworkUrl, 52.dp, 12.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(t.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artists.joinToString(", ").ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    t.album?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    if (downloadItem != null) {
                                        PonifyTrackInlineDownloadStatus(downloadItem, Modifier.padding(top = 4.dp))
                                    } else {
                                        PonifyTrackStatusOrError(
                                            onDevice = t.onDevice,
                                            wanted = wanted,
                                            isError = isError,
                                            errorRaw = errorRaw,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                                if (playable != null) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                } else if (downloadItem != null) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else if (!t.onDevice) {
                                    IconButton(onClick = { onDownloadTrack(t.id) }) {
                                        Icon(
                                            imageVector = if (isError) Icons.Rounded.Refresh else Icons.Rounded.Download,
                                            contentDescription = stringResource(if (isError) Res.string.ponify_retry else Res.string.ponify_download),
                                            tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (filter == PonifyFilter.ALL || filter == PonifyFilter.ALBUMS) {
                    if (localAlbumHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_local_albums), Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                    itemsIndexed(localAlbumHits, key = { _, a -> "la-${a.key}" }) { i, a ->
                        Surface(
                            shape = ponifyGroupedRowShape(i, localAlbumHits.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { onOpenLocalAlbum(a.key) },
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PonifyCover(a.cover, 76.dp, 18.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(a.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(a.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pluralStringResource(Res.plurals.ponify_tracks_plural, a.tracks.size, a.tracks.size), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (manifestAlbumHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_manifest_albums), Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                    itemsIndexed(manifestAlbumHits, key = { _, a -> "ma-${a.key}" }) { i, a ->
                        Surface(
                            shape = ponifyGroupedRowShape(i, manifestAlbumHits.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { onOpenManifestAlbum(a.key) },
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PonifyCover(a.artworkUrl, 76.dp, 18.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(a.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(a.artist.ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(stringResource(Res.string.ponify_album_present_of, a.presentCount, a.expectedTotal), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                if (filter == PonifyFilter.ALL || filter == PonifyFilter.ARTISTS) {
                    if (localArtistHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_artists), Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                    itemsIndexed(localArtistHits, key = { _, name -> "artist-$name" }) { i, name ->
                        val artistTracks = localTracks.filter { t -> t.artists.any { it.name.equals(name, ignoreCase = true) } }
                        Surface(
                            shape = ponifyGroupedRowShape(i, localArtistHits.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { if (artistTracks.isNotEmpty()) ponifyPlayLocalTracksSmart(bridge, scope, artistTracks, 0, status.tracks, player) },
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pluralStringResource(Res.plurals.ponify_tracks_plural, artistTracks.size, artistTracks.size), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
internal fun PonifyLibraryScreen(
    spotifyRepo: SpotifyRepository,
    localTracks: List<FullTrack>,
    status: PonifySyncStatus,
    player: PlayerController,
    currentTrackId: String?,
    onOpenLocalAlbum: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (String) -> Unit = {},
    onImportPlaylist: () -> Unit = {},
    onCreatePlaylist: () -> Unit = {},
) {
    val bridge = LocalAppServices.current.ponifyBridge() ?: EmptyPonifyBridge
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(PonifyFilter.TRACKS) }
    var query by remember { mutableStateOf("") }
    val tabs = listOf(PonifyFilter.TRACKS, PonifyFilter.ALBUMS, PonifyFilter.ARTISTS, PonifyFilter.PLAYLISTS, PonifyFilter.FAVORITES)
    val q = query.trim().lowercase()
    val unknownArtist = stringResource(Res.string.ponify_unknown_artist)
    val filtered = remember(localTracks, q) {
        if (q.isBlank()) localTracks else localTracks.filter { t ->
            t.name.lowercase().contains(q) || t.artists.any { it.name.lowercase().contains(q) } || (t.album?.name.orEmpty()).lowercase().contains(q)
        }
    }
    val albums = remember(filtered, unknownArtist, status.tracks) {
        localAlbums(filtered, unknownArtist, status.tracks)
    }
    val artists = remember(filtered, unknownArtist) {
        filtered.flatMap { t -> t.artists.ifEmpty { listOf(com.varuna.rustify.bridge.SimpleArtist(name = unknownArtist)) }.map { it.name to t } }
            .groupBy({ it.first }, { it.second }).toList().sortedBy { it.first.lowercase() }
    }
    val localPlaylists = spotifyRepo.localPlaylists.toList()
    val mergedPlaylists = remember(status, localPlaylists, localTracks) {
        mergePonifyPlaylists(status, localPlaylists, localTracks)
    }
    val favorites = spotifyRepo.localFavoriteTracks()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(
                title = stringResource(Res.string.ponify_library_title),
                actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, stringResource(Res.string.ponify_settings)) } },
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PonifySearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(Res.string.ponify_search_library),
                    modifier = Modifier.widthIn(max = 560.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs) { t ->
                    FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t.label(), style = MaterialTheme.typography.labelLarge) })
                }
            }
        }
        AnimatedContent(
            targetState = tab,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val forward = tabs.indexOf(targetState) >= tabs.indexOf(initialState)
                (
                    (slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) {
                        if (forward) it / 20 else -it / 20
                    } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(150, easing = FastOutSlowInEasing)) {
                            if (forward) -it / 20 else it / 20
                        } + fadeOut(tween(120)))
                    ).using(SizeTransform(clip = false))
            },
            label = "libraryTab",
        ) { currentTab ->
        when (currentTab) {
            PonifyFilter.TRACKS -> if (filtered.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.MusicNote, stringResource(Res.string.ponify_no_tracks_title), stringResource(Res.string.ponify_empty_library_body), Modifier.fillMaxSize())
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(filtered, key = { i, t -> t.id ?: "t$i" }) { index, track ->
                        val isCur = track.id == currentTrackId
                        PonifyTrackRow(
                            track = track,
                            isCurrent = isCur,
                            shape = ponifyGroupedRowShape(index, filtered.size, isCur),
                            onClick = { ponifyPlayLocalTracksSmart(bridge, scope, filtered, index, status.tracks, player) },
                            fallbackCoverUrl = ponifyArtworkForLocalTrack(track.name, track.artists.map { it.name }, status.tracks),
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        formatPonifyDuration(track.durationMs.toLong()),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    IconButton(onClick = { track.id?.let { spotifyRepo.toggleLocalFavorite(it) } }) {
                                        Icon(
                                            if (track.id?.let { spotifyRepo.isLocalFavorite(it) } == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            if (track.id?.let { spotifyRepo.isLocalFavorite(it) } == true) stringResource(Res.string.ponify_in_favorites) else stringResource(Res.string.ponify_add_favorite),
                                            tint = if (track.id?.let { spotifyRepo.isLocalFavorite(it) } == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
            PonifyFilter.ALBUMS -> if (albums.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_no_albums_title), stringResource(Res.string.ponify_empty_local_albums_body), Modifier.fillMaxSize())
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val cols = if (maxWidth < 600.dp) GridCells.Fixed(2) else GridCells.Adaptive(minSize = 190.dp)
                    LazyVerticalGrid(
                        columns = cols,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        gridItems(albums, key = { it.key }) { album ->
                            PonifyAlbumGridCard(album, onClick = { onOpenLocalAlbum(album.key) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            PonifyFilter.ARTISTS -> if (artists.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.MusicNote, stringResource(Res.string.ponify_no_artists_title), stringResource(Res.string.ponify_empty_local_albums_body), Modifier.fillMaxSize())
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(artists, key = { _, it -> it.first }) { index, (name, tracks) ->
                        Surface(shape = ponifyGroupedRowShape(index, artists.size), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable { ponifyPlayLocalTracksSmart(bridge, scope, tracks, 0, status.tracks, player) }) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(pluralStringResource(Res.plurals.ponify_tracks_plural, tracks.size, tracks.size), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            PonifyFilter.PLAYLISTS -> {
                val filteredPlaylists = remember(mergedPlaylists, q) {
                    if (q.isBlank()) mergedPlaylists
                    else mergedPlaylists.filter { it.name.lowercase().contains(q) }
                }
                val leadingShapes = ButtonGroupDefaults.connectedLeadingButtonShapes()
                val trailingShapes = ButtonGroupDefaults.connectedTrailingButtonShapes()
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        Button(
                            onClick = onImportPlaylist,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shapes = ButtonDefaults.shapes(
                                shape = leadingShapes.shape,
                                pressedShape = leadingShapes.pressedShape,
                            ),
                        ) {
                            Icon(Icons.Rounded.CloudDownload, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(Res.string.ponify_import_action),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(
                            onClick = onCreatePlaylist,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shapes = ButtonDefaults.shapes(
                                shape = trailingShapes.shape,
                                pressedShape = trailingShapes.pressedShape,
                            ),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(Res.string.ponify_create),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (filteredPlaylists.isEmpty()) {
                        PonifyEmptyState(
                            Icons.Rounded.QueueMusic,
                            stringResource(Res.string.ponify_no_playlists_title),
                            stringResource(Res.string.ponify_no_playlists_body),
                            Modifier.fillMaxSize(),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            itemsIndexed(filteredPlaylists, key = { _, it -> it.id }) { index, pl ->
                                PonifyPlaylistRow(
                                    playlist = pl,
                                    shape = ponifyGroupedRowShape(index, filteredPlaylists.size),
                                    onClick = { onOpenPlaylist(pl.id) },
                                )
                            }
                        }
                    }
                }
            }
            else -> if (favorites.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.Favorite, stringResource(Res.string.ponify_no_favorites_title), stringResource(Res.string.ponify_no_favorites_body), Modifier.fillMaxSize())
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(favorites, key = { i, t -> t.id ?: "f$i" }) { i, t ->
                        val isCur = t.id == currentTrackId
                        PonifyTrackRow(
                            t,
                            onClick = { ponifyPlayLocalTracksSmart(bridge, scope, favorites, i, status.tracks, player) },
                            isCurrent = isCur,
                            shape = ponifyGroupedRowShape(i, favorites.size, isCur),
                            trailing = {
                                Text(
                                    formatPonifyDuration(t.durationMs.toLong()),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            fallbackCoverUrl = ponifyArtworkForLocalTrack(t.name, t.artists.map { it.name }, status.tracks),
                        )
                    }
                }
            }
        }
        }
        }
    }
}

@Composable
internal fun PonifyLikedScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    player: PlayerController,
    downloadProgress: PonifyDownloadProgress = PonifyDownloadProgress(),
    onBack: () -> Unit,
    onDownload: (String) -> Unit,
) {
    val bridge = LocalAppServices.current.ponifyBridge() ?: EmptyPonifyBridge
    val remoteSession by bridge.remoteSession.collectAsState()
    val isRemote = remoteSession != null
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(PonifyLikedSort.NEWEST) }
    var onlyDownloaded by remember { mutableStateOf(false) }
    val allLiked = remember(status.tracks) { status.tracks.filter { it.isLiked } }
    val downloadedCount = remember(allLiked, localTracks) {
        allLiked.count { it.onDevice || localFor(it, localTracks) != null }
    }
    val selectedSort = sort
    val items = remember(status.tracks, localTracks, query, selectedSort, onlyDownloaded) {
        filterAndSortLiked(
            items = status.tracks,
            query = query,
            sort = selectedSort,
            onlyOnDevice = onlyDownloaded,
            isOnDevice = { it.onDevice || localFor(it, localTracks) != null },
        )
    }
    val playable = remember(items, localTracks) {
        items.mapNotNull { t -> ponifyPlayableTrack(t, localTracks)?.let { t to it } }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(title = stringResource(Res.string.ponify_liked_title), onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(
                        Res.string.ponify_liked_summary_fmt,
                        pluralStringResource(Res.plurals.ponify_tracks_plural, allLiked.size, allLiked.size),
                        downloadedCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                )
                PonifySearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(Res.string.ponify_search_liked),
                    modifier = Modifier.widthIn(max = 560.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PonifyLikedSortChip(
                        sort = sort,
                        onSelect = { sort = it },
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    PonifyLikedDownloadedChip(
                        checked = onlyDownloaded,
                        count = downloadedCount,
                        onToggle = { onlyDownloaded = !onlyDownloaded },
                    )
                }
                PonifyPlayShuffleButtons(
                    onPlay = {
                        if (isRemote) {
                            bridge.playTrackSmart(items, 0, status.tracks, player)
                        } else {
                            playable.firstOrNull()?.let { (_, local) -> player.loadPlaylist(playable.map { it.second }, playable.indexOfFirst { it.second == local }) }
                        }
                    },
                    onShuffle = {
                        if (isRemote) {
                            val shuffled = items.shuffled()
                            bridge.playTrackSmart(shuffled, 0, status.tracks, player)
                        } else if (playable.isNotEmpty()) {
                            player.shufflePlay(playable.map { it.second })
                        }
                    },
                    enabled = if (isRemote) items.isNotEmpty() else playable.isNotEmpty(),
                    modifier = Modifier.widthIn(max = 360.dp),
                )
            }
            val contentState = when {
                items.isNotEmpty() -> PonifyLikedContentState.LIST
                onlyDownloaded -> PonifyLikedContentState.EMPTY_DOWNLOADED
                else -> PonifyLikedContentState.EMPTY_ALL
            }
            AnimatedContent(
                targetState = contentState,
                transitionSpec = {
                    fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec())
                },
                label = "likedListState",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { state ->
                when (state) {
                    PonifyLikedContentState.EMPTY_DOWNLOADED -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            PonifyEmptyState(
                                icon = Icons.Rounded.Download,
                                title = stringResource(Res.string.ponify_liked_downloaded_empty_title),
                                body = stringResource(Res.string.ponify_liked_downloaded_empty_body),
                                action = {
                                    FilledTonalButton(
                                        onClick = { onlyDownloaded = false },
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Text(stringResource(Res.string.ponify_show_all))
                                    }
                                },
                            )
                        }
                    }
                    PonifyLikedContentState.EMPTY_ALL -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            PonifyEmptyState(
                                icon = Icons.Rounded.MusicNote,
                                title = stringResource(Res.string.ponify_no_liked_title),
                                body = stringResource(Res.string.ponify_no_liked_body),
                            )
                        }
                    }
                    PonifyLikedContentState.LIST -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(items, key = { _, it -> it.id }) { index, t ->
                            val playableTrack = ponifyPlayableTrack(t, localTracks)
                            val wanted = status.wanted.firstOrNull { it.trackId == t.id }
                            val trackItem = downloadProgress.items.firstOrNull { it.trackId == t.id }
                            val downloadItem = trackItem?.takeIf { it.phase in activeDownloadPhases(downloadProgress.running) }
                            val isError = !t.onDevice && (
                                wanted?.state == "failed" || wanted?.state == "needs_manual" ||
                                    trackItem?.phase == PonifyDownloadItemPhase.FAILED ||
                                    trackItem?.phase == PonifyDownloadItemPhase.NEEDS_MANUAL
                                )
                            val errorRaw = wanted?.lastError ?: trackItem?.error
                            Surface(
                                shape = ponifyGroupedRowShape(index, items.size),
                                color = colors.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = motionScheme.defaultEffectsSpec(),
                                        placementSpec = motionScheme.defaultSpatialSpec(),
                                        fadeOutSpec = motionScheme.fastEffectsSpec(),
                                    )
                                    .clickable(enabled = playableTrack != null || isRemote) {
                                        if (isRemote) {
                                            bridge.playTrackSmart(items, index, status.tracks, player)
                                        } else {
                                            playableTrack?.let { l ->
                                                val list = items.mapNotNull { ponifyPlayableTrack(it, localTracks) }
                                                val idx = list.indexOf(l).coerceAtLeast(0)
                                                if (list.isNotEmpty()) player.loadPlaylist(list, idx)
                                            }
                                        }
                                    },
                            ) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    PonifyCover(ponifyCoverUrl(playableTrack?.album?.images?.lastOrNull()?.url, t.artworkUrl), 52.dp, 12.dp)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(t.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(t.artists.joinToString(", ").ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        t.album?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        if (downloadItem != null) {
                                            PonifyTrackInlineDownloadStatus(downloadItem, Modifier.padding(top = 4.dp))
                                        } else {
                                            PonifyTrackStatusOrError(
                                                onDevice = t.onDevice,
                                                wanted = wanted,
                                                isError = isError,
                                                errorRaw = errorRaw,
                                                modifier = Modifier.padding(top = 4.dp),
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
                                        Text(
                                            formatPonifyDuration(t.durationMs ?: 0L),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                        if (playableTrack != null) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = colors.primary, modifier = Modifier.padding(top = 4.dp).size(20.dp))
                                        } else if (downloadItem != null) {
                                            androidx.compose.material3.CircularProgressIndicator(
                                                modifier = Modifier.padding(top = 6.dp).size(20.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else if (!t.onDevice) {
                                            IconButton(onClick = { onDownload(t.id) }) {
                                                Icon(
                                                    imageVector = if (isError) Icons.Rounded.Refresh else Icons.Rounded.Download,
                                                    contentDescription = stringResource(if (isError) Res.string.ponify_retry else Res.string.ponify_download),
                                                    tint = if (isError) colors.error else colors.primary,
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
    }
}

private enum class PonifyLikedContentState { LIST, EMPTY_DOWNLOADED, EMPTY_ALL }

@Composable
private fun ponifyLikedSortLabel(sort: PonifyLikedSort): String = when (sort) {
    PonifyLikedSort.NEWEST -> stringResource(Res.string.ponify_sort_newest)
    PonifyLikedSort.OLDEST -> stringResource(Res.string.ponify_sort_oldest)
    PonifyLikedSort.TOP -> stringResource(Res.string.ponify_sort_top)
    PonifyLikedSort.TITLE -> stringResource(Res.string.ponify_sort_title)
}

@Composable
private fun PonifyLikedSortChip(
    sort: PonifyLikedSort,
    onSelect: (PonifyLikedSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val isCompact = LocalPonifyCompactPhone.current
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            modifier = Modifier
                .ponifyPressScale(interactionSource)
                .heightIn(min = 38.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = { expanded = true },
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = if (isCompact) 10.dp else 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = stringResource(Res.string.ponify_sort_label),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                AnimatedContent(
                    targetState = sort,
                    transitionSpec = {
                        fadeIn(motionScheme.fastEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec())
                    },
                    label = "likedSortLabel",
                    modifier = Modifier.weight(1f, fill = false),
                ) { currentSort ->
                    Text(
                        text = ponifyLikedSortLabel(currentSort),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.surfaceContainerHigh,
        ) {
            PonifyLikedSort.entries.forEach { option ->
                val isSelected = option == sort
                DropdownMenuItem(
                    text = {
                        Text(
                            text = ponifyLikedSortLabel(option),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) colors.primary else colors.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun PonifyLikedDownloadedChip(
    checked: Boolean,
    count: Int,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val isCompact = LocalPonifyCompactPhone.current
    val interactionSource = remember { MutableInteractionSource() }
    val corner by animateDpAsState(
        targetValue = if (checked) 12.dp else 20.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "likedFilterCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (checked) colors.secondaryContainer else colors.surfaceContainerHigh,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "likedFilterContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (checked) colors.onSecondaryContainer else colors.onSurface,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "likedFilterContent",
    )
    val shape = RoundedCornerShape(corner)
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .ponifyPressScale(interactionSource)
            .heightIn(min = 38.dp)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onToggle,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (isCompact) 10.dp else 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 6.dp),
        ) {
            AnimatedContent(
                targetState = checked,
                transitionSpec = {
                    fadeIn(motionScheme.fastEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec())
                },
                label = "likedFilterIcon",
            ) { isChecked ->
                Icon(
                    imageVector = if (isChecked) Icons.Rounded.Check else Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = stringResource(Res.string.ponify_liked_downloaded_chip_fmt, count),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PonifyAlbumsScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onDownloadAlbum: (String) -> Unit,
) {
    val albums = status.albums
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(title = stringResource(Res.string.ponify_albums), onBack = onBack)
            if (albums.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_no_albums_title), stringResource(Res.string.ponify_no_albums_body), Modifier.weight(1f))
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val isNarrow = maxWidth < 600.dp
                    val cols = if (isNarrow) GridCells.Fixed(2) else GridCells.Adaptive(minSize = 190.dp)
                    LazyVerticalGrid(
                        columns = cols,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                    gridItems(albums, key = { it.key }) { a ->
                        val interactionSource = remember { MutableInteractionSource() }
                        val coverTrack = status.tracks.firstOrNull { it.albumKey == a.key && it.onDevice }?.let { localFor(it, localTracks) }
                        val coverUrl = ponifyCoverUrl(
                            coverTrack?.album?.images?.lastOrNull()?.url,
                            a.artworkUrl ?: ponifyAlbumArtworkUrl(a.key, status.tracks),
                        )
                        val progress = if (a.expectedTotal > 0) a.presentCount.toFloat() / a.expectedTotal else 0f
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .ponifyPressScale(interactionSource)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(interactionSource = interactionSource, indication = androidx.compose.material3.ripple()) { onOpenAlbum(a.key) },
                        ) {
                            Column(
                                Modifier.padding(if (isNarrow) 10.dp else 14.dp),
                                verticalArrangement = Arrangement.spacedBy(if (isNarrow) 8.dp else 10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                ) {
                                    if (!coverUrl.isNullOrBlank()) {
                                        AsyncImage(model = coverUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Album, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(56.dp))
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(a.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(a.artist.ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                LinearWavyProgressIndicator(
                                    progress = { progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    amplitude = { if (!a.complete && progress > 0f) 0.7f else 0f },
                                    wavelength = 24.dp,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        stringResource(Res.string.ponify_album_present_of, a.presentCount, a.expectedTotal),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (a.complete) {
                                        Spacer(Modifier.width(4.dp))
                                        PonifyPill(
                                            stringResource(Res.string.ponify_complete),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onDownloadAlbum(a.key) },
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = if (isNarrow) PaddingValues(horizontal = 10.dp, vertical = 8.dp) else ButtonDefaults.ContentPadding,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(if (isNarrow) 16.dp else 18.dp))
                                    Spacer(Modifier.width(if (isNarrow) 6.dp else 8.dp))
                                    Text(
                                        stringResource(Res.string.ponify_download_album),
                                        style = if (isNarrow) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifyAlbumDetailScreen(
    status: PonifySyncStatus,
    albumKey: String,
    localTracks: List<FullTrack>,
    player: PlayerController,
    downloadProgress: PonifyDownloadProgress = PonifyDownloadProgress(),
    onBack: () -> Unit,
    onDownloadAlbum: (String) -> Unit,
    onDownloadTrack: (String) -> Unit,
) {
    val bridge = LocalAppServices.current.ponifyBridge() ?: EmptyPonifyBridge
    val remoteSession by bridge.remoteSession.collectAsState()
    val isRemote = remoteSession != null
    val album = status.albums.firstOrNull { it.key == albumKey }
    val tracks = status.tracks.filter { it.albumKey == albumKey }
    val playable = tracks.mapNotNull { ponifyPlayableTrack(it, localTracks) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(title = album?.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.ponify_album), onBack = onBack)
            if (album == null) {
                PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_album_not_found), stringResource(Res.string.ponify_back_to_albums), Modifier.weight(1f))
            } else {
                val cover = tracks.firstOrNull { it.onDevice }?.let { localFor(it, localTracks) }
                val coverUrl = ponifyCoverUrl(
                    cover?.album?.images?.lastOrNull()?.url,
                    album.artworkUrl ?: ponifyAlbumArtworkUrl(albumKey, tracks),
                )
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    item {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            val isWide = maxWidth >= 640.dp
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(if (isWide) 28.dp else 24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (isWide) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            PonifyCover(coverUrl, 172.dp, 24.dp)
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        album.title.ifBlank { stringResource(Res.string.ponify_untitled) },
                                                        style = MaterialTheme.typography.headlineMediumEmphasized,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        album.artist.ifBlank { stringResource(Res.string.ponify_unknown_artist) },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        stringResource(Res.string.ponify_album_present_of, album.presentCount, album.expectedTotal),
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                if (album.legacyV1) {
                                                    PonifyPill(
                                                        stringResource(Res.string.ponify_album_v1_notice),
                                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    )
                                                }
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    PonifyPlayShuffleButtons(
                                                        onPlay = {
                                                            if (isRemote) bridge.playTrackSmart(tracks, 0, status.tracks, player)
                                                            else if (playable.isNotEmpty()) player.loadPlaylist(playable, 0)
                                                        },
                                                        onShuffle = {
                                                            if (isRemote) bridge.playTrackSmart(tracks.shuffled(), 0, status.tracks, player)
                                                            else if (playable.isNotEmpty()) player.shufflePlay(playable)
                                                        },
                                                        enabled = if (isRemote) tracks.isNotEmpty() else playable.isNotEmpty(),
                                                        modifier = Modifier.widthIn(max = 360.dp),
                                                    )
                                                    FilledTonalButton(
                                                        onClick = { onDownloadAlbum(albumKey) },
                                                        modifier = Modifier.height(56.dp),
                                                        shapes = ButtonDefaults.shapes(),
                                                    ) {
                                                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(stringResource(Res.string.ponify_download_album), fontWeight = FontWeight.SemiBold)
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                PonifyCover(coverUrl, 104.dp, 22.dp)
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        album.title.ifBlank { stringResource(Res.string.ponify_untitled) },
                                                        style = MaterialTheme.typography.headlineSmallEmphasized,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        album.artist.ifBlank { stringResource(Res.string.ponify_unknown_artist) },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        stringResource(Res.string.ponify_album_present_of, album.presentCount, album.expectedTotal),
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            if (album.legacyV1) {
                                                PonifyPill(
                                                    stringResource(Res.string.ponify_album_v1_notice),
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                            }
                                            PonifyPlayShuffleButtons(
                                                onPlay = {
                                                    if (isRemote) bridge.playTrackSmart(tracks, 0, status.tracks, player)
                                                    else if (playable.isNotEmpty()) player.loadPlaylist(playable, 0)
                                                },
                                                onShuffle = {
                                                    if (isRemote) bridge.playTrackSmart(tracks.shuffled(), 0, status.tracks, player)
                                                    else if (playable.isNotEmpty()) player.shufflePlay(playable)
                                                },
                                                enabled = if (isRemote) tracks.isNotEmpty() else playable.isNotEmpty(),
                                                modifier = Modifier.widthIn(max = 360.dp),
                                            )
                                            FilledTonalButton(
                                                onClick = { onDownloadAlbum(albumKey) },
                                                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                                                shapes = ButtonDefaults.shapes(),
                                            ) {
                                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text(stringResource(Res.string.ponify_download_album))
                                            }
                                        }
                                    }
                                }
                                PonifySectionTitle(stringResource(Res.string.ponify_tracks))
                            }
                        }
                    }
                    itemsIndexed(tracks, key = { _, it -> it.id }) { index, t ->
                        val local = ponifyPlayableTrack(t, localTracks)
                        val wanted = status.wanted.firstOrNull { it.trackId == t.id }
                        val trackItem = downloadProgress.items.firstOrNull { it.trackId == t.id }
                        val downloadItem = trackItem?.takeIf { it.phase in activeDownloadPhases(downloadProgress.running) }
                        val isError = !t.onDevice && (
                            wanted?.state == "failed" || wanted?.state == "needs_manual" ||
                                trackItem?.phase == PonifyDownloadItemPhase.FAILED ||
                                trackItem?.phase == PonifyDownloadItemPhase.NEEDS_MANUAL
                            )
                        val errorRaw = wanted?.lastError ?: trackItem?.error
                        Surface(shape = ponifyGroupedRowShape(index, tracks.size), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable(enabled = local != null || isRemote) {
                            if (isRemote) {
                                bridge.playTrackSmart(tracks, index, status.tracks, player)
                            } else if (local != null) {
                                val list = tracks.mapNotNull { ponifyPlayableTrack(it, localTracks) }
                                player.loadPlaylist(list, list.indexOf(local).coerceAtLeast(0))
                            }
                        }) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PonifyCover(ponifyCoverUrl(local?.album?.images?.lastOrNull()?.url, t.artworkUrl), 42.dp, 10.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(t.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artists.joinToString(", ").ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (downloadItem != null) {
                                        PonifyTrackInlineDownloadStatus(downloadItem, Modifier.padding(top = 4.dp))
                                    } else {
                                        PonifyTrackStatusOrError(
                                            onDevice = t.onDevice,
                                            wanted = wanted,
                                            isError = isError,
                                            errorRaw = errorRaw,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                                Text(
                                    formatPonifyDuration(t.durationMs ?: 0L),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (downloadItem != null) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else if (!t.onDevice) {
                                    IconButton(onClick = { onDownloadTrack(t.id) }) {
                                        Icon(
                                            imageVector = if (isError) Icons.Rounded.Refresh else Icons.Rounded.Download,
                                            contentDescription = stringResource(if (isError) Res.string.ponify_retry else Res.string.ponify_download),
                                            tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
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

private val PONIFY_ACTIVE_DOWNLOAD_PHASES = setOf(
    PonifyDownloadItemPhase.QUEUED,
    PonifyDownloadItemPhase.SEARCHING,
    PonifyDownloadItemPhase.DOWNLOADING,
    PonifyDownloadItemPhase.VERIFYING,
    PonifyDownloadItemPhase.TAGGING,
    PonifyDownloadItemPhase.IMPORTING,
)

private val PONIFY_ACTIVE_DOWNLOAD_PHASES_NO_QUEUED = setOf(
    PonifyDownloadItemPhase.SEARCHING,
    PonifyDownloadItemPhase.DOWNLOADING,
    PonifyDownloadItemPhase.VERIFYING,
    PonifyDownloadItemPhase.TAGGING,
    PonifyDownloadItemPhase.IMPORTING,
)

internal fun activeDownloadPhases(running: Boolean): Set<PonifyDownloadItemPhase> =
    if (running) PONIFY_ACTIVE_DOWNLOAD_PHASES else PONIFY_ACTIVE_DOWNLOAD_PHASES_NO_QUEUED

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PonifyTrackStatusOrError(
    onDevice: Boolean,
    wanted: PonifyWantedInfo?,
    isError: Boolean,
    errorRaw: String?,
    modifier: Modifier = Modifier,
) {
    if (onDevice) {
        PonifyPill(
            stringResource(Res.string.ponify_on_device),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = modifier,
        )
        return
    }
    if (isError) {
        val errText = ponifyDownloadErrorText(errorRaw) ?: stringResource(Res.string.ponify_download_err_manual)
        Text(
            text = errText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PonifyPill(
            stringResource(Res.string.ponify_no_file),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (wanted != null && wanted.state != "done") {
            PonifyPill(
                wanted.state,
                modifier = Modifier.widthIn(max = 120.dp),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun PonifyTrackInlineDownloadStatus(
    item: PonifyDownloadItem,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val phaseText = ponifyPhaseLabel(item.phase)
    val pctText = item.progress?.let { "${(it * 100f).toInt().coerceIn(0, 100)}%" }
    val etaText = if (item.phase == PonifyDownloadItemPhase.DOWNLOADING) ponifyEtaLabel(item.etaSeconds) else null
    val sourceText = item.source?.takeIf { it.isNotBlank() }
    val metaLine = listOfNotNull(etaText, sourceText).joinToString(" · ")
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = phaseText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (pctText != null) {
                    Text(
                        text = pctText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val p = item.progress
        if (p != null) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { p.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
                color = colors.primary,
                trackColor = colors.surfaceContainerHighest,
            )
        } else {
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
                color = colors.primary,
                trackColor = colors.surfaceContainerHighest,
            )
        }
    }
}

@Composable
internal fun PonifyLocalAlbumScreen(album: LocalAlbum?, player: PlayerController, manifestTracks: List<PonifyTrackInfo> = emptyList(), onBack: () -> Unit) {
    val bridge = LocalAppServices.current.ponifyBridge() ?: EmptyPonifyBridge
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(title = album?.name ?: stringResource(Res.string.ponify_album), onBack = onBack)
            if (album == null) {
                PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_album_not_found), stringResource(Res.string.ponify_back_to_library), Modifier.weight(1f))
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    item {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            val isWide = maxWidth >= 640.dp
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(if (isWide) 28.dp else 24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (isWide) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            PonifyCover(album.cover, 172.dp, 24.dp)
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(album.name, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                    Text(album.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(pluralStringResource(Res.plurals.ponify_tracks_plural, album.tracks.size, album.tracks.size), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                PonifyPlayShuffleButtons(
                                                    onPlay = { ponifyPlayLocalTracksSmart(bridge, scope, album.tracks, 0, manifestTracks, player) },
                                                    onShuffle = { ponifyShuffleLocalTracksSmart(bridge, scope, album.tracks, manifestTracks, player) },
                                                    enabled = album.tracks.isNotEmpty(),
                                                    modifier = Modifier.widthIn(max = 360.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                PonifyCover(album.cover, 104.dp, 22.dp)
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(album.name, style = MaterialTheme.typography.headlineSmallEmphasized)
                                                    Text(album.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(pluralStringResource(Res.plurals.ponify_tracks_plural, album.tracks.size, album.tracks.size), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            PonifyPlayShuffleButtons(
                                                onPlay = { ponifyPlayLocalTracksSmart(bridge, scope, album.tracks, 0, manifestTracks, player) },
                                                onShuffle = { ponifyShuffleLocalTracksSmart(bridge, scope, album.tracks, manifestTracks, player) },
                                                enabled = album.tracks.isNotEmpty(),
                                                modifier = Modifier.widthIn(max = 360.dp),
                                            )
                                        }
                                    }
                                }
                                PonifySectionTitle(stringResource(Res.string.ponify_tracks))
                            }
                        }
                    }
                    itemsIndexed(album.tracks, key = { i, t -> t.id ?: "track$i" }) { i, t ->
                        PonifyTrackRow(
                            t,
                            onClick = { ponifyPlayLocalTracksSmart(bridge, scope, album.tracks, i, manifestTracks, player) },
                            shape = ponifyGroupedRowShape(i, album.tracks.size),
                            trailing = {
                                Text(
                                    formatPonifyDuration(t.durationMs.toLong()),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            fallbackCoverUrl = ponifyArtworkForLocalTrack(t.name, t.artists.map { it.name }, manifestTracks),
                        )
                    }
                }
            }
        }
    }
}
