package com.varuna.rustify.ui.spotik

enum class PonifyExternalService {
    SPOTIFY,
    YANDEX,
    DEEZER,
}

sealed interface PonifyExternalAuthResult {
    data class Spotify(
        val bearerToken: String? = null,
        val clientToken: String? = null,
        val spDc: String? = null,
    ) : PonifyExternalAuthResult {
        override fun toString(): String =
            "Spotify(bearerToken=[REDACTED], clientToken=[REDACTED], spDc=[REDACTED])"
    }

    data class Yandex(
        val accessToken: String,
    ) : PonifyExternalAuthResult {
        override fun toString(): String = "Yandex(accessToken=[REDACTED])"
    }

    data class Deezer(
        val arl: String,
    ) : PonifyExternalAuthResult {
        override fun toString(): String = "Deezer(arl=[REDACTED])"
    }
}

data class PonifyExternalAccount(
    val service: PonifyExternalService,
    val userId: String,
    val displayName: String,
)

data class PonifyExternalPlaylistItem(
    val id: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val trackCount: Int? = null,
    val isPrivate: Boolean = false,
    val isLiked: Boolean = false,
    val ownerName: String? = null,
    val sourceUrl: String? = null,
)

data class PonifyBatchImportProgress(
    val currentIndex: Int,
    val totalPlaylists: Int,
    val currentPlaylistName: String,
    val stage: String,
    val loadedTracks: Int = 0,
    val totalTracks: Int? = null,
    val createdCount: Int = 0,
    val failedCount: Int = 0,
)

data class PonifyBatchImportResult(
    val createdPlaylists: List<PonifyPlaylistInfo>,
    val failures: List<Pair<String, String>> = emptyList(),
    val totalTracksAdded: Int = 0,
)
