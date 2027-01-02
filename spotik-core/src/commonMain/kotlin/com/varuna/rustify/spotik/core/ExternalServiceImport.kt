package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient

enum class ExternalMusicService(val wireName: String) {
    SPOTIFY("spotify"),
    YANDEX("yandex"),
    DEEZER("deezer"),
}

sealed interface ExternalAuthCredential {
    val service: ExternalMusicService

    data class SpotifySession(
        val bearerToken: String? = null,
        val clientToken: String? = null,
        val spDc: String? = null,
    ) : ExternalAuthCredential {
        override val service: ExternalMusicService get() = ExternalMusicService.SPOTIFY

        override fun toString(): String =
            "SpotifySession(bearerToken=[REDACTED], clientToken=[REDACTED], spDc=[REDACTED])"
    }

    data class YandexOAuth(
        val accessToken: String,
    ) : ExternalAuthCredential {
        override val service: ExternalMusicService get() = ExternalMusicService.YANDEX

        override fun toString(): String = "YandexOAuth(accessToken=[REDACTED])"
    }

    data class DeezerArl(
        val arl: String,
    ) : ExternalAuthCredential {
        override val service: ExternalMusicService get() = ExternalMusicService.DEEZER

        override fun toString(): String = "DeezerArl(arl=[REDACTED])"
    }
}

data class ExternalAccountInfo(
    val service: ExternalMusicService,
    val userId: String,
    val displayName: String,
    val avatarUrl: String? = null,
)

data class ExternalPlaylistSummary(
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

data class ExternalPlaylistTracks(
    val summary: ExternalPlaylistSummary,
    val tracks: List<ImportedTrackDto>,
    val warnings: List<String> = emptyList(),
)

class ExternalImportException(
    val code: String,
    override val message: String,
    val recoverableHint: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

interface ExternalServiceClient {
    val service: ExternalMusicService

    suspend fun fetchAccountAndPlaylists(
        client: HttpClient,
        credential: ExternalAuthCredential,
    ): Pair<ExternalAccountInfo, List<ExternalPlaylistSummary>>

    suspend fun fetchPlaylistTracks(
        client: HttpClient,
        credential: ExternalAuthCredential,
        playlist: ExternalPlaylistSummary,
        onProgress: (loaded: Int, total: Int?) -> Unit = { _, _ -> },
    ): ExternalPlaylistTracks
}

fun registerExternalCredentialSecrets(credential: ExternalAuthCredential) {
    when (credential) {
        is ExternalAuthCredential.SpotifySession -> {
            if (!credential.bearerToken.isNullOrBlank()) SpotikLog.registerSecret(credential.bearerToken)
            if (!credential.clientToken.isNullOrBlank()) SpotikLog.registerSecret(credential.clientToken)
            if (!credential.spDc.isNullOrBlank()) SpotikLog.registerSecret(credential.spDc)
        }
        is ExternalAuthCredential.YandexOAuth -> {
            if (credential.accessToken.isNotBlank()) SpotikLog.registerSecret(credential.accessToken)
        }
        is ExternalAuthCredential.DeezerArl -> {
            if (credential.arl.isNotBlank()) SpotikLog.registerSecret(credential.arl)
        }
    }
}
