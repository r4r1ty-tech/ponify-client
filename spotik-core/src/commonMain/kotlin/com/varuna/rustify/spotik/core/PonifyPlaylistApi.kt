package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ServerPlaylistView(
    @SerialName("playlist_id") val playlistId: String,
    val name: String,
    val description: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("source_kind") val sourceKind: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    @SerialName("track_ids") val trackIds: List<String> = emptyList(),
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val version: Int = 1,
    @SerialName("updated_by") val updatedBy: String = "",
    val deleted: Boolean = false,
) {
    fun toRow(): PlaylistRow = PlaylistRow(
        playlistId = playlistId,
        name = name,
        description = description,
        coverUrl = coverUrl,
        sourceType = sourceKind,
        sourceUrl = sourceUrl,
        trackIds = trackIds,
        updatedAt = updatedAt,
        updatedBy = updatedBy,
        deleted = deleted,
        syncState = PlaylistRow.SYNC_STATE_SYNCED,
    )
}

@Serializable
data class ServerPlaylistsResponse(
    val playlists: List<ServerPlaylistView> = emptyList(),
)

@Serializable
data class CreatePlaylistRequest(
    @SerialName("playlist_id") val playlistId: String? = null,
    val name: String,
    val description: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("source_kind") val sourceKind: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    @SerialName("track_ids") val trackIds: List<String> = emptyList(),
)

@Serializable
data class UpdatePlaylistRequest(
    val name: String? = null,
    val description: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("source_kind") val sourceKind: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    @SerialName("track_ids") val trackIds: List<String>? = null,
)

@Serializable
data class PatchPlaylistTracksRequest(
    @SerialName("add_track_ids") val addTrackIds: List<String>? = null,
    @SerialName("remove_track_ids") val removeTrackIds: List<String>? = null,
)

@Serializable
data class DeletePlaylistResponse(
    val status: String = "deleted",
    @SerialName("playlist_id") val playlistId: String = "",
)

@Serializable
data class ImportParseRequest(
    val url: String,
)

@Serializable
data class ImportedTrackDto(
    val title: String,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    val isrc: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("external_id") val externalId: String? = null,
    @SerialName("external_source") val externalSource: String? = null,
)

@Serializable
data class ImportParseResponse(
    val source: String = "",
    val name: String = "",
    val description: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    val tracks: List<ImportedTrackDto> = emptyList(),
    val warnings: List<String> = emptyList(),
)

/**
 * Ktor client for `/v1/playlists*` and `POST /v1/import/parse`.
 * Tokens are only sent in `Authorization` headers, registered with [SpotikLog], and redacted.
 */
