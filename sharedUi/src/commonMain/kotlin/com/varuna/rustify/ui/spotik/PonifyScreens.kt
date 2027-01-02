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
import com.varuna.rustify.ui.resources.ponify_connect_playing_on_fmt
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
import com.varuna.rustify.ui.resources.ponify_download_err_http_403
import com.varuna.rustify.ui.resources.ponify_download_err_lossless_unavailable
import com.varuna.rustify.ui.resources.ponify_download_err_manual
import com.varuna.rustify.ui.resources.ponify_download_err_network
import com.varuna.rustify.ui.resources.ponify_download_err_no_space
import com.varuna.rustify.ui.resources.ponify_download_err_qbit
import com.varuna.rustify.ui.resources.ponify_download_err_soulseek
import com.varuna.rustify.ui.resources.ponify_download_err_timeout
import com.varuna.rustify.ui.resources.ponify_download_err_torrent_download_timeout
import com.varuna.rustify.ui.resources.ponify_download_err_torrent_metadata_timeout
import com.varuna.rustify.ui.resources.ponify_download_err_torrent_no_peers
import com.varuna.rustify.ui.resources.ponify_download_err_unknown
import com.varuna.rustify.ui.resources.ponify_download_err_youtube
import com.varuna.rustify.ui.resources.ponify_download_err_youtube_not_found
import com.varuna.rustify.ui.resources.ponify_download_err_youtube_rate_limited
import com.varuna.rustify.ui.resources.ponify_download_err_youtube_unavailable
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
import com.varuna.rustify.ui.resources.ponify_liked_in_manifest
import com.varuna.rustify.ui.resources.ponify_liked_short
import com.varuna.rustify.ui.resources.ponify_liked_title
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
import com.varuna.rustify.ui.resources.ponify_remote_command_failed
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.varuna.rustify.ui.PlatformBackHandler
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


internal sealed interface PonifyRoute {
    data object Home : PonifyRoute
    data object Discover : PonifyRoute
    data class DiscoverAlbum(val provider: String, val externalId: String) : PonifyRoute
    data class DiscoverArtist(val provider: String, val externalId: String) : PonifyRoute
    data object Search : PonifyRoute
    data object Library : PonifyRoute
    data object Liked : PonifyRoute
    data object Albums : PonifyRoute
    data class AlbumDetail(val key: String) : PonifyRoute
    data class LocalAlbumDetail(val key: String) : PonifyRoute
    data class PlaylistDetail(val playlistId: String) : PonifyRoute
    data object ImportPlaylist : PonifyRoute
    data object Sync : PonifyRoute
    data object Settings : PonifyRoute
    data object Appearance : PonifyRoute
    data object NowPlaying : PonifyRoute
    data object LogViewer : PonifyRoute
    data class LegacySettings(val slot: String, val setting: String? = null) : PonifyRoute
}

/** Survives the language-change recomposition (`key(language)`): stay on the screen the user was on. */
internal object PonifyRouteMemory {
    var route: PonifyRoute? = null
}

internal data class LocalAlbum(
    val key: String,
    val name: String,
    val artist: String,
    val tracks: List<FullTrack>,
    val cover: String?,
)

internal fun localAlbums(
    tracks: List<FullTrack>,
    unknownArtist: String = "Unknown Artist",
    manifestTracks: List<PonifyTrackInfo> = emptyList(),
): List<LocalAlbum> =
    tracks.groupBy { t ->
        val album = t.album?.name?.takeIf { it.isNotBlank() } ?: LocalAlbums.UNKNOWN
        val artist = t.album?.artists?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            ?: t.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: unknownArtist
        "$artist|$album"
    }.map { (key, list) ->
        val first = list.first()
        val localCover = list.firstNotNullOfOrNull { t ->
            t.album?.images?.lastOrNull()?.url?.takeIf { it.isNotBlank() }
                ?: t.externalUri.takeIf { it.isNotBlank() }
        }
        LocalAlbum(
            key = key,
            name = first.album?.name?.takeIf { it.isNotBlank() } ?: LocalAlbums.UNKNOWN,
            artist = first.album?.artists?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
                ?: first.artists.firstOrNull()?.name ?: unknownArtist,
            tracks = list,
            cover = ponifyCoverUrl(localCover, ponifyAlbumArtworkUrl(key, manifestTracks)),
        )
    }.sortedBy { it.name.lowercase() }

