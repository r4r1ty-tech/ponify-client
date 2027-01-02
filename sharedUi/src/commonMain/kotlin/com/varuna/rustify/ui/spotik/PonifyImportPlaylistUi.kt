@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
package com.varuna.rustify.ui.spotik

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.varuna.rustify.ui.AppPlatform
import com.varuna.rustify.ui.LocalAppPlatform
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_import_account_no_matches
import com.varuna.rustify.ui.resources.ponify_import_account_no_playlists
import com.varuna.rustify.ui.resources.ponify_import_account_search_hint
import com.varuna.rustify.ui.resources.ponify_import_account_section_desc
import com.varuna.rustify.ui.resources.ponify_import_account_section_title
import com.varuna.rustify.ui.resources.ponify_import_account_sign_in_fmt
import com.varuna.rustify.ui.resources.ponify_import_account_sign_out
import com.varuna.rustify.ui.resources.ponify_import_add_liked_favorites
import com.varuna.rustify.ui.resources.ponify_import_add_liked_favorites_desc
import com.varuna.rustify.ui.resources.ponify_import_another
import com.varuna.rustify.ui.resources.ponify_import_badge_in_catalog
import com.varuna.rustify.ui.resources.ponify_import_badge_liked
import com.varuna.rustify.ui.resources.ponify_import_badge_new
import com.varuna.rustify.ui.resources.ponify_import_badge_private
import com.varuna.rustify.ui.resources.ponify_import_batch_failures_title
import com.varuna.rustify.ui.resources.ponify_import_batch_progress_fmt
import com.varuna.rustify.ui.resources.ponify_import_batch_stage_downloading
import com.varuna.rustify.ui.resources.ponify_import_batch_stage_fetching
import com.varuna.rustify.ui.resources.ponify_import_batch_stage_matching
import com.varuna.rustify.ui.resources.ponify_import_batch_stage_syncing
import com.varuna.rustify.ui.resources.ponify_import_batch_submit_fmt
import com.varuna.rustify.ui.resources.ponify_import_batch_success_body_fmt
import com.varuna.rustify.ui.resources.ponify_import_batch_success_partial_title
import com.varuna.rustify.ui.resources.ponify_import_batch_success_title
import com.varuna.rustify.ui.resources.ponify_import_batch_title
import com.varuna.rustify.ui.resources.ponify_import_batch_tracks_fmt
import com.varuna.rustify.ui.resources.ponify_import_batch_tracks_of_fmt
import com.varuna.rustify.ui.resources.ponify_import_change_source
import com.varuna.rustify.ui.resources.ponify_import_clear_selection
import com.varuna.rustify.ui.resources.ponify_import_commit_btn
import com.varuna.rustify.ui.resources.ponify_import_committing
import com.varuna.rustify.ui.resources.ponify_import_done
import com.varuna.rustify.ui.resources.ponify_import_download_after
import com.varuna.rustify.ui.resources.ponify_import_download_after_desc
import com.varuna.rustify.ui.resources.ponify_import_error_empty
import com.varuna.rustify.ui.resources.ponify_import_error_empty_playlist
import com.varuna.rustify.ui.resources.ponify_import_error_spotify_server
import com.varuna.rustify.ui.resources.ponify_import_error_title
import com.varuna.rustify.ui.resources.ponify_import_error_yandex_captcha
import com.varuna.rustify.ui.resources.ponify_import_find_tracks
import com.varuna.rustify.ui.resources.ponify_import_load_playlists
import com.varuna.rustify.ui.resources.ponify_import_loading
import com.varuna.rustify.ui.resources.ponify_import_loading_playlists
import com.varuna.rustify.ui.resources.ponify_import_manual_empty_token
import com.varuna.rustify.ui.resources.ponify_import_manual_hint_deezer
import com.varuna.rustify.ui.resources.ponify_import_manual_hint_spotify
import com.varuna.rustify.ui.resources.ponify_import_manual_hint_yandex
import com.varuna.rustify.ui.resources.ponify_import_manual_invalid_yandex
import com.varuna.rustify.ui.resources.ponify_import_manual_label_deezer
import com.varuna.rustify.ui.resources.ponify_import_manual_label_spotify
import com.varuna.rustify.ui.resources.ponify_import_manual_label_yandex
import com.varuna.rustify.ui.resources.ponify_import_manual_toggle
import com.varuna.rustify.ui.resources.ponify_import_open_login_page
import com.varuna.rustify.ui.resources.ponify_import_open_playlist
import com.varuna.rustify.ui.resources.ponify_import_or_public_link
import com.varuna.rustify.ui.resources.ponify_import_paste
import com.varuna.rustify.ui.resources.ponify_import_paste_clipboard
import com.varuna.rustify.ui.resources.ponify_import_playlist_title
import com.varuna.rustify.ui.resources.ponify_import_playlist_tracks_fmt
import com.varuna.rustify.ui.resources.ponify_import_playlist_tracks_unknown
import com.varuna.rustify.ui.resources.ponify_import_provider_csv_text
import com.varuna.rustify.ui.resources.ponify_import_provider_deezer
import com.varuna.rustify.ui.resources.ponify_import_provider_spotify
import com.varuna.rustify.ui.resources.ponify_import_provider_yandex
import com.varuna.rustify.ui.resources.ponify_import_select_all
import com.varuna.rustify.ui.resources.ponify_import_selected_count_fmt
import com.varuna.rustify.ui.resources.ponify_import_show_all_fmt
import com.varuna.rustify.ui.resources.ponify_import_spotify_hint
import com.varuna.rustify.ui.resources.ponify_import_stat_matched_fmt
import com.varuna.rustify.ui.resources.ponify_import_stat_new_fmt
import com.varuna.rustify.ui.resources.ponify_import_stat_total_fmt
import com.varuna.rustify.ui.resources.ponify_import_success_body_fmt
import com.varuna.rustify.ui.resources.ponify_import_success_title
import com.varuna.rustify.ui.resources.ponify_import_switch_to_csv
import com.varuna.rustify.ui.resources.ponify_import_text_label
import com.varuna.rustify.ui.resources.ponify_import_text_placeholder
import com.varuna.rustify.ui.resources.ponify_import_token_hide
import com.varuna.rustify.ui.resources.ponify_import_token_show
import com.varuna.rustify.ui.resources.ponify_import_tracks_preview_title
import com.varuna.rustify.ui.resources.ponify_import_url_label
import com.varuna.rustify.ui.resources.ponify_import_url_placeholder_deezer
import com.varuna.rustify.ui.resources.ponify_import_url_placeholder_spotify
import com.varuna.rustify.ui.resources.ponify_import_url_placeholder_yandex
import com.varuna.rustify.ui.resources.ponify_import_warn_csv_fallback
import com.varuna.rustify.ui.resources.ponify_import_warn_empty_playlist
import com.varuna.rustify.ui.resources.ponify_import_warn_no_tracks
import com.varuna.rustify.ui.resources.ponify_import_warn_pagination_truncated
import com.varuna.rustify.ui.resources.ponify_import_warn_spotify_limit
import com.varuna.rustify.ui.resources.ponify_playlist_name_label
import com.varuna.rustify.ui.resources.ponify_playlist_name_placeholder
import com.varuna.rustify.ui.resources.ponify_unknown_artist
import com.varuna.rustify.ui.resources.ponify_untitled
import com.varuna.rustify.ui.theme.RustifySwitch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

