package com.varuna.rustify.ui.spotik

import com.varuna.rustify.Screen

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

/** Compact phone layout (Android phones and very narrow windows). */
fun ponifyIsCompactPhone(widthDp: Float): Boolean = widthDp < 600f

/** Now Playing: stacked column below ~820 dp of content, two-pane with a large cover above it. */
fun ponifyNowPlayingWide(widthDp: Float, heightDp: Float): Boolean = widthDp >= 820f && heightDp >= 520f

fun filterAndSortLiked(
    items: List<PonifyTrackInfo>,
    query: String,
    sort: PonifyLikedSort,
    onlyOnDevice: Boolean = false,
    isOnDevice: (PonifyTrackInfo) -> Boolean = { it.onDevice },
): List<PonifyTrackInfo> {
    val q = query.trim().lowercase()
    val filtered = items
        .filter { it.isLiked && (!onlyOnDevice || isOnDevice(it)) }
        .filter { t ->
            q.isBlank() ||
                t.title.lowercase().contains(q) ||
                t.artists.any { it.lowercase().contains(q) } ||
                t.album.orEmpty().lowercase().contains(q)
        }
    val addedAtDesc = compareBy<PonifyTrackInfo, String?>(nullsLast(reverseOrder())) {
        it.addedAt?.takeIf { s -> s.isNotBlank() }
    }
    val addedAtAsc = compareBy<PonifyTrackInfo, String?>(nullsLast()) {
        it.addedAt?.takeIf { s -> s.isNotBlank() }
    }
    val topRankAsc = compareBy<PonifyTrackInfo, Long?>(nullsLast()) {
        it.topRank?.takeIf { rank -> rank > 0L }
    }
    val titleKey = compareBy<PonifyTrackInfo> { it.title.trim().lowercase() }
    val firstArtistKey = compareBy<PonifyTrackInfo> {
        it.artists.firstOrNull()?.trim()?.lowercase().orEmpty()
    }
    val idKey = compareBy<PonifyTrackInfo> { it.id }
    return when (sort) {
        PonifyLikedSort.NEWEST -> filtered.sortedWith(addedAtDesc.then(titleKey).then(idKey))
        PonifyLikedSort.OLDEST -> filtered.sortedWith(addedAtAsc.then(titleKey).then(idKey))
        PonifyLikedSort.TOP -> filtered.sortedWith(topRankAsc.then(addedAtDesc).then(titleKey).then(idKey))
        PonifyLikedSort.TITLE -> filtered.sortedWith(titleKey.then(firstArtistKey).then(idKey))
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

/** Manifest track matching a local queue/playing track by title+artist (title alone only when artist unknown). */
fun ponifyManifestTrackForLocal(title: String, artists: List<String>, tracks: List<PonifyTrackInfo>): PonifyTrackInfo? {
    val wanted = title.trim()
    if (wanted.isEmpty()) return null
    val byTitle = tracks.filter { it.title.trim().equals(wanted, ignoreCase = true) }
    val withArtist = if (artists.isEmpty()) emptyList() else byTitle.filter { m ->
        m.artists.any { ma -> artists.any { a -> a.equals(ma, ignoreCase = true) } }
    }
    val scope = if (artists.isNotEmpty()) withArtist else byTitle
    return scope.firstOrNull { !it.artworkUrl.isNullOrBlank() } ?: scope.firstOrNull()
}

/** Manifest artwork URL for a local queue/playing track, matched by title+artist (title alone as fallback). */
fun ponifyArtworkForLocalTrack(title: String, artists: List<String>, tracks: List<PonifyTrackInfo>): String? =
    ponifyManifestTrackForLocal(title, artists, tracks)?.artworkUrl?.takeIf { it.isNotBlank() }

/** Number of tracks on device: prefer manifest `onDevice` flags when manifest is non-empty, else local track count. */
internal fun ponifySyncOnDeviceCount(status: PonifySyncStatus, localTracksCount: Int): Int =
    if (status.tracks.isNotEmpty()) status.tracks.count { it.onDevice } else localTracksCount

/** Number of wanted items not yet marked `done`. */
internal fun ponifyPendingWantedCount(status: PonifySyncStatus): Int =
    status.wanted.count { it.state != "done" }

private val PONIFY_ISO_UTC_REGEX =
    Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::\d{2}(?:\.\d+)?)?(?:Z|\+00:?00)?$""")

/** Formats ISO-8601 UTC timestamp (e.g. `2026-12-30T23:31:18.762Z`) as `30.12.2026, 23:31 UTC`. */
internal fun formatPonifySyncTimestamp(iso: String?): String {
    val trimmed = iso?.trim().orEmpty()
    if (trimmed.isEmpty()) return "—"
    val match = PONIFY_ISO_UTC_REGEX.matchEntire(trimmed) ?: return trimmed
    val (year, month, day, hour, minute) = match.destructured
    return "$day.$month.$year, $hour:$minute UTC"
}
