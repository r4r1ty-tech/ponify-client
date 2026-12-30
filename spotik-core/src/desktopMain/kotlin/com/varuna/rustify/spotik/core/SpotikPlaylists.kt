package com.varuna.rustify.spotik.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

@Serializable
data class WantedTrackJson(
    val id: String,
    val isrc: String? = null,
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val path: String? = null,
    val reason: String,
    @SerialName("added_at") val addedAt: String? = null,
    val contexts: List<String> = emptyList(),
    @SerialName("top_rank") val topRank: Long? = null,
)

@Serializable
data class WantedJson(
    val version: Int = 1,
    val count: Int,
    val tracks: List<WantedTrackJson>,
)

data class PlaylistStats(
    val active: Int,
    val deleted: Int,
    val localActive: Int,
    val wanted: Int,
    val likedNewest: Int,
    val likedOldest: Int,
    val top2026: Int,
)

data class PlaylistResult(
    val stats: PlaylistStats,
    val wantedRows: List<WantedRow>,
    val files: List<Path>,
)

/**
 * Spotik M3U8/wanted generator (`docs/spec/03-DATA-AND-SYNC.md` §13): absolute paths,
 * `#EXTM3U`/`#EXTINF`, UTF-8 no BOM, LF, atomic tmp+fsync+rename; only active existing files.
 */