internal enum class PonifyImportProvider(val sourceHint: String?) {
    SPOTIFY("spotify"),
    DEEZER("deezer"),
    YANDEX("yandex"),
    CSV_TEXT(null),
}

private fun PonifyImportProvider.toExternalService(): PonifyExternalService? = when (this) {
    PonifyImportProvider.SPOTIFY -> PonifyExternalService.SPOTIFY
    PonifyImportProvider.DEEZER -> PonifyExternalService.DEEZER
    PonifyImportProvider.YANDEX -> PonifyExternalService.YANDEX
    PonifyImportProvider.CSV_TEXT -> null
}

private fun PonifyExternalService.loginPageUrl(): String = when (this) {
    PonifyExternalService.SPOTIFY -> "https://open.spotify.com/"
    PonifyExternalService.YANDEX ->
        "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d"
    PonifyExternalService.DEEZER -> "https://www.deezer.com/login"
}

private fun extractYandexAccessToken(rawInput: String): String? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    val looksLikeUrl = trimmed.contains("://") || trimmed.contains("access_token=")
    if (!looksLikeUrl) {
        return trimmed.takeIf { token -> token.none { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F } }
    }
    val fragmentOrQuery = when {
        '#' in trimmed -> trimmed.substringAfter('#')
        '?' in trimmed -> trimmed.substringAfter('?')
        else -> trimmed
    }
    for (part in fragmentOrQuery.split('&')) {
        val eq = part.indexOf('=')
        if (eq <= 0) continue
        val key = part.substring(0, eq).trim()
        if (key == "access_token") {
            val value = part.substring(eq + 1).substringBefore('#').trim()
            if (value.isNotEmpty() && value.none { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
                return value
            }
        }
    }
    return null
}

private sealed interface ImportUiState {
    data object Input : ImportUiState
    data object Loading : ImportUiState
    data object LoadingAccountPlaylists : ImportUiState
    data class Preview(val preview: PonifyImportPreview) : ImportUiState
    data class AccountPlaylists(
        val account: PonifyExternalAccount,
        val playlists: List<PonifyExternalPlaylistItem>,
    ) : ImportUiState
    data class BatchImporting(
        val progress: PonifyBatchImportProgress,
    ) : ImportUiState
    data class BatchSuccess(
        val result: PonifyBatchImportResult,
    ) : ImportUiState
    data class Success(val playlist: PonifyPlaylistInfo) : ImportUiState
}

private fun isSpotifyRelatedError(raw: String?, provider: PonifyImportProvider): Boolean {
    if (provider == PonifyImportProvider.SPOTIFY) return true
    val msg = raw?.lowercase().orEmpty()
    return "spotify" in msg || "embed" in msg
}

private fun isYandexCaptchaError(raw: String?, provider: PonifyImportProvider): Boolean {
    val msg = raw?.lowercase().orEmpty()
    if ("captcha" in msg || "showcaptcha" in msg || "капч" in msg) return true
    return provider == PonifyImportProvider.YANDEX && ("403" in msg || "429" in msg || "blocked" in msg)
}

@Composable
private fun ponifyImportWarningText(warning: String): String = when (warning.trim().lowercase()) {
    "spotify_embed_100_limit" -> stringResource(Res.string.ponify_import_warn_spotify_limit)
    "pagination_truncated" -> stringResource(Res.string.ponify_import_warn_pagination_truncated)
    "csv_header_missing_fallback_text" -> stringResource(Res.string.ponify_import_warn_csv_fallback)
    "empty_playlist" -> stringResource(Res.string.ponify_import_warn_empty_playlist)
    "empty_input" -> stringResource(Res.string.ponify_import_error_empty)
    "no_tracks_parsed" -> stringResource(Res.string.ponify_import_warn_no_tracks)
    else -> warning
}