@Composable
internal fun PonifyFilter.label(): String = when (this) {
    PonifyFilter.ALL -> stringResource(Res.string.ponify_all)
    PonifyFilter.TRACKS -> stringResource(Res.string.ponify_tracks)
    PonifyFilter.ALBUMS -> stringResource(Res.string.ponify_albums)
    PonifyFilter.ARTISTS -> stringResource(Res.string.ponify_artists)
    PonifyFilter.PLAYLISTS -> stringResource(Res.string.ponify_playlists)
    PonifyFilter.FAVORITES -> stringResource(Res.string.ponify_favorites)
}

internal fun localFor(track: PonifyTrackInfo, local: List<FullTrack>): FullTrack? {
    val title = track.title.trim().lowercase()
    return local.firstOrNull { it.name.trim().lowercase() == title && it.artists.any { a -> track.artists.any { ta -> ta.equals(a.name, ignoreCase = true) } } }
        ?: local.firstOrNull { it.name.trim().lowercase() == title }
        ?: track.relPath?.let { rel -> local.firstOrNull { it.externalUri.endsWith(rel) } }
}

fun ponifyPlayableTrack(track: PonifyTrackInfo, localTracks: List<FullTrack>): FullTrack? {
    localFor(track, localTracks)?.let { return it }
    if (!track.onDevice) return null
    val uri = track.playbackUri?.takeIf { it.isNotBlank() }
        ?: track.localPath?.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("content://") || path.startsWith("file://")) path else "file://$path"
        }
        ?: return null
    val coverImages = track.artworkUrl?.takeIf { it.isNotBlank() }?.let {
        listOf(com.varuna.rustify.bridge.SpotifyImage(it))
    }.orEmpty()
    val album = track.album?.takeIf { it.isNotBlank() }?.let {
        com.varuna.rustify.bridge.SimpleAlbum(name = it, images = coverImages)
    } ?: if (coverImages.isNotEmpty()) {
        com.varuna.rustify.bridge.SimpleAlbum(name = "", images = coverImages)
    } else {
        null
    }
    return FullTrack(
        id = com.varuna.rustify.bridge.TrackRef.Local(uri).raw,
        name = track.title.ifBlank { track.id },
        artists = track.artists.map { com.varuna.rustify.bridge.SimpleArtist(name = it) },
        album = album,
        durationMs = (track.durationMs ?: 0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        externalUri = track.artworkUrl.orEmpty(),
    )
}

internal fun spotifyRepoLocalPlaylistTracks(pl: com.varuna.rustify.bridge.LocalPlaylist, local: List<FullTrack>): List<FullTrack> =
    pl.trackIds.mapNotNull { id -> local.firstOrNull { it.id == id } }

