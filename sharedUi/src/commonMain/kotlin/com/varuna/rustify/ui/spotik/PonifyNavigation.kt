@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import com.varuna.rustify.Screen
import com.varuna.rustify.ui.SpotikUiPolicy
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
import com.varuna.rustify.ui.resources.ponify_discover
import com.varuna.rustify.ui.resources.ponify_discover_short
import com.varuna.rustify.ui.resources.ponify_download
import com.varuna.rustify.ui.resources.ponify_download_album
import com.varuna.rustify.ui.resources.ponify_download_error
import com.varuna.rustify.ui.resources.ponify_download_bytes_fmt
import com.varuna.rustify.ui.resources.ponify_download_bytes_single_fmt
import com.varuna.rustify.ui.resources.ponify_download_cancel
import com.varuna.rustify.ui.resources.ponify_download_details_count
import com.varuna.rustify.ui.resources.ponify_download_err_cancelled
import com.varuna.rustify.ui.resources.ponify_download_err_manual
import com.varuna.rustify.ui.resources.ponify_download_err_qbit
import com.varuna.rustify.ui.resources.ponify_download_err_soulseek
import com.varuna.rustify.ui.resources.ponify_download_err_unknown
import com.varuna.rustify.ui.resources.ponify_download_err_youtube
import com.varuna.rustify.ui.resources.ponify_download_hide
import com.varuna.rustify.ui.resources.ponify_download_phase_cancelled
import com.varuna.rustify.ui.resources.ponify_download_phase_done
import com.varuna.rustify.ui.resources.ponify_download_phase_downloading
import com.varuna.rustify.ui.resources.ponify_download_phase_failed
import com.varuna.rustify.ui.resources.ponify_download_phase_importing
import com.varuna.rustify.ui.resources.ponify_download_phase_manual
import com.varuna.rustify.ui.resources.ponify_download_phase_queued
import com.varuna.rustify.ui.resources.ponify_download_phase_searching
import com.varuna.rustify.ui.resources.ponify_download_phase_tagging
import com.varuna.rustify.ui.resources.ponify_download_phase_verifying
import com.varuna.rustify.ui.resources.ponify_download_progress_count
import com.varuna.rustify.ui.resources.ponify_download_progress_stats
import com.varuna.rustify.ui.resources.ponify_download_progress_title
import com.varuna.rustify.ui.resources.ponify_download_summary
import com.varuna.rustify.ui.resources.ponify_download_summary_short
import com.varuna.rustify.ui.resources.ponify_downloads_title
import com.varuna.rustify.ui.resources.ponify_eta_hour_min_fmt
import com.varuna.rustify.ui.resources.ponify_eta_min_sec_fmt
import com.varuna.rustify.ui.resources.ponify_eta_sec_fmt
import com.varuna.rustify.ui.resources.ponify_retry
import com.varuna.rustify.ui.resources.ponify_retry_failed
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
import com.varuna.rustify.ui.resources.ponify_connect_brand
import com.varuna.rustify.ui.resources.ponify_playlist_created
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
import com.varuna.rustify.ui.resources.ponify_settings_short
import com.varuna.rustify.ui.resources.ponify_shuffle
import com.varuna.rustify.ui.resources.ponify_sync
import com.varuna.rustify.ui.resources.ponify_sync_short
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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Explore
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
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import coil3.compose.AsyncImage
import com.varuna.rustify.bridge.effectiveCoverUrl
import androidx.compose.ui.graphics.Brush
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
import com.varuna.rustify.ui.theme.CoverColorExtractor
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
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_logo
import com.varuna.rustify.ui.resources.nav_home
import com.varuna.rustify.ui.resources.nav_search
import com.varuna.rustify.ui.resources.ponify_rail_collection
import com.varuna.rustify.ui.resources.settings_title
import com.varuna.rustify.ui.resources.ytm_home_browse

/** A navigation request from the legacy screen world into the Ponify shell. */
data class PonifyTarget(
    val route: String,
    val category: String? = null,
    val setting: String? = null,
)

/** Route bridge between CommandPalette / legacy Screen navigation and the Ponify desktop shell. */
object PonifyNavigation {
    var pending: PonifyTarget? by mutableStateOf(null)

    fun request(target: String) { pending = PonifyTarget(target) }

    fun requestSettings(category: String?, setting: String? = null) {
        pending = PonifyTarget("settings", category, setting)
    }

    fun requestLegacyScreen(screen: Screen?, category: String? = null, setting: String? = null) {
        val target = when (screen) {
            Screen.Home -> "home"
            Screen.Search -> "search"
            Screen.Library -> "library"
            Screen.Settings -> "settings"
            else -> null
        } ?: return
        pending = if (target == "settings" && !category.isNullOrBlank()) {
            PonifyTarget(target, category, setting)
        } else {
            PonifyTarget(target)
        }
    }

    fun consume(): PonifyTarget? {
        val value = pending
        pending = null
        return value
    }
}

internal val LocalPonifyCompactPhone = staticCompositionLocalOf { false }

@Composable
private fun PonifyPlaybackStatsHost(
    playerStateHolder: State<AudioPlayerState>,
    manifestTracks: List<PonifyTrackInfo>,
    bridge: PonifyBridge,
) {
    PonifyPlaybackStatsEffect(
        state = playerStateHolder.value,
        manifestTracks = manifestTracks,
        bridge = bridge,
    )
}