private suspend fun resolveImportErrorMessage(err: Throwable, provider: PonifyImportProvider): Pair<String, Boolean> {
    val raw = err.message.orEmpty()
    val lower = raw.lowercase()
    val suggestCsvForProvider = provider == PonifyImportProvider.SPOTIFY || provider == PonifyImportProvider.YANDEX
    return when {
        "empty import input" in lower || "empty_input" in lower ->
            getString(Res.string.ponify_import_error_empty) to false
        isYandexCaptchaError(raw, provider) ->
            getString(Res.string.ponify_import_error_yandex_captcha) to true
        "connected ponify server" in lower || "requires a connected" in lower ->
            getString(Res.string.ponify_import_error_spotify_server) to true
        "empty_playlist" in lower || "no_tracks_parsed" in lower ->
            getString(Res.string.ponify_import_error_empty_playlist) to (suggestCsvForProvider || isSpotifyRelatedError(raw, provider))
        else -> {
            val fallback = raw.ifBlank { err::class.simpleName.orEmpty() }
            fallback to (suggestCsvForProvider || isSpotifyRelatedError(raw, provider) || isYandexCaptchaError(raw, provider))
        }
    }
}

private const val INITIAL_PREVIEW_ROWS = 100

/**
 * Full-screen M3E playlist import screen wired to [PonifyRoute.ImportPlaylist].
 */
@Composable
internal fun PonifyImportPlaylistScreen(
    bridge: PonifyBridge,
    onBack: () -> Unit,
    onImported: (PonifyPlaylistInfo) -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 920.dp).fillMaxWidth().fillMaxHeight()) {
            PonifyTopBar(
                title = stringResource(Res.string.ponify_import_playlist_title),
                onBack = onBack,
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            ) {
                item {
                    PonifyImportPlaylistContent(
                        bridge = bridge,
                        showInlineSuccess = false,
                        onImported = onImported,
                        onDone = onBack,
                    )
                }
            }
        }
    }
}

