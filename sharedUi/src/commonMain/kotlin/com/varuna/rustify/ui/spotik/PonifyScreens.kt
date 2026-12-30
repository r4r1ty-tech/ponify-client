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
import androidx.compose.animation.core.animateFloatAsState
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

private sealed interface PonifyRoute {
    data object Home : PonifyRoute
    data object Search : PonifyRoute
    data object Library : PonifyRoute
    data object Liked : PonifyRoute
    data object Albums : PonifyRoute
    data class AlbumDetail(val key: String) : PonifyRoute
    data class LocalAlbumDetail(val key: String) : PonifyRoute
    data object Sync : PonifyRoute
    data object Settings : PonifyRoute
    data object Appearance : PonifyRoute
    data object NowPlaying : PonifyRoute
    data object LogViewer : PonifyRoute
    data class LegacySettings(val slot: String, val setting: String? = null) : PonifyRoute
}

/** Survives the language-change recomposition (`key(language)`): stay on the screen the user was on. */
private object PonifyRouteMemory {
    var route: PonifyRoute? = null
}

private data class LocalAlbum(
    val key: String,
    val name: String,
    val artist: String,
    val tracks: List<FullTrack>,
    val cover: String?,
)

private fun localAlbums(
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
private fun PonifyFilter.label(): String = when (this) {
    PonifyFilter.ALL -> stringResource(Res.string.ponify_all)
    PonifyFilter.TRACKS -> stringResource(Res.string.ponify_tracks)
    PonifyFilter.ALBUMS -> stringResource(Res.string.ponify_albums)
    PonifyFilter.ARTISTS -> stringResource(Res.string.ponify_artists)
    PonifyFilter.PLAYLISTS -> stringResource(Res.string.ponify_playlists)
    PonifyFilter.FAVORITES -> stringResource(Res.string.ponify_favorites)
}

private fun localFor(track: PonifyTrackInfo, local: List<FullTrack>): FullTrack? {
    val title = track.title.trim().lowercase()
    return local.firstOrNull { it.name.trim().lowercase() == title && it.artists.any { a -> track.artists.any { ta -> ta.equals(a.name, ignoreCase = true) } } }
        ?: local.firstOrNull { it.name.trim().lowercase() == title }
        ?: track.relPath?.let { rel -> local.firstOrNull { it.externalUri.endsWith(rel) } }
}

@Composable
fun PonifyShell(
    spotifyRepo: SpotifyRepository,
    shell: AppShell,
    host: ShellHost,
    player: PlayerController,
    playerStateHolder: State<AudioPlayerState>,
    onLanguageChanged: (String) -> Unit,
) {
    val platform = LocalAppPlatform.current
    val services = LocalAppServices.current
    val bridge = remember { services.ponifyBridge() ?: EmptyPonifyBridge }
    val scope = rememberCoroutineScope()
    val downloadProgress = bridge.downloadProgress.collectAsState().value
    var dismissedDownloadAt by remember { mutableStateOf<Long?>(null) }
    var route by remember {
        mutableStateOf(
            PonifyRouteMemory.route ?: when (ponifyDebugEnv("PONIFY_UI_START")) {
                "search" -> PonifyRoute.Search
                "library" -> PonifyRoute.Library
                "liked" -> PonifyRoute.Liked
                "albums" -> PonifyRoute.Albums
                "sync" -> PonifyRoute.Sync
                "settings" -> PonifyRoute.Settings
                "appearance" -> PonifyRoute.Appearance
                "nowplaying" -> PonifyRoute.NowPlaying
                else -> PonifyRoute.Home
            },
        )
    }
    LaunchedEffect(route) { PonifyRouteMemory.route = route }
    val pendingNavigation = PonifyNavigation.pending
    LaunchedEffect(pendingNavigation) {
        val target = pendingNavigation ?: return@LaunchedEffect
        PonifyNavigation.consume()
        if (target.route == "settings" && !target.category.isNullOrBlank()) {
            com.varuna.rustify.ui.screens.Overlays.setting = target.setting
            route = PonifyRoute.LegacySettings(target.category, target.setting)
        } else {
            route = when (target.route) {
                "home" -> PonifyRoute.Home
                "search" -> PonifyRoute.Search
                "library" -> PonifyRoute.Library
                "liked" -> PonifyRoute.Liked
                "albums" -> PonifyRoute.Albums
                "sync" -> PonifyRoute.Sync
                "settings" -> PonifyRoute.Settings
                "appearance" -> PonifyRoute.Appearance
                "nowplaying" -> PonifyRoute.NowPlaying
                else -> route
            }
        }
    }
    var status by remember { mutableStateOf(PonifySyncStatus()) }
    var statusLoaded by remember { mutableStateOf(false) }
    var actionNotice by remember { mutableStateOf<String?>(null) }
    val downloadErrorText = stringResource(Res.string.ponify_download_error)
    val reload: suspend () -> Unit = {
        status = runCatching { withContext(Dispatchers.IO) { bridge.load() } }
            .onFailure { com.varuna.rustify.platform.Log.w("PonifyUi", "bridge load failed: ${it.message}") }
            .getOrElse { PonifySyncStatus() }
        statusLoaded = true
    }
    LaunchedEffect(bridge) {
        val first = runCatching { withContext(Dispatchers.IO) { bridge.load() } }.getOrElse { PonifySyncStatus() }
        status = first
        statusLoaded = true
        // Default local library is ~/Music/Ponify (bridge resolves it via SpotikConfigLoader).
        val prefs = platform.prefs()
        val dirs = prefs.getStringSet("local_music_directories", emptySet())
        if (SpotikMode.ENABLED && dirs.isEmpty() && first.libraryRoot.isNotBlank()) {
            prefs.putStringSet("local_music_directories", setOf(first.libraryRoot))
        }
        if (!spotifyRepo.isScanningLocalTracks) spotifyRepo.scanLocalMusic()
        val autoDownload = prefs.getBoolean("ponify_auto_download", false)
        if ((prefs.getBoolean("ponify_auto_sync", false) || autoDownload) && first.configured && first.hasToken) {
            val msg = runCatching {
                withContext(Dispatchers.IO) {
                    bridge.syncNow(
                        runFetcher = autoDownload,
                        writeM3u = prefs.getBoolean("ponify_write_m3u", true),
                    )
                }
            }.fold(
                onSuccess = { it.localized() },
                onFailure = { org.jetbrains.compose.resources.getString(Res.string.ponify_auto_sync_fmt, it.message ?: it.javaClass.simpleName) },
            )
            actionNotice = msg
            status = runCatching { withContext(Dispatchers.IO) { bridge.load() } }.getOrElse { status }
        }
    }
    // Refresh the status (and local files) when a background download finishes.
    LaunchedEffect(downloadProgress.running, downloadProgress.finishedAt) {
        if (!downloadProgress.running && downloadProgress.finishedAt != null) {
            reload()
            runCatching { spotifyRepo.scanLocalMusic() }
        }
    }
    LaunchedEffect(Unit) {
        when (ponifyDebugEnv("PONIFY_UI_THEME")) {
            "light" -> { Look.setMode(platform.prefs(), Look.ThemeMode.LIGHT); Look.setBlack(platform.prefs(), false) }
            "dark" -> { Look.setMode(platform.prefs(), Look.ThemeMode.DARK); Look.setBlack(platform.prefs(), false) }
            "amoled" -> { Look.setMode(platform.prefs(), Look.ThemeMode.DARK); Look.setBlack(platform.prefs(), true) }
        }
    }
    val state = playerStateHolder.value
    val currentTrack = state.currentTrack
    val localTracks = spotifyRepo.localTracks.toList()
    LaunchedEffect(localTracks.size, state.currentTrack?.id) {
        if (ponifyDebugEnv("PONIFY_UI_START") == "nowplaying" && state.currentTrack == null && localTracks.isNotEmpty()) {
            val wantedName = ponifyDebugEnv("PONIFY_UI_TRACK").orEmpty()
            val chosen = localTracks.firstOrNull { wantedName.isNotBlank() && it.name.contains(wantedName, ignoreCase = true) }
                ?: localTracks.first()
            player.loadPlaylist(localTracks, localTracks.indexOf(chosen).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Read density explicitly: BoxWithConstraints keeps the density of its measure pass, so a
        // pure LocalDensity change (scale without pixel resize) would otherwise keep a stale breakpoint.
        val density = LocalDensity.current
        val widthDp = with(density) { constraints.maxWidth.toDp().value }
        val wide = ponifyShellUsesRail(widthDp)
        fun startDownload(action: suspend () -> PonifyMessage) {
            scope.launch {
                val msg = runCatching { action() }.getOrNull()
                if (msg != null && msg.code != PonifyMessageCode.DOWNLOAD_STARTED) {
                    actionNotice = msg.localized()
                }
            }
        }
        val writeM3uNow: () -> Boolean = { platform.prefs().getBoolean("ponify_write_m3u", true) }
        var pendingQualitySources by remember { mutableStateOf<List<PonifyTrackSource>>(emptyList()) }
        var pendingQualityAction by remember { mutableStateOf<((PonifyDownloadQuality) -> Unit)?>(null) }
        fun requestDownload(
            sources: List<PonifyTrackSource> = emptyList(),
            invoke: suspend (PonifyDownloadQuality) -> PonifyMessage,
        ) {
            val pref = PonifyDownloadQuality.fromPref(platform.prefs().getString(PonifyDownloadQuality.PREF_KEY))
            if (pref != PonifyDownloadQuality.ASK_EVERY_TIME) {
                startDownload { invoke(pref) }
            } else {
                pendingQualitySources = sources
                pendingQualityAction = { chosen -> startDownload { invoke(chosen) } }
            }
        }
        fun trackSourcesFor(trackId: String): List<PonifyTrackSource> =
            status.tracks.firstOrNull {
                it.id == trackId || it.isrc?.equals(trackId, ignoreCase = true) == true ||
                    it.id.equals("trk_$trackId", ignoreCase = true)
            }?.sources.orEmpty()
        val motionScheme = MaterialTheme.motionScheme
        val content: @Composable () -> Unit = {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    (fadeIn(motionScheme.defaultEffectsSpec()) + scaleIn(initialScale = 0.97f, animationSpec = motionScheme.defaultSpatialSpec())) togetherWith
                        fadeOut(motionScheme.fastEffectsSpec())
                },
                label = "ponifyRoute",
            ) { r ->
                when (r) {
                PonifyRoute.Home -> PonifyHomeScreen(
                    status = status,
                    localTracks = localTracks,
                    localPlaylists = spotifyRepo.localPlaylists.toList(),
                    player = player,
                    onNavigate = { route = it },
                    onOpenSettings = { route = PonifyRoute.Settings },
                )
                PonifyRoute.Search -> PonifySearchScreen(
                    status = status,
                    localTracks = localTracks,
                    player = player,
                    onOpenLocalAlbum = { route = PonifyRoute.LocalAlbumDetail(it) },
                    onOpenManifestAlbum = { route = PonifyRoute.AlbumDetail(it) },
                    onDownloadTrack = { trackId -> requestDownload(trackSourcesFor(trackId)) { q -> bridge.downloadTrack(trackId, writeM3uNow(), q) } },
                )
                PonifyRoute.Library -> PonifyLibraryScreen(
                    spotifyRepo = spotifyRepo,
                    localTracks = localTracks,
                    status = status,
                    player = player,
                    currentTrackId = currentTrack?.id,
                    onOpenLocalAlbum = { route = PonifyRoute.LocalAlbumDetail(it) },
                    onOpenSettings = { route = PonifyRoute.Settings },
                )
                PonifyRoute.Liked -> PonifyLikedScreen(
                    status = status,
                    localTracks = localTracks,
                    player = player,
                    onBack = { route = PonifyRoute.Home },
                    onDownload = { trackId -> requestDownload(trackSourcesFor(trackId)) { q -> bridge.downloadTrack(trackId, writeM3uNow(), q) } },
                )
                PonifyRoute.Albums -> PonifyAlbumsScreen(
                    status = status,
                    localTracks = localTracks,
                    onBack = { route = PonifyRoute.Home },
                    onOpenAlbum = { route = PonifyRoute.AlbumDetail(it) },
                    onDownloadAlbum = { key -> requestDownload { q -> bridge.downloadAlbum(key, writeM3uNow(), q) } },
                )
                is PonifyRoute.AlbumDetail -> PonifyAlbumDetailScreen(
                    status = status,
                    albumKey = r.key,
                    localTracks = localTracks,
                    player = player,
                    onBack = { route = PonifyRoute.Albums },
                    onDownloadAlbum = { key -> requestDownload { q -> bridge.downloadAlbum(key, writeM3uNow(), q) } },
                    onDownloadTrack = { trackId -> requestDownload(trackSourcesFor(trackId)) { q -> bridge.downloadTrack(trackId, writeM3uNow(), q) } },
                )
                is PonifyRoute.LocalAlbumDetail -> {
                    val album = localAlbums(localTracks, stringResource(Res.string.ponify_unknown_artist), status.tracks).firstOrNull { it.key == r.key }
                    PonifyLocalAlbumScreen(album = album, player = player, manifestTracks = status.tracks, onBack = { route = PonifyRoute.Library })
                }
                PonifyRoute.Sync -> PonifySyncScreen(
                    status = status,
                    bridge = bridge,
                    localTracks = localTracks,
                    platform = platform,
                    onBack = { route = PonifyRoute.Home },
                    onLiked = { route = PonifyRoute.Liked },
                    onAlbums = { route = PonifyRoute.Albums },
                    onReload = { scope.launch { reload() } },
                    onDownloadMissing = { requestDownload { q -> bridge.downloadMissing(writeM3uNow(), q) } },
                )
                PonifyRoute.Settings -> PonifySettingsScreen(
                    status = status,
                    onBack = { route = PonifyRoute.Home },
                    onAppearance = { route = PonifyRoute.Appearance },
                    onSync = { route = PonifyRoute.Sync },
                    onLegacy = { slot ->
                        com.varuna.rustify.ui.screens.Overlays.setting = null
                        route = PonifyRoute.LegacySettings(slot)
                    },
                )
                is PonifyRoute.LegacySettings -> PonifyLegacySettingsScreen(
                    slot = r.slot,
                    setting = r.setting,
                    shell = shell,
                    host = host,
                    onBack = { route = PonifyRoute.Settings },
                    onOpenLogViewer = { route = PonifyRoute.LogViewer },
                )
                PonifyRoute.LogViewer -> com.varuna.rustify.ui.screens.LogViewerScreen(
                    onBack = { route = PonifyRoute.LegacySettings("ADVANCED") },
                )
                PonifyRoute.Appearance -> PonifyAppearanceScreen(
                    onBack = { route = PonifyRoute.Settings },
                    onLanguageChanged = { code ->
                        platform.prefs().putString("app_language", code)
                        shell.applyLanguage(code)
                        host.onLanguageChanged(code)
                    },
                )
                PonifyRoute.NowPlaying -> PonifyNowPlayingScreen(state = state, player = player, spotifyRepo = spotifyRepo, manifestTracks = status.tracks, onBack = { route = PonifyRoute.Home })
                }
            }
        }

        val showMiniPlayer = currentTrack != null &&
            route != PonifyRoute.NowPlaying &&
            route != PonifyRoute.LogViewer &&
            route !is PonifyRoute.LegacySettings
        val miniPlayerEnter = expandVertically(motionScheme.defaultSpatialSpec()) + fadeIn(motionScheme.defaultEffectsSpec())
        val miniPlayerExit = shrinkVertically(motionScheme.fastSpatialSpec()) + fadeOut(motionScheme.fastEffectsSpec())

        if (wide) {
            Row(Modifier.fillMaxSize()) {
                PonifyRail(
                    route = route,
                    onNavigate = { route = it },
                    onSettings = { route = PonifyRoute.Settings },
                    modifier = Modifier.width(232.dp).fillMaxHeight(),
                )
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    PonifyDownloadBanner(
                        progress = downloadProgress,
                        dismissedAt = dismissedDownloadAt,
                        onCancel = { bridge.cancelDownload() },
                        onDismiss = { dismissedDownloadAt = downloadProgress.finishedAt },
                    )
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        content()
                        ActionNoticeBanner(actionNotice) { actionNotice = null }
                    }
                    AnimatedVisibility(visible = showMiniPlayer, enter = miniPlayerEnter, exit = miniPlayerExit) {
                        if (currentTrack != null) {
                            PonifyMiniPlayer(
                                state = state,
                                player = player,
                                fallbackCoverUrl = ponifyArtworkForLocalTrack(currentTrack.name, currentTrack.artists.map { it.name }, status.tracks),
                                onClick = { route = PonifyRoute.NowPlaying },
                            )
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                PonifyDownloadBanner(
                    progress = downloadProgress,
                    dismissedAt = dismissedDownloadAt,
                    onCancel = { bridge.cancelDownload() },
                    onDismiss = { dismissedDownloadAt = downloadProgress.finishedAt },
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    content()
                    ActionNoticeBanner(actionNotice) { actionNotice = null }
                }
                AnimatedVisibility(visible = showMiniPlayer, enter = miniPlayerEnter, exit = miniPlayerExit) {
                    if (currentTrack != null) {
                        PonifyMiniPlayer(
                            state = state,
                            player = player,
                            fallbackCoverUrl = ponifyArtworkForLocalTrack(currentTrack.name, currentTrack.artists.map { it.name }, status.tracks),
                            onClick = { route = PonifyRoute.NowPlaying },
                        )
                    }
                }
                PonifyBottomBar(route = route, onNavigate = { route = it }, onSettings = { route = PonifyRoute.Settings })
            }
        }
        com.varuna.rustify.ui.screens.AppOverlays(shell, host)
        val qualityAction = pendingQualityAction
        if (qualityAction != null) {
            PonifyQualityDialog(
                sources = pendingQualitySources,
                onDismiss = { pendingQualityAction = null },
                onConfirm = { chosen, rememberChoice ->
                    if (rememberChoice) {
                        platform.prefs().putString(PonifyDownloadQuality.PREF_KEY, chosen.prefValue)
                    }
                    pendingQualityAction = null
                    qualityAction(chosen)
                },
            )
        }
    }
}

@Composable
private fun PonifyRail(route: PonifyRoute, onNavigate: (PonifyRoute) -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ponify", style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp))
            PonifyNavItem(Icons.Outlined.Home, stringResource(Res.string.ponify_home), route == PonifyRoute.Home, { onNavigate(PonifyRoute.Home) }, selectedIcon = Icons.Rounded.Home)
            PonifyNavItem(Icons.Outlined.Search, stringResource(Res.string.ponify_search), route == PonifyRoute.Search, { onNavigate(PonifyRoute.Search) }, selectedIcon = Icons.Rounded.Search)
            PonifyNavItem(Icons.Outlined.LibraryMusic, stringResource(Res.string.ponify_library_title), route == PonifyRoute.Library, { onNavigate(PonifyRoute.Library) }, selectedIcon = Icons.Rounded.LibraryMusic)
            Spacer(Modifier.height(8.dp))
            PonifyNavItem(Icons.Outlined.FavoriteBorder, stringResource(Res.string.ponify_liked_title), route == PonifyRoute.Liked, { onNavigate(PonifyRoute.Liked) }, selectedIcon = Icons.Rounded.Favorite)
            PonifyNavItem(Icons.Outlined.Album, stringResource(Res.string.ponify_albums), route == PonifyRoute.Albums || route is PonifyRoute.AlbumDetail, { onNavigate(PonifyRoute.Albums) }, selectedIcon = Icons.Rounded.Album)
            PonifyNavItem(Icons.Rounded.Sync, stringResource(Res.string.ponify_sync), route == PonifyRoute.Sync, { onNavigate(PonifyRoute.Sync) })
            Spacer(Modifier.weight(1f))
            PonifyNavItem(Icons.Outlined.Settings, stringResource(Res.string.ponify_settings), route == PonifyRoute.Settings || route == PonifyRoute.Appearance || route == PonifyRoute.LogViewer || route is PonifyRoute.LegacySettings, onSettings, selectedIcon = Icons.Rounded.Settings)
        }
    }
}