@Composable
fun PonifyShell(
    spotifyRepo: SpotifyRepository,
    shell: AppShell,
    host: ShellHost,
    player: PlayerController,
    playerStateHolder: State<AudioPlayerState>,
    onLanguageChanged: (String) -> Unit,
    onboardingContent: (@Composable (onSkip: () -> Unit, onCompleted: () -> Unit) -> Unit)? = null,
) {
    val platform = LocalAppPlatform.current
    val services = LocalAppServices.current
    val bridge = remember { services.ponifyBridge() ?: EmptyPonifyBridge }
    val scope = rememberCoroutineScope()
    val downloadProgress = bridge.downloadProgress.collectAsState().value
    val missingPrompt = bridge.missingTrackPrompt.collectAsState().value
    var dismissedDownloadAt by remember { mutableStateOf<Long?>(null) }
    var showDownloadDetails by remember { mutableStateOf(false) }
    var route by remember {
        mutableStateOf(
            PonifyRouteMemory.route ?: when (ponifyDebugEnv("PONIFY_UI_START")) {
                "discover" -> PonifyRoute.Discover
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
    val backStack = remember { mutableStateListOf<PonifyRoute>() }
    fun navigateTo(target: PonifyRoute) {
        if (target == route) return
        ponifyPushBackStack(backStack, route, target)
        route = target
    }
    fun navigateBack(): Boolean {
        if (backStack.isNotEmpty()) {
            route = backStack.removeAt(backStack.lastIndex)
            return true
        }
        val parent = ponifyParentRoute(route)
        if (parent != null) {
            route = parent
            return true
        }
        return false
    }
    LaunchedEffect(route) { PonifyRouteMemory.route = route }
    val pendingNavigation = PonifyNavigation.pending
    LaunchedEffect(pendingNavigation) {
        val target = pendingNavigation ?: return@LaunchedEffect
        PonifyNavigation.consume()
        if (target.route == "settings" && !target.category.isNullOrBlank()) {
            com.varuna.rustify.ui.screens.Overlays.setting = target.setting
            navigateTo(PonifyRoute.LegacySettings(target.category, target.setting))
        } else {
            val next = when (target.route) {
                "home" -> PonifyRoute.Home
                "discover" -> PonifyRoute.Discover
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
            navigateTo(next)
        }
    }
    var status by remember { mutableStateOf(PonifySyncStatus()) }
    var statusLoaded by remember { mutableStateOf(false) }
    var showConnectSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var onboardingDismissed by remember { mutableStateOf(false) }
    var onboardingCompleted by remember {
        mutableStateOf(platform.prefs().getBoolean(PONIFY_ONBOARDING_COMPLETED_KEY, false))
    }
    var initialOnboardingCheckDone by remember { mutableStateOf(false) }
    var showOnboardingOverride by remember { mutableStateOf(false) }
    LaunchedEffect(statusLoaded) {
        if (statusLoaded && !initialOnboardingCheckDone) {
            initialOnboardingCheckDone = true
            if (!onboardingCompleted && status.configured && status.hasToken) {
                platform.prefs().putBoolean(PONIFY_ONBOARDING_COMPLETED_KEY, true)
                onboardingCompleted = true
            }
        }
    }
    val shouldShowOnboarding = showOnboardingOverride ||
        (initialOnboardingCheckDone && !onboardingCompleted && !onboardingDismissed)
    // Keep Connect alive across Android Activity recreation (do NOT stop in DisposableEffect.onDispose).
    // Wait until statusLoaded is true so the initial default empty PonifySyncStatus doesn't stop an active session.
    LaunchedEffect(bridge, player, statusLoaded, status.configured, status.hasToken, status.serverUrl, status.deviceId) {
        if (!statusLoaded) return@LaunchedEffect
        if (status.configured && status.hasToken) {
            bridge.startConnectSession(player)
        } else {
            bridge.stopConnectSession()
        }
    }
    var actionNotice by remember { mutableStateOf<String?>(null) }
    val downloadErrorText = stringResource(Res.string.ponify_download_error)
    val playlistCreatedText = stringResource(Res.string.ponify_playlist_created)
    val reload: suspend () -> Unit = {
        val loaded = runCatching { withContext(Dispatchers.IO) { bridge.load() } }
            .onFailure { com.varuna.rustify.platform.Log.w("PonifyUi", "bridge load failed: ${it.message}") }
            .getOrNull()
        if (loaded != null) {
            status = loaded
        }
        statusLoaded = true
    }
    LaunchedEffect(bridge) {
        val prefs = platform.prefs()
        SpotikUiPolicy.loadExternalSources(prefs)
        val first = runCatching { withContext(Dispatchers.IO) { bridge.load() } }.getOrElse { PonifySyncStatus() }
        status = first
        statusLoaded = true
        // Default local library is ~/Music/Ponify (bridge resolves it via SpotikConfigLoader).
        val dirs = prefs.getStringSet("local_music_directories", emptySet())
        if (SpotikMode.ENABLED && platform.kind != com.varuna.rustify.ui.AppPlatform.Kind.ANDROID && dirs.isEmpty() && first.libraryRoot.isNotBlank()) {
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
    // Refresh immediately when each track completes so a single downloaded song becomes playable at once.
    LaunchedEffect(downloadProgress.done) {
        if (downloadProgress.done > 0) {
            reload()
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
    val currentTrack by remember(playerStateHolder) { derivedStateOf { playerStateHolder.value.currentTrack } }
    val remoteSession by bridge.remoteSession.collectAsState()
    PonifyPlaybackStatsHost(playerStateHolder = playerStateHolder, manifestTracks = status.tracks, bridge = bridge)
    val currentCoverUrl = remember(currentTrack?.id, currentTrack?.name, currentTrack?.artists, status.tracks) {
        currentTrack?.let { track ->
            ponifyCoverUrl(
                track.effectiveCoverUrl(),
                ponifyArtworkForLocalTrack(track.name, track.artists.map { it.name }, status.tracks),
            )
        }
    }
    LaunchedEffect(Look.dynamicCoverTheme, currentTrack?.id, currentCoverUrl) {
        if (!Look.dynamicCoverTheme || currentTrack == null || currentCoverUrl.isNullOrBlank()) {
            Look.updateDynamicCoverColor(null)
        } else {
            val extracted = CoverColorExtractor.extractFromSource(currentCoverUrl)
            if (Look.dynamicCoverTheme) {
                Look.updateDynamicCoverColor(extracted)
            }
        }
    }
    val localTracks by remember(spotifyRepo) { derivedStateOf { spotifyRepo.localTracks.toList() } }
    LaunchedEffect(bridge, localTracks) {
        bridge.updateLocalLibrary(localTracks)
    }
    LaunchedEffect(localTracks.size, currentTrack?.id) {
        if (ponifyDebugEnv("PONIFY_UI_START") == "nowplaying" && currentTrack == null && localTracks.isNotEmpty()) {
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
        val compactPhone = ponifyIsCompactPhone(widthDp)
        val hasUnresolvedIssues = !downloadProgress.running &&
            (downloadProgress.failed > 0 || downloadProgress.needsManual > 0)
        val downloadFinishedVisible = !downloadProgress.running && (
            (downloadProgress.finishedAt != null && downloadProgress.finishedAt != dismissedDownloadAt &&
                (downloadProgress.total > 0 || downloadProgress.lastError != null || downloadProgress.items.isNotEmpty())) ||
                (downloadProgress.finishedAt == null && hasUnresolvedIssues && dismissedDownloadAt != -1L)
            )
        val showDownloadChip = downloadProgress.running || downloadFinishedVisible
        val downloadIndicator: (@Composable () -> Unit)? = if (showDownloadChip) {
            {
                PonifyDownloadTopChip(
                    progress = downloadProgress,
                    onClick = { showDownloadDetails = true },
                )
            }
        } else {
            null
        }
        CompositionLocalProvider(
            LocalPonifyCompactPhone provides compactPhone,
            LocalPonifyDownloadIndicator provides downloadIndicator,
        ) {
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
        val canHandleBack = !shouldShowOnboarding && (
            showDownloadDetails ||
                showConnectSheet ||
                showCreatePlaylistDialog ||
                pendingQualityAction != null ||
                missingPrompt != null ||
                backStack.isNotEmpty() ||
                ponifyParentRoute(route) != null
            )
        PlatformBackHandler(enabled = canHandleBack) {
            when {
                showDownloadDetails -> showDownloadDetails = false
                showConnectSheet -> showConnectSheet = false
                showCreatePlaylistDialog -> showCreatePlaylistDialog = false
                pendingQualityAction != null -> pendingQualityAction = null
                missingPrompt != null -> bridge.dismissMissingTrackPrompt()
                else -> navigateBack()
            }
        }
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
                    val transition = when {
                        targetState == PonifyRoute.NowPlaying -> {
                            (slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 6 } +
                                fadeIn(tween(220))) togetherWith fadeOut(tween(160))
                        }
                        initialState == PonifyRoute.NowPlaying -> {
                            fadeIn(tween(180)) togetherWith
                                (slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 6 } +
                                    fadeOut(tween(160)))
                        }
                        else -> {
                            val forward = ponifyRouteIndex(targetState) >= ponifyRouteIndex(initialState)
                            if (!wide) {
                                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                                    if (forward) it / 14 else -it / 14
                                } + fadeIn(tween(200, easing = FastOutSlowInEasing))) togetherWith
                                    (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) {
                                        if (forward) -it / 18 else it / 18
                                    } + fadeOut(tween(140)))
                            } else {
                                (slideInVertically(tween(220, easing = FastOutSlowInEasing)) {
                                    if (forward) it / 24 else -it / 24
                                } + fadeIn(tween(200, easing = FastOutSlowInEasing))) togetherWith
                                    (slideOutVertically(tween(160, easing = FastOutSlowInEasing)) {
                                        if (forward) -it / 28 else it / 28
                                    } + fadeOut(tween(130)))
                            }
                        }
                    }
                    transition.using(SizeTransform(clip = false))
                },
                label = "ponifyRoute",
            ) { r ->
                when (r) {
                PonifyRoute.Home -> PonifyHomeScreen(
                    status = status,
                    localTracks = localTracks,
                    localPlaylists = spotifyRepo.localPlaylists.toList(),
                    player = player,
                    onNavigate = { navigateTo(it) },
                    onOpenSettings = { navigateTo(PonifyRoute.Settings) },
                    showCompactShortcuts = compactPhone,
                    bridge = bridge,
                    onOpenConnect = { showConnectSheet = true },
                    onOpenCreatePlaylist = { showCreatePlaylistDialog = true },
                )
                PonifyRoute.Discover -> PonifyDiscoverScreen(
                    status = status,
                    bridge = bridge,
                    onOpenAlbum = { provider, externalId -> navigateTo(PonifyRoute.DiscoverAlbum(provider, externalId)) },
                    onOpenArtist = { provider, externalId -> navigateTo(PonifyRoute.DiscoverArtist(provider, externalId)) },
                    onOpenSettings = { navigateTo(PonifyRoute.Settings) },
                    onReload = { scope.launch { reload() } },
                    onNotice = { actionNotice = it },
                )
                is PonifyRoute.DiscoverAlbum -> PonifyDiscoverAlbumScreen(
                    provider = r.provider,
                    externalId = r.externalId,
                    bridge = bridge,
                    onBack = { navigateBack() },
                    onReload = { scope.launch { reload() } },
                    onNotice = { actionNotice = it },
                )
                is PonifyRoute.DiscoverArtist -> PonifyDiscoverArtistScreen(
                    provider = r.provider,
                    externalId = r.externalId,
                    bridge = bridge,
                    onBack = { navigateBack() },
                    onOpenAlbum = { provider, externalId -> navigateTo(PonifyRoute.DiscoverAlbum(provider, externalId)) },
                    onOpenArtist = { provider, externalId -> navigateTo(PonifyRoute.DiscoverArtist(provider, externalId)) },
                    onReload = { scope.launch { reload() } },
                    onNotice = { actionNotice = it },
                )
                PonifyRoute.Search -> PonifySearchScreen(
                    status = status,
                    localTracks = localTracks,
                    player = player,
                    downloadProgress = downloadProgress,
                    onOpenLocalAlbum = { navigateTo(PonifyRoute.LocalAlbumDetail(it)) },
                    onOpenManifestAlbum = { navigateTo(PonifyRoute.AlbumDetail(it)) },
                    onDownloadTrack = { trackId -> requestDownload(trackSourcesFor(trackId)) { q -> bridge.downloadTrack(trackId, writeM3uNow(), q) } },
                )
                PonifyRoute.Library -> PonifyLibraryScreen(
                    spotifyRepo = spotifyRepo,
                    localTracks = localTracks,
                    status = status,
                    player = player,
                    currentTrackId = currentTrack?.id,
                    onOpenLocalAlbum = { navigateTo(PonifyRoute.LocalAlbumDetail(it)) },
                    onOpenSettings = { navigateTo(PonifyRoute.Settings) },
                    onOpenPlaylist = { navigateTo(PonifyRoute.PlaylistDetail(it)) },
                    onImportPlaylist = { navigateTo(PonifyRoute.ImportPlaylist) },
                    onCreatePlaylist = { showCreatePlaylistDialog = true },
                )
                is PonifyRoute.PlaylistDetail -> PonifyPlaylistDetailScreen(
                    playlistId = r.playlistId,
                    status = status,
                    bridge = bridge,
                    localTracks = localTracks,
                    localPlaylists = spotifyRepo.localPlaylists.toList(),
                    player = player,
                    downloadProgress = downloadProgress,
                    onBack = { navigateBack() },
                    onReload = { scope.launch { reload() } },
                    onDownloadTrack = { trackId -> requestDownload(trackSourcesFor(trackId)) { q -> bridge.downloadTrack(trackId, writeM3uNow(), q) } },
                    onDownloadPlaylist = { pid -> requestDownload { q -> bridge.downloadPlaylist(pid, writeM3uNow(), q) } },
                    onNotice = { msg -> actionNotice = msg },
                )
                PonifyRoute.ImportPlaylist -> PonifyImportPlaylistScreen(
                    bridge = bridge,
                    onBack = { navigateBack() },
                    onImported = { playlist ->
                        scope.launch { reload() }
                        navigateTo(PonifyRoute.PlaylistDetail(playlist.id))
                    },
                )
                PonifyRoute.Liked -> PonifyLikedScreen(
                    status = status,
                    localTracks = localTracks,
                    player = player,
                    downloadProgress = downloadProgress,
                    onBack = { navigateBack() },
                    onDownload = { trackId -> requestDownload(trackSourcesFor(trackId)) { q -> bridge.downloadTrack(trackId, writeM3uNow(), q) } },
                )
                PonifyRoute.Albums -> PonifyAlbumsScreen(
                    status = status,
                    localTracks = localTracks,
                    onBack = { navigateBack() },
                    onOpenAlbum = { navigateTo(PonifyRoute.AlbumDetail(it)) },
                    onDownloadAlbum = { key -> requestDownload { q -> bridge.downloadAlbum(key, writeM3uNow(), q) } },
                )
                is PonifyRoute.AlbumDetail -> PonifyAlbumDetailScreen(
                    status = status,
                    albumKey = r.key,
                    localTracks = localTracks,
                    player = player,
                    downloadProgress = downloadProgress,
                    onBack = { navigateBack() },
                    onDownloadAlbum = { key -> requestDownload { q -> bridge.downloadAlbum(key, writeM3uNow(), q) } },
                    onDownloadTrack = { trackId -> requestDownload(trackSourcesFor(trackId)) { q -> bridge.downloadTrack(trackId, writeM3uNow(), q) } },
                )
                is PonifyRoute.LocalAlbumDetail -> {
                    val album = localAlbums(localTracks, stringResource(Res.string.ponify_unknown_artist), status.tracks).firstOrNull { it.key == r.key }
                    PonifyLocalAlbumScreen(album = album, player = player, manifestTracks = status.tracks, onBack = { navigateBack() })
                }
                PonifyRoute.Sync -> PonifySyncScreen(
                    status = status,
                    bridge = bridge,
                    localTracks = localTracks,
                    platform = platform,
                    onBack = { navigateBack() },
                    onLiked = { navigateTo(PonifyRoute.Liked) },
                    onAlbums = { navigateTo(PonifyRoute.Albums) },
                    onReload = { scope.launch { reload() } },
                    onDownloadMissing = { requestDownload { q -> bridge.downloadMissing(writeM3uNow(), q) } },
                    onOpenConnect = { showConnectSheet = true },
                    onOpenOnboarding = { showOnboardingOverride = true },
                )
                PonifyRoute.Settings -> PonifySettingsScreen(
                    status = status,
                    bridge = bridge,
                    onBack = { navigateBack() },
                    onAppearance = { navigateTo(PonifyRoute.Appearance) },
                    onSync = { navigateTo(PonifyRoute.Sync) },
                    onLegacy = { slot ->
                        com.varuna.rustify.ui.screens.Overlays.setting = null
                        navigateTo(PonifyRoute.LegacySettings(slot))
                    },
                    onReload = { scope.launch { reload() } },
                    onNotice = { actionNotice = it },
                )
                is PonifyRoute.LegacySettings -> PonifyLegacySettingsScreen(
                    slot = r.slot,
                    setting = r.setting,
                    shell = shell,
                    host = host,
                    onBack = { navigateBack() },
                    onOpenLogViewer = { navigateTo(PonifyRoute.LogViewer) },
                )
                PonifyRoute.LogViewer -> com.varuna.rustify.ui.screens.LogViewerScreen(
                    onBack = { navigateBack() },
                )
                PonifyRoute.Appearance -> PonifyAppearanceScreen(
                    onBack = { navigateBack() },
                    onLanguageChanged = { code ->
                        platform.prefs().putString("app_language", code)
                        shell.applyLanguage(code)
                        host.onLanguageChanged(code)
                    },
                )
                PonifyRoute.NowPlaying -> PonifyNowPlayingScreen(
                    playerStateHolder = playerStateHolder,
                    player = player,
                    spotifyRepo = spotifyRepo,
                    manifestTracks = status.tracks,
                    bridge = bridge,
                    compactModal = compactPhone,
                    onBack = { navigateBack() },
                    status = status,
                    onOpenSync = { navigateTo(PonifyRoute.Sync) },
                    onRemoteError = { actionNotice = it },
                )
                }
            }
        }

        val showMiniPlayer = (currentTrack != null || remoteSession != null) &&
            route != PonifyRoute.NowPlaying &&
            route != PonifyRoute.LogViewer &&
            route !is PonifyRoute.LegacySettings
        val miniPlayerEnter = expandVertically(motionScheme.defaultSpatialSpec()) + fadeIn(motionScheme.defaultEffectsSpec())
        val miniPlayerExit = shrinkVertically(motionScheme.fastSpatialSpec()) + fadeOut(motionScheme.fastEffectsSpec())

        if (wide) {
            Row(Modifier.fillMaxSize()) {
                PonifyRail(
                    route = route,
                    onNavigate = { navigateTo(it) },
                    onSettings = { navigateTo(PonifyRoute.Settings) },
                    bridge = bridge,
                    onOpenConnect = { showConnectSheet = true },
                    modifier = Modifier.width(236.dp).fillMaxHeight(),
                )
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        content()
                        ActionNoticeBanner(actionNotice) { actionNotice = null }
                    }
                    AnimatedVisibility(visible = showMiniPlayer, enter = miniPlayerEnter, exit = miniPlayerExit) {
                        val track = currentTrack
                        if (track != null || remoteSession != null) {
                            PonifyMiniPlayer(
                                playerStateHolder = playerStateHolder,
                                player = player,
                                fallbackCoverUrl = track?.let { ponifyArtworkForLocalTrack(it.name, it.artists.map { a -> a.name }, status.tracks) },
                                onClick = { navigateTo(PonifyRoute.NowPlaying) },
                                remoteSession = remoteSession,
                                bridge = bridge,
                                manifestTracks = status.tracks,
                                onRemoteError = { actionNotice = it },
                                connectButton = {
                                    PonifyConnectIconButton(
                                        bridge = bridge,
                                        onClick = { showConnectSheet = true },
                                        buttonSize = 36.dp,
                                        containerColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .then(if (compactPhone) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    content()
                    ActionNoticeBanner(actionNotice) { actionNotice = null }
                }
                AnimatedVisibility(visible = showMiniPlayer && route != PonifyRoute.NowPlaying, enter = miniPlayerEnter, exit = miniPlayerExit) {
                    val track = currentTrack
                    if (track != null || remoteSession != null) {
                        PonifyMiniPlayer(
                            playerStateHolder = playerStateHolder,
                            player = player,
                            fallbackCoverUrl = track?.let { ponifyArtworkForLocalTrack(it.name, it.artists.map { a -> a.name }, status.tracks) },
                            onClick = { navigateTo(PonifyRoute.NowPlaying) },
                            remoteSession = remoteSession,
                            bridge = bridge,
                            manifestTracks = status.tracks,
                            onRemoteError = { actionNotice = it },
                            connectButton = {
                                PonifyConnectIconButton(
                                    bridge = bridge,
                                    onClick = { showConnectSheet = true },
                                    buttonSize = 36.dp,
                                    containerColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f),
                                )
                            },
                        )
                    }
                }
                if (route != PonifyRoute.NowPlaying) {
                    PonifyBottomBar(
                        route = route,
                        compactPhone = compactPhone,
                        onNavigate = { navigateTo(it) },
                        onSettings = { navigateTo(PonifyRoute.Settings) },
                    )
                }
            }
        }
        com.varuna.rustify.ui.screens.AppOverlays(shell, host)
        // Full-screen onboarding wizard (or caller-provided slot)
        val finishOnboarding: (reloadAfter: Boolean) -> Unit = { reloadAfter ->
            val wasOverride = showOnboardingOverride
            platform.prefs().putBoolean(PONIFY_ONBOARDING_COMPLETED_KEY, true)
            onboardingCompleted = true
            onboardingDismissed = true
            showOnboardingOverride = false
            if (reloadAfter) scope.launch { reload() }
            if (!wasOverride) {
                navigateTo(PonifyRoute.Home)
            }
        }
        AnimatedVisibility(
            visible = shouldShowOnboarding,
            enter = fadeIn(motionScheme.defaultEffectsSpec()),
            exit = fadeOut(motionScheme.fastEffectsSpec()),
        ) {
            if (onboardingContent != null) {
                onboardingContent(
                    { finishOnboarding(false) },
                    { finishOnboarding(true) },
                )
            } else {
                PonifyOnboardingScreen(
                    status = status,
                    bridge = bridge,
                    platform = platform,
                    onSkip = { finishOnboarding(false) },
                    onCompleted = { finishOnboarding(true) },
                    onAuthSuccess = { scope.launch { reload() } },
                    onPlaylistImported = { scope.launch { reload() } },
                )
            }
        }
        if (showConnectSheet) {
            PonifyConnectSheet(
                bridge = bridge,
                onDismiss = { showConnectSheet = false },
                status = status,
                onOpenSync = { navigateTo(PonifyRoute.Sync) },
            )
        }
        if (showCreatePlaylistDialog) {
            PonifyCreatePlaylistDialog(
                onDismiss = { showCreatePlaylistDialog = false },
                onCreate = { name ->
                    showCreatePlaylistDialog = false
                    scope.launch {
                        val res = bridge.createPlaylist(name, emptyList())
                        res.fold(
                            onSuccess = { created ->
                                actionNotice = playlistCreatedText
                                reload()
                                navigateTo(PonifyRoute.PlaylistDetail(created.id))
                            },
                            onFailure = { err ->
                                actionNotice = err.message ?: err.javaClass.simpleName
                            },
                        )
                    }
                },
            )
        }
        missingPrompt?.let { prompt ->
            PonifyMissingTrackDialog(
                prompt = prompt,
                onDownload = {
                    scope.launch {
                        val msg = bridge.requestDownloadMissingTrack(prompt)
                        if (msg.code != PonifyMessageCode.DOWNLOAD_STARTED) {
                            actionNotice = msg.localized()
                        }
                        bridge.dismissMissingTrackPrompt()
                    }
                },
                onDismiss = { bridge.dismissMissingTrackPrompt() },
            )
        }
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
        if (showDownloadDetails) {
            PonifyDownloadDetailsSheet(
                progress = downloadProgress,
                compactPhone = compactPhone,
                onCancel = { bridge.cancelDownload() },
                onHide = {
                    dismissedDownloadAt = downloadProgress.finishedAt ?: -1L
                    showDownloadDetails = false
                },
                onDismiss = { showDownloadDetails = false },
                onRetryTrack = { id -> startDownload { bridge.retryTrack(id) } },
                onRetryAllFailed = {
                    val failedIds = (
                        downloadProgress.items
                            .filter {
                                it.phase == PonifyDownloadItemPhase.FAILED ||
                                    it.phase == PonifyDownloadItemPhase.NEEDS_MANUAL
                            }
                            .map { it.trackId } +
                            status.wanted
                                .filter { it.state == "failed" || it.state == "needs_manual" }
                                .map { it.trackId }
                        ).distinct()
                    if (failedIds.isNotEmpty()) {
                        scope.launch {
                            failedIds.forEach { id -> runCatching { bridge.retryTrack(id) } }
                        }
                    }
                },
            )
        }
        }
    }
}

internal const val PONIFY_ONBOARDING_COMPLETED_KEY = "ponify_onboarding_completed"

internal const val PONIFY_BACK_STACK_LIMIT = 32

internal fun ponifyParentRoute(route: PonifyRoute): PonifyRoute? = when (route) {
    PonifyRoute.Home -> null
    is PonifyRoute.DiscoverAlbum, is PonifyRoute.DiscoverArtist -> PonifyRoute.Discover
    is PonifyRoute.AlbumDetail -> PonifyRoute.Albums
    is PonifyRoute.LocalAlbumDetail -> PonifyRoute.Library
    is PonifyRoute.PlaylistDetail -> PonifyRoute.Library
    PonifyRoute.ImportPlaylist -> PonifyRoute.Home
    PonifyRoute.Sync -> PonifyRoute.Settings
    PonifyRoute.LogViewer -> PonifyRoute.LegacySettings("ADVANCED")
    is PonifyRoute.LegacySettings, PonifyRoute.Appearance -> PonifyRoute.Settings
    else -> PonifyRoute.Home
}

internal fun ponifyPushBackStack(
    stack: MutableList<PonifyRoute>,
    current: PonifyRoute,
    target: PonifyRoute,
    maxSize: Int = PONIFY_BACK_STACK_LIMIT,
) {
    if (target == current) return
    if (target == PonifyRoute.Home) {
        stack.clear()
        return
    }
    if (stack.lastOrNull() != current) {
        stack.add(current)
        while (stack.size > maxSize) {
            stack.removeAt(0)
        }
    }
}

internal fun ponifyRouteIndex(route: PonifyRoute): Int = when (route) {
    PonifyRoute.Home -> 0
    PonifyRoute.Discover, is PonifyRoute.DiscoverAlbum, is PonifyRoute.DiscoverArtist, PonifyRoute.Search -> 1
    PonifyRoute.Library, is PonifyRoute.LocalAlbumDetail, is PonifyRoute.PlaylistDetail, PonifyRoute.ImportPlaylist -> 2
    PonifyRoute.Liked -> 3
    PonifyRoute.Albums, is PonifyRoute.AlbumDetail -> 4
    PonifyRoute.Sync -> 5
    PonifyRoute.Settings -> 6
    PonifyRoute.Appearance, is PonifyRoute.LegacySettings -> 7
    PonifyRoute.LogViewer -> 8
    PonifyRoute.NowPlaying -> 9
}

@Composable
internal fun PonifyRail(
    route: PonifyRoute,
    onNavigate: (PonifyRoute) -> Unit,
    onSettings: () -> Unit,
    bridge: PonifyBridge = EmptyPonifyBridge,
    onOpenConnect: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val railShape = RoundedCornerShape(24.dp)
    val settingsSelected = route == PonifyRoute.Settings ||
        route == PonifyRoute.Sync ||
        route == PonifyRoute.Appearance ||
        route == PonifyRoute.LogViewer ||
        route is PonifyRoute.LegacySettings
    Box(
        modifier = modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.18f), railShape),
            shape = railShape,
            color = colors.surfaceContainerLow.copy(alpha = 0.88f),
            contentColor = colors.onSurface,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    colors.primary.copy(alpha = 0.06f),
                                    Color.Transparent,
                                    colors.surfaceContainerHigh.copy(alpha = 0.16f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            painter = painterResource(Res.drawable.ponify_logo),
                            contentDescription = "Ponify",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(42.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Ponify",
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = colors.onSurface,
                            )
                            Text(
                                text = stringResource(Res.string.ponify_hero_tag).substringAfter('·').trim(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PonifyRailSectionLabel(stringResource(Res.string.ytm_home_browse))
                    PonifyNavItem(
                        icon = Icons.Outlined.Home,
                        label = stringResource(Res.string.ponify_home),
                        selected = route == PonifyRoute.Home,
                        onClick = { onNavigate(PonifyRoute.Home) },
                        modifier = Modifier.fillMaxWidth(),
                        selectedIcon = Icons.Rounded.Home,
                    )
                    PonifyNavItem(
                        icon = Icons.Outlined.Explore,
                        label = stringResource(Res.string.ponify_discover),
                        selected = route == PonifyRoute.Discover ||
                            route is PonifyRoute.DiscoverAlbum ||
                            route is PonifyRoute.DiscoverArtist,
                        onClick = { onNavigate(PonifyRoute.Discover) },
                        modifier = Modifier.fillMaxWidth(),
                        selectedIcon = Icons.Rounded.Explore,
                    )
                    PonifyNavItem(
                        icon = Icons.Outlined.Search,
                        label = stringResource(Res.string.ponify_search),
                        selected = route == PonifyRoute.Search,
                        onClick = { onNavigate(PonifyRoute.Search) },
                        modifier = Modifier.fillMaxWidth(),
                        selectedIcon = Icons.Rounded.Search,
                    )
                    PonifyNavItem(
                        icon = Icons.Outlined.LibraryMusic,
                        label = stringResource(Res.string.ponify_library_title),
                        selected = route == PonifyRoute.Library,
                        onClick = { onNavigate(PonifyRoute.Library) },
                        modifier = Modifier.fillMaxWidth(),
                        selectedIcon = Icons.Rounded.LibraryMusic,
                    )
                    Spacer(Modifier.height(10.dp))
                    PonifyRailSectionLabel(stringResource(Res.string.ponify_rail_collection))
                    PonifyNavItem(
                        icon = Icons.Outlined.FavoriteBorder,
                        label = stringResource(Res.string.ponify_liked_title),
                        selected = route == PonifyRoute.Liked,
                        onClick = { onNavigate(PonifyRoute.Liked) },
                        modifier = Modifier.fillMaxWidth(),
                        selectedIcon = Icons.Rounded.Favorite,
                    )
                    PonifyNavItem(
                        icon = Icons.Outlined.Album,
                        label = stringResource(Res.string.ponify_albums),
                        selected = route == PonifyRoute.Albums || route is PonifyRoute.AlbumDetail,
                        onClick = { onNavigate(PonifyRoute.Albums) },
                        modifier = Modifier.fillMaxWidth(),
                        selectedIcon = Icons.Rounded.Album,
                    )
                    Spacer(Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenConnect)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PonifyConnectIconGlyph(
                            bridge = bridge,
                            buttonSize = 36.dp,
                            containerColor = colors.surfaceContainerHigh,
                        )
                        Text(
                            text = stringResource(Res.string.ponify_connect_brand),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    PonifyNavItem(
                        icon = Icons.Outlined.Settings,
                        label = stringResource(Res.string.ponify_settings),
                        selected = settingsSelected,
                        onClick = onSettings,
                        modifier = Modifier.fillMaxWidth(),
                        selectedIcon = Icons.Rounded.Settings,
                    )
                }
            }
        }
    }
}

@Composable
private fun PonifyRailSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
    )
}

@Composable
internal fun PonifyBottomBar(
    route: PonifyRoute,
    onNavigate: (PonifyRoute) -> Unit,
    onSettings: () -> Unit,
    compactPhone: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val barShape = RoundedCornerShape(28.dp)
    val settingsSelected = route == PonifyRoute.Settings ||
        route == PonifyRoute.Sync ||
        route == PonifyRoute.Appearance ||
        route == PonifyRoute.LogViewer ||
        route is PonifyRoute.LegacySettings
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.border(1.dp, colors.outlineVariant.copy(alpha = 0.20f), barShape),
            shape = barShape,
            color = colors.surfaceContainerHigh.copy(alpha = 0.90f),
            contentColor = colors.onSurface,
            shadowElevation = 4.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                    if (compactPhone) {
                        val homeSelected = route == PonifyRoute.Home
                        val discoverSelected = route == PonifyRoute.Discover ||
                            route is PonifyRoute.DiscoverAlbum ||
                            route is PonifyRoute.DiscoverArtist
                        val likedSelected = route == PonifyRoute.Liked
                        val albumsSelected = route == PonifyRoute.Albums || route is PonifyRoute.AlbumDetail
                        val tabSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 420f)
                        val homeWeight by animateFloatAsState(if (homeSelected) 2.2f else 1f, tabSpring, label = "homeWeight")
                        val discoverWeight by animateFloatAsState(if (discoverSelected) 2.2f else 1f, tabSpring, label = "discoverWeight")
                        val likedWeight by animateFloatAsState(if (likedSelected) 2.4f else 1f, tabSpring, label = "likedWeight")
                        val albumsWeight by animateFloatAsState(if (albumsSelected) 2.3f else 1f, tabSpring, label = "albumsWeight")
                        val settingsWeight by animateFloatAsState(if (settingsSelected) 2.1f else 1f, tabSpring, label = "settingsWeight")
                        PonifyNavItem(
                            Icons.Outlined.Home,
                            stringResource(Res.string.ponify_home),
                            homeSelected,
                            { onNavigate(PonifyRoute.Home) },
                            modifier = Modifier.weight(homeWeight),
                            selectedIcon = Icons.Rounded.Home,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.Explore,
                            stringResource(Res.string.ponify_discover_short),
                            discoverSelected,
                            { onNavigate(PonifyRoute.Discover) },
                            modifier = Modifier.weight(discoverWeight),
                            selectedIcon = Icons.Rounded.Explore,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.FavoriteBorder,
                            stringResource(Res.string.ponify_liked_short),
                            likedSelected,
                            { onNavigate(PonifyRoute.Liked) },
                            modifier = Modifier.weight(likedWeight),
                            selectedIcon = Icons.Rounded.Favorite,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.Album,
                            stringResource(Res.string.ponify_albums),
                            albumsSelected,
                            { onNavigate(PonifyRoute.Albums) },
                            modifier = Modifier.weight(albumsWeight),
                            selectedIcon = Icons.Rounded.Album,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.Settings,
                            stringResource(Res.string.ponify_settings_short),
                            settingsSelected,
                            onSettings,
                            modifier = Modifier.weight(settingsWeight),
                            selectedIcon = Icons.Rounded.Settings,
                            compact = true,
                        )
                    } else {
                        val homeSelected = route == PonifyRoute.Home
                        val discoverSelected = route == PonifyRoute.Discover ||
                            route is PonifyRoute.DiscoverAlbum ||
                            route is PonifyRoute.DiscoverArtist
                        val searchSelected = route == PonifyRoute.Search
                        val librarySelected = route == PonifyRoute.Library
                        val tabSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 420f)
                        val homeWeight by animateFloatAsState(if (homeSelected) 2.2f else 1f, tabSpring, label = "desktopHomeWeight")
                        val discoverWeight by animateFloatAsState(if (discoverSelected) 2.2f else 1f, tabSpring, label = "desktopDiscoverWeight")
                        val searchWeight by animateFloatAsState(if (searchSelected) 2.2f else 1f, tabSpring, label = "desktopSearchWeight")
                        val libraryWeight by animateFloatAsState(if (librarySelected) 2.4f else 1f, tabSpring, label = "desktopLibraryWeight")
                        val settingsWeight by animateFloatAsState(if (settingsSelected) 2.4f else 1f, tabSpring, label = "desktopSettingsWeight")
                        PonifyNavItem(
                            Icons.Outlined.Home,
                            stringResource(Res.string.ponify_home),
                            homeSelected,
                            { onNavigate(PonifyRoute.Home) },
                            modifier = Modifier.weight(homeWeight),
                            selectedIcon = Icons.Rounded.Home,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.Explore,
                            stringResource(Res.string.ponify_discover),
                            discoverSelected,
                            { onNavigate(PonifyRoute.Discover) },
                            modifier = Modifier.weight(discoverWeight),
                            selectedIcon = Icons.Rounded.Explore,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.Search,
                            stringResource(Res.string.ponify_search),
                            searchSelected,
                            { onNavigate(PonifyRoute.Search) },
                            modifier = Modifier.weight(searchWeight),
                            selectedIcon = Icons.Rounded.Search,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.LibraryMusic,
                            stringResource(Res.string.ponify_library_title),
                            librarySelected,
                            { onNavigate(PonifyRoute.Library) },
                            modifier = Modifier.weight(libraryWeight),
                            selectedIcon = Icons.Rounded.LibraryMusic,
                            compact = true,
                        )
                        PonifyNavItem(
                            Icons.Outlined.Settings,
                            stringResource(Res.string.ponify_settings),
                            settingsSelected,
                            onSettings,
                            modifier = Modifier.weight(settingsWeight),
                            selectedIcon = Icons.Rounded.Settings,
                            compact = true,
                        )
                    }
            }
        }
    }
}