@Composable
internal fun PonifyAlbumGridCard(album: LocalAlbum, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .ponifyPressScale(interactionSource)
            .clip(RoundedCornerShape(24.dp))
            .clickable(interactionSource = interactionSource, indication = androidx.compose.material3.ripple(), onClick = onClick),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            ) {
                if (!album.cover.isNullOrBlank()) {
                    AsyncImage(model = album.cover, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(58.dp))
                    }
                }
            }
            Text(album.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(album.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifyQualityDialog(
    sources: List<PonifyTrackSource>,
    onDismiss: () -> Unit,
    onConfirm: (PonifyDownloadQuality, Boolean) -> Unit,
) {
    val compactPhone = LocalPonifyCompactPhone.current
    val colors = MaterialTheme.colorScheme
    var selected by remember { mutableStateOf(PonifyDownloadQuality.BEST_AVAILABLE) }
    var rememberChoice by remember { mutableStateOf(false) }
    val options = listOf(
        Triple(PonifyDownloadQuality.BEST_AVAILABLE, stringResource(Res.string.ponify_quality_best), stringResource(Res.string.ponify_quality_best_desc)),
        Triple(PonifyDownloadQuality.LOSSLESS_ONLY, stringResource(Res.string.ponify_quality_lossless), stringResource(Res.string.ponify_quality_lossless_desc)),
        Triple(PonifyDownloadQuality.LOSSY_HIGH, stringResource(Res.string.ponify_quality_lossy), stringResource(Res.string.ponify_quality_lossy_desc)),
    )

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = if (compactPhone) 12.dp else 24.dp)
                .then(if (compactPhone) Modifier.navigationBarsPadding() else Modifier),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(Res.string.ponify_quality_dialog_title),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = colors.onSurface,
            )

            if (sources.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(Res.string.ponify_quality_available_sources),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        sources.forEach { src ->
                            PonifyPill(text = src.displayLabel())
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEachIndexed { index, (quality, title, desc) ->
                    val isSelected = selected == quality
                    val interactionSource = remember { MutableInteractionSource() }
                    val containerColor by animateColorAsState(
                        targetValue = if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh,
                        label = "qualityOptionContainer",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                        label = "qualityOptionContent",
                    )
                    val descColor by animateColorAsState(
                        targetValue = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                        label = "qualityOptionDesc",
                    )
                    val optionShape = ponifyGroupedRowShape(index, options.size)
                    val optionIcon = when (quality) {
                        PonifyDownloadQuality.BEST_AVAILABLE -> Icons.Rounded.GraphicEq
                        PonifyDownloadQuality.LOSSLESS_ONLY -> Icons.Rounded.Album
                        PonifyDownloadQuality.LOSSY_HIGH,
                        PonifyDownloadQuality.ASK_EVERY_TIME -> Icons.Rounded.MusicNote
                    }
                    Surface(
                        shape = optionShape,
                        color = containerColor,
                        contentColor = contentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .ponifyPressScale(interactionSource)
                            .clip(optionShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = androidx.compose.material3.ripple(),
                                onClick = { selected = quality },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = optionIcon,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = if (isSelected) colors.onPrimaryContainer else colors.primary,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = descColor,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = colors.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }

            val rememberInteraction = remember { MutableInteractionSource() }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .ponifyPressScale(rememberInteraction)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = rememberInteraction,
                        indication = androidx.compose.material3.ripple(),
                        onClick = { rememberChoice = !rememberChoice },
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.ponify_quality_remember),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = rememberChoice,
                        onCheckedChange = { rememberChoice = it },
                        colors = RustifySwitch.colors(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val cancelInteraction = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = onDismiss,
                    interactionSource = cancelInteraction,
                    modifier = Modifier.weight(1f).height(48.dp).ponifyPressScale(cancelInteraction),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(Res.string.ponify_download_cancel))
                }
                val confirmInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = { onConfirm(selected, rememberChoice) },
                    interactionSource = confirmInteraction,
                    modifier = Modifier.weight(1f).height(48.dp).ponifyPressScale(confirmInteraction),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(Res.string.ponify_quality_start_download))
                }
            }
        }
    }

    if (compactPhone) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = colors.surfaceContainerLow,
        ) {
            content()
        }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerLow,
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            ) {
                content()
            }
        }
    }
}