@Composable
private fun PonifyBottomBar(route: PonifyRoute, onNavigate: (PonifyRoute) -> Unit, onSettings: () -> Unit) {
    val settingsSelected = route == PonifyRoute.Settings ||
        route == PonifyRoute.Appearance ||
        route == PonifyRoute.LogViewer ||
        route is PonifyRoute.LegacySettings
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PonifyNavItem(Icons.Outlined.Home, stringResource(Res.string.ponify_home), route == PonifyRoute.Home, { onNavigate(PonifyRoute.Home) }, selectedIcon = Icons.Rounded.Home, compact = true)
                PonifyNavItem(Icons.Outlined.Search, stringResource(Res.string.ponify_search), route == PonifyRoute.Search, { onNavigate(PonifyRoute.Search) }, selectedIcon = Icons.Rounded.Search, compact = true)
                PonifyNavItem(Icons.Outlined.LibraryMusic, stringResource(Res.string.ponify_library_title), route == PonifyRoute.Library, { onNavigate(PonifyRoute.Library) }, selectedIcon = Icons.Rounded.LibraryMusic, compact = true)
                PonifyNavItem(Icons.Outlined.Settings, stringResource(Res.string.ponify_settings), settingsSelected, onSettings, selectedIcon = Icons.Rounded.Settings, compact = true)
            }
        }
    }
}

