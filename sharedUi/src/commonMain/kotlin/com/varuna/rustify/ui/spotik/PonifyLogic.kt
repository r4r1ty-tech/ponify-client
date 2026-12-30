package com.varuna.rustify.ui.spotik

import com.varuna.rustify.Screen
import com.varuna.rustify.bridge.LyricsResult

/** Pure Ponify screen logic shared by UI and tests (liked filters/sorts, wanted actions, token mask). */
enum class PonifyLikedSort { NEWEST, OLDEST, TOP, TITLE }

/** Stable screen filter/tab ids; labels are resolved from resources so a language switch keeps the tab. */
enum class PonifyFilter { ALL, TRACKS, ALBUMS, ARTISTS, PLAYLISTS, FAVORITES }

/** Navigation requested by a legacy settings screen inside the Ponify shell. */
enum class PonifyLegacyNav { BACK, LOG_VIEWER }

fun ponifyLegacyNavigation(screen: Screen): PonifyLegacyNav =
    if (screen == Screen.LogViewer) PonifyLegacyNav.LOG_VIEWER else PonifyLegacyNav.BACK

/** Rail on wide windows, bottom bar on half/narrow ones. */
fun ponifyShellUsesRail(widthDp: Float): Boolean = widthDp >= 860f

/** Now Playing: stacked column below ~820 dp of content, two-pane with a large cover above it. */
fun ponifyNowPlayingWide(widthDp: Float, heightDp: Float): Boolean = widthDp >= 820f && heightDp >= 520f

fun filterAndSortLiked(items: List<PonifyTrackInfo>, query: String, sort: PonifyLikedSort): List<PonifyTrackInfo> {
    val q = query.trim().lowercase()
    val filtered = items.filter { it.isLiked }.filter { t ->
        q.isBlank() || t.title.lowercase().contains(q) ||
            t.artists.any { it.lowercase().contains(q) } || t.album.orEmpty().lowercase().contains(q)
    }
    return when (sort) {
        PonifyLikedSort.NEWEST -> filtered.sortedByDescending { it.addedAt ?: "" }
        PonifyLikedSort.OLDEST -> filtered.sortedBy { it.addedAt ?: "" }
        PonifyLikedSort.TOP -> filtered.sortedWith(compareBy(nullsLast()) { it.topRank })
        PonifyLikedSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
    }
}

fun wantedActions(state: String): Set<String> {
    val s = state.lowercase()
    val out = LinkedHashSet<String>()
    if (s != "done") out += "retry"
    if (s != "needs_manual") out += "manual"
    if (s != "done" && s != "needs_manual") out += "cancel"
    return out
}

/** Returns only the mask suffix (no localized text); UI prefixes it with a localized label. */
fun maskToken(hasToken: Boolean, last4: String? = null): String = when {
    !hasToken -> ""
    last4.isNullOrBlank() -> "••••"
    else -> "••••${last4.takeLast(4)}"
}

/** Text for the Now Playing «Текст» dialog: embedded/local lyrics first, then manifest lyrics from SQLite. */
fun ponifyLyricsText(local: LyricsResult?, manifestLyrics: String?): String? {
    val fromLocal = local?.let { r ->
        r.plain?.takeIf { it.isNotBlank() }
            ?: r.synced.joinToString("\n") { it.text }.takeIf { it.isNotBlank() }
    }
    return fromLocal ?: manifestLyrics?.takeIf { it.isNotBlank() }
}

/** Cover preference: local/embedded artwork first, manifest `artwork_url` public CDN URL as fallback. */
fun ponifyCoverUrl(localCoverUrl: String?, artworkUrl: String?): String? =
    localCoverUrl?.takeIf { it.isNotBlank() } ?: artworkUrl?.takeIf { it.isNotBlank() }

/** First non-blank manifest artwork URL among the tracks of an album (or all tracks when key is null). */
fun ponifyAlbumArtworkUrl(albumKey: String?, tracks: List<PonifyTrackInfo>): String? {
    val scope = if (albumKey.isNullOrBlank()) tracks else tracks.filter { it.albumKey == albumKey }
    return scope.asSequence()
        .mapNotNull { it.artworkUrl?.takeIf { url -> url.isNotBlank() } }
        .firstOrNull()
}

/** Manifest artwork URL for a local queue/playing track, matched by title+artist (title alone as fallback). */
fun ponifyArtworkForLocalTrack(title: String, artists: List<String>, tracks: List<PonifyTrackInfo>): String? {
    val wanted = title.trim()
    if (wanted.isEmpty()) return null
    val byTitle = tracks.filter { it.title.trim().equals(wanted, ignoreCase = true) }
    val withArtist = if (artists.isEmpty()) emptyList() else byTitle.filter { m ->
        m.artists.any { ma -> artists.any { a -> a.equals(ma, ignoreCase = true) } }
    }
    val scope = if (artists.isNotEmpty()) withArtist else byTitle
    return scope.asSequence()
        .mapNotNull { it.artworkUrl?.takeIf { url -> url.isNotBlank() } }
        .firstOrNull()
}
