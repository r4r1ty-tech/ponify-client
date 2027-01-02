@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import com.varuna.rustify.ui.resources.ponify_add_favorite
import com.varuna.rustify.ui.resources.ponify_advanced
import com.varuna.rustify.ui.resources.ponify_settings_section_player
import com.varuna.rustify.ui.resources.ponify_settings_section_system
import com.varuna.rustify.ui.resources.ponify_album
import com.varuna.rustify.ui.resources.ponify_album_not_found
import com.varuna.rustify.ui.resources.ponify_album_present_of
import com.varuna.rustify.ui.resources.ponify_albums
import com.varuna.rustify.ui.resources.ponify_allow_external_sources
import com.varuna.rustify.ui.resources.ponify_allow_external_sources_desc
import com.varuna.rustify.ui.resources.ponify_all
import com.varuna.rustify.ui.resources.ponify_amoled
import com.varuna.rustify.ui.resources.ponify_amoled_desc
import com.varuna.rustify.ui.resources.ponify_amoled_light_hint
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
import com.varuna.rustify.ui.resources.ponify_settings_sync_card_configure
import com.varuna.rustify.ui.resources.ponify_settings_sync_card_connected
import com.varuna.rustify.ui.resources.ponify_settings_sync_card_last_fmt
import com.varuna.rustify.ui.resources.ponify_settings_sync_card_metrics_fmt
import com.varuna.rustify.ui.resources.ponify_settings_sync_card_never
import com.varuna.rustify.ui.resources.ponify_settings_sync_card_not_configured
import com.varuna.rustify.ui.resources.ponify_settings_sync_card_sync_now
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
import com.varuna.rustify.ui.resources.ponify_preset_emerald_mint
import com.varuna.rustify.ui.resources.ponify_preset_warm_vinyl
import com.varuna.rustify.ui.resources.ponify_preset_midnight_sapphire
import com.varuna.rustify.ui.resources.ponify_preset_ruby_velvet
import com.varuna.rustify.ui.resources.ponify_preset_monochrome_slate
import com.varuna.rustify.ui.resources.ponify_dynamic_cover_theme
import com.varuna.rustify.ui.resources.ponify_dynamic_cover_theme_desc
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
import androidx.compose.material3.ButtonGroupDefaults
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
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
import androidx.compose.ui.draw.alpha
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
import com.varuna.rustify.ui.SpotikUiPolicy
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
private fun PonifySettingRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    shape: RoundedCornerShape,
    iconContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    },
) {
    val interactionSource = remember { MutableInteractionSource() }
    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.52f)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(contentAlignment = Alignment.CenterEnd) {
                trailing()
            }
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .ponifyPressScale(interactionSource),
            content = rowContent,
        )
    } else {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
            content = rowContent,
        )
    }
}

internal fun ponifyShowExternalSourcesRow(
    allowExternalSources: Boolean = SpotikUiPolicy.allowExternalSources,
): Boolean = !SpotikMode.ENABLED || allowExternalSources