@Composable
private fun HeroCard(
    title: String,
    subtitle: String,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    enabled: Boolean,
) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.ponify_hero_tag), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.displaySmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
            Spacer(Modifier.height(4.dp))
            PonifyPlayShuffleButtons(onPlay = onPlay, onShuffle = onShuffle, enabled = enabled)
        }
    }
}

@Composable
private fun QuickLink(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .ponifyPressScale(interactionSource)
            .clip(RoundedCornerShape(24.dp))
            .clickable(interactionSource = interactionSource, indication = androidx.compose.material3.ripple(), onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PonifyHomeScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    localPlaylists: List<com.varuna.rustify.bridge.LocalPlaylist>,
    player: PlayerController,
    onNavigate: (PonifyRoute) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val albums = localAlbums(localTracks, stringResource(Res.string.ponify_unknown_artist), status.tracks)
    val likedCount = status.tracks.count { it.isLiked }
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(
            title = stringResource(Res.string.ponify_home),
            actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, stringResource(Res.string.ponify_settings)) } },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                hero@ HeroCard(
                    title = if (localTracks.isNotEmpty()) stringResource(Res.string.ponify_your_mix) else stringResource(Res.string.ponify_welcome),
                    subtitle = buildString {
                        append(stringResource(Res.string.ponify_home_stats_fmt, localTracks.size, albums.size))
                        if (status.configured) append(stringResource(Res.string.ponify_sync_configured_suffix))
                    },
                    onPlay = { if (localTracks.isNotEmpty()) player.loadPlaylist(localTracks, 0) },
                    onShuffle = { if (localTracks.isNotEmpty()) player.shufflePlay(localTracks) },
                    enabled = localTracks.isNotEmpty(),
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { QuickLink(Icons.Rounded.Favorite, stringResource(Res.string.ponify_liked_title), stringResource(Res.string.ponify_liked_in_manifest, likedCount), onClick = { onNavigate(PonifyRoute.Liked) }) }
                        Box(Modifier.weight(1f)) { QuickLink(Icons.Rounded.Album, stringResource(Res.string.ponify_albums), stringResource(Res.string.ponify_manifest_albums_count, status.albums.size), onClick = { onNavigate(PonifyRoute.Albums) }) }
                    }
                    QuickLink(Icons.Rounded.Sync, stringResource(Res.string.ponify_sync_title), if (status.configured) stringResource(Res.string.ponify_server_fmt, status.serverUrl) else stringResource(Res.string.ponify_connect_server_token), onClick = { onNavigate(PonifyRoute.Sync) })
                }
            }
            item { PonifySectionTitle(stringResource(Res.string.ponify_recently_added)) }
            if (localTracks.isEmpty()) {
                item {
                    PonifyEmptyState(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(Res.string.ponify_no_local_music_title),
                        body = stringResource(Res.string.ponify_empty_library_not_configured),
                    )
                }
            } else {
                val recent = localTracks.sortedByDescending { it.addedAt ?: "" }.take(8)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        recent.forEachIndexed { index, track ->
                            PonifyTrackRow(
                                track = track,
                                onClick = { player.loadPlaylist(localTracks, localTracks.indexOf(track)) },
                                shape = ponifyGroupedRowShape(index, recent.size),
                                trailing = {
                                    Text(
                                        formatPonifyDuration(track.durationMs.toLong()),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                fallbackCoverUrl = ponifyArtworkForLocalTrack(track.name, track.artists.map { it.name }, status.tracks),
                            )
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item { PonifySectionTitle(stringResource(Res.string.ponify_albums)) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums.take(12), key = { it.key }) { album ->
                            PonifyAlbumGridCard(album = album, onClick = { onNavigate(PonifyRoute.LocalAlbumDetail(album.key)) }, modifier = Modifier.width(190.dp))
                        }
                    }
                }
            }
            if (localPlaylists.isNotEmpty()) {
                item { PonifySectionTitle(stringResource(Res.string.ponify_playlists)) }
                items(localPlaylists, key = { it.id }) { pl ->
                    val playlistTracks = remember(pl.id, localTracks.size) { spotifyRepoLocalPlaylistTracks(pl, localTracks) }
                    QuickLink(
                        Icons.Rounded.LibraryMusic,
                        pl.name,
                        stringResource(Res.string.ponify_tracks_count, pl.trackIds.size),
                    ) { if (playlistTracks.isNotEmpty()) player.loadPlaylist(playlistTracks, 0) }
                }
            }
        }
    }
}

private fun spotifyRepoLocalPlaylistTracks(pl: com.varuna.rustify.bridge.LocalPlaylist, local: List<FullTrack>): List<FullTrack> =
    pl.trackIds.mapNotNull { id -> local.firstOrNull { it.id == id } }