class PonifyPlaylistApi(
    private val client: HttpClient,
    baseUrl: String,
    private val tokenProvider: () -> String? = { null },
    private val allowInsecureHttp: Boolean = false,
) {
    val root: String = baseUrl.trimEnd('/')

    init {
        SpotikApi.validateBaseUrl(root, allowInsecureHttp)
    }

    /** `GET /v1/playlists?include_deleted=0|1` */
    suspend fun listPlaylists(
        includeDeleted: Boolean = false,
        token: String? = null,
    ): List<ServerPlaylistView> {
        val resp: ServerPlaylistsResponse = parse(execute {
            client.get("$root/v1/playlists") {
                authenticated(token)
                parameter("include_deleted", if (includeDeleted) "1" else "0")
            }
        })
        return resp.playlists
    }

    /** `POST /v1/playlists` */
    suspend fun createPlaylist(
        request: CreatePlaylistRequest,
        token: String? = null,
    ): ServerPlaylistView = parse(execute {
        val body = SpotikJson.encodeToString(CreatePlaylistRequest.serializer(), request)
        client.post("$root/v1/playlists") {
            authenticated(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    })

    /** `PUT /v1/playlists/{playlistId}` */
    suspend fun updatePlaylist(
        playlistId: String,
        request: UpdatePlaylistRequest,
        token: String? = null,
    ): ServerPlaylistView = parse(execute {
        val encodedId = playlistId.encodeURLPathPart()
        val body = SpotikJson.encodeToString(UpdatePlaylistRequest.serializer(), request)
        client.put("$root/v1/playlists/$encodedId") {
            authenticated(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    })

    /** `POST /v1/playlists/{playlistId}/tracks` with `{"add_track_ids":[...],"remove_track_ids":[...]}`. */
    suspend fun patchPlaylistTracks(
        playlistId: String,
        addTrackIds: List<String>? = null,
        removeTrackIds: List<String>? = null,
        token: String? = null,
    ): ServerPlaylistView = parse(execute {
        val encodedId = playlistId.encodeURLPathPart()
        val body = SpotikJson.encodeToString(
            PatchPlaylistTracksRequest.serializer(),
            PatchPlaylistTracksRequest(
                addTrackIds = addTrackIds?.takeIf { it.isNotEmpty() },
                removeTrackIds = removeTrackIds?.takeIf { it.isNotEmpty() },
            ),
        )
        client.post("$root/v1/playlists/$encodedId/tracks") {
            authenticated(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    })

    /** `DELETE /v1/playlists/{playlistId}` */
    suspend fun deletePlaylist(
        playlistId: String,
        token: String? = null,
    ): DeletePlaylistResponse {
        val resp = execute {
            val encodedId = playlistId.encodeURLPathPart()
            client.delete("$root/v1/playlists/$encodedId") {
                authenticated(token)
            }
        }
        val text = resp.bodyAsText().trim()
        if (text.isEmpty()) return DeletePlaylistResponse(status = "deleted", playlistId = playlistId)
        return runCatching {
            SpotikJson.decodeFromString(DeletePlaylistResponse.serializer(), text)
        }.getOrElse { DeletePlaylistResponse(status = "deleted", playlistId = playlistId) }
    }

    /** `POST /v1/import/parse` (strict server body: `{"url": "..."}`). */
    suspend fun parseImportUrl(
        url: String,
        token: String? = null,
    ): ImportParseResponse = parse(execute {
        val body = SpotikJson.encodeToString(
            ImportParseRequest.serializer(),
            ImportParseRequest(url = url),
        )
        client.post("$root/v1/import/parse") {
            authenticated(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    })

    private fun HttpRequestBuilder.authenticated(explicitToken: String?) {
        val resolved = explicitToken?.takeIf { it.isNotBlank() }
            ?: tokenProvider()?.takeIf { it.isNotBlank() }
            ?: throw SpotikApiException(401, "unauthorized", "token is not configured")
        SpotikLog.registerSecret(resolved)
        header(HttpHeaders.Authorization, "Bearer $resolved")
    }

    private suspend fun execute(send: suspend () -> HttpResponse): HttpResponse {
        val response = try {
            send()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotikApiException) {
            throw e
        } catch (e: Exception) {
            val message = SpotikLog.redact(e.message ?: e::class.simpleName ?: "network error")
            throw SpotikApiException(0, "network", "network error: $message")
        }
        val status = response.status.value
        if (status !in 200..299) {
            val text = response.bodyAsText()
            val detail = runCatching {
                SpotikJson.decodeFromString(ApiErrorBody.serializer(), text).error
            }.getOrNull()
            throw SpotikApiException(
                status = status,
                code = detail?.code ?: "http_$status",
                message = SpotikLog.redact(detail?.message ?: text.take(500)),
                retryAfterSeconds = if (status == 429) {
                    SpotikApi.parseRetryAfter(response.headers[HttpHeaders.RetryAfter])
                } else {
                    null
                },
            )
        }
        return response
    }

    private suspend inline fun <reified T> parse(response: HttpResponse): T =
        SpotikJson.decodeFromString<T>(response.bodyAsText())

    /**
     * Pushes pending local playlist mutations and pulls `GET /v1/playlists`.
     * Gracefully ignores HTTP 404/405 for older servers that do not expose playlists yet.
     */
    suspend fun syncWithStore(
        store: SpotikStore,
        token: String? = null,
        log: (String) -> Unit = {},
    ): Boolean {
        val pending = store.listPendingPlaylists()
        for (row in pending) {
            try {
                if (row.syncState == PlaylistRow.SYNC_STATE_PENDING_DELETE || row.deleted) {
                    try {
                        deletePlaylist(row.playlistId, token = token)
                    } catch (e: SpotikApiException) {
                        if (e.status != 404) throw e
                    }
                    store.markPlaylistSynced(row.playlistId)
                } else {
                    val saved = try {
                        updatePlaylist(
                            row.playlistId,
                            UpdatePlaylistRequest(
                                name = row.name,
                                description = row.description,
                                coverUrl = row.coverUrl,
                                sourceKind = row.sourceType,
                                sourceUrl = row.sourceUrl,
                                trackIds = row.trackIds,
                            ),
                            token = token,
                        )
                    } catch (e: SpotikApiException) {
                        if (e.status == 404) {
                            createPlaylist(
                                CreatePlaylistRequest(
                                    playlistId = row.playlistId,
                                    name = row.name,
                                    description = row.description,
                                    coverUrl = row.coverUrl,
                                    sourceKind = row.sourceType,
                                    sourceUrl = row.sourceUrl,
                                    trackIds = row.trackIds,
                                ),
                                token = token,
                            )
                        } else {
                            throw e
                        }
                    }
                    store.markPlaylistSynced(row.playlistId, saved.updatedAt.ifBlank { null })
                }
            } catch (e: SpotikApiException) {
                if (e.status == 404 || e.status == 405) {
                    log("playlists endpoint unavailable (HTTP ${e.status}); skipping")
                    return false
                }
                log("playlist sync failed id=${row.playlistId}: HTTP ${e.status} ${e.code}")
            } catch (e: Exception) {
                log("playlist sync failed id=${row.playlistId}: ${SpotikLog.redact(e.message ?: e::class.simpleName.orEmpty())}")
            }
        }
        return try {
            val remote = listPlaylists(includeDeleted = false, token = token)
            store.replacePlaylistsFromServer(remote.map { it.toRow() })
            true
        } catch (e: SpotikApiException) {
            if (e.status == 404 || e.status == 405) {
                log("playlists endpoint unavailable (HTTP ${e.status}); skipping")
                false
            } else {
                log("playlist pull failed: HTTP ${e.status} ${e.code}")
                false
            }
        } catch (e: Exception) {
            log("playlist pull failed: ${SpotikLog.redact(e.message ?: e::class.simpleName.orEmpty())}")
            false
        }
    }
}