@Composable
internal fun PonifyNowPlayingScreen(
    playerStateHolder: State<AudioPlayerState>,
    player: PlayerController,
    spotifyRepo: SpotifyRepository,
    manifestTracks: List<PonifyTrackInfo>,
    onBack: () -> Unit,
    bridge: PonifyBridge = EmptyPonifyBridge,
    compactModal: Boolean = false,
    status: PonifySyncStatus = PonifySyncStatus(),
    onOpenSync: (() -> Unit)? = null,
    onRemoteError: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val state = playerStateHolder.value
    val remoteSession by bridge.remoteSession.collectAsState()
    val remote = remoteSession
    val isRemote = remote != null
    val localTrack = state.currentTrack
    val colors = MaterialTheme.colorScheme
    val activeGreen = ponifyConnectActiveGreen()
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showConnect by remember { mutableStateOf(false) }
    var localRemoteError by remember { mutableStateOf<String?>(null) }
    val remoteErrorFallback = stringResource(Res.string.ponify_remote_command_failed)
    val reportRemoteFailure: (String, Throwable) -> Unit = { cmd, err ->
        com.varuna.rustify.platform.Log.w("PonifyNowPlaying", "remote command '$cmd' failed: ${err.message}")
        val msg = err.message?.takeIf { it.isNotBlank() }?.let { "$remoteErrorFallback: $it" } ?: remoteErrorFallback
        if (onRemoteError != null) onRemoteError(msg) else localRemoteError = msg
    }
    val sendRemote: (String, String?) -> Unit = { cmd, payload ->
        val targetId = remote?.targetDeviceId
        if (!targetId.isNullOrBlank()) {
            scope.launch {
                val res = if (payload != null) {
                    bridge.sendRemoteCommand(targetId, cmd, payload)
                } else {
                    bridge.sendRemoteCommand(targetId, cmd)
                }
                res.onFailure { err -> reportRemoteFailure(cmd, err) }
            }
        }
    }
    val sendRemoteSeek: (Long) -> Unit = { clamped ->
        scope.launch {
            bridge.sendRemoteSeek(clamped).onFailure { err -> reportRemoteFailure("seek", err) }
        }
    }
    val insetMod = if (compactModal) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier
    if (localTrack == null && remote == null) {
        Surface(modifier = Modifier.fillMaxSize(), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
            Column(Modifier.fillMaxSize().then(insetMod).padding(20.dp)) {
                FilledIconButton(onClick = onBack, colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.ponify_collapse))
                }
                PonifyEmptyState(Icons.Rounded.MusicNote, stringResource(Res.string.ponify_nothing_playing_title), stringResource(Res.string.ponify_nothing_playing_body), modifier = Modifier.weight(1f))
            }
        }
        return
    }
    val remoteManifest = remember(remote?.state?.trackId, remote?.state?.title, manifestTracks) {
        remote?.let { resolveRemoteManifestTrack(it.state, manifestTracks) }
    }
    val remotePositionMs = if (isRemote) rememberInterpolatedRemotePositionMs(remote) else 0L
    val remoteDisplayTrack = remember(remote?.state, remoteManifest) {
        if (remote == null) null
        else {
            val coverImages = resolveRemoteCoverUrl(remote.state, manifestTracks)
                ?.takeIf { it.isNotBlank() }
                ?.let { listOf(com.varuna.rustify.bridge.SpotifyImage(it)) }
                .orEmpty()
            val albumName = remote.state.album?.takeIf { it.isNotBlank() } ?: remoteManifest?.album.orEmpty()
            FullTrack(
                id = remote.state.trackId ?: remoteManifest?.id,
                name = remote.state.title?.takeIf { it.isNotBlank() }
                    ?: remoteManifest?.title?.takeIf { it.isNotBlank() }
                    ?: "",
                artists = remote.state.artists.takeIf { it.isNotEmpty() }
                    ?.map { com.varuna.rustify.bridge.SimpleArtist(name = it) }
                    ?: remoteManifest?.artists?.map { com.varuna.rustify.bridge.SimpleArtist(name = it) }.orEmpty(),
                album = if (albumName.isNotEmpty() || coverImages.isNotEmpty()) {
                    com.varuna.rustify.bridge.SimpleAlbum(name = albumName, images = coverImages)
                } else null,
                durationMs = (remote.state.durationMs ?: remoteManifest?.durationMs ?: 0L)
                    .coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                externalUri = resolveRemoteCoverUrl(remote.state, manifestTracks).orEmpty(),
            )
        }
    }
    val displayTrack = if (isRemote) remoteDisplayTrack!! else localTrack!!
    val displayTitle = displayTrack.name.ifBlank { stringResource(Res.string.ponify_untitled) }
    val displayArtists = displayTrack.artists.joinToString(", ") { it.name }.ifBlank { stringResource(Res.string.ponify_unknown_artist) }
    val displayAlbum = displayTrack.album?.name?.takeIf { it.isNotBlank() }
    val displayIsPlaying = if (isRemote) remote!!.state.isPlaying else state.isPlaying
    val displayShuffle = if (isRemote) remote!!.state.shuffle == true else state.isShuffle
    val displayRepeatMode = if (isRemote) RepeatMode.fromWire(remote!!.state.repeatMode) else state.repeatMode
    val favoriteTargetTrack = remember(isRemote, localTrack, remoteManifest, spotifyRepo.localTracks) {
        if (isRemote) remoteManifest?.let { ponifyPlayableTrack(it, spotifyRepo.localTracks) } else localTrack
    }
    Box(Modifier.fillMaxSize()) {
    Surface(modifier = Modifier.fillMaxSize(), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        val rawDuration = if (isRemote) {
            (remote!!.state.durationMs ?: remoteManifest?.durationMs ?: 0L)
        } else {
            if (state.durationMs > 0) state.durationMs else localTrack!!.durationMs.toLong()
        }
        val duration = rawDuration.coerceAtLeast(1L)
        val position = (if (isRemote) remotePositionMs else state.positionMs).coerceIn(0L, duration)
        val isFav = favoriteTargetTrack?.id?.let { spotifyRepo.isLocalFavorite(it) } == true
        val isLocal = favoriteTargetTrack?.id?.let { id -> spotifyRepo.localTracks.any { it.id == id } } == true
        BoxWithConstraints(Modifier.fillMaxSize().then(insetMod).padding(horizontal = 24.dp, vertical = 16.dp)) {
            val density = LocalDensity.current
            val widthDp = with(density) { constraints.maxWidth.toDp().value }
            val heightDp = with(density) { constraints.maxHeight.toDp().value }
            val wide = ponifyNowPlayingWide(widthDp, heightDp)
            val cover: @Composable (Modifier) -> Unit = { mod ->
                Surface(modifier = mod, shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerHigh) {
                    val url = if (isRemote) {
                        resolveRemoteCoverUrl(remote!!.state, manifestTracks)
                    } else {
                        ponifyCoverUrl(
                            localTrack!!.effectiveCoverUrl(),
                            ponifyArtworkForLocalTrack(localTrack.name, localTrack.artists.map { it.name }, manifestTracks),
                        )
                    }
                    if (!url.isNullOrBlank()) AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(96.dp), tint = colors.onSurfaceVariant) }
                }
            }
            val info: @Composable () -> Unit = {
                val playCorner by animateDpAsState(
                    targetValue = if (displayIsPlaying) 28.dp else 44.dp,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "nowPlayingPlayCorner",
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(displayTitle, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(displayArtists, style = MaterialTheme.typography.bodyLarge, color = colors.onPrimaryContainer.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        displayAlbum?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    var draggingMs by remember(displayTrack.id, isRemote) { mutableStateOf<Long?>(null) }
                    val shownPosition = (draggingMs ?: position).coerceIn(0L, duration)
                    val performSeek: (Long) -> Unit = { posMs ->
                        val clamped = posMs.coerceIn(0L, duration)
                        if (isRemote) {
                            sendRemoteSeek(clamped)
                        } else {
                            player.seekTo(clamped)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .pointerInput(displayTrack.id, duration, isRemote) {
                                    detectTapGestures { offset ->
                                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        performSeek((frac * duration).toLong())
                                    }
                                }
                                .pointerInput(displayTrack.id, duration, isRemote) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset ->
                                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            draggingMs = (frac * duration).toLong()
                                        },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            draggingMs = (frac * duration).toLong()
                                        },
                                        onDragEnd = {
                                            draggingMs?.let(performSeek)
                                            draggingMs = null
                                        },
                                        onDragCancel = { draggingMs = null },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            LinearWavyProgressIndicator(
                                progress = { (shownPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = if (isRemote) activeGreen else colors.primary,
                                trackColor = (if (isRemote) activeGreen else colors.primary).copy(alpha = 0.18f),
                                amplitude = { if (displayIsPlaying && draggingMs == null) 1f else 0f },
                                wavelength = 28.dp,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatPonifyDuration(shownPosition), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = colors.onPrimaryContainer.copy(alpha = 0.85f))
                            Text(formatPonifyDuration(duration), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = colors.onPrimaryContainer.copy(alpha = 0.85f))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                        val shuffleActive = displayShuffle
                        val shuffleBg by animateColorAsState(
                            targetValue = if (shuffleActive) colors.primary.copy(alpha = 0.18f) else Color.Transparent,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "shuffleBg",
                        )
                        val shuffleTint by animateColorAsState(
                            targetValue = if (shuffleActive) colors.primary else colors.onPrimaryContainer.copy(alpha = 0.8f),
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "shuffleTint",
                        )
                        IconButton(
                            onClick = {
                                if (isRemote) {
                                    sendRemote("set_shuffle", """{"enabled":${!shuffleActive}}""")
                                } else {
                                    player.toggleShuffle()
                                }
                            },
                            modifier = Modifier.background(shuffleBg, CircleShape),
                        ) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                stringResource(Res.string.ponify_shuffle),
                                tint = shuffleTint,
                            )
                        }
                        FilledIconButton(
                            onClick = {
                                if (isRemote) sendRemote("prev", null)
                                else player.skipToPrevious()
                            },
                            modifier = Modifier.size(56.dp),
                            colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer),
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, stringResource(Res.string.ponify_previous), modifier = Modifier.size(30.dp))
                        }
                        FilledIconButton(
                            onClick = {
                                if (isRemote) sendRemote("toggle", null)
                                else player.togglePlayPause()
                            },
                            modifier = Modifier.size(88.dp),
                            shape = RoundedCornerShape(playCorner),
                        ) {
                            Icon(if (displayIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (displayIsPlaying) stringResource(Res.string.ponify_pause) else stringResource(Res.string.ponify_play), modifier = Modifier.size(44.dp))
                        }
                        FilledIconButton(
                            onClick = {
                                if (isRemote) sendRemote("next", null)
                                else player.skipToNext()
                            },
                            modifier = Modifier.size(56.dp),
                            colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer),
                        ) {
                            Icon(Icons.Rounded.SkipNext, stringResource(Res.string.ponify_next), modifier = Modifier.size(30.dp))
                        }
                        val repeatMode = displayRepeatMode
                        val repeatActive = repeatMode != RepeatMode.OFF
                        val repeatBg by animateColorAsState(
                            targetValue = if (repeatActive) colors.primary.copy(alpha = 0.18f) else Color.Transparent,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "repeatBg",
                        )
                        val repeatTint by animateColorAsState(
                            targetValue = if (repeatActive) colors.primary else colors.onPrimaryContainer.copy(alpha = 0.8f),
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "repeatTint",
                        )
                        IconButton(
                            onClick = {
                                if (isRemote) {
                                    sendRemote("set_repeat", """{"mode":"${repeatMode.next().wire()}"}""")
                                } else {
                                    player.cycleRepeatMode()
                                }
                            },
                            modifier = Modifier.background(repeatBg, CircleShape),
                        ) {
                            Icon(
                                if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                stringResource(Res.string.ponify_repeat),
                                tint = repeatTint,
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        PonifyConnectButton(bridge = bridge, onClick = { showConnect = true })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val actionPadding = PaddingValues(horizontal = 8.dp)
                        FilledTonalButton(
                            onClick = { if (isLocal) favoriteTargetTrack?.id?.let { spotifyRepo.toggleLocalFavorite(it) } },
                            enabled = isLocal,
                            modifier = Modifier.weight(1f).height(44.dp),
                            contentPadding = actionPadding,
                        ) {
                            Icon(if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFav) stringResource(Res.string.ponify_in_liked) else stringResource(Res.string.ponify_liked_short), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = { showQueue = true },
                            modifier = Modifier.weight(1f).height(44.dp),
                            contentPadding = actionPadding,
                        ) {
                            Icon(Icons.Rounded.QueueMusic, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.ponify_queue), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = { showLyrics = true },
                            modifier = Modifier.weight(1f).height(44.dp),
                            contentPadding = actionPadding,
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.ponify_lyrics_short), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilledIconButton(
                        onClick = onBack,
                        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurface,
                        ),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.ponify_collapse))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(Res.string.ponify_now_playing), style = MaterialTheme.typography.labelSmall, color = colors.onPrimaryContainer.copy(alpha = 0.85f))
                        Text("Ponify", style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                    IconButton(onClick = { showQueue = true }) {
                        Icon(Icons.Rounded.QueueMusic, stringResource(Res.string.ponify_queue), tint = colors.onPrimaryContainer)
                    }
                }
                if (isRemote) {
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            onClick = { showConnect = true },
                            shape = CircleShape,
                            color = activeGreen.copy(alpha = 0.16f),
                            contentColor = activeGreen,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(activeGreen),
                                )
                                Text(
                                    text = stringResource(Res.string.ponify_connect_playing_on_fmt, remote!!.targetDeviceName),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (wide) {
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                cover(Modifier.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(1f))
                            }
                            Box(Modifier.weight(1f)) { info() }
                        }
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            cover(Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f))
                            info()
                        }
                    }
                }
            }
        }
    }
    if (showQueue) {
        Dialog(onDismissRequest = { showQueue = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerHigh, contentColor = colors.onSurface) {
                Column(Modifier.widthIn(max = 520.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.ponify_queue), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { showQueue = false }) { Icon(Icons.Rounded.Close, stringResource(Res.string.ponify_close)) }
                    }
                    if (isRemote) {
                        val remoteQueueIds = remote!!.state.queueTrackIds
                        val manifestById = remember(manifestTracks) { manifestTracks.associateBy { it.id } }
                        if (remoteQueueIds.isEmpty()) {
                            Text(stringResource(Res.string.ponify_queue_empty), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        } else {
                            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(remoteQueueIds, key = { i, id -> "$id-$i" }) { i, tid ->
                                    val mt = manifestById[tid]
                                    val isCurrentItem = i == remote.state.queueIndex || tid == remote.state.trackId
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                            sendRemote("skip_to_index", """{"index":$i}""")
                                            showQueue = false
                                        }.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        PonifyCover(mt?.artworkUrl, 40.dp, 10.dp)
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                mt?.title?.ifBlank { tid } ?: tid,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isCurrentItem) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            mt?.artists?.takeIf { it.isNotEmpty() }?.let { arts ->
                                                Text(arts.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        mt?.durationMs?.takeIf { it > 0L }?.let { dur ->
                                            Text(formatPonifyDuration(dur), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (state.queue.isEmpty()) {
                        Text(stringResource(Res.string.ponify_queue_empty), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    } else {
                        LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsIndexed(state.queue, key = { i, t -> "${t.id}-$i" }) { i, t ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                        player.playSpecificTrackInQueue(t.id.orEmpty(), null, i)
                                        showQueue = false
                                    }.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PonifyCover(
                                        ponifyCoverUrl(
                                            t.effectiveCoverUrl(),
                                            ponifyArtworkForLocalTrack(t.name, t.artists.map { it.name }, manifestTracks),
                                        ),
                                        40.dp,
                                        10.dp,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(t.name, style = MaterialTheme.typography.bodyMedium, fontWeight = if (t.id == displayTrack.id) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(t.artists.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(formatPonifyDuration(t.durationMs.toLong()), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    PlatformBackHandler(enabled = showLyrics) { showLyrics = false }
    PonifyLyricsOverlay(
        visible = showLyrics,
        track = displayTrack,
        state = state,
        player = player,
        manifestTracks = manifestTracks,
        onDismiss = { showLyrics = false },
        remoteSession = remote,
        remoteTrackId = remote?.state?.trackId ?: remoteManifest?.id,
        onSeekOverride = if (isRemote) sendRemoteSeek else null,
        isRemote = isRemote,
        onRemoteCommand = if (isRemote) sendRemote else null,
    )
    if (showConnect) {
        PonifyConnectSheet(
            bridge = bridge,
            onDismiss = { showConnect = false },
            status = status,
            onOpenSync = onOpenSync,
        )
    }
    if (localRemoteError != null) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(insetMod)
                .padding(top = 64.dp),
        ) {
            ActionNoticeBanner(localRemoteError) { localRemoteError = null }
        }
    }
    }
}

@Composable
internal fun ponifyDownloadErrorText(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return when (classifyPonifyDownloadError(raw)) {
        PonifyDownloadErrorKind.YOUTUBE_BOT -> stringResource(Res.string.ponify_download_err_youtube)
        PonifyDownloadErrorKind.QBIT_NOT_CONFIGURED -> stringResource(Res.string.ponify_download_err_qbit)
        PonifyDownloadErrorKind.SOULSEEK_NOT_CONFIGURED -> stringResource(Res.string.ponify_download_err_soulseek)
        PonifyDownloadErrorKind.TORRENT_NO_PEERS -> stringResource(Res.string.ponify_download_err_torrent_no_peers)
        PonifyDownloadErrorKind.TORRENT_METADATA_TIMEOUT -> stringResource(Res.string.ponify_download_err_torrent_metadata_timeout)
        PonifyDownloadErrorKind.TORRENT_DOWNLOAD_TIMEOUT -> stringResource(Res.string.ponify_download_err_torrent_download_timeout)
        PonifyDownloadErrorKind.YOUTUBE_RATE_LIMITED -> stringResource(Res.string.ponify_download_err_youtube_rate_limited)
        PonifyDownloadErrorKind.YOUTUBE_NOT_FOUND -> stringResource(Res.string.ponify_download_err_youtube_not_found)
        PonifyDownloadErrorKind.YOUTUBE_UNAVAILABLE -> stringResource(Res.string.ponify_download_err_youtube_unavailable)
        PonifyDownloadErrorKind.HTTP_403 -> stringResource(Res.string.ponify_download_err_http_403)
        PonifyDownloadErrorKind.NETWORK_ERROR -> stringResource(Res.string.ponify_download_err_network)
        PonifyDownloadErrorKind.TIMEOUT -> stringResource(Res.string.ponify_download_err_timeout)
        PonifyDownloadErrorKind.NO_SPACE -> stringResource(Res.string.ponify_download_err_no_space)
        PonifyDownloadErrorKind.LOSSLESS_UNAVAILABLE -> stringResource(Res.string.ponify_download_err_lossless_unavailable)
        PonifyDownloadErrorKind.MANUAL_REQUIRED -> stringResource(Res.string.ponify_download_err_manual)
        PonifyDownloadErrorKind.CANCELLED -> stringResource(Res.string.ponify_download_err_cancelled)
        PonifyDownloadErrorKind.UNKNOWN -> {
            val detail = sanitizePonifyDownloadError(raw)
            if (detail.isNullOrBlank()) stringResource(Res.string.ponify_download_err_manual)
            else stringResource(Res.string.ponify_download_err_unknown, detail)
        }
    }
}