@Composable
private fun PonifyAlbumGridCard(album: LocalAlbum, onClick: () -> Unit, modifier: Modifier = Modifier) {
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

@Composable
private fun PonifySearchScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    player: PlayerController,
    onOpenLocalAlbum: (String) -> Unit,
    onOpenManifestAlbum: (String) -> Unit,
    onDownloadTrack: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PonifyFilter.ALL) }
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
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = stringResource(Res.string.ponify_search))
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PonifySearchField(query, { query = it }, stringResource(Res.string.ponify_search_placeholder))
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
                            onClick = { player.loadPlaylist(localHits, i) },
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
                        Surface(shape = ponifyGroupedRowShape(i, manifestHits.size), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PonifyCover(t.artworkUrl, 52.dp, 12.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(t.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artists.joinToString(", ").ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    t.album?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                                }
                                if (!t.onDevice) IconButton(onClick = { onDownloadTrack(t.id) }) {
                                    Icon(Icons.Rounded.Download, stringResource(Res.string.ponify_download), tint = MaterialTheme.colorScheme.primary)
                                }
                                PonifyPill(if (t.onDevice) stringResource(Res.string.ponify_on_device) else stringResource(Res.string.ponify_no_file), containerColor = if (t.onDevice) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = if (t.onDevice) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (filter == PonifyFilter.ALL || filter == PonifyFilter.ALBUMS) {
                    if (localAlbumHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_local_albums)) }
                    items(localAlbumHits, key = { "la-${it.key}" }) { a ->
                        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable { onOpenLocalAlbum(a.key) }) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PonifyCover(a.cover, 76.dp, 18.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(a.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(a.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(stringResource(Res.string.ponify_tracks_count, a.tracks.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (manifestAlbumHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_manifest_albums)) }
                    items(manifestAlbumHits, key = { "ma-${it.key}" }) { a ->
                        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable { onOpenManifestAlbum(a.key) }) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PonifyCover(a.artworkUrl, 76.dp, 18.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(a.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(a.artist.ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(stringResource(Res.string.ponify_album_present_of, a.presentCount, a.expectedTotal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                if (filter == PonifyFilter.ALL || filter == PonifyFilter.ARTISTS) {
                    if (localArtistHits.isNotEmpty()) item { PonifySectionTitle(stringResource(Res.string.ponify_artists)) }
                    items(localArtistHits, key = { "artist-$it" }) { name ->
                        val artistTracks = localTracks.filter { t -> t.artists.any { it.name.equals(name, ignoreCase = true) } }
                        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable { if (artistTracks.isNotEmpty()) player.loadPlaylist(artistTracks, 0) }) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(stringResource(Res.string.ponify_tracks_count, artistTracks.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun PonifyLibraryScreen(
    spotifyRepo: SpotifyRepository,
    localTracks: List<FullTrack>,
    status: PonifySyncStatus,
    player: PlayerController,
    currentTrackId: String?,
    onOpenLocalAlbum: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var tab by remember { mutableStateOf(PonifyFilter.TRACKS) }
    var query by remember { mutableStateOf("") }
    val tabs = listOf(PonifyFilter.TRACKS, PonifyFilter.ALBUMS, PonifyFilter.ARTISTS, PonifyFilter.PLAYLISTS, PonifyFilter.FAVORITES)
    val q = query.trim().lowercase()
    val filtered = if (q.isBlank()) localTracks else localTracks.filter { t ->
        t.name.lowercase().contains(q) || t.artists.any { it.name.lowercase().contains(q) } || (t.album?.name.orEmpty()).lowercase().contains(q)
    }
    val albums = localAlbums(filtered, stringResource(Res.string.ponify_unknown_artist), status.tracks)
    val artists = filtered.flatMap { t -> t.artists.ifEmpty { listOf(com.varuna.rustify.bridge.SimpleArtist(name = stringResource(Res.string.ponify_unknown_artist))) }.map { it.name to t } }
        .groupBy({ it.first }, { it.second }).toList().sortedBy { it.first.lowercase() }
    val playlists = spotifyRepo.localPlaylists.toList()
    val favorites = spotifyRepo.localFavoriteTracks()
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(
            title = stringResource(Res.string.ponify_library_title),
            actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, stringResource(Res.string.ponify_settings)) } },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PonifySearchField(query, { query = it }, stringResource(Res.string.ponify_search_library))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs) { t ->
                    FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t.label(), style = MaterialTheme.typography.labelLarge) })
                }
            }
        }
        when (tab) {
            PonifyFilter.TRACKS -> if (filtered.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.MusicNote, stringResource(Res.string.ponify_no_tracks_title), stringResource(Res.string.ponify_empty_library_body), Modifier.weight(1f))
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(filtered, key = { i, t -> t.id ?: "t$i" }) { index, track ->
                        val isCur = track.id == currentTrackId
                        PonifyTrackRow(
                            track = track,
                            isCurrent = isCur,
                            shape = ponifyGroupedRowShape(index, filtered.size, isCur),
                            onClick = { player.loadPlaylist(filtered, index) },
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
                PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_no_albums_title), stringResource(Res.string.ponify_empty_local_albums_body), Modifier.weight(1f))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(220.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    gridItems(albums, key = { it.key }) { album ->
                        PonifyAlbumGridCard(album, onClick = { onOpenLocalAlbum(album.key) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            PonifyFilter.ARTISTS -> if (artists.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.MusicNote, stringResource(Res.string.ponify_no_artists_title), stringResource(Res.string.ponify_empty_local_albums_body), Modifier.weight(1f))
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(artists, key = { _, it -> it.first }) { index, (name, tracks) ->
                        Surface(shape = ponifyGroupedRowShape(index, artists.size), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable { player.loadPlaylist(tracks, 0) }) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(stringResource(Res.string.ponify_tracks_count, tracks.size), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            PonifyFilter.PLAYLISTS -> if (playlists.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.LibraryMusic, stringResource(Res.string.ponify_no_playlists_title), stringResource(Res.string.ponify_no_playlists_body), Modifier.weight(1f))
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(playlists, key = { _, it -> it.id }) { index, pl ->
                        val tracks = remember(pl.id, localTracks.size) { spotifyRepo.localPlaylistTracks(pl.id) }
                        Surface(shape = ponifyGroupedRowShape(index, playlists.size), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable { if (tracks.isNotEmpty()) player.loadPlaylist(tracks, 0) }) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.LibraryMusic, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(stringResource(Res.string.ponify_tracks_count, pl.trackIds.size), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            else -> if (favorites.isEmpty()) {
                PonifyEmptyState(Icons.Rounded.Favorite, stringResource(Res.string.ponify_no_favorites_title), stringResource(Res.string.ponify_no_favorites_body), Modifier.weight(1f))
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(favorites, key = { i, t -> t.id ?: "f$i" }) { i, t ->
                        val isCur = t.id == currentTrackId
                        PonifyTrackRow(
                            t,
                            onClick = { player.loadPlaylist(favorites, i) },
                            isCurrent = isCur,
                            shape = ponifyGroupedRowShape(i, favorites.size, isCur),
                            fallbackCoverUrl = ponifyArtworkForLocalTrack(t.name, t.artists.map { it.name }, status.tracks),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PonifyLikedScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    player: PlayerController,
    onBack: () -> Unit,
    onDownload: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(PonifyLikedSort.NEWEST) }
    val sorts = PonifyLikedSort.entries
    val allLiked = status.tracks.filter { it.isLiked }
    val selectedSort = sort
    val items = filterAndSortLiked(status.tracks, query, selectedSort)
    val playable = items.mapNotNull { t -> localFor(t, localTracks)?.let { t to it } }
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = stringResource(Res.string.ponify_liked_title), onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(Res.string.ponify_liked_count_fmt, allLiked.size, allLiked.count { it.onDevice }), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PonifySearchField(query, { query = it }, stringResource(Res.string.ponify_search_liked))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sorts) { s ->
                            FilterChip(
                                selected = sort == s,
                                onClick = { sort = s },
                                label = {
                                    Text(
                                        when (s) {
                                            PonifyLikedSort.NEWEST -> stringResource(Res.string.ponify_sort_newest)
                                            PonifyLikedSort.OLDEST -> stringResource(Res.string.ponify_sort_oldest)
                                            PonifyLikedSort.TOP -> stringResource(Res.string.ponify_sort_top)
                                            PonifyLikedSort.TITLE -> stringResource(Res.string.ponify_sort_title)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                            )
                        }
                    }
                    PonifyPlayShuffleButtons(
                        onPlay = { playable.firstOrNull()?.let { (_, local) -> player.loadPlaylist(playable.map { it.second }, playable.indexOfFirst { it.second == local }) } },
                        onShuffle = { if (playable.isNotEmpty()) player.shufflePlay(playable.map { it.second }) },
                        enabled = playable.isNotEmpty(),
                    )
                }
            }
            if (items.isEmpty()) {
                item {
                    PonifyEmptyState(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(Res.string.ponify_no_liked_title),
                        body = stringResource(Res.string.ponify_no_liked_body),
                    )
                }
            } else {
                itemsIndexed(items, key = { _, it -> it.id }) { index, t ->
                    val local = localFor(t, localTracks)
                    val wanted = status.wanted.firstOrNull { it.trackId == t.id }
                    Surface(shape = ponifyGroupedRowShape(index, items.size), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable(enabled = local != null) {
                        local?.let { l ->
                            val list = items.mapNotNull { localFor(it, localTracks) }
                            val idx = list.indexOf(l).coerceAtLeast(0)
                            if (list.isNotEmpty()) player.loadPlaylist(list, idx)
                        }
                    }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PonifyCover(ponifyCoverUrl(local?.album?.images?.lastOrNull()?.url, t.artworkUrl), 52.dp, 12.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(t.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artists.joinToString(", ").ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                t.album?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    PonifyPill(
                                        if (t.onDevice) stringResource(Res.string.ponify_on_device) else stringResource(Res.string.ponify_no_file),
                                        containerColor = if (t.onDevice) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = if (t.onDevice) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (wanted != null && wanted.state != "done") {
                                        PonifyPill(wanted.state, containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer)
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
                                Text(formatPonifyDuration(t.durationMs ?: 0L), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!t.onDevice) IconButton(onClick = { onDownload(t.id) }) { Icon(Icons.Rounded.Download, stringResource(Res.string.ponify_download), tint = MaterialTheme.colorScheme.primary) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PonifyAlbumsScreen(
    status: PonifySyncStatus,
    localTracks: List<FullTrack>,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onDownloadAlbum: (String) -> Unit,
) {
    val albums = status.albums
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = stringResource(Res.string.ponify_albums), onBack = onBack)
        if (albums.isEmpty()) {
            PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_no_albums_title), stringResource(Res.string.ponify_no_albums_body), Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(albums, key = { it.key }) { a ->
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable { onOpenAlbum(a.key) }) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                val coverTrack = status.tracks.firstOrNull { it.albumKey == a.key && it.onDevice }?.let { localFor(it, localTracks) }
                                PonifyCover(
                                    ponifyCoverUrl(
                                        coverTrack?.album?.images?.lastOrNull()?.url,
                                        a.artworkUrl ?: ponifyAlbumArtworkUrl(a.key, status.tracks),
                                    ),
                                    76.dp,
                                    18.dp,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(a.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(a.artist.ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (a.complete) PonifyPill(stringResource(Res.string.ponify_complete), containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            val progress = if (a.expectedTotal > 0) a.presentCount.toFloat() / a.expectedTotal else 0f
                            LinearWavyProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                amplitude = { if (!a.complete && progress > 0f) 0.7f else 0f },
                                wavelength = 24.dp,
                            )
                            Text(stringResource(Res.string.ponify_album_present_of, a.presentCount, a.expectedTotal), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FilledTonalButton(onClick = { onDownloadAlbum(a.key) }, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.ponify_download_album), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PonifyAlbumDetailScreen(
    status: PonifySyncStatus,
    albumKey: String,
    localTracks: List<FullTrack>,
    player: PlayerController,
    onBack: () -> Unit,
    onDownloadAlbum: (String) -> Unit,
    onDownloadTrack: (String) -> Unit,
) {
    val album = status.albums.firstOrNull { it.key == albumKey }
    val tracks = status.tracks.filter { it.albumKey == albumKey }
    val playable = tracks.mapNotNull { localFor(it, localTracks) }
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = album?.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.ponify_album), onBack = onBack)
        if (album == null) {
            PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_album_not_found), stringResource(Res.string.ponify_back_to_albums), Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item {
                    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            val cover = tracks.firstOrNull { it.onDevice }?.let { localFor(it, localTracks) }
                            PonifyCover(
                                ponifyCoverUrl(
                                    cover?.album?.images?.lastOrNull()?.url,
                                    album.artworkUrl ?: ponifyAlbumArtworkUrl(albumKey, tracks),
                                ),
                                104.dp,
                                22.dp,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(album.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.headlineSmallEmphasized)
                                Text(album.artist.ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stringResource(Res.string.ponify_album_present_of, album.presentCount, album.expectedTotal), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        PonifyPlayShuffleButtons(
                            onPlay = { if (playable.isNotEmpty()) player.loadPlaylist(playable, 0) },
                            onShuffle = { if (playable.isNotEmpty()) player.shufflePlay(playable) },
                            enabled = playable.isNotEmpty(),
                        )
                        FilledTonalButton(onClick = { onDownloadAlbum(albumKey) }, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.ponify_download_album))
                        }
                        if (album.legacyV1) PonifyPill(stringResource(Res.string.ponify_album_v1_notice), containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                        PonifySectionTitle(stringResource(Res.string.ponify_tracks))
                    }
                }
                itemsIndexed(tracks, key = { _, it -> it.id }) { index, t ->
                    val local = localFor(t, localTracks)
                    Surface(shape = ponifyGroupedRowShape(index, tracks.size), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable(enabled = local != null) {
                        if (local != null) {
                            val list = tracks.mapNotNull { localFor(it, localTracks) }
                            player.loadPlaylist(list, list.indexOf(local).coerceAtLeast(0))
                        }
                    }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PonifyCover(ponifyCoverUrl(local?.album?.images?.lastOrNull()?.url, t.artworkUrl), 42.dp, 10.dp)
                            Column(Modifier.weight(1f)) {
                                Text(t.title.ifBlank { stringResource(Res.string.ponify_untitled) }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artists.joinToString(", ").ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(formatPonifyDuration(t.durationMs ?: 0L), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PonifyPill(if (t.onDevice) stringResource(Res.string.ponify_on_device) else stringResource(Res.string.ponify_no_file))
                            if (!t.onDevice) IconButton(onClick = { onDownloadTrack(t.id) }) {
                                Icon(Icons.Rounded.Download, stringResource(Res.string.ponify_download), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PonifyLocalAlbumScreen(album: LocalAlbum?, player: PlayerController, manifestTracks: List<PonifyTrackInfo> = emptyList(), onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = album?.name ?: stringResource(Res.string.ponify_album), onBack = onBack)
        if (album == null) {
            PonifyEmptyState(Icons.Rounded.Album, stringResource(Res.string.ponify_album_not_found), stringResource(Res.string.ponify_back_to_library), Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item {
                    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            PonifyCover(album.cover, 104.dp, 22.dp)
                            Column(Modifier.weight(1f)) {
                                Text(album.name, style = MaterialTheme.typography.headlineSmallEmphasized)
                                Text(album.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stringResource(Res.string.ponify_tracks_count, album.tracks.size), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        PonifyPlayShuffleButtons(
                            onPlay = { player.loadPlaylist(album.tracks, 0) },
                            onShuffle = { player.shufflePlay(album.tracks) },
                            enabled = album.tracks.isNotEmpty(),
                        )
                    }
                }
                itemsIndexed(album.tracks, key = { i, t -> t.id ?: "track$i" }) { i, t ->
                    PonifyTrackRow(
                        t,
                        onClick = { player.loadPlaylist(album.tracks, i) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PonifyQualityDialog(
    sources: List<PonifyTrackSource>,
    onDismiss: () -> Unit,
    onConfirm: (PonifyDownloadQuality, Boolean) -> Unit,
) {
    var selected by remember { mutableStateOf(PonifyDownloadQuality.BEST_AVAILABLE) }
    var rememberChoice by remember { mutableStateOf(false) }
    val options = listOf(
        Triple(PonifyDownloadQuality.BEST_AVAILABLE, stringResource(Res.string.ponify_quality_best), stringResource(Res.string.ponify_quality_best_desc)),
        Triple(PonifyDownloadQuality.LOSSLESS_ONLY, stringResource(Res.string.ponify_quality_lossless), stringResource(Res.string.ponify_quality_lossless_desc)),
        Triple(PonifyDownloadQuality.LOSSY_HIGH, stringResource(Res.string.ponify_quality_lossy), stringResource(Res.string.ponify_quality_lossy_desc)),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.ponify_quality_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sources.isNotEmpty()) {
                    Text(
                        stringResource(Res.string.ponify_quality_available_sources),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        sources.forEach { src ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    src.displayLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                options.forEach { (quality, title, desc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selected = quality }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == quality, onClick = { selected = quality })
                        Column(Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(title, style = MaterialTheme.typography.bodyLarge)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { rememberChoice = !rememberChoice }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                    Text(
                        stringResource(Res.string.ponify_quality_remember),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selected, rememberChoice) }) {
                Text(stringResource(Res.string.ponify_quality_start_download))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.ponify_download_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PonifySyncScreen(
    status: PonifySyncStatus,
    bridge: PonifyBridge,
    localTracks: List<FullTrack>,
    platform: com.varuna.rustify.ui.AppPlatform,
    onBack: () -> Unit,
    onLiked: () -> Unit,
    onAlbums: () -> Unit,
    onReload: () -> Unit,
    onDownloadMissing: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var server by remember(status.serverUrl) { mutableStateOf(status.serverUrl.ifBlank { "https://player.r4r1ty.fun" }) }
    var deviceId by remember(status.deviceId) { mutableStateOf(status.deviceId.ifBlank { "linux-desktop" }) }
    var token by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }
    val prefs = platform.prefs()
    val provideTokenText = stringResource(Res.string.ponify_provide_token)
    val tokenClearedText = stringResource(Res.string.ponify_token_cleared)
    var autoSync by remember { mutableStateOf(prefs.getBoolean("ponify_auto_sync", false)) }
    var autoDownload by remember { mutableStateOf(prefs.getBoolean("ponify_auto_download", false)) }
    var writeM3u by remember { mutableStateOf(prefs.getBoolean("ponify_write_m3u", true)) }
    var qualityPref by remember { mutableStateOf(PonifyDownloadQuality.fromPref(prefs.getString(PonifyDownloadQuality.PREF_KEY))) }
    var showOnboarding by remember { mutableStateOf(!status.configured) }
    LaunchedEffect(status.configured) { if (status.configured) showOnboarding = false }
    if (!status.configured && showOnboarding) {
        Column(Modifier.fillMaxSize()) {
            PonifyTopBar(title = stringResource(Res.string.ponify_connect_ponify), onBack = onBack)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(Res.string.ponify_connect_ponify), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(Res.string.ponify_onboarding_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(server, { server = it }, label = { Text(stringResource(Res.string.ponify_server)) }, placeholder = { Text("https://player.r4r1ty.fun") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(deviceId, { deviceId = it }, label = { Text(stringResource(Res.string.ponify_device_id)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(token, { token = it }, label = { Text(stringResource(Res.string.ponify_server_token)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(Res.string.ponify_auto_download), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(stringResource(Res.string.ponify_auto_download_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = autoDownload,
                                    onCheckedChange = { autoDownload = it; prefs.putBoolean("ponify_auto_download", it) },
                                    colors = RustifySwitch.colors(),
                                )
                            }
                            notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { showOnboarding = false }, enabled = !busy) { Text(stringResource(Res.string.ponify_later)) }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            val cfgErr = bridge.saveConfig(server, deviceId)
                                            if (cfgErr != null) {
                                                notice = cfgErr.localized()
                                            } else if (token.isBlank()) {
                                                // Do not reload status here: a saved config without a token must keep
                                                // the onboarding open and show "Enter a server token".
                                                notice = provideTokenText
                                            } else {
                                                val tokErr = bridge.saveToken(token)
                                                if (tokErr != null) {
                                                    notice = tokErr.localized()
                                                } else {
                                                    token = ""
                                                    // New device: first sync (snapshot + replay) fills SQLite with
                                                    // manifest tracks, sources/alt_sources and wanted; no manual data.
                                                    val syncMsg = runCatching {
                                                        bridge.syncNow(
                                                            runFetcher = autoDownload,
                                                            writeM3u = prefs.getBoolean("ponify_write_m3u", true),
                                                        )
                                                    }.getOrNull()
                                                    notice = syncMsg?.localized()
                                                    showOnboarding = false
                                                    onReload()
                                                }
                                            }
                                            busy = false
                                        }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f),
                                ) { Text(stringResource(Res.string.ponify_save_and_connect), fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = stringResource(Res.string.ponify_sync_title), onBack = onBack, actions = {
            if (busy) ContainedLoadingIndicator(modifier = Modifier.size(24.dp))
        })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!status.configured) item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(Res.string.ponify_connect_ponify), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(Res.string.ponify_onboarding_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PonifySectionTitle(stringResource(Res.string.ponify_library))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(onClick = onLiked, modifier = Modifier.weight(1f), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.MusicNote, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.ponify_liked_title)) }
                        FilledTonalButton(onClick = onAlbums, modifier = Modifier.weight(1f), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Album, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.ponify_albums)) }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Link, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(Res.string.ponify_ponify_server), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedTextField(server, { server = it }, label = { Text(stringResource(Res.string.ponify_server)) }, placeholder = { Text("https://player.r4r1ty.fun") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(deviceId, { deviceId = it }, label = { Text(stringResource(Res.string.ponify_device_id)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    notice = bridge.saveConfig(server, deviceId)?.localized()
                                    busy = false
                                    onReload()
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(stringResource(Res.string.ponify_save), fontWeight = FontWeight.Bold) }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Key, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(Res.string.ponify_ponify_token), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(if (status.hasToken) stringResource(Res.string.ponify_token_saved_file) else stringResource(Res.string.ponify_token_missing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(token, { token = it }, label = { Text(stringResource(Res.string.ponify_server_token)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        val err = bridge.saveToken(token)
                                        notice = if (err != null) err.localized() else PonifyMessage(PonifyMessageCode.TOKEN_SAVED).localized()
                                        token = ""
                                        busy = false
                                        onReload()
                                    }
                                },
                                enabled = token.isNotBlank() && !busy,
                                modifier = Modifier.weight(1f),
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(stringResource(Res.string.ponify_save)) }
                            OutlinedButton(
                                onClick = { scope.launch { busy = true; bridge.clearToken(); notice = tokenClearedText; busy = false; onReload() } },
                                enabled = status.hasToken && !busy,
                                modifier = Modifier.weight(1f),
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(stringResource(Res.string.ponify_clear_token)) }
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(Res.string.ponify_test_connection), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        testResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (testOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    val result = bridge.testConnection()
                                    testOk = result.ok
                                    testResult = result.message.localized()
                                    busy = false
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes(),
                        ) { Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.ponify_test_connection)) }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(Res.string.ponify_status), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (busy) ContainedLoadingIndicator(modifier = Modifier.size(20.dp))
                        }
                        PonifyInfoRow(stringResource(Res.string.ponify_phase), if (busy) stringResource(Res.string.ponify_syncing) else stringResource(Res.string.ponify_idle))
                        PonifyInfoRow(stringResource(Res.string.ponify_last_sync), status.lastSyncAt ?: "—", tabularValue = true)
                        PonifyInfoRow(stringResource(Res.string.ponify_cursor), status.cursor.toString(), tabularValue = true)
                        PonifyInfoRow(stringResource(Res.string.ponify_pending_ops), status.pendingOps.toString(), tabularValue = true)
                        PonifyInfoRow(stringResource(Res.string.ponify_tracks), status.tracks.size.toString(), tabularValue = true)
                        PonifyInfoRow(stringResource(Res.string.ponify_wanted), status.wanted.size.toString(), tabularValue = true)
                        status.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                        Button(
                            onClick = { scope.launch { busy = true; notice = bridge.syncNow(runFetcher = autoDownload, writeM3u = writeM3u).localized(); busy = false; onReload() } },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes(),
                        ) { Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.ponify_sync_now), fontWeight = FontWeight.Bold) }
                        FilledTonalButton(
                            onClick = onDownloadMissing,
                            enabled = !busy && status.wanted.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes(),
                        ) { Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.ponify_download_missing_fmt, status.wanted.size)) }
                    }
                }
            }
            notice?.let { msg -> item { Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PonifySectionTitle(stringResource(Res.string.ponify_download_queue))
                    if (status.wanted.isEmpty()) {
                        Text(stringResource(Res.string.ponify_download_queue_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        status.wanted.take(20).forEach { w ->
                            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(w.trackId, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        PonifyPill(w.state)
                                    }
                                    w.relPath.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    w.lastError?.let { raw ->
                                        ponifyDownloadErrorText(raw)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                    val actions = wantedActions(w.state)
                                    if (actions.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if ("retry" in actions) TextButton(onClick = { scope.launch { busy = true; notice = bridge.updateWanted(w.trackId, "retry").localized(); busy = false; onReload() } }) { Text(stringResource(Res.string.ponify_retry)) }
                                            if ("manual" in actions) TextButton(onClick = { scope.launch { busy = true; notice = bridge.updateWanted(w.trackId, "manual").localized(); busy = false; onReload() } }) { Text(stringResource(Res.string.ponify_manual)) }
                                            if ("cancel" in actions) TextButton(onClick = { scope.launch { busy = true; notice = bridge.updateWanted(w.trackId, "cancel").localized(); busy = false; onReload() } }) { Text(stringResource(Res.string.ponify_cancel)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PonifySectionTitle(stringResource(Res.string.ponify_settings))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(Res.string.ponify_auto_sync), style = MaterialTheme.typography.bodyLarge)
                                Text(stringResource(Res.string.ponify_auto_sync_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = autoSync, onCheckedChange = { autoSync = it; prefs.putBoolean("ponify_auto_sync", it) }, colors = RustifySwitch.colors())
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(Res.string.ponify_auto_download), style = MaterialTheme.typography.bodyLarge)
                                Text(stringResource(Res.string.ponify_auto_download_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = autoDownload, onCheckedChange = { autoDownload = it; prefs.putBoolean("ponify_auto_download", it) }, colors = RustifySwitch.colors())
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(Res.string.ponify_quality_setting_title), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(Res.string.ponify_quality_setting_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            val qualityChoices = listOf(
                                PonifyDownloadQuality.ASK_EVERY_TIME to stringResource(Res.string.ponify_quality_ask),
                                PonifyDownloadQuality.BEST_AVAILABLE to stringResource(Res.string.ponify_quality_best),
                                PonifyDownloadQuality.LOSSLESS_ONLY to stringResource(Res.string.ponify_quality_lossless),
                                PonifyDownloadQuality.LOSSY_HIGH to stringResource(Res.string.ponify_quality_lossy),
                            )
                            qualityChoices.forEach { (q, label) ->
                                FilterChip(
                                    selected = qualityPref == q,
                                    onClick = {
                                        qualityPref = q
                                        prefs.putString(PonifyDownloadQuality.PREF_KEY, q.prefValue)
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(46.dp).clip(SpotikShapeCache.expressiveClover).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(Res.string.ponify_m3u_folder), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(status.playlistsDir.ifBlank { "~/Music/Ponify/.ponify/playlists" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        val notWritten = stringResource(Res.string.ponify_not_written_yet)
                        Text(stringResource(Res.string.ponify_files_fmt, status.m3uFiles.joinToString().ifBlank { notWritten }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(Res.string.ponify_write_m3u), style = MaterialTheme.typography.bodyLarge)
                                Text(stringResource(Res.string.ponify_write_m3u_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = writeM3u, onCheckedChange = { writeM3u = it; prefs.putBoolean("ponify_write_m3u", it) }, colors = RustifySwitch.colors())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PonifySettingsScreen(
    status: PonifySyncStatus,
    onBack: () -> Unit,
    onAppearance: () -> Unit,
    onSync: () -> Unit,
    onLegacy: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    data class RowItem(val title: String, val subtitle: String, val icon: ImageVector, val action: () -> Unit)
    val rows = listOf(
        RowItem(stringResource(Res.string.ponify_appearance_and_language), stringResource(Res.string.ponify_appearance_desc), Icons.Rounded.Palette, onAppearance),
        RowItem(stringResource(Res.string.ponify_sync_title), if (status.configured) stringResource(Res.string.ponify_server_fmt, status.serverUrl) else stringResource(Res.string.ponify_sync_default_desc), Icons.Rounded.Sync, onSync),
        RowItem(stringResource(Res.string.ponify_playback), stringResource(Res.string.ponify_playback_desc), Icons.Rounded.MusicNote, { onLegacy("PLAYBACK") }),
        RowItem(stringResource(Res.string.ponify_sound), stringResource(Res.string.ponify_sound_desc), Icons.Rounded.GraphicEq, { onLegacy("SOUND") }),
        RowItem(stringResource(Res.string.ponify_sources), stringResource(Res.string.ponify_sources_desc), Icons.Rounded.LibraryMusic, { onLegacy("SOURCES") }),
        RowItem(stringResource(Res.string.ponify_downloads_memory), stringResource(Res.string.ponify_downloads_desc), Icons.Rounded.Download, { onLegacy("DOWNLOADS") }),
        RowItem(stringResource(Res.string.ponify_advanced), stringResource(Res.string.ponify_diagnostics_logs), Icons.Rounded.Build, { onLegacy("ADVANCED") }),
    )
    val filtered = if (query.isBlank()) rows else rows.filter { it.title.contains(query, ignoreCase = true) || it.subtitle.contains(query, ignoreCase = true) }
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = stringResource(Res.string.ponify_settings), onBack = onBack)
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PonifySearchField(query, { query = it }, stringResource(Res.string.ponify_search_settings))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(filtered, key = { _, it -> it.title }) { filteredIdx, row ->
                val idx = rows.indexOfFirst { it.title == row.title }
                val tones = listOf(
                    MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
                    MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
                    MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
                    MaterialTheme.colorScheme.primaryFixed to MaterialTheme.colorScheme.onPrimaryFixed,
                    MaterialTheme.colorScheme.secondaryFixed to MaterialTheme.colorScheme.onSecondaryFixed,
                    MaterialTheme.colorScheme.tertiaryFixed to MaterialTheme.colorScheme.onTertiaryFixed,
                    MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val (tone, onTone) = tones[idx.coerceIn(0, tones.lastIndex)]
                Surface(shape = ponifyGroupedRowShape(filteredIdx, filtered.size), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().clickable(onClick = row.action)) {
                    PonifySettingsRow(title = row.title, subtitle = row.subtitle, icon = row.icon, iconTone = tone, iconTint = onTone)
                }
            }
            item {
                Text("Ponify ${LocalAppPlatform.current.appVersion}".trim(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun PonifyLegacySettingsScreen(
    slot: String,
    setting: String?,
    shell: AppShell,
    host: ShellHost,
    onBack: () -> Unit,
    onOpenLogViewer: () -> Unit,
) {
    var current by remember(slot) { mutableStateOf<String?>(slot) }
    LaunchedEffect(setting) {
        if (setting != null) com.varuna.rustify.ui.screens.Overlays.setting = setting
    }
    val localHost = remember(slot, host, onOpenLogViewer) {
        ShellHost(
            spotifyRepo = host.spotifyRepo,
            ytmRepo = host.ytmRepo,
            player = host.player,
            navigate = { screen ->
                when (ponifyLegacyNavigation(screen)) {
                    PonifyLegacyNav.LOG_VIEWER -> onOpenLogViewer()
                    PonifyLegacyNav.BACK -> onBack()
                }
            },
            back = onBack,
            isSignedInNow = { true },
            signIn = {},
            isSigningInNow = { false },
            signedOut = {},
            settingsCategoryNow = { current },
            onSettingsCategory = { next -> if (next == null) onBack() else current = next },
            onLanguageChanged = host.onLanguageChanged,
        )
    }
    SettingsScreen(shell, localHost)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PonifyAppearanceScreen(onBack: () -> Unit, onLanguageChanged: (String) -> Unit) {
    val platform = LocalAppPlatform.current
    val prefs = platform.prefs()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = stringResource(Res.string.ponify_appearance_and_language), onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.padding(6.dp).fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Ponify", style = MaterialTheme.typography.titleLargeEmphasized)
                                Text("Material 3 Expressive · " + if (Look.black) "AMOLED" else stringResource(if (Look.dark) Res.string.ponify_theme_dark else Res.string.ponify_theme_light), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item {
                PonifySectionTitle(stringResource(Res.string.ponify_theme))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    Look.ThemeMode.entries.forEach { m ->
                        FilterChip(
                            selected = Look.mode == m,
                            onClick = { Look.setMode(prefs, m, systemDark) },
                            label = {
                                Text(
                                    when (m) {
                                        Look.ThemeMode.SYSTEM -> stringResource(Res.string.ponify_theme_system)
                                        Look.ThemeMode.LIGHT -> stringResource(Res.string.ponify_theme_light)
                                        Look.ThemeMode.DARK -> stringResource(Res.string.ponify_theme_dark)
                                    },
                                )
                            },
                        )
                    }
                }
            }
            item {
                Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Contrast, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.ponify_amoled), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(stringResource(Res.string.ponify_amoled_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = Look.black, onCheckedChange = { Look.setBlack(prefs, it) }, colors = RustifySwitch.colors())
                    }
                }
            }
            item { PonifySectionTitle(stringResource(Res.string.ponify_colors_theme)) }
            item {
                val colors = listOf(Look.DEFAULT) + Look.PRESETS.map { it.second }
                val names = listOf(
                    stringResource(Res.string.ponify_default_preset),
                    stringResource(Res.string.ponify_preset_ocean),
                    stringResource(Res.string.ponify_preset_mint),
                    stringResource(Res.string.ponify_preset_forest),
                    stringResource(Res.string.ponify_preset_amber),
                    stringResource(Res.string.ponify_preset_sunset),
                    stringResource(Res.string.ponify_preset_rose),
                    stringResource(Res.string.ponify_preset_lavender),
                    stringResource(Res.string.ponify_preset_graphite),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.chunked(3).forEachIndexed { rowIndex, rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            rowColors.forEachIndexed { col, colour ->
                                val index = rowIndex * 3 + col
                                val label = names.getOrElse(index) { "" }
                                val chosen = if (index == 0) Look.choice.isEmpty() else Look.named(colour) == Look.choice
                                val cardShape = RoundedCornerShape(20.dp)
                                val containerColor by animateColorAsState(
                                    targetValue = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "presetContainer",
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (chosen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "presetContent",
                                )
                                val checkScale by animateFloatAsState(
                                    targetValue = if (chosen) 1f else 0f,
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                                    label = "presetCheckScale",
                                )
                                Surface(
                                    shape = cardShape,
                                    color = containerColor,
                                    contentColor = contentColor,
                                    modifier = Modifier.weight(1f)
                                        .clip(cardShape)
                                        .clickable {
                                            Look.choose(prefs, if (index == 0) "" else Look.named(colour), null, Look.matugen)
                                        },
                                ) {
                                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.size(48.dp)) {
                                            Box(Modifier.size(48.dp).clip(CircleShape).background(colour))
                                            if (checkScale > 0.01f) {
                                                Box(
                                                    Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .size(20.dp)
                                                        .scale(checkScale)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
                                                }
                                            }
                                        }
                                        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(Look.named(colour), style = MaterialTheme.typography.labelSmall, color = contentColor.copy(alpha = 0.72f))
                                    }
                                }
                            }
                            repeat(3 - rowColors.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = Look.choice == Look.COVER, onClick = { Look.choose(prefs, Look.COVER, null, Look.matugen) }, label = { Text(stringResource(Res.string.ponify_from_cover)) })
                        Look.matugen?.let { m ->
                            FilterChip(selected = Look.choice == Look.MATUGEN, onClick = { Look.choose(prefs, Look.MATUGEN, null, m) }, label = { Text("Matugen") }, leadingIcon = { Box(Modifier.size(16.dp).clip(CircleShape).background(m)) })
                        }
                    }
                }
            }
            item {
                PonifySectionTitle(stringResource(Res.string.ponify_language))
                val currentLang = prefs.getString("app_language") ?: "system"
                val langs = listOf(
                    "system" to stringResource(Res.string.ponify_system),
                    "en" to "English", "es" to "Español", "pt" to "Português (Brasil)",
                    "fr" to "Français", "de" to "Deutsch", "it" to "Italiano",
                    "ru" to stringResource(Res.string.ponify_russian), "ja" to "日本語", "zh" to "简体中文",
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    langs.forEach { (code, label) ->
                        FilterChip(
                            selected = currentLang == code,
                            onClick = { onLanguageChanged(code) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun PonifyNowPlayingScreen(
    state: AudioPlayerState,
    player: PlayerController,
    spotifyRepo: SpotifyRepository,
    manifestTracks: List<PonifyTrackInfo>,
    onBack: () -> Unit,
) {
    val track = state.currentTrack
    val colors = MaterialTheme.colorScheme
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    if (track == null) {
        Surface(modifier = Modifier.fillMaxSize(), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                FilledIconButton(onClick = onBack, colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.ponify_collapse))
                }
                PonifyEmptyState(Icons.Rounded.MusicNote, stringResource(Res.string.ponify_nothing_playing_title), stringResource(Res.string.ponify_nothing_playing_body), modifier = Modifier.weight(1f))
            }
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
    Surface(modifier = Modifier.fillMaxSize(), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        val duration = if (state.durationMs > 0) state.durationMs else (track.durationMs.toLong().coerceAtLeast(1))
        val position = state.positionMs.coerceIn(0L, duration)
        val isFav = track.id?.let { spotifyRepo.isLocalFavorite(it) } == true
        val isLocal = track.id?.let { id -> spotifyRepo.localTracks.any { it.id == id } } == true
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
            val density = LocalDensity.current
            val widthDp = with(density) { constraints.maxWidth.toDp().value }
            val heightDp = with(density) { constraints.maxHeight.toDp().value }
            val wide = ponifyNowPlayingWide(widthDp, heightDp)
            val cover: @Composable (Modifier) -> Unit = { mod ->
                Surface(modifier = mod, shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerHigh) {
                    val url = ponifyCoverUrl(
                        track.effectiveCoverUrl(),
                        ponifyArtworkForLocalTrack(track.name, track.artists.map { it.name }, manifestTracks),
                    )
                    if (!url.isNullOrBlank()) AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(96.dp), tint = colors.onSurfaceVariant) }
                }
            }
            val info: @Composable () -> Unit = {
                val playCorner by animateDpAsState(
                    targetValue = if (state.isPlaying) 28.dp else 44.dp,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "nowPlayingPlayCorner",
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(track.name, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(track.artists.joinToString(", ") { it.name }.ifBlank { stringResource(Res.string.ponify_unknown_artist) }, style = MaterialTheme.typography.bodyLarge, color = colors.onPrimaryContainer.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        track.album?.name?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    var draggingMs by remember(track.id) { mutableStateOf<Long?>(null) }
                    val shownPosition = (draggingMs ?: position).coerceIn(0L, duration)
                    val waveAmp by animateFloatAsState(
                        targetValue = if (state.isPlaying && draggingMs == null) 1f else 0f,
                        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                        label = "nowPlayingWaveAmp",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .pointerInput(track.id, duration) {
                                    detectTapGestures { offset ->
                                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        player.seekTo((frac * duration).toLong())
                                    }
                                }
                                .pointerInput(track.id, duration) {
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
                                            draggingMs?.let { player.seekTo(it) }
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
                                color = colors.primary,
                                trackColor = colors.primary.copy(alpha = 0.18f),
                                amplitude = { waveAmp },
                                wavelength = 28.dp,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatPonifyDuration(shownPosition), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = colors.onPrimaryContainer.copy(alpha = 0.85f))
                            Text(formatPonifyDuration(duration), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = colors.onPrimaryContainer.copy(alpha = 0.85f))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                        val shuffleActive = state.isShuffle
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
                            onClick = { player.toggleShuffle() },
                            modifier = Modifier.background(shuffleBg, CircleShape),
                        ) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                stringResource(Res.string.ponify_shuffle),
                                tint = shuffleTint,
                            )
                        }
                        FilledIconButton(onClick = { player.skipToPrevious() }, modifier = Modifier.size(56.dp), colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer)) {
                            Icon(Icons.Rounded.SkipPrevious, stringResource(Res.string.ponify_previous), modifier = Modifier.size(30.dp))
                        }
                        FilledIconButton(
                            onClick = { player.togglePlayPause() },
                            modifier = Modifier.size(88.dp),
                            shape = RoundedCornerShape(playCorner),
                        ) {
                            Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.isPlaying) stringResource(Res.string.ponify_pause) else stringResource(Res.string.ponify_play), modifier = Modifier.size(44.dp))
                        }
                        FilledIconButton(onClick = { player.skipToNext() }, modifier = Modifier.size(56.dp), colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer)) {
                            Icon(Icons.Rounded.SkipNext, stringResource(Res.string.ponify_next), modifier = Modifier.size(30.dp))
                        }
                        val repeatMode = state.repeatMode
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
                            onClick = { player.cycleRepeatMode() },
                            modifier = Modifier.background(repeatBg, CircleShape),
                        ) {
                            Icon(
                                if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                stringResource(Res.string.ponify_repeat),
                                tint = repeatTint,
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val actionPadding = PaddingValues(horizontal = 8.dp)
                        FilledTonalButton(
                            onClick = { if (isLocal) track.id?.let { spotifyRepo.toggleLocalFavorite(it) } },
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
                    if (state.queue.isEmpty()) {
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
                                        Text(t.name, style = MaterialTheme.typography.bodyMedium, fontWeight = if (t.id == track.id) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    PonifyLyricsOverlay(
        visible = showLyrics,
        track = track,
        state = state,
        player = player,
        manifestTracks = manifestTracks,
        onDismiss = { showLyrics = false },
    )
    }
}


@Composable
private fun ponifyDownloadErrorText(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return when (classifyPonifyDownloadError(raw)) {
        PonifyDownloadErrorKind.YOUTUBE_BOT -> stringResource(Res.string.ponify_download_err_youtube)
        PonifyDownloadErrorKind.QBIT_NOT_CONFIGURED -> stringResource(Res.string.ponify_download_err_qbit)
        PonifyDownloadErrorKind.SOULSEEK_NOT_CONFIGURED -> stringResource(Res.string.ponify_download_err_soulseek)
        PonifyDownloadErrorKind.MANUAL_REQUIRED -> stringResource(Res.string.ponify_download_err_manual)
        PonifyDownloadErrorKind.CANCELLED -> stringResource(Res.string.ponify_download_err_cancelled)
        PonifyDownloadErrorKind.UNKNOWN -> {
            val detail = sanitizePonifyDownloadError(raw)
            if (detail.isNullOrBlank()) stringResource(Res.string.ponify_download_err_manual)
            else stringResource(Res.string.ponify_download_err_unknown, detail)
        }
    }
}

@Composable
private fun PonifyDownloadBanner(
    progress: PonifyDownloadProgress,
    dismissedAt: Long?,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val finishedVisible = !progress.running && progress.finishedAt != null &&
        progress.finishedAt != dismissedAt && (progress.total > 0 || progress.lastError != null)
    val visible = progress.running || finishedVisible
    val motionScheme = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(motionScheme.defaultSpatialSpec()) + fadeIn(motionScheme.defaultEffectsSpec()),
        exit = shrinkVertically(motionScheme.fastSpatialSpec()) + fadeOut(motionScheme.fastEffectsSpec()),
    ) {
        val colors = MaterialTheme.colorScheme
        val target = listOfNotNull(
            progress.currentArtist?.takeIf { it.isNotBlank() },
            progress.currentTitle?.takeIf { it.isNotBlank() },
        ).joinToString(" — ").ifBlank { progress.currentTrackId.orEmpty() }
        val errorText = ponifyDownloadErrorText(progress.lastError)
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(18.dp),
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (progress.running) {
                        Text(
                            stringResource(Res.string.ponify_download_progress_title, target.ifBlank { "…" }),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = onCancel) { Text(stringResource(Res.string.ponify_download_cancel)) }
                    } else {
                        Text(
                            stringResource(Res.string.ponify_download_summary, progress.done, progress.failed, progress.needsManual),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(Res.string.ponify_close)) }
                    }
                }
                if (progress.running) {
                    LinearWavyProgressIndicator(
                        progress = { progress.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                        trackColor = colors.surfaceContainerHighest,
                        amplitude = { 0.8f },
                        wavelength = 24.dp,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            stringResource(Res.string.ponify_download_progress_count, progress.processed.coerceAtMost(progress.total.coerceAtLeast(0)), progress.total),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            stringResource(Res.string.ponify_download_progress_stats, progress.done, progress.failed, progress.needsManual),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                errorText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error) }
            }
        }
    }
}

@Composable
private fun ActionNoticeBanner(message: String?, onDismiss: () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(motionScheme.defaultEffectsSpec()) + slideInVertically(motionScheme.fastSpatialSpec()) { -it / 2 },
        exit = fadeOut(motionScheme.fastEffectsSpec()) + slideOutVertically(motionScheme.fastSpatialSpec()) { -it / 2 },
    ) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 4.dp,
            ) {
                Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(message.orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(Res.string.ponify_close)) }
                }
            }
        }
    }
}