/**
 * Reusable M3E playlist import workflow (provider selector -> loading -> preview -> commit).
 * Renders a non-scrolling [Column] so it embeds cleanly in both standalone screens and Onboarding.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PonifyImportPlaylistContent(
    bridge: PonifyBridge,
    onImported: (PonifyPlaylistInfo) -> Unit,
    modifier: Modifier = Modifier,
    showInlineSuccess: Boolean = false,
    onDone: (() -> Unit)? = null,
    platform: AppPlatform? = null,
    onBatchFinished: ((PonifyBatchImportResult) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val clipboard = LocalClipboardManager.current
    val activePlatform = platform ?: LocalAppPlatform.current

    var provider by remember { mutableStateOf(PonifyImportProvider.SPOTIFY) }
    var inputText by remember { mutableStateOf("") }
    var uiState by remember { mutableStateOf<ImportUiState>(ImportUiState.Input) }
    var editableName by remember { mutableStateOf("") }
    var downloadAfterImport by remember { mutableStateOf(false) }
    var addLikedToFavorites by remember { mutableStateOf(true) }
    var committing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var suggestCsvFallback by remember { mutableStateOf(false) }
    var showAllPreviewTracks by remember { mutableStateOf(false) }

    // Account import state (in-memory only; cleared on sign-out or dispose).
    var webViewLoginService by remember { mutableStateOf<PonifyExternalService?>(null) }
    var activeAuth by remember { mutableStateOf<PonifyExternalAuthResult?>(null) }
    var manualExpanded by remember { mutableStateOf(!ponifySupportsInAppWebView) }
    var manualTokenInput by remember { mutableStateOf("") }
    var manualTokenVisible by remember { mutableStateOf(false) }
    var manualError by remember { mutableStateOf<String?>(null) }
    var accountSearchQuery by remember { mutableStateOf("") }
    var selectedPlaylistIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val batchProgressFlow = remember { MutableStateFlow<PonifyBatchImportProgress?>(null) }

    LaunchedEffect(batchProgressFlow) {
        batchProgressFlow.filterNotNull().collect { progress ->
            if (uiState is ImportUiState.BatchImporting) {
                uiState = ImportUiState.BatchImporting(progress)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeAuth = null
            manualTokenInput = ""
            webViewLoginService = null
        }
    }

    val clearAccountSession: () -> Unit = {
        activeAuth = null
        manualTokenInput = ""
        manualError = null
        accountSearchQuery = ""
        selectedPlaylistIds = emptySet()
        errorMessage = null
        suggestCsvFallback = false
        uiState = ImportUiState.Input
    }

    val fetchWithAuth: (PonifyExternalAuthResult) -> Unit = { auth ->
        scope.launch {
            activeAuth = auth
            manualError = null
            errorMessage = null
            suggestCsvFallback = false
            uiState = ImportUiState.LoadingAccountPlaylists
            val result = bridge.fetchExternalPlaylists(auth)
            result.fold(
                onSuccess = { (account, playlists) ->
                    accountSearchQuery = ""
                    selectedPlaylistIds = playlists.filter { it.isLiked }.mapTo(LinkedHashSet()) { it.id }
                    uiState = ImportUiState.AccountPlaylists(account, playlists)
                },
                onFailure = { err ->
                    activeAuth = null
                    val (msg, showCsvBtn) = resolveImportErrorMessage(err, provider)
                    errorMessage = msg
                    suggestCsvFallback = showCsvBtn
                    uiState = ImportUiState.Input
                },
            )
        }
    }

    val submitManualToken: (PonifyExternalService) -> Unit = { service ->
        val raw = manualTokenInput.trim()
        if (raw.isEmpty()) {
            scope.launch {
                manualError = getString(Res.string.ponify_import_manual_empty_token)
            }
        } else {
            val authResult: PonifyExternalAuthResult? = when (service) {
                PonifyExternalService.SPOTIFY -> PonifyExternalAuthResult.Spotify(spDc = raw)
                PonifyExternalService.DEEZER -> PonifyExternalAuthResult.Deezer(arl = raw)
                PonifyExternalService.YANDEX -> extractYandexAccessToken(raw)?.let {
                    PonifyExternalAuthResult.Yandex(accessToken = it)
                }
            }
            if (authResult == null) {
                scope.launch {
                    manualError = getString(Res.string.ponify_import_manual_invalid_yandex)
                }
            } else {
                manualTokenInput = ""
                fetchWithAuth(authResult)
            }
        }
    }

    val startBatchImport: (PonifyExternalAccount, List<PonifyExternalPlaylistItem>) -> Unit = { account, allPlaylists ->
        val auth = activeAuth
        val chosen = allPlaylists.filter { it.id in selectedPlaylistIds }
        if (auth != null && chosen.isNotEmpty()) {
            scope.launch {
                errorMessage = null
                val initialProgress = PonifyBatchImportProgress(
                    currentIndex = 1,
                    totalPlaylists = chosen.size,
                    currentPlaylistName = chosen.first().name,
                    stage = "fetching",
                    totalTracks = chosen.first().trackCount,
                )
                batchProgressFlow.value = initialProgress
                uiState = ImportUiState.BatchImporting(initialProgress)
                val result = bridge.importExternalPlaylists(
                    auth = auth,
                    playlists = chosen,
                    addLikedToFavorites = addLikedToFavorites,
                    downloadAfterImport = downloadAfterImport,
                    onProgress = { progress ->
                        batchProgressFlow.value = progress
                    },
                )
                batchProgressFlow.value = null
                result.fold(
                    onSuccess = { batchResult ->
                        activeAuth = null
                        manualTokenInput = ""
                        selectedPlaylistIds = emptySet()
                        onBatchFinished?.invoke(batchResult)
                        uiState = ImportUiState.BatchSuccess(batchResult)
                    },
                    onFailure = { err ->
                        val (msg, showCsvBtn) = resolveImportErrorMessage(err, provider)
                        errorMessage = msg
                        suggestCsvFallback = showCsvBtn
                        uiState = ImportUiState.AccountPlaylists(
                            account = account,
                            playlists = allPlaylists,
                        )
                    },
                )
            }
        }
    }

    val startParse: () -> Unit = {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) {
            scope.launch {
                errorMessage = getString(Res.string.ponify_import_error_empty)
                suggestCsvFallback = false
            }
        } else {
            scope.launch {
                errorMessage = null
                suggestCsvFallback = false
                uiState = ImportUiState.Loading
                val result = bridge.parsePlaylistImport(trimmed, provider.sourceHint)
                result.fold(
                    onSuccess = { preview ->
                        editableName = preview.name
                        showAllPreviewTracks = false
                        uiState = ImportUiState.Preview(preview)
                    },
                    onFailure = { err ->
                        val (msg, showCsvBtn) = resolveImportErrorMessage(err, provider)
                        errorMessage = msg
                        suggestCsvFallback = showCsvBtn
                        uiState = ImportUiState.Input
                    },
                )
            }
        }
    }

    val startCommit: (PonifyImportPreview) -> Unit = { preview ->
        if (!committing) {
            scope.launch {
                committing = true
                errorMessage = null
                suggestCsvFallback = false
                val finalName = editableName.trim().ifBlank { preview.name }
                val res = bridge.commitPlaylistImport(
                    preview = preview,
                    playlistName = finalName,
                    downloadAfterImport = downloadAfterImport,
                )
                committing = false
                res.fold(
                    onSuccess = { playlist ->
                        if (showInlineSuccess) {
                            uiState = ImportUiState.Success(playlist)
                        }
                        onImported(playlist)
                    },
                    onFailure = { err ->
                        val (msg, showCsvBtn) = resolveImportErrorMessage(err, provider)
                        errorMessage = msg
                        suggestCsvFallback = showCsvBtn
                    },
                )
            }
        }
    }

    webViewLoginService?.let { service ->
        Dialog(
            onDismissRequest = { webViewLoginService = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            PonifyServiceLoginWebView(
                service = service,
                onAuthSuccess = { auth ->
                    webViewLoginService = null
                    fetchWithAuth(auth)
                },
                onCancel = {
                    webViewLoginService = null
                },
            )
        }
    }

    AnimatedContent(
        targetState = uiState,
        transitionSpec = {
            (fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec()))
                .using(SizeTransform(clip = false))
        },
        label = "importUiState",
        modifier = modifier.fillMaxWidth(),
    ) { state ->
        when (state) {
            ImportUiState.Input -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Top row: 3 equal-width M3E provider cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PonifyProviderCard(
                            label = stringResource(Res.string.ponify_import_provider_spotify),
                            icon = Icons.Rounded.GraphicEq,
                            selected = provider == PonifyImportProvider.SPOTIFY,
                            onClick = {
                                if (provider != PonifyImportProvider.SPOTIFY) {
                                    provider = PonifyImportProvider.SPOTIFY
                                    errorMessage = null
                                    manualError = null
                                    manualTokenInput = ""
                                    suggestCsvFallback = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PonifyProviderCard(
                            label = stringResource(Res.string.ponify_import_provider_deezer),
                            icon = Icons.Rounded.Album,
                            selected = provider == PonifyImportProvider.DEEZER,
                            onClick = {
                                if (provider != PonifyImportProvider.DEEZER) {
                                    provider = PonifyImportProvider.DEEZER
                                    errorMessage = null
                                    manualError = null
                                    manualTokenInput = ""
                                    suggestCsvFallback = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PonifyProviderCard(
                            label = stringResource(Res.string.ponify_import_provider_yandex),
                            icon = Icons.Rounded.QueueMusic,
                            selected = provider == PonifyImportProvider.YANDEX,
                            onClick = {
                                if (provider != PonifyImportProvider.YANDEX) {
                                    provider = PonifyImportProvider.YANDEX
                                    errorMessage = null
                                    manualError = null
                                    manualTokenInput = ""
                                    suggestCsvFallback = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Compact pill toggle for CSV / Text mode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        PonifyTogglePill(
                            checked = provider == PonifyImportProvider.CSV_TEXT,
                            onToggle = {
                                provider = PonifyImportProvider.CSV_TEXT
                                errorMessage = null
                                manualError = null
                                suggestCsvFallback = false
                            },
                            text = stringResource(Res.string.ponify_import_provider_csv_text),
                            icon = Icons.Rounded.Description,
                        )
                    }

                    // Prominent M3E Account transfer card for Spotify / Deezer / Yandex
                    val externalService = provider.toExternalService()
                    AnimatedVisibility(
                        visible = externalService != null,
                        enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
                    ) {
                        externalService?.let { service ->
                            PonifyAccountTransferCard(
                                service = service,
                                manualExpanded = manualExpanded,
                                onToggleManual = { manualExpanded = !manualExpanded },
                                manualTokenInput = manualTokenInput,
                                onManualTokenChange = {
                                    manualTokenInput = it
                                    manualError = null
                                },
                                manualTokenVisible = manualTokenVisible,
                                onToggleTokenVisibility = { manualTokenVisible = !manualTokenVisible },
                                manualError = manualError,
                                onSignInInApp = { webViewLoginService = service },
                                onOpenLoginPage = { activePlatform.openUrl(service.loginPageUrl()) },
                                onPasteToken = {
                                    val pasted = clipboard.getText()?.text
                                    if (!pasted.isNullOrBlank()) {
                                        manualTokenInput = pasted.trim()
                                        manualError = null
                                    }
                                },
                                onSubmitManual = { submitManualToken(service) },
                            )
                        }
                    }

                    // Section divider title for legacy public link / CSV path when a service is active
                    if (externalService != null) {
                        PonifySectionTitle(stringResource(Res.string.ponify_import_or_public_link))
                    }

                    // Input card
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (provider == PonifyImportProvider.CSV_TEXT) {
                                OutlinedTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    label = { Text(stringResource(Res.string.ponify_import_text_label)) },
                                    placeholder = { Text(stringResource(Res.string.ponify_import_text_placeholder)) },
                                    minLines = 5,
                                    maxLines = 10,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val pasted = clipboard.getText()?.text
                                        if (!pasted.isNullOrBlank()) {
                                            inputText = pasted
                                            errorMessage = null
                                        }
                                    },
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(Res.string.ponify_import_paste_clipboard))
                                }
                            } else {
                                val placeholder = when (provider) {
                                    PonifyImportProvider.SPOTIFY -> stringResource(Res.string.ponify_import_url_placeholder_spotify)
                                    PonifyImportProvider.DEEZER -> stringResource(Res.string.ponify_import_url_placeholder_deezer)
                                    PonifyImportProvider.YANDEX -> stringResource(Res.string.ponify_import_url_placeholder_yandex)
                                    PonifyImportProvider.CSV_TEXT -> ""
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = inputText,
                                        onValueChange = { inputText = it },
                                        label = { Text(stringResource(Res.string.ponify_import_url_label)) },
                                        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            val pasted = clipboard.getText()?.text
                                            if (!pasted.isNullOrBlank()) {
                                                inputText = pasted.trim()
                                                errorMessage = null
                                            }
                                        },
                                        modifier = Modifier.padding(top = 6.dp).height(52.dp),
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(Res.string.ponify_import_paste),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = provider == PonifyImportProvider.SPOTIFY,
                                enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
                                exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colors.surfaceContainer,
                                    contentColor = colors.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(20.dp).padding(top = 1.dp),
                                        )
                                        Text(
                                            text = stringResource(Res.string.ponify_import_spotify_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }

                            val findInteraction = remember { MutableInteractionSource() }
                            Button(
                                onClick = startParse,
                                enabled = inputText.isNotBlank(),
                                interactionSource = findInteraction,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .ponifyPressScale(findInteraction),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Icon(Icons.Rounded.Search, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.ponify_import_find_tracks))
                            }
                        }
                    }

                    // Error card
                    AnimatedVisibility(
                        visible = errorMessage != null,
                        enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
                    ) {
                        errorMessage?.let { msg ->
                            PonifyImportErrorCard(
                                message = msg,
                                showCsvSwitch = suggestCsvFallback && provider != PonifyImportProvider.CSV_TEXT,
                                onSwitchToCsv = {
                                    provider = PonifyImportProvider.CSV_TEXT
                                    errorMessage = null
                                    suggestCsvFallback = false
                                },
                            )
                        }
                    }
                }
            }

            ImportUiState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ContainedLoadingIndicator(Modifier.size(48.dp))
                        Text(
                            text = stringResource(Res.string.ponify_import_loading),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = colors.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            ImportUiState.LoadingAccountPlaylists -> {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ContainedLoadingIndicator(Modifier.size(48.dp))
                        Text(
                            text = stringResource(Res.string.ponify_import_loading_playlists),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = colors.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            is ImportUiState.AccountPlaylists -> {
                val filteredPlaylists = remember(state.playlists, accountSearchQuery) {
                    val q = accountSearchQuery.trim()
                    if (q.isEmpty()) state.playlists
                    else state.playlists.filter { pl ->
                        pl.name.contains(q, ignoreCase = true) ||
                            pl.ownerName?.contains(q, ignoreCase = true) == true
                    }
                }
                val hasSelectedLiked = state.playlists.any { it.isLiked && it.id in selectedPlaylistIds }
                val selectedCount = selectedPlaylistIds.size

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Account header card
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.AccountCircle, null, Modifier.size(26.dp))
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = state.account.displayName.ifBlank { serviceLabel(state.account.service) },
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = serviceLabel(state.account.service),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            TextButton(
                                onClick = clearAccountSession,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Icon(Icons.Rounded.Logout, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(Res.string.ponify_import_account_sign_out))
                            }
                        }
                    }

                    // Search + selection controls
                    PonifySearchField(
                        value = accountSearchQuery,
                        onValueChange = { accountSearchQuery = it },
                        placeholder = stringResource(Res.string.ponify_import_account_search_hint),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = {
                                selectedPlaylistIds = selectedPlaylistIds + filteredPlaylists.map { it.id }
                            },
                            enabled = filteredPlaylists.isNotEmpty(),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(
                                text = stringResource(Res.string.ponify_import_select_all),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                selectedPlaylistIds = emptySet()
                            },
                            enabled = selectedPlaylistIds.isNotEmpty(),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(
                                text = stringResource(Res.string.ponify_import_clear_selection),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        PonifyImportStatPill(
                            text = stringResource(Res.string.ponify_import_selected_count_fmt, selectedCount),
                            containerColor = if (selectedCount > 0) colors.secondaryContainer else colors.surfaceContainerHigh,
                            contentColor = if (selectedCount > 0) colors.onSecondaryContainer else colors.onSurfaceVariant,
                        )
                    }

                    // Grouped playlists list
                    if (filteredPlaylists.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(
                                    if (state.playlists.isEmpty()) {
                                        Res.string.ponify_import_account_no_playlists
                                    } else {
                                        Res.string.ponify_import_account_no_matches
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            filteredPlaylists.forEachIndexed { idx, playlist ->
                                val isChecked = playlist.id in selectedPlaylistIds
                                PonifyExternalPlaylistRow(
                                    playlist = playlist,
                                    checked = isChecked,
                                    index = idx,
                                    count = filteredPlaylists.size,
                                    onToggle = {
                                        selectedPlaylistIds = if (isChecked) {
                                            selectedPlaylistIds - playlist.id
                                        } else {
                                            selectedPlaylistIds + playlist.id
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Options
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val showLikedToggle = hasSelectedLiked || state.playlists.any { it.isLiked }
                        if (showLikedToggle) {
                            Surface(
                                shape = ponifyGroupedRowShape(0, 2),
                                color = colors.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = stringResource(Res.string.ponify_import_add_liked_favorites),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.onSurface,
                                        )
                                        Text(
                                            text = stringResource(Res.string.ponify_import_add_liked_favorites_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = addLikedToFavorites,
                                        onCheckedChange = { addLikedToFavorites = it },
                                        colors = RustifySwitch.colors(),
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = if (showLikedToggle) ponifyGroupedRowShape(1, 2) else RoundedCornerShape(20.dp),
                            color = colors.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(Res.string.ponify_import_download_after),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.onSurface,
                                    )
                                    Text(
                                        text = stringResource(Res.string.ponify_import_download_after_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = downloadAfterImport,
                                    onCheckedChange = { downloadAfterImport = it },
                                    colors = RustifySwitch.colors(),
                                )
                            }
                        }
                    }

                    // Primary submit button
                    val submitInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = { startBatchImport(state.account, state.playlists) },
                        enabled = selectedCount > 0,
                        interactionSource = submitInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .ponifyPressScale(submitInteraction),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            text = stringResource(Res.string.ponify_import_batch_submit_fmt, selectedCount),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            is ImportUiState.BatchImporting -> {
                val p = state.progress
                val stageText = when (p.stage.lowercase()) {
                    "fetching" -> stringResource(Res.string.ponify_import_batch_stage_fetching)
                    "matching" -> stringResource(Res.string.ponify_import_batch_stage_matching)
                    "syncing" -> stringResource(Res.string.ponify_import_batch_stage_syncing)
                    "downloading" -> stringResource(Res.string.ponify_import_batch_stage_downloading)
                    else -> p.stage
                }
                val fraction = if (p.totalPlaylists > 0) {
                    (p.currentIndex.toFloat() / p.totalPlaylists.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ContainedLoadingIndicator(Modifier.size(48.dp))
                        Text(
                            text = stringResource(Res.string.ponify_import_batch_title),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = colors.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        if (p.currentPlaylistName.isNotBlank()) {
                            Text(
                                text = p.currentPlaylistName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Text(
                            text = stageText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        LinearWavyProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    Res.string.ponify_import_batch_progress_fmt,
                                    p.currentIndex.coerceAtMost(p.totalPlaylists.coerceAtLeast(1)),
                                    p.totalPlaylists.coerceAtLeast(1),
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.onSurfaceVariant,
                            )
                            if (p.loadedTracks > 0 || p.totalTracks != null) {
                                Text(
                                    text = if (p.totalTracks != null && p.totalTracks > 0) {
                                        stringResource(Res.string.ponify_import_batch_tracks_of_fmt, p.loadedTracks, p.totalTracks)
                                    } else {
                                        stringResource(Res.string.ponify_import_batch_tracks_fmt, p.loadedTracks)
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            is ImportUiState.BatchSuccess -> {
                val res = state.result
                val hasFailures = res.failures.isNotEmpty()
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = if (res.createdPlaylists.isNotEmpty()) colors.primaryContainer else colors.errorContainer,
                        contentColor = if (res.createdPlaylists.isNotEmpty()) colors.onPrimaryContainer else colors.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (res.createdPlaylists.isNotEmpty() && !hasFailures) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.WarningAmber
                                },
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (hasFailures) {
                                        Res.string.ponify_import_batch_success_partial_title
                                    } else {
                                        Res.string.ponify_import_batch_success_title
                                    },
                                ),
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(
                                    Res.string.ponify_import_batch_success_body_fmt,
                                    res.createdPlaylists.size,
                                    res.totalTracksAdded,
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                textAlign = TextAlign.Center,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = clearAccountSession,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(Res.string.ponify_import_another))
                                }
                                if (res.createdPlaylists.size == 1 && !showInlineSuccess) {
                                    FilledTonalButton(
                                        onClick = { onImported(res.createdPlaylists.first()) },
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Text(stringResource(Res.string.ponify_import_open_playlist))
                                    }
                                }
                                if (onDone != null) {
                                    Button(
                                        onClick = onDone,
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Text(stringResource(Res.string.ponify_import_done))
                                    }
                                }
                            }
                        }
                    }

                    if (hasFailures) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.ponify_import_batch_failures_title),
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                )
                                res.failures.forEach { (name, err) ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(
                                                text = err,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            is ImportUiState.Preview -> {
                val preview = state.preview
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header preview card: cover + editable name + stats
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
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PonifyCover(
                                    url = preview.coverUrl,
                                    size = 76.dp,
                                    corner = 18.dp,
                                )
                                OutlinedTextField(
                                    value = editableName,
                                    onValueChange = { editableName = it },
                                    enabled = !committing,
                                    label = { Text(stringResource(Res.string.ponify_playlist_name_label)) },
                                    placeholder = { Text(stringResource(Res.string.ponify_playlist_name_placeholder)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PonifyImportStatPill(
                                    text = stringResource(Res.string.ponify_import_stat_total_fmt, preview.tracks.size),
                                    containerColor = colors.surfaceContainerHigh,
                                    contentColor = colors.onSurface,
                                )
                                PonifyImportStatPill(
                                    text = stringResource(Res.string.ponify_import_stat_matched_fmt, preview.matchedCount),
                                    containerColor = colors.primaryContainer,
                                    contentColor = colors.onPrimaryContainer,
                                )
                                PonifyImportStatPill(
                                    text = stringResource(Res.string.ponify_import_stat_new_fmt, preview.newCount),
                                    containerColor = colors.secondaryContainer,
                                    contentColor = colors.onSecondaryContainer,
                                )
                            }

                            if (preview.warnings.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colors.surfaceContainer,
                                    contentColor = colors.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        preview.warnings.distinct().forEach { warning ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.WarningAmber,
                                                    contentDescription = null,
                                                    tint = colors.tertiary,
                                                    modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                                )
                                                Text(
                                                    text = ponifyImportWarningText(warning),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Download toggle row
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(Res.string.ponify_import_download_after),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurface,
                                )
                                Text(
                                    text = stringResource(Res.string.ponify_import_download_after_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = downloadAfterImport,
                                onCheckedChange = { downloadAfterImport = it },
                                enabled = !committing,
                                colors = RustifySwitch.colors(),
                            )
                        }
                    }

                    // Commit / Change source actions
                    AnimatedVisibility(visible = errorMessage != null) {
                        errorMessage?.let { msg ->
                            PonifyImportErrorCard(
                                message = msg,
                                showCsvSwitch = false,
                                onSwitchToCsv = {},
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val commitInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = { startCommit(preview) },
                            enabled = !committing && preview.tracks.isNotEmpty(),
                            interactionSource = commitInteraction,
                            modifier = Modifier.height(50.dp).ponifyPressScale(commitInteraction),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            if (committing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = LocalContentColor.current,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.ponify_import_committing))
                            } else {
                                Text(stringResource(Res.string.ponify_import_commit_btn))
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                uiState = ImportUiState.Input
                            },
                            enabled = !committing,
                            modifier = Modifier.height(50.dp),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(Res.string.ponify_import_change_source))
                        }
                    }

                    // Grouped preview tracks list
                    if (preview.tracks.isNotEmpty()) {
                        PonifySectionTitle(stringResource(Res.string.ponify_import_tracks_preview_title))
                        val visibleTracks = if (showAllPreviewTracks || preview.tracks.size <= INITIAL_PREVIEW_ROWS) {
                            preview.tracks
                        } else {
                            preview.tracks.take(INITIAL_PREVIEW_ROWS)
                        }
                        val unknownArtist = stringResource(Res.string.ponify_unknown_artist)
                        val untitled = stringResource(Res.string.ponify_untitled)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            visibleTracks.forEachIndexed { idx, track ->
                                PonifyImportTrackRow(
                                    track = track,
                                    index = idx,
                                    count = visibleTracks.size,
                                    unknownArtist = unknownArtist,
                                    untitled = untitled,
                                )
                            }
                        }
                        if (!showAllPreviewTracks && preview.tracks.size > INITIAL_PREVIEW_ROWS) {
                            FilledTonalButton(
                                onClick = { showAllPreviewTracks = true },
                                modifier = Modifier.fillMaxWidth(),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    text = stringResource(Res.string.ponify_import_show_all_fmt, preview.tracks.size),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }
            }

            is ImportUiState.Success -> {
                val playlist = state.playlist
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = stringResource(Res.string.ponify_import_success_title),
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(
                                Res.string.ponify_import_success_body_fmt,
                                playlist.name,
                                maxOf(playlist.trackCount, playlist.trackIds.size),
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.onPrimaryContainer.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    inputText = ""
                                    errorMessage = null
                                    suggestCsvFallback = false
                                    uiState = ImportUiState.Input
                                },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(Res.string.ponify_import_another))
                            }
                            if (onDone != null) {
                                Button(
                                    onClick = onDone,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(Res.string.ponify_import_done))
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
private fun PonifyProviderCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "importProviderContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "importProviderContent",
    )
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .ponifyPressScale(interactionSource)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceContainerHighest,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PonifyImportStatPill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun PonifyImportErrorCard(
    message: String,
    showCsvSwitch: Boolean,
    onSwitchToCsv: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).padding(top = 1.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.ponify_import_error_title),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (showCsvSwitch) {
                TextButton(
                    onClick = onSwitchToCsv,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Description, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.ponify_import_switch_to_csv))
                }
            }
        }
    }
}

@Composable
private fun PonifyImportTrackRow(
    track: PonifyImportTrackPreview,
    index: Int,
    count: Int,
    unknownArtist: String,
    untitled: String,
) {
    val colors = MaterialTheme.colorScheme
    val inCatalog = track.matchedTrackId != null
    Surface(
        shape = ponifyGroupedRowShape(index, count),
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = track.title.ifBlank { untitled },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artists.joinToString(", ").ifBlank { unknownArtist },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val durationMs = track.durationMs ?: 0L
            if (durationMs > 0L) {
                Text(
                    text = formatPonifyDuration(durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            PonifyPill(
                text = stringResource(
                    if (inCatalog) Res.string.ponify_import_badge_in_catalog else Res.string.ponify_import_badge_new,
                ),
                containerColor = if (inCatalog) colors.primaryContainer else colors.surfaceContainerHigh,
                contentColor = if (inCatalog) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun serviceLabel(service: PonifyExternalService): String = when (service) {
    PonifyExternalService.SPOTIFY -> stringResource(Res.string.ponify_import_provider_spotify)
    PonifyExternalService.YANDEX -> stringResource(Res.string.ponify_import_provider_yandex)
    PonifyExternalService.DEEZER -> stringResource(Res.string.ponify_import_provider_deezer)
}

@Composable
private fun PonifyAccountTransferCard(
    service: PonifyExternalService,
    manualExpanded: Boolean,
    onToggleManual: () -> Unit,
    manualTokenInput: String,
    onManualTokenChange: (String) -> Unit,
    manualTokenVisible: Boolean,
    onToggleTokenVisibility: () -> Unit,
    manualError: String?,
    onSignInInApp: () -> Unit,
    onOpenLoginPage: () -> Unit,
    onPasteToken: () -> Unit,
    onSubmitManual: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val svcName = serviceLabel(service)

    val tokenLabel = when (service) {
        PonifyExternalService.SPOTIFY -> stringResource(Res.string.ponify_import_manual_label_spotify)
        PonifyExternalService.YANDEX -> stringResource(Res.string.ponify_import_manual_label_yandex)
        PonifyExternalService.DEEZER -> stringResource(Res.string.ponify_import_manual_label_deezer)
    }
    val tokenHint = when (service) {
        PonifyExternalService.SPOTIFY -> stringResource(Res.string.ponify_import_manual_hint_spotify)
        PonifyExternalService.YANDEX -> stringResource(Res.string.ponify_import_manual_hint_yandex)
        PonifyExternalService.DEEZER -> stringResource(Res.string.ponify_import_manual_hint_deezer)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Login, null, Modifier.size(22.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.ponify_import_account_section_title),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = colors.onSurface,
                    )
                    Text(
                        text = stringResource(Res.string.ponify_import_account_section_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            if (ponifySupportsInAppWebView) {
                val signInInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onSignInInApp,
                    interactionSource = signInInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .ponifyPressScale(signInInteraction),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Login, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.ponify_import_account_sign_in_fmt, svcName))
                }

                TextButton(
                    onClick = onToggleManual,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Icon(
                        imageVector = if (manualExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.ponify_import_manual_toggle))
                }
            }

            AnimatedVisibility(
                visible = !ponifySupportsInAppWebView || manualExpanded,
                enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
                exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = tokenHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )

                        OutlinedButton(
                            onClick = onOpenLoginPage,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.ponify_import_open_login_page))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = manualTokenInput,
                                onValueChange = onManualTokenChange,
                                label = { Text(tokenLabel) },
                                singleLine = true,
                                visualTransformation = if (manualTokenVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    autoCorrectEnabled = false,
                                ),
                                trailingIcon = {
                                    IconButton(onClick = onToggleTokenVisibility) {
                                        Icon(
                                            imageVector = if (manualTokenVisible) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = stringResource(
                                                if (manualTokenVisible) {
                                                    Res.string.ponify_import_token_hide
                                                } else {
                                                    Res.string.ponify_import_token_show
                                                },
                                            ),
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = onPasteToken,
                                modifier = Modifier.padding(top = 6.dp).height(52.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = stringResource(Res.string.ponify_import_paste),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        if (!manualError.isNullOrBlank()) {
                            Text(
                                text = manualError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error,
                            )
                        }

                        Button(
                            onClick = onSubmitManual,
                            enabled = manualTokenInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(Res.string.ponify_import_load_playlists))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PonifyExternalPlaylistRow(
    playlist: PonifyExternalPlaylistItem,
    checked: Boolean,
    index: Int,
    count: Int,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val rowColor by animateColorAsState(
        targetValue = if (checked) colors.secondaryContainer.copy(alpha = 0.55f) else colors.surfaceContainerLow,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "externalPlaylistRowColor",
    )
    val shape = ponifyGroupedRowShape(index, count)

    Surface(
        shape = shape,
        color = rowColor,
        modifier = Modifier
            .fillMaxWidth()
            .ponifyPressScale(interactionSource)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onToggle,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PonifyCover(
                url = playlist.coverUrl,
                size = 48.dp,
                corner = 12.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (playlist.trackCount != null) {
                            stringResource(Res.string.ponify_import_playlist_tracks_fmt, playlist.trackCount)
                        } else {
                            stringResource(Res.string.ponify_import_playlist_tracks_unknown)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (playlist.isLiked) {
                        PonifyPill(
                            text = stringResource(Res.string.ponify_import_badge_liked),
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        )
                    }
                    if (playlist.isPrivate) {
                        PonifyPill(
                            text = stringResource(Res.string.ponify_import_badge_private),
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggle() },
            )
        }
    }
}