object SpotikPlaylistWriter {
    private val SUPPORTED_RECIPE_TYPES = setOf("http", "youtube", "torrent", "soundcloud")

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
        ignoreUnknownKeys = true
    }

    private fun trackContexts(track: Track): Set<String> {
        val out = LinkedHashSet<String>()
        out += track.contexts
        for (alias in track.aliases) out += alias.contexts
        return out
    }

    private fun cleanText(value: String?): String =
        (value ?: "").replace('\r', ' ').replace('\n', ' ').trim().split(Regex("\\s+"))
            .filter { it.isNotEmpty() }.joinToString(" ")

    private fun extinf(track: Track): String {
        val artists = track.artists.map(::cleanText).filter { it.isNotEmpty() }
        val artistText = if (artists.isEmpty()) "Unknown Artist" else artists.joinToString(", ")
        val title = cleanText(track.title).ifEmpty { "Untitled" }
        val ms = track.durationMs ?: 0L
        val seconds = if (ms > 0) (ms + 500L) / 1000L else 0L
        return "#EXTINF:$seconds,$artistText - $title"
    }

    private fun existingFile(root: Path, rawPath: String?): Pair<Path?, String?> {
        if (rawPath.isNullOrBlank()) return null to "missing_path"
        val rel = try {
            SpotikValidation.validateRelPath(rawPath)
        } catch (e: IllegalArgumentException) {
            return null to "invalid_path"
        }
        val abs = root.resolve(rel).normalize()
        if (!abs.startsWith(root)) return null to "invalid_path"
        if (!Files.isRegularFile(abs)) return null to "missing_file"
        return abs to null
    }

    private fun renderPlaylist(root: Path, tracks: List<Track>): String {
        val lines = ArrayList<String>()
        lines += "#EXTM3U"
        val seen = HashSet<String>()
        for (track in tracks) {
            val (abs, _) = existingFile(root, track.path)
            val path = abs?.toAbsolutePath()?.normalize()?.toString() ?: continue
            if (!seen.add(path)) continue
            lines += extinf(track)
            lines += path
        }
        return lines.joinToString("\n") + "\n"
    }

    fun recipeFor(track: Track): Pair<String, JsonObject?> {
        val candidates = ArrayList<JsonObject>()
        track.source?.let { candidates += it }
        candidates += track.altSources
        val supported = candidates.firstOrNull { (it["type"] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content in SUPPORTED_RECIPE_TYPES }
        if (supported != null) return "pending" to supported
        return "needs_manual" to candidates.firstOrNull()
    }

    /**
     * Compute and write M3U playlists + wanted.json and return wanted DB rows.
     * `playlistDir` is normally `<libraryRoot>/.ponify/playlists`;
     * `wantedJsonPath` is normally `<AppDirs.data>/ponify/playlists/wanted.json`.
     */
    fun generate(
        tracks: List<Track>,
        libraryRoot: Path,
        playlistDir: Path,
        wantedJsonPath: Path,
        previousWanted: Map<String, WantedRow> = emptyMap(),
        writePlaylists: Boolean = true,
    ): PlaylistResult {
        val root = libraryRoot.toAbsolutePath().normalize()
        val active = tracks.filter { !it.deleted }
        val deletedCount = tracks.size - active.size

        val existing = ArrayList<Track>()
        val missing = ArrayList<Pair<Track, String>>()
        for (track in active.sortedWith(compareBy { it.id })) {
            val (abs, reason) = existingFile(root, track.path)
            if (abs != null) existing += track else missing += track to (reason ?: "missing_file")
        }

        val liked = existing.filter { "liked" in trackContexts(it) }
        val likedNewest = liked.sortedWith(
            compareByDescending<Track> { it.addedAt ?: "" }.thenBy { it.id },
        )
        val likedOldest = liked.sortedWith(
            compareBy<Track> { it.addedAt ?: "" }.thenBy { it.id },
        )
        val top = existing.filter { it.topRank != null && it.topRank in 1L..99L }
            .sortedWith(compareBy<Track> { it.topRank ?: Long.MAX_VALUE }.thenBy { it.id })

        val files = ArrayList<Path>()
        val playlistDirAbs = playlistDir.toAbsolutePath().normalize()
        if (writePlaylists) {
            atomicWrite(playlistDirAbs.resolve("liked_newest.m3u8"), renderPlaylist(root, likedNewest))
            atomicWrite(playlistDirAbs.resolve("liked_oldest.m3u8"), renderPlaylist(root, likedOldest))
            atomicWrite(playlistDirAbs.resolve("top_2026.m3u8"), renderPlaylist(root, top))
        }

        val wantedTracks = missing.sortedBy { it.first.id }.map { (track, reason) ->
            val validRel = try {
                track.path?.takeIf { it.isNotBlank() }?.let(SpotikValidation::validateRelPath)
            } catch (e: IllegalArgumentException) {
                null
            }
            WantedTrackJson(
                id = track.id,
                isrc = track.isrc,
                title = track.title,
                artists = track.artists,
                album = track.album,
                path = if (reason == "missing_file") validRel else null,
                reason = reason,
                addedAt = track.addedAt,
                contexts = track.contexts,
                topRank = track.topRank,
            )
        }
        val wantedJson = WantedJson(count = wantedTracks.size, tracks = wantedTracks)
        atomicWrite(
            wantedJsonPath.toAbsolutePath().normalize(),
            prettyJson.encodeToString(WantedJson.serializer(), wantedJson) + "\n",
        )

        val wantedRows = wantedTracks.map { entry ->
            val track = active.first { it.id == entry.id }
            val (state, recipe) = recipeFor(track)
            val recipeJson = recipe?.let(CanonicalJson::compact) ?: "{}"
            val prev = previousWanted[entry.id]
            WantedRow(
                trackId = entry.id,
                relPath = entry.path ?: "",
                state = state,
                recipeJson = recipeJson,
                attempts = prev?.attempts ?: 0,
                nextAt = prev?.nextAt,
                lastError = prev?.lastError,
            )
        }
        val stats = PlaylistStats(
            active = active.size,
            deleted = deletedCount,
            localActive = existing.size,
            wanted = wantedTracks.size,
            likedNewest = likedNewest.size,
            likedOldest = likedOldest.size,
            top2026 = top.size,
        )
        return PlaylistResult(stats, wantedRows, files)
    }

    fun renderM3uForTest(root: Path, tracks: List<Track>): String = renderPlaylist(root.toAbsolutePath().normalize(), tracks)

    fun atomicWrite(path: Path, text: String) {
        val absolute = path.toAbsolutePath().normalize()
        val parent = absolute.parent ?: throw IllegalArgumentException("no parent directory for $path")
        Files.createDirectories(parent)
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        // Keep identical files untouched (stable mtime, no needless rewrite/fsync).
        if (Files.isRegularFile(absolute)) {
            val existing = runCatching { Files.readAllBytes(absolute) }.getOrNull()
            if (existing != null && existing.contentEquals(bytes)) return
        }
        val tmp = Files.createTempFile(parent, ".${absolute.fileName}.", ".tmp")
        try {
            FileChannel.open(
                tmp,
                StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING,
            ).use { ch ->
                var buf = java.nio.ByteBuffer.wrap(bytes)
                while (buf.hasRemaining()) ch.write(buf)
                ch.force(true)
            }
            runCatching {
                Files.setPosixFilePermissions(tmp, java.nio.file.attribute.PosixFilePermissions.fromString("rw-r--r--"))
            }
            try {
                Files.move(tmp, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(tmp, absolute, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            runCatching { Files.deleteIfExists(tmp) }
        }
    }
}