@Composable
internal fun PonifyDownloadTopChip(
    progress: PonifyDownloadProgress,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val hasIssues = progress.failed > 0 || progress.needsManual > 0 || progress.lastError != null
    val containerColor = when {
        progress.running -> colors.secondaryContainer
        hasIssues -> colors.errorContainer
        else -> colors.primaryContainer
    }
    val contentColor = when {
        progress.running -> colors.onSecondaryContainer
        hasIssues -> colors.onErrorContainer
        else -> colors.onPrimaryContainer
    }
    val activeItemProgress = progress.items.firstOrNull {
        it.phase == PonifyDownloadItemPhase.DOWNLOADING ||
            it.phase == PonifyDownloadItemPhase.VERIFYING ||
            it.phase == PonifyDownloadItemPhase.TAGGING ||
            it.phase == PonifyDownloadItemPhase.IMPORTING
    }?.progress
    val label = when {
        progress.running && progress.total == 1 -> {
            val pct = activeItemProgress ?: progress.progress.takeIf { it > 0f }
            if (pct != null) "${(pct * 100f).toInt().coerceIn(0, 100)}%" else "${progress.done}/${progress.total}"
        }
        progress.running && progress.total > 0 -> "${progress.done}/${progress.total}"
        progress.running -> "…"
        progress.total > 0 -> "${progress.done}/${progress.total}"
        else -> "${progress.done}"
    }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .widthIn(max = 160.dp)
            .height(36.dp)
            .ponifyPressScale(interactionSource)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (progress.running) {
                if (activeItemProgress != null) {
                    CircularProgressIndicator(
                        progress = { activeItemProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                        trackColor = contentColor.copy(alpha = 0.2f),
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                    )
                }
            } else {
                Icon(
                    imageVector = if (hasIssues) Icons.Rounded.ErrorOutline else Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PonifyDownloadDetailsSheet(
    progress: PonifyDownloadProgress,
    compactPhone: Boolean,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    onDismiss: () -> Unit,
    onRetryTrack: (String) -> Unit = {},
    onRetryAllFailed: () -> Unit = {},
) {
    val content: @Composable () -> Unit = {
        val colors = MaterialTheme.colorScheme
        val total = progress.total.coerceAtLeast(progress.items.size)
        val processed = progress.processed.coerceAtMost(total.coerceAtLeast(0))
        val hasFailedItems = progress.failed > 0 || progress.needsManual > 0 || progress.items.any {
            it.phase == PonifyDownloadItemPhase.FAILED || it.phase == PonifyDownloadItemPhase.NEEDS_MANUAL
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val headerActions: @Composable () -> Unit = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!progress.running && hasFailedItems) {
                        TextButton(onClick = onRetryAllFailed) {
                            Text(
                                text = stringResource(Res.string.ponify_retry_failed),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (progress.running) {
                        TextButton(onClick = onCancel) {
                            Text(
                                text = stringResource(Res.string.ponify_download_cancel),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        TextButton(onClick = onHide) {
                            Text(
                                text = stringResource(Res.string.ponify_download_hide),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (compactPhone) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.ponify_downloads_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(Res.string.ponify_download_details_count, processed, total),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    headerActions()
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(Res.string.ponify_downloads_title),
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(Res.string.ponify_download_details_count, processed, total),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    headerActions()
                }
            }

            if (progress.running || total > 0) {
                LinearWavyProgressIndicator(
                    progress = { progress.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.primary,
                    trackColor = colors.surfaceContainerHighest,
                    amplitude = { if (progress.running) 0.8f else 0f },
                    wavelength = 24.dp,
                )
            }

            Text(
                text = stringResource(
                    Res.string.ponify_download_summary_short,
                    progress.done,
                    progress.failed,
                    progress.needsManual,
                ),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant,
            )

            ponifyDownloadErrorText(progress.lastError)?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            }

            if (progress.items.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(progress.items, key = { it.trackId }) { item ->
                        PonifyDownloadItemRow(
                            item = item,
                            onRetry = { onRetryTrack(item.trackId) },
                        )
                    }
                }
            }
        }
    }

    if (compactPhone) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            content()
        }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .heightIn(max = 600.dp)
                    .fillMaxWidth(),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun PonifyDownloadItemRow(
    item: PonifyDownloadItem,
    onRetry: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val phaseLabel = ponifyPhaseLabel(item.phase)
    val isError = item.phase == PonifyDownloadItemPhase.FAILED || item.phase == PonifyDownloadItemPhase.NEEDS_MANUAL
    val isDone = item.phase == PonifyDownloadItemPhase.DONE
    val pctText = item.progress?.let { "${(it * 100f).toInt().coerceIn(0, 100)}%" }
    val hasRealBytes = item.totalBytes == null || item.totalBytes > 1000L
    val bytesText = when {
        hasRealBytes && item.downloadedBytes > 0L && item.totalBytes != null && item.totalBytes > 0L ->
            stringResource(
                Res.string.ponify_download_bytes_fmt,
                formatDownloadMb(item.downloadedBytes),
                formatDownloadMb(item.totalBytes),
            )
        hasRealBytes && item.downloadedBytes > 0L ->
            stringResource(Res.string.ponify_download_bytes_single_fmt, formatDownloadMb(item.downloadedBytes))
        else -> null
    }
    val speedText = if (item.phase == PonifyDownloadItemPhase.DOWNLOADING && hasRealBytes) {
        formatDownloadSpeed(item.speedBytesPerSec)
    } else {
        null
    }
    val etaText = if (item.phase == PonifyDownloadItemPhase.DOWNLOADING) {
        ponifyEtaLabel(item.etaSeconds)
    } else {
        null
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.title.ifBlank { item.trackId },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.artist.isNotBlank()) {
                        Text(
                            text = item.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item.source?.takeIf { it.isNotBlank() }?.let { src ->
                    PonifyPill(
                        text = src,
                        modifier = Modifier.widthIn(max = 104.dp),
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                    )
                }
                if (isError) {
                    IconButton(onClick = onRetry, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(Res.string.ponify_retry),
                            tint = colors.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            val detailMetric = listOfNotNull(bytesText, speedText, etaText).joinToString(" · ")
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isError -> colors.error
                            isDone -> colors.primary
                            else -> colors.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (pctText != null) {
                        Text(
                            text = pctText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                if (detailMetric.isNotBlank()) {
                    Text(
                        text = detailMetric,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item.progress?.let { p ->
                if (!isDone) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { p.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        color = colors.primary,
                        trackColor = colors.surfaceContainerHighest,
                    )
                }
            }
            ponifyDownloadErrorText(item.error)?.let { errText ->
                Text(
                    text = errText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun formatDownloadMb(bytes: Long): String {
    val tenths = ((bytes.coerceAtLeast(0L) * 10L) / (1024L * 1024L)).toInt()
    return "${tenths / 10}.${tenths % 10}"
}

internal fun formatDownloadSpeed(bytesPerSec: Long?): String? {
    val speed = bytesPerSec?.takeIf { it > 0L } ?: return null
    return if (speed >= 1024L * 1024L) {
        val tenths = ((speed * 10L) / (1024L * 1024L)).toInt()
        "${tenths / 10}.${tenths % 10} MB/s"
    } else {
        val kb = (speed / 1024L).coerceAtLeast(1L)
        "$kb KB/s"
    }
}

internal fun formatPonifyEta(etaSeconds: Long?): String? {
    val s = etaSeconds?.takeIf { it > 0L } ?: return null
    return when {
        s < 60L -> "~${s}s"
        s < 3600L -> "~${s / 60L}m ${s % 60L}s"
        else -> "~${s / 3600L}h ${(s % 3600L) / 60L}m"
    }
}

@Composable
internal fun ponifyEtaLabel(etaSeconds: Long?): String? {
    val s = etaSeconds?.takeIf { it > 0L } ?: return null
    return when {
        s < 60L -> stringResource(Res.string.ponify_eta_sec_fmt, s.toInt())
        s < 3600L -> stringResource(Res.string.ponify_eta_min_sec_fmt, (s / 60L).toInt(), (s % 60L).toInt())
        else -> stringResource(Res.string.ponify_eta_hour_min_fmt, (s / 3600L).toInt(), ((s % 3600L) / 60L).toInt())
    }
}

@Composable
internal fun ponifyPhaseLabel(phase: PonifyDownloadItemPhase): String = when (phase) {
    PonifyDownloadItemPhase.QUEUED -> stringResource(Res.string.ponify_download_phase_queued)
    PonifyDownloadItemPhase.SEARCHING -> stringResource(Res.string.ponify_download_phase_searching)
    PonifyDownloadItemPhase.DOWNLOADING -> stringResource(Res.string.ponify_download_phase_downloading)
    PonifyDownloadItemPhase.VERIFYING -> stringResource(Res.string.ponify_download_phase_verifying)
    PonifyDownloadItemPhase.TAGGING -> stringResource(Res.string.ponify_download_phase_tagging)
    PonifyDownloadItemPhase.IMPORTING -> stringResource(Res.string.ponify_download_phase_importing)
    PonifyDownloadItemPhase.DONE -> stringResource(Res.string.ponify_download_phase_done)
    PonifyDownloadItemPhase.FAILED -> stringResource(Res.string.ponify_download_phase_failed)
    PonifyDownloadItemPhase.NEEDS_MANUAL -> stringResource(Res.string.ponify_download_phase_manual)
    PonifyDownloadItemPhase.CANCELLED -> stringResource(Res.string.ponify_download_phase_cancelled)
}

@Composable
internal fun ActionNoticeBanner(message: String?, onDismiss: () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(motionScheme.defaultEffectsSpec()) + slideInVertically(motionScheme.fastSpatialSpec()) { -it / 2 },
        exit = fadeOut(motionScheme.fastEffectsSpec()) + slideOutVertically(motionScheme.fastSpatialSpec()) { -it / 2 },
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.TopCenter) {
            Surface(
                shape = RoundedCornerShape(20.dp),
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
