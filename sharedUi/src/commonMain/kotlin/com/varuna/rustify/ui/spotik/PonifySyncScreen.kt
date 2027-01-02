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
import com.varuna.rustify.ui.resources.ponify_auth_tab_qr
import com.varuna.rustify.ui.resources.ponify_auth_tab_telegram
import com.varuna.rustify.ui.resources.ponify_auto_download
import com.varuna.rustify.ui.resources.ponify_auto_download_desc
import com.varuna.rustify.ui.resources.ponify_auto_download_desc_android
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
import com.varuna.rustify.ui.resources.ponify_connect_account_not_signed_in
import com.varuna.rustify.ui.resources.ponify_connect_account_title
import com.varuna.rustify.ui.resources.ponify_connect_id_fmt
import com.varuna.rustify.ui.resources.ponify_connect_open_devices
import com.varuna.rustify.ui.resources.ponify_connect_ponify
import com.varuna.rustify.ui.resources.ponify_connect_role_fmt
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
import com.varuna.rustify.ui.resources.ponify_onboarding_rerun_desc
import com.varuna.rustify.ui.resources.ponify_onboarding_rerun_title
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
import com.varuna.rustify.ui.resources.ponify_token_saved_android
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
import com.varuna.rustify.ui.resources.ponify_proxy_mirrors_desc
import com.varuna.rustify.ui.resources.ponify_proxy_mirrors_placeholder
import com.varuna.rustify.ui.resources.ponify_proxy_mirrors_title
import com.varuna.rustify.ui.resources.ponify_proxy_mode_always
import com.varuna.rustify.ui.resources.ponify_proxy_mode_auto
import com.varuna.rustify.ui.resources.ponify_proxy_mode_desc
import com.varuna.rustify.ui.resources.ponify_proxy_mode_direct
import com.varuna.rustify.ui.resources.ponify_proxy_mode_title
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
import androidx.compose.material.icons.rounded.Devices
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
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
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


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifySyncScreen(
    status: PonifySyncStatus,
    bridge: PonifyBridge,
    localTracks: List<FullTrack>,
    platform: com.varuna.rustify.ui.AppPlatform,
    onBack: () -> Unit,
    onLiked: () -> Unit,
    onAlbums: () -> Unit,
    onReload: () -> Unit,
    onDownloadMissing: () -> Unit,
    onOpenConnect: (() -> Unit)? = null,
    onOpenOnboarding: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val isAndroid = platform.kind == com.varuna.rustify.ui.AppPlatform.Kind.ANDROID
    val prefs = platform.prefs()
    val defaultDeviceId = remember(prefs) {
        PonifyDeviceIdentity.defaultDeviceId(prefs)
    }
    var server by remember(status.serverUrl) { mutableStateOf(status.serverUrl.ifBlank { "https://player.r4r1ty.fun" }) }
    var deviceId by remember(status.deviceId, defaultDeviceId) { mutableStateOf(status.deviceId.ifBlank { defaultDeviceId }) }
    var token by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }
    var showLocalConnectSheet by remember { mutableStateOf(false) }
    val openConnectSheet: () -> Unit = {
        if (onOpenConnect != null) onOpenConnect() else showLocalConnectSheet = true
    }
    val provideTokenText = stringResource(Res.string.ponify_provide_token)
    val tokenClearedText = stringResource(Res.string.ponify_token_cleared)
    var autoSync by remember { mutableStateOf(prefs.getBoolean("ponify_auto_sync", false)) }
    var autoDownload by remember { mutableStateOf(prefs.getBoolean("ponify_auto_download", false)) }
    var writeM3u by remember { mutableStateOf(prefs.getBoolean("ponify_write_m3u", true)) }
    var qualityPref by remember { mutableStateOf(PonifyDownloadQuality.fromPref(prefs.getString(PonifyDownloadQuality.PREF_KEY))) }
    var proxyModePref by remember { mutableStateOf(PonifyProxyMode.fromPref(prefs.getString(PonifyProxyMode.PREF_KEY))) }
    var proxyMirrors by remember { mutableStateOf(prefs.getString(PonifyProxyMode.MIRRORS_PREF_KEY).orEmpty()) }
    var showOnboarding by remember { mutableStateOf(!status.configured) }
    LaunchedEffect(status.configured) { if (status.configured) showOnboarding = false }
    if (!status.configured && showOnboarding) {
        Column(Modifier.fillMaxSize()) {
            PonifyTopBar(title = stringResource(Res.string.ponify_connect_ponify), onBack = onBack)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                stringResource(Res.string.ponify_onboarding_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            PonifyAuthTabsCard(
                                bridge = bridge,
                                platform = platform,
                                serverUrl = server,
                                onServerUrlChange = { server = it },
                                deviceId = deviceId,
                                onDeviceIdChange = { deviceId = it },
                                autoDownload = autoDownload,
                                onAuthenticated = { msg ->
                                    notice = msg
                                    showOnboarding = false
                                    onReload()
                                },
                                onSkip = { showOnboarding = false },
                            )
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stringResource(Res.string.ponify_auto_download),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            stringResource(if (isAndroid) Res.string.ponify_auto_download_desc_android else Res.string.ponify_auto_download_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = autoDownload,
                                        onCheckedChange = { autoDownload = it; prefs.putBoolean("ponify_auto_download", it) },
                                        colors = RustifySwitch.colors(),
                                    )
                                }
                            }
                            AnimatedVisibility(
                                visible = notice != null,
                                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                            ) {
                                notice?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    var selectedWantedFilter by remember { mutableStateOf<String?>(null) }
    val wantedStates = remember(status.wanted) { status.wanted.map { it.state }.distinct() }
    LaunchedEffect(wantedStates) {
        if (selectedWantedFilter != null && selectedWantedFilter !in wantedStates) {
            selectedWantedFilter = null
        }
    }
    val filteredWanted = remember(status.wanted, selectedWantedFilter) {
        val f = selectedWantedFilter
        if (f == null) status.wanted else status.wanted.filter { it.state == f }
    }

    Column(Modifier.fillMaxSize()) {
        PonifyTopBar(title = stringResource(Res.string.ponify_sync_title), onBack = onBack, actions = {
            if (busy) ContainedLoadingIndicator(modifier = Modifier.size(24.dp))
        })
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 820.dp
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!status.configured) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    stringResource(Res.string.ponify_connect_ponify),
                                    style = MaterialTheme.typography.headlineSmallEmphasized,
                                )
                                Text(
                                    stringResource(Res.string.ponify_onboarding_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = notice != null,
                        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                    ) {
                        notice?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                            ) {
                                Text(
                                    msg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }

                item {
                    PonifyAccountCard(
                        status = status,
                        onOpenConnect = openConnectSheet,
                        modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                    )
                }

                if (isWide) {
                    item {
                        Row(
                            modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PonifySyncStatusCard(
                                    status = status,
                                    localTracksCount = localTracks.size,
                                    busy = busy,
                                    onSyncNow = {
                                        scope.launch {
                                            busy = true
                                            notice = bridge.syncNow(runFetcher = autoDownload, writeM3u = writeM3u).localized()
                                            busy = false
                                            onReload()
                                        }
                                    },
                                    onDownloadMissing = onDownloadMissing,
                                )
                                PonifySyncLibraryQuickCard(onLiked = onLiked, onAlbums = onAlbums)
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PonifySyncConnectionAndSettingsCard(
                                    status = status,
                                    isAndroid = isAndroid,
                                    server = server,
                                    onServerChange = { server = it },
                                    deviceId = deviceId,
                                    onDeviceIdChange = { deviceId = it },
                                    token = token,
                                    onTokenChange = { token = it },
                                    busy = busy,
                                    testResult = testResult,
                                    testOk = testOk,
                                    autoSync = autoSync,
                                    onAutoSyncChange = { autoSync = it; prefs.putBoolean("ponify_auto_sync", it) },
                                    autoDownload = autoDownload,
                                    onAutoDownloadChange = { autoDownload = it; prefs.putBoolean("ponify_auto_download", it) },
                                    writeM3u = writeM3u,
                                    onWriteM3uChange = { writeM3u = it; prefs.putBoolean("ponify_write_m3u", it) },
                                    qualityPref = qualityPref,
                                    onQualityPrefChange = {
                                        qualityPref = it
                                        prefs.putString(PonifyDownloadQuality.PREF_KEY, it.prefValue)
                                    },
                                    proxyModePref = proxyModePref,
                                    onProxyModePrefChange = {
                                        proxyModePref = it
                                        prefs.putString(PonifyProxyMode.PREF_KEY, it.prefValue)
                                    },
                                    proxyMirrors = proxyMirrors,
                                    onProxyMirrorsChange = {
                                        proxyMirrors = it
                                        prefs.putString(PonifyProxyMode.MIRRORS_PREF_KEY, it.trim())
                                    },
                                    onSaveConfig = {
                                        scope.launch {
                                            busy = true
                                            notice = bridge.saveConfig(server, deviceId)?.localized()
                                            busy = false
                                            onReload()
                                        }
                                    },
                                    onSaveToken = {
                                        scope.launch {
                                            busy = true
                                            val err = bridge.saveToken(token)
                                            notice = if (err != null) err.localized() else PonifyMessage(PonifyMessageCode.TOKEN_SAVED).localized()
                                            token = ""
                                            busy = false
                                            onReload()
                                        }
                                    },
                                    onClearToken = {
                                        scope.launch {
                                            busy = true
                                            bridge.clearToken()
                                            notice = tokenClearedText
                                            busy = false
                                            onReload()
                                        }
                                    },
                                    onTestConnection = {
                                        scope.launch {
                                            busy = true
                                            val result = bridge.testConnection()
                                            testOk = result.ok
                                            testResult = result.message.localized()
                                            busy = false
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else {
                    item {
                        Column(
                            modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PonifySyncStatusCard(
                                status = status,
                                localTracksCount = localTracks.size,
                                busy = busy,
                                onSyncNow = {
                                    scope.launch {
                                        busy = true
                                        notice = bridge.syncNow(runFetcher = autoDownload, writeM3u = writeM3u).localized()
                                        busy = false
                                        onReload()
                                    }
                                },
                                onDownloadMissing = onDownloadMissing,
                            )
                            PonifySyncLibraryQuickCard(onLiked = onLiked, onAlbums = onAlbums)
                            PonifySyncConnectionAndSettingsCard(
                                status = status,
                                isAndroid = isAndroid,
                                server = server,
                                onServerChange = { server = it },
                                deviceId = deviceId,
                                onDeviceIdChange = { deviceId = it },
                                token = token,
                                onTokenChange = { token = it },
                                busy = busy,
                                testResult = testResult,
                                testOk = testOk,
                                autoSync = autoSync,
                                onAutoSyncChange = { autoSync = it; prefs.putBoolean("ponify_auto_sync", it) },
                                autoDownload = autoDownload,
                                onAutoDownloadChange = { autoDownload = it; prefs.putBoolean("ponify_auto_download", it) },
                                writeM3u = writeM3u,
                                onWriteM3uChange = { writeM3u = it; prefs.putBoolean("ponify_write_m3u", it) },
                                qualityPref = qualityPref,
                                onQualityPrefChange = {
                                    qualityPref = it
                                    prefs.putString(PonifyDownloadQuality.PREF_KEY, it.prefValue)
                                },
                                proxyModePref = proxyModePref,
                                onProxyModePrefChange = {
                                    proxyModePref = it
                                    prefs.putString(PonifyProxyMode.PREF_KEY, it.prefValue)
                                },
                                proxyMirrors = proxyMirrors,
                                onProxyMirrorsChange = {
                                    proxyMirrors = it
                                    prefs.putString(PonifyProxyMode.MIRRORS_PREF_KEY, it.trim())
                                },
                                onSaveConfig = {
                                    scope.launch {
                                        busy = true
                                        notice = bridge.saveConfig(server, deviceId)?.localized()
                                        busy = false
                                        onReload()
                                    }
                                },
                                onSaveToken = {
                                    scope.launch {
                                        busy = true
                                        val err = bridge.saveToken(token)
                                        notice = if (err != null) err.localized() else PonifyMessage(PonifyMessageCode.TOKEN_SAVED).localized()
                                        token = ""
                                        busy = false
                                        onReload()
                                    }
                                },
                                onClearToken = {
                                    scope.launch {
                                        busy = true
                                        bridge.clearToken()
                                        notice = tokenClearedText
                                        busy = false
                                        onReload()
                                    }
                                },
                                onTestConnection = {
                                    scope.launch {
                                        busy = true
                                        val result = bridge.testConnection()
                                        testOk = result.ok
                                        testResult = result.message.localized()
                                        busy = false
                                    }
                                },
                            )
                        }
                    }
                }

                item {
                    var showAuthCard by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { showAuthCard = !showAuthCard },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(
                                if (showAuthCard) stringResource(Res.string.ponify_close)
                                else "${stringResource(Res.string.ponify_auth_tab_telegram)} / ${stringResource(Res.string.ponify_auth_tab_qr)}",
                            )
                        }
                        AnimatedVisibility(visible = showAuthCard) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                PonifyAuthTabsCard(
                                    bridge = bridge,
                                    platform = platform,
                                    serverUrl = server,
                                    onServerUrlChange = { server = it },
                                    deviceId = deviceId,
                                    onDeviceIdChange = { deviceId = it },
                                    autoDownload = autoDownload,
                                    onAuthenticated = { msg ->
                                        notice = msg
                                        showAuthCard = false
                                        onReload()
                                    },
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        }
                    }
                }

                item {
                    PonifyLinkedDevicesCard(
                        bridge = bridge,
                        configured = status.configured,
                        hasToken = status.hasToken,
                        modifier = Modifier.widthIn(max = 980.dp),
                    )
                }

                if (onOpenOnboarding != null) {
                    item {
                        val wizardInteraction = remember { MutableInteractionSource() }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .widthIn(max = 980.dp)
                                .fillMaxWidth()
                                .ponifyPressScale(wizardInteraction)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(
                                    interactionSource = wizardInteraction,
                                    indication = androidx.compose.material3.ripple(),
                                    onClick = onOpenOnboarding,
                                ),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(Res.string.ponify_onboarding_rerun_title),
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(Res.string.ponify_onboarding_rerun_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item {
                    PonifySyncQueueSection(
                        wanted = status.wanted,
                        wantedStates = wantedStates,
                        selectedFilter = selectedWantedFilter,
                        onSelectFilter = { selectedWantedFilter = it },
                        filteredWanted = filteredWanted,
                        onAction = { trackId, action ->
                            scope.launch {
                                busy = true
                                notice = bridge.updateWanted(trackId, action).localized()
                                busy = false
                                onReload()
                            }
                        },
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    Modifier.size(46.dp)
                                        .clip(SpotikShapeCache.expressiveClover)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(Res.string.ponify_m3u_folder), style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        status.playlistsDir.ifBlank { "~/Music/Ponify/.ponify/playlists" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            val notWritten = stringResource(Res.string.ponify_not_written_yet)
                            Text(
                                stringResource(Res.string.ponify_files_fmt, status.m3uFiles.joinToString().ifBlank { notWritten }),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    if (showLocalConnectSheet) {
        PonifyConnectSheet(
            bridge = bridge,
            onDismiss = { showLocalConnectSheet = false },
            status = status,
        )
    }
}

@Composable
private fun PonifyAccountCard(
    status: PonifySyncStatus,
    onOpenConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shortId = status.accountUserId.trim().let { if (it.length > 16) it.take(16) else it }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(colors.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = status.accountDisplayName.ifBlank {
                        if (status.hasToken) stringResource(Res.string.ponify_connect_account_title)
                        else stringResource(Res.string.ponify_connect_account_not_signed_in)
                    },
                    style = MaterialTheme.typography.titleMediumEmphasized,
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
                if (status.accountRole.isNotBlank()) {
                    Text(
                        text = stringResource(Res.string.ponify_connect_role_fmt, status.accountRole),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FilledTonalButton(
                onClick = onOpenConnect,
                shapes = ButtonDefaults.shapes(),
            ) {
                Icon(Icons.Rounded.Devices, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(Res.string.ponify_connect_open_devices),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PonifySyncStatusCard(
    status: PonifySyncStatus,
    localTracksCount: Int,
    busy: Boolean,
    onSyncNow: () -> Unit,
    onDownloadMissing: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.ponify_status),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
                if (busy) {
                    ContainedLoadingIndicator(modifier = Modifier.size(20.dp))
                } else {
                    PonifyPill(
                        text = stringResource(Res.string.ponify_idle),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val onDeviceCount = ponifySyncOnDeviceCount(status, localTracksCount)
            val pendingWantedCount = ponifyPendingWantedCount(status)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PonifySyncMetricTile(
                        label = stringResource(Res.string.ponify_tracks),
                        value = status.tracks.size.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    PonifySyncMetricTile(
                        label = stringResource(Res.string.ponify_on_device),
                        value = onDeviceCount.toString(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PonifySyncMetricTile(
                        label = stringResource(Res.string.ponify_wanted),
                        value = pendingWantedCount.toString(),
                        highlighted = pendingWantedCount > 0,
                        modifier = Modifier.weight(1f),
                    )
                    PonifySyncMetricTile(
                        label = stringResource(Res.string.ponify_cursor),
                        value = status.cursor.toString(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PonifyInfoRow(
                    label = stringResource(Res.string.ponify_phase),
                    value = if (busy) stringResource(Res.string.ponify_syncing) else stringResource(Res.string.ponify_idle),
                    tabularValue = true,
                )
                PonifyInfoRow(
                    label = stringResource(Res.string.ponify_last_sync),
                    value = formatPonifySyncTimestamp(status.lastSyncAt),
                    tabularValue = true,
                )
                PonifyInfoRow(
                    label = stringResource(Res.string.ponify_pending_ops),
                    value = status.pendingOps.toString(),
                    tabularValue = true,
                )
            }

            status.lastError?.let {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        softWrap = true,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = !busy,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.ponify_sync_now))
                }
                FilledTonalButton(
                    onClick = onDownloadMissing,
                    enabled = !busy && pendingWantedCount > 0,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(Res.string.ponify_download_missing_fmt, pendingWantedCount),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PonifySyncMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val containerColor by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "metricTileContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "metricTileContent",
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmallEmphasized.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PonifySyncLibraryQuickCard(
    onLiked: () -> Unit,
    onAlbums: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PonifySectionTitle(stringResource(Res.string.ponify_library))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = onLiked, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.MusicNote, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.ponify_liked_title))
                }
                FilledTonalButton(onClick = onAlbums, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Album, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.ponify_albums))
                }
            }
        }
    }
}

@Composable
private fun PonifySyncConnectionAndSettingsCard(
    status: PonifySyncStatus,
    isAndroid: Boolean = false,
    server: String,
    onServerChange: (String) -> Unit,
    deviceId: String,
    onDeviceIdChange: (String) -> Unit,
    token: String,
    onTokenChange: (String) -> Unit,
    busy: Boolean,
    testResult: String?,
    testOk: Boolean,
    autoSync: Boolean,
    onAutoSyncChange: (Boolean) -> Unit,
    autoDownload: Boolean,
    onAutoDownloadChange: (Boolean) -> Unit,
    writeM3u: Boolean,
    onWriteM3uChange: (Boolean) -> Unit,
    qualityPref: PonifyDownloadQuality,
    onQualityPrefChange: (PonifyDownloadQuality) -> Unit,
    proxyModePref: PonifyProxyMode,
    onProxyModePrefChange: (PonifyProxyMode) -> Unit,
    proxyMirrors: String,
    onProxyMirrorsChange: (String) -> Unit,
    onSaveConfig: () -> Unit,
    onSaveToken: () -> Unit,
    onClearToken: () -> Unit,
    onTestConnection: () -> Unit,
) {
    val qualityChoices = listOf(
        PonifyDownloadQuality.ASK_EVERY_TIME to stringResource(Res.string.ponify_quality_ask),
        PonifyDownloadQuality.BEST_AVAILABLE to stringResource(Res.string.ponify_quality_best),
        PonifyDownloadQuality.LOSSLESS_ONLY to stringResource(Res.string.ponify_quality_lossless),
        PonifyDownloadQuality.LOSSY_HIGH to stringResource(Res.string.ponify_quality_lossy),
    )
    val currentQualityLabel = qualityChoices.firstOrNull { it.first == qualityPref }?.second ?: ""
    val proxyModeChoices = listOf(
        PonifyProxyMode.AUTO to stringResource(Res.string.ponify_proxy_mode_auto),
        PonifyProxyMode.ALWAYS to stringResource(Res.string.ponify_proxy_mode_always),
        PonifyProxyMode.DIRECT to stringResource(Res.string.ponify_proxy_mode_direct),
    )
    val currentProxyModeLabel = proxyModeChoices.firstOrNull { it.first == proxyModePref }?.second ?: ""

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Link, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(Res.string.ponify_ponify_server),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                PonifyPill(
                    text = if (status.hasToken) {
                        stringResource(if (isAndroid) Res.string.ponify_token_saved_android else Res.string.ponify_token_saved_file)
                    } else {
                        stringResource(Res.string.ponify_token_missing)
                    },
                    containerColor = if (status.hasToken) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (status.hasToken) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }

            OutlinedTextField(
                server,
                onServerChange,
                label = { Text(stringResource(Res.string.ponify_server)) },
                placeholder = { Text("https://player.r4r1ty.fun") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                deviceId,
                onDeviceIdChange,
                label = { Text(stringResource(Res.string.ponify_device_id)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                token,
                onTokenChange,
                label = { Text(stringResource(Res.string.ponify_server_token)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onSaveConfig, enabled = !busy, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.ponify_save))
                }
                FilledTonalButton(
                    onClick = onSaveToken,
                    enabled = token.isNotBlank() && !busy,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Key, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.ponify_ponify_token))
                }
                OutlinedButton(
                    onClick = onClearToken,
                    enabled = status.hasToken && !busy,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(Res.string.ponify_clear_token))
                }
                FilledTonalButton(onClick = onTestConnection, enabled = !busy, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.ponify_test_connection))
                }
            }

            testResult?.let {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (testOk) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (testOk) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        softWrap = true,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            PonifySectionTitle(stringResource(Res.string.ponify_settings))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PonifySyncToggleRow(
                    index = 0,
                    count = 3,
                    title = stringResource(Res.string.ponify_auto_sync),
                    description = stringResource(Res.string.ponify_auto_sync_desc),
                    checked = autoSync,
                    onCheckedChange = onAutoSyncChange,
                )
                PonifySyncToggleRow(
                    index = 1,
                    count = 3,
                    title = stringResource(Res.string.ponify_auto_download),
                    description = stringResource(if (isAndroid) Res.string.ponify_auto_download_desc_android else Res.string.ponify_auto_download_desc),
                    checked = autoDownload,
                    onCheckedChange = onAutoDownloadChange,
                )
                PonifySyncToggleRow(
                    index = 2,
                    count = 3,
                    title = stringResource(Res.string.ponify_write_m3u),
                    description = stringResource(Res.string.ponify_write_m3u_desc),
                    checked = writeM3u,
                    onCheckedChange = onWriteM3uChange,
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            stringResource(Res.string.ponify_quality_setting_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        if (currentQualityLabel.isNotBlank()) {
                            PonifyPill(
                                text = currentQualityLabel,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        stringResource(Res.string.ponify_quality_setting_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        qualityChoices.forEach { (q, label) ->
                            FilterChip(
                                selected = qualityPref == q,
                                onClick = { onQualityPrefChange(q) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            stringResource(Res.string.ponify_proxy_mode_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        if (currentProxyModeLabel.isNotBlank()) {
                            PonifyPill(
                                text = currentProxyModeLabel,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        stringResource(Res.string.ponify_proxy_mode_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        proxyModeChoices.forEach { (mode, label) ->
                            FilterChip(
                                selected = proxyModePref == mode,
                                onClick = { onProxyModePrefChange(mode) },
                                label = { Text(label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = proxyMirrors,
                        onValueChange = onProxyMirrorsChange,
                        label = { Text(stringResource(Res.string.ponify_proxy_mirrors_title)) },
                        placeholder = { Text(stringResource(Res.string.ponify_proxy_mirrors_placeholder)) },
                        supportingText = { Text(stringResource(Res.string.ponify_proxy_mirrors_desc)) },
                        minLines = 1,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun PonifySyncToggleRow(
    index: Int,
    count: Int,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = ponifyGroupedRowShape(index = index, count = count),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange, colors = RustifySwitch.colors())
        }
    }
}

@Composable
private fun PonifySyncQueueSection(
    wanted: List<PonifyWantedInfo>,
    wantedStates: List<String>,
    selectedFilter: String?,
    onSelectFilter: (String?) -> Unit,
    filteredWanted: List<PonifyWantedInfo>,
    onAction: (trackId: String, action: String) -> Unit,
) {
    Column(
        modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PonifySectionTitle(stringResource(Res.string.ponify_download_queue), modifier = Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = filteredWanted.size.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        if (wanted.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(Res.string.ponify_download_queue_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            return
        }

        if (wantedStates.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { onSelectFilter(null) },
                    label = {
                        Text(
                            "${stringResource(Res.string.ponify_all)} (${wanted.size})",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        )
                    },
                )
                wantedStates.forEach { state ->
                    val count = wanted.count { it.state == state }
                    FilterChip(
                        selected = selectedFilter == state,
                        onClick = { onSelectFilter(if (selectedFilter == state) null else state) },
                        label = {
                            Text(
                                "$state ($count)",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            )
                        },
                    )
                }
            }
        }

        val visibleWanted = filteredWanted.take(20)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            visibleWanted.forEachIndexed { idx, w ->
                Surface(
                    shape = ponifyGroupedRowShape(index = idx, count = visibleWanted.size),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                w.trackId,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            PonifyPill(
                                text = w.state,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        w.relPath.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        w.lastError?.let { raw ->
                            ponifyDownloadErrorText(raw)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        val actions = wantedActions(w.state)
                        if (actions.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if ("retry" in actions) {
                                    TextButton(onClick = { onAction(w.trackId, "retry") }, shapes = ButtonDefaults.shapes()) {
                                        Text(stringResource(Res.string.ponify_retry))
                                    }
                                }
                                if ("manual" in actions) {
                                    TextButton(onClick = { onAction(w.trackId, "manual") }, shapes = ButtonDefaults.shapes()) {
                                        Text(stringResource(Res.string.ponify_manual))
                                    }
                                }
                                if ("cancel" in actions) {
                                    TextButton(onClick = { onAction(w.trackId, "cancel") }, shapes = ButtonDefaults.shapes()) {
                                        Text(stringResource(Res.string.ponify_cancel))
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