@Composable
private fun PonifySettingsSyncHeroCard(
    status: PonifySyncStatus,
    syncing: Boolean,
    onSyncNow: () -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val connected = status.configured && status.hasToken
    val badgeContainer = if (connected) colors.primaryContainer else colors.surfaceContainerHigh
    val badgeContent = if (connected) colors.onPrimaryContainer else colors.onSurfaceVariant
    val dotColor = if (connected) colors.primary else colors.outlineVariant
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (connected) colors.primaryContainer else colors.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = if (connected) colors.onPrimaryContainer else colors.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.ponify_sync_title),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (status.serverUrl.isNotBlank()) {
                            status.serverUrl
                        } else {
                            stringResource(Res.string.ponify_sync_default_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = badgeContainer,
                    contentColor = badgeContent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Text(
                            text = stringResource(
                                if (connected) Res.string.ponify_settings_sync_card_connected
                                else Res.string.ponify_settings_sync_card_not_configured,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        Res.string.ponify_settings_sync_card_metrics_fmt,
                        status.cursor.toString(),
                        status.pendingOps,
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = status.lastSyncAt?.takeIf { it.isNotBlank() }?.let {
                        stringResource(Res.string.ponify_settings_sync_card_last_fmt, it)
                    } ?: stringResource(Res.string.ponify_settings_sync_card_never),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onSyncNow,
                    enabled = connected && !syncing,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    if (syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.onSecondaryContainer,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.ponify_settings_sync_card_sync_now),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = onConfigure,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(
                        text = stringResource(Res.string.ponify_settings_sync_card_configure),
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
internal fun PonifySettingsScreen(
    status: PonifySyncStatus,
    onBack: () -> Unit,
    onAppearance: () -> Unit,
    onSync: () -> Unit,
    onLegacy: (String) -> Unit,
    bridge: PonifyBridge = EmptyPonifyBridge,
    onReload: () -> Unit = {},
    onNotice: (String) -> Unit = {},
) {
    val prefs = LocalAppPlatform.current.prefs()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var statsRefreshNonce by remember { mutableStateOf(0) }
    var syncingNow by remember { mutableStateOf(false) }
    data class RowItem(
        val title: String,
        val subtitle: String,
        val icon: ImageVector,
        val iconTone: Color,
        val iconTint: Color,
        val action: (() -> Unit)? = null,
        val trailing: (@Composable () -> Unit)? = null,
    )
    data class SettingSection(
        val title: String?,
        val rows: List<RowItem>,
    )

    val sections = listOf(
        SettingSection(
            title = null,
            rows = listOf(
                RowItem(
                    title = stringResource(Res.string.ponify_appearance_and_language),
                    subtitle = stringResource(Res.string.ponify_appearance_desc),
                    icon = Icons.Rounded.Palette,
                    iconTone = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    action = onAppearance,
                ),
            ),
        ),
        SettingSection(
            title = stringResource(Res.string.ponify_settings_section_player),
            rows = buildList {
                add(
                    RowItem(
                        title = stringResource(Res.string.ponify_playback),
                        subtitle = stringResource(Res.string.ponify_playback_desc),
                        icon = Icons.Rounded.MusicNote,
                        iconTone = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        action = { onLegacy("PLAYBACK") },
                    ),
                )
                add(
                    RowItem(
                        title = stringResource(Res.string.ponify_sound),
                        subtitle = stringResource(Res.string.ponify_sound_desc),
                        icon = Icons.Rounded.GraphicEq,
                        iconTone = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        action = { onLegacy("SOUND") },
                    ),
                )
                add(
                    RowItem(
                        title = stringResource(Res.string.ponify_allow_external_sources),
                        subtitle = stringResource(Res.string.ponify_allow_external_sources_desc),
                        icon = Icons.Rounded.LibraryMusic,
                        iconTone = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        action = {
                            SpotikUiPolicy.setAllowExternalSources(prefs, !SpotikUiPolicy.allowExternalSources)
                        },
                        trailing = {
                            Switch(
                                checked = SpotikUiPolicy.allowExternalSources,
                                onCheckedChange = { SpotikUiPolicy.setAllowExternalSources(prefs, it) },
                                colors = RustifySwitch.colors(),
                            )
                        },
                    ),
                )
                if (ponifyShowExternalSourcesRow()) {
                    add(
                        RowItem(
                            title = stringResource(Res.string.ponify_sources),
                            subtitle = stringResource(Res.string.ponify_sources_desc),
                            icon = Icons.Rounded.LibraryMusic,
                            iconTone = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            action = { onLegacy("SOURCES") },
                        ),
                    )
                }
                add(
                    RowItem(
                        title = stringResource(Res.string.ponify_downloads_memory),
                        subtitle = stringResource(Res.string.ponify_downloads_desc),
                        icon = Icons.Rounded.Download,
                        iconTone = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        action = { onLegacy("DOWNLOADS") },
                    ),
                )
            },
        ),
        SettingSection(
            title = stringResource(Res.string.ponify_settings_section_system),
            rows = listOf(
                RowItem(
                    title = stringResource(Res.string.ponify_advanced),
                    subtitle = stringResource(Res.string.ponify_diagnostics_logs),
                    icon = Icons.Rounded.Build,
                    iconTone = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                    action = { onLegacy("ADVANCED") },
                ),
            ),
        ),
    )

    val syncTitleLocalized = stringResource(Res.string.ponify_sync_title)
    val syncDescLocalized = stringResource(Res.string.ponify_sync_default_desc)
    val filteredSections = sections.mapNotNull { section ->
        val matching = if (query.isBlank()) {
            section.rows
        } else {
            section.rows.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.subtitle.contains(query, ignoreCase = true)
            }
        }
        if (matching.isEmpty()) null else section.copy(rows = matching)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
            PonifyTopBar(title = stringResource(Res.string.ponify_settings), onBack = onBack)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PonifySearchField(query, { query = it }, stringResource(Res.string.ponify_search_settings))
            }
        }
        LazyColumn(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val showSyncHero = query.isBlank() ||
                syncTitleLocalized.contains(query, ignoreCase = true) ||
                syncDescLocalized.contains(query, ignoreCase = true) ||
                "sync".contains(query, ignoreCase = true) ||
                "синхр".contains(query, ignoreCase = true) ||
                "сервер".contains(query, ignoreCase = true) ||
                status.serverUrl.contains(query, ignoreCase = true)
            if (showSyncHero) {
                item(key = "sync_hero_card") {
                    PonifySettingsSyncHeroCard(
                        status = status,
                        syncing = syncingNow,
                        onSyncNow = {
                            if (!syncingNow) {
                                syncingNow = true
                                scope.launch {
                                    val msg = runCatching {
                                        withContext(Dispatchers.IO) {
                                            bridge.syncNow(
                                                runFetcher = false,
                                                writeM3u = prefs.getBoolean("ponify_write_m3u", true),
                                            )
                                        }
                                    }.fold(
                                        onSuccess = { it.localized() },
                                        onFailure = { it.message ?: it.javaClass.simpleName },
                                    )
                                    syncingNow = false
                                    onNotice(msg)
                                    onReload()
                                }
                            }
                        },
                        onConfigure = onSync,
                    )
                }
                item(key = "sync_hero_spacer") {
                    Spacer(Modifier.height(14.dp))
                }
            }
            filteredSections.forEachIndexed { sectionIndex, section ->
                if (sectionIndex > 0) {
                    item(key = "spacer_$sectionIndex") {
                        Spacer(Modifier.height(20.dp))
                    }
                }
                if (section.title != null) {
                    item(key = "header_$sectionIndex") {
                        PonifySectionTitle(
                            title = section.title,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
                itemsIndexed(section.rows, key = { _, it -> "${sectionIndex}_${it.title}" }) { idx, row ->
                    val shape = ponifyGroupedRowShape(idx, section.rows.size)
                    val trailing = row.trailing
                    if (trailing != null) {
                        PonifySettingRow(
                            title = row.title,
                            subtitle = row.subtitle,
                            icon = row.icon,
                            shape = shape,
                            iconContainerColor = row.iconTone,
                            iconTint = row.iconTint,
                            onClick = row.action,
                            trailing = trailing,
                        )
                    } else {
                        PonifySettingRow(
                            title = row.title,
                            subtitle = row.subtitle,
                            icon = row.icon,
                            shape = shape,
                            iconContainerColor = row.iconTone,
                            iconTint = row.iconTint,
                            onClick = row.action,
                        )
                    }
                }
            }
            item(key = "stats_spacer") {
                Spacer(Modifier.height(20.dp))
            }
            item(key = "stats_settings") {
                PonifyStatsSettingsCard(
                    bridge = bridge,
                    onStatsChanged = { statsRefreshNonce++ },
                )
            }
            item(key = "stats_summary_spacer") {
                Spacer(Modifier.height(10.dp))
            }
            item(key = "stats_summary") {
                PonifyStatsSummaryCard(
                    bridge = bridge,
                    refreshKey = statsRefreshNonce,
                )
            }
            item(key = "version") {
                Text(
                    text = "Ponify ${LocalAppPlatform.current.appVersion}".trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 20.dp, start = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun PonifyLegacySettingsScreen(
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
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(modifier = Modifier.widthIn(max = 820.dp).fillMaxSize()) {
            SettingsScreen(shell, localHost)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PonifyAppearanceScreen(onBack: () -> Unit, onLanguageChanged: (String) -> Unit) {
    val platform = LocalAppPlatform.current
    val prefs = platform.prefs()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
            PonifyTopBar(title = stringResource(Res.string.ponify_appearance_and_language), onBack = onBack)
        }
        LazyColumn(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "preview") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text("Ponify", style = MaterialTheme.typography.titleLargeEmphasized)
                            Text(
                                text = "Material 3 Expressive · " + if (Look.effectiveAmoled) {
                                    "AMOLED"
                                } else {
                                    stringResource(if (Look.dark) Res.string.ponify_theme_dark else Res.string.ponify_theme_light)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                            Box(Modifier.size(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary))
                            Box(Modifier.size(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
                        }
                    }
                }
            }
            item(key = "theme_spacer") { Spacer(Modifier.height(20.dp)) }
            item(key = "theme_section") {
                val themeColors = MaterialTheme.colorScheme
                val modes = Look.ThemeMode.entries
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = themeColors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.ponify_theme),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = themeColors.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        ) {
                            modes.forEachIndexed { idx, m ->
                                val shapes = when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                                ToggleButton(
                                    checked = Look.mode == m,
                                    onCheckedChange = { Look.setMode(prefs, m, systemDark) },
                                    shapes = shapes,
                                    colors = ToggleButtonDefaults.colors(
                                        containerColor = themeColors.surfaceContainerHigh,
                                        contentColor = themeColors.onSurfaceVariant,
                                        checkedContainerColor = themeColors.primaryContainer,
                                        checkedContentColor = themeColors.onPrimaryContainer,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                ) {
                                    Text(
                                        text = when (m) {
                                            Look.ThemeMode.SYSTEM -> stringResource(Res.string.ponify_theme_system)
                                            Look.ThemeMode.LIGHT -> stringResource(Res.string.ponify_theme_light)
                                            Look.ThemeMode.DARK -> stringResource(Res.string.ponify_theme_dark)
                                        },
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
            }
            item(key = "amoled_spacer") { Spacer(Modifier.height(10.dp)) }
            item(key = "amoled") {
                val amoledAvailable = Look.dark
                PonifySettingRow(
                    title = stringResource(Res.string.ponify_amoled),
                    subtitle = stringResource(
                        if (amoledAvailable) Res.string.ponify_amoled_desc else Res.string.ponify_amoled_light_hint,
                    ),
                    icon = Icons.Rounded.Contrast,
                    shape = ponifyGroupedRowShape(0, 2),
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    enabled = amoledAvailable,
                    onClick = if (amoledAvailable) ({ Look.setBlack(prefs, !Look.black) }) else null,
                    trailing = {
                        Switch(
                            checked = Look.effectiveAmoled,
                            enabled = amoledAvailable,
                            onCheckedChange = { Look.setBlack(prefs, it) },
                            colors = RustifySwitch.colors(),
                        )
                    },
                )
            }
            item(key = "dynamic_cover_theme") {
                PonifySettingRow(
                    title = stringResource(Res.string.ponify_dynamic_cover_theme),
                    subtitle = stringResource(Res.string.ponify_dynamic_cover_theme_desc),
                    icon = Icons.Rounded.MusicNote,
                    shape = ponifyGroupedRowShape(1, 2),
                    iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { Look.setDynamicCoverTheme(prefs, !Look.dynamicCoverTheme) },
                    trailing = {
                        Switch(
                            checked = Look.dynamicCoverTheme,
                            onCheckedChange = { Look.setDynamicCoverTheme(prefs, it) },
                            colors = RustifySwitch.colors(),
                        )
                    },
                )
            }
            item(key = "colors_spacer") { Spacer(Modifier.height(20.dp)) }
            item(key = "colors_title") {
                PonifySectionTitle(
                    title = stringResource(Res.string.ponify_colors_theme),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            item(key = "colors_grid") {
                val colors = listOf(Look.DEFAULT) + Look.PRESETS.map { it.second }
                val names = listOf(
                    stringResource(Res.string.ponify_default_preset),
                    stringResource(Res.string.ponify_preset_emerald_mint),
                    stringResource(Res.string.ponify_preset_warm_vinyl),
                    stringResource(Res.string.ponify_preset_midnight_sapphire),
                    stringResource(Res.string.ponify_preset_ruby_velvet),
                    stringResource(Res.string.ponify_preset_monochrome_slate),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.chunked(3).forEachIndexed { rowIndex, rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            rowColors.forEachIndexed { col, colour ->
                                val index = rowIndex * 3 + col
                                val label = names.getOrElse(index) { "" }
                                val chosen = if (index == 0) Look.choice.isEmpty() else Look.named(colour) == Look.choice
                                val cardShape = RoundedCornerShape(20.dp)
                                val interactionSource = remember { MutableInteractionSource() }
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
                                    onClick = {
                                        Look.choose(prefs, if (index == 0) "" else Look.named(colour), null, Look.matugen)
                                    },
                                    shape = cardShape,
                                    color = containerColor,
                                    contentColor = contentColor,
                                    interactionSource = interactionSource,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(116.dp)
                                        .ponifyPressScale(interactionSource),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Box(Modifier.size(44.dp)) {
                                            Box(Modifier.size(44.dp).clip(CircleShape).background(colour))
                                            if (checkScale > 0.01f) {
                                                Box(
                                                    Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .size(18.dp)
                                                        .scale(checkScale)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowColors.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            item(key = "dynamic_colors") {
                val colors = MaterialTheme.colorScheme
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val coverSelected = Look.choice == Look.COVER
                        val coverBg by animateColorAsState(
                            if (coverSelected) colors.primaryContainer else colors.surfaceContainerHigh,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "dynCoverBg",
                        )
                        val coverFg by animateColorAsState(
                            if (coverSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "dynCoverFg",
                        )
                        Surface(
                            onClick = { Look.choose(prefs, Look.COVER, null, Look.matugen) },
                            shape = CircleShape,
                            color = coverBg,
                            contentColor = coverFg,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (coverSelected) {
                                    Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                                }
                                Text(
                                    text = stringResource(Res.string.ponify_from_cover),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        Look.matugen?.let { m ->
                            val matugenSelected = Look.choice == Look.MATUGEN
                            val matBg by animateColorAsState(
                                if (matugenSelected) colors.primaryContainer else colors.surfaceContainerHigh,
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "dynMatBg",
                            )
                            val matFg by animateColorAsState(
                                if (matugenSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "dynMatFg",
                            )
                            Surface(
                                onClick = { Look.choose(prefs, Look.MATUGEN, null, m) },
                                shape = CircleShape,
                                color = matBg,
                                contentColor = matFg,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(Modifier.size(14.dp).clip(CircleShape).background(m))
                                    Text(
                                        text = "Matugen",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "lang_spacer") { Spacer(Modifier.height(20.dp)) }
            item(key = "language") {
                val colors = MaterialTheme.colorScheme
                val currentLang = prefs.getString("app_language") ?: "system"
                val langs = listOf(
                    "system" to stringResource(Res.string.ponify_system),
                    "en" to "English", "es" to "Español", "pt" to "Português (Brasil)",
                    "fr" to "Français", "de" to "Deutsch", "it" to "Italiano",
                    "ru" to stringResource(Res.string.ponify_russian), "ja" to "日本語", "zh" to "简体中文",
                )
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.ponify_language),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = colors.onSurface,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            langs.forEach { (code, label) ->
                                val selected = currentLang == code
                                val bg by animateColorAsState(
                                    if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "langBg_$code",
                                )
                                val fg by animateColorAsState(
                                    if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "langFg_$code",
                                )
                                Surface(
                                    onClick = { onLanguageChanged(code) },
                                    shape = CircleShape,
                                    color = bg,
                                    contentColor = fg,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, null, Modifier.size(15.dp))
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false,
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
