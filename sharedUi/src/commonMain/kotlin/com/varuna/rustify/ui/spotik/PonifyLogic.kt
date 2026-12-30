package com.varuna.rustify.ui.spotik

/** Pure Ponify screen logic shared by UI and tests (liked filters/sorts, wanted actions, token mask). */
enum class PonifyLikedSort { NEWEST, OLDEST, TOP, TITLE }

/** Stable screen filter/tab ids; labels are resolved from resources so a language switch keeps the tab. */
enum class PonifyFilter { ALL, TRACKS, ALBUMS, ARTISTS, PLAYLISTS, FAVORITES }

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
