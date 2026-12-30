package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Exported per-field clock for persistent exact reduction. */
data class FieldClock(
    val trackId: String,
    val field: String,
    val ts: String,
    val deviceId: String,
    val opId: String,
)

/**
 * Deterministic, exact per-field LWW reducer (`docs/protocol.md` §5).
 *
 * Keeps the winning `(ts, device_id, op_id)` stamp per scalar/field and per alias scalar, so a
 * materialized snapshot plus [fieldClocks] can resume incremental reduction without replaying the
 * whole op-log. Supports protocol v2 `album_completion` as one nullable scalar.
 */
internal data class Stamp(val ts: String, val device: String, val opId: String) : Comparable<Stamp> {
    override fun compareTo(other: Stamp): Int {
        val byTs = ts.compareTo(other.ts)
        if (byTs != 0) return byTs
        val byDevice = device.compareTo(other.device)
        if (byDevice != 0) return byDevice
        return opId.compareTo(other.opId)
    }
}

internal class Reg {
    var value: Any? = null
    var stamp: Stamp? = null
    var set: Boolean = false

    fun put(v: Any?, s: Stamp) {
        if (!set || s > stamp!!) {
            value = v
            stamp = s
            set = true
        }
    }
}

internal class AliasState {
    val scalars = HashMap<String, Reg>()
    val contexts = LinkedHashSet<String>()
}

internal class TrackState(val id: String) {
    val fields = HashMap<String, Reg>()
    val aliases = HashMap<String, AliasState>()
    val altSources = LinkedHashMap<String, JsonObject>()
    var last: Stamp? = null
}

internal sealed interface ParsedSet {
    data class Add(val fields: Map<String, Any?>) : ParsedSet
    data class Update(val fields: Map<String, Any?>) : ParsedSet
    data class Delete(val deletedAt: String?) : ParsedSet
    data object Restore : ParsedSet
}


class ReducerState {
    internal val tracks = HashMap<String, TrackState>()
    var maxSeq: Long = 0L
        private set

    fun applyAll(ops: List<StoredOp>) {
        for (op in ops) apply(op)
    }

    fun apply(op: StoredOp) {
        if (!Hlc.isValid(op.ts)) throw IllegalArgumentException("invalid stored op ts")
        require(SpotikValidation.isValidTrackId(op.trackId)) { "invalid track id" }
        require(SpotikValidation.isValidOpId(op.opId)) { "invalid op id" }
        val parsed = parseSet(op.set)
        val stamp = Stamp(op.ts, op.deviceId, op.opId)
        val state = tracks.getOrPut(op.trackId) { TrackState(op.trackId) }
        val last = state.last
        if (last == null || stamp > last) state.last = stamp
        when (parsed) {
            is ParsedSet.Add -> {
                parsed.fields.forEach { (name, value) -> applyField(state, name, value, stamp) }
                putReg(state, "deleted", false, stamp)
                putReg(state, "deleted_at", null, stamp)
            }
            is ParsedSet.Update -> parsed.fields.forEach { (name, value) -> applyField(state, name, value, stamp) }
            is ParsedSet.Delete -> {
                putReg(state, "deleted", true, stamp)
                putReg(state, "deleted_at", parsed.deletedAt ?: op.ts, stamp)
            }
            ParsedSet.Restore -> {
                putReg(state, "deleted", false, stamp)
                putReg(state, "deleted_at", null, stamp)
            }
        }
        if (op.seq > maxSeq) maxSeq = op.seq
    }

    fun snapshot(): Snapshot =
        Snapshot(seq = maxSeq, tracks = tracks.keys.sortedWith(CanonicalJson::compareUtf8).map { buildTrack(tracks.getValue(it)) })

    fun fieldClocks(): List<FieldClock> {
        val out = ArrayList<FieldClock>()
        for (state in tracks.values) {
            for ((name, reg) in state.fields) {
                if (!reg.set) continue
                val s = reg.stamp ?: continue
                out += FieldClock(state.id, name, s.ts, s.device, s.opId)
            }
            for ((uri, alias) in state.aliases) {
                for ((name, reg) in alias.scalars) {
                    if (!reg.set) continue
                    val s = reg.stamp ?: continue
                    out += FieldClock(state.id, "aliases:$uri:$name", s.ts, s.device, s.opId)
                }
            }
        }
        return out.sortedWith { a, b ->
            val byTrack = CanonicalJson.compareUtf8(a.trackId, b.trackId)
            if (byTrack != 0) byTrack else CanonicalJson.compareUtf8(a.field, b.field)
        }
    }

    fun trackById(id: String): Track? = tracks[id]?.let(::buildTrack)

    companion object {
        fun fromSnapshot(snapshot: Snapshot, clocks: List<FieldClock> = emptyList()): ReducerState {
            val state = ReducerState()
            state.maxSeq = snapshot.seq
            for (track in snapshot.tracks) {
                require(SpotikValidation.isValidTrackId(track.id)) { "invalid track id in snapshot" }
            }
            for (clock in clocks) {
                require(SpotikValidation.isValidTrackId(clock.trackId)) { "invalid track id in field clock" }
            }
            val byKey = clocks.associateBy { it.trackId to it.field }
            for (track in snapshot.tracks) state.tracks[track.id] = seed(track, byKey)
            return state
        }
    }
}

object Reducer {
    fun reduceState(ops: List<StoredOp>): ReducerState = ReducerState().also { it.applyAll(ops) }

    fun reduce(ops: List<StoredOp>): Snapshot = reduceState(ops).snapshot()

    fun stateFromSnapshot(snapshot: Snapshot, clocks: List<FieldClock> = emptyList()): ReducerState =
        ReducerState.fromSnapshot(snapshot, clocks)

    /** Approximate fallback for callers without stored per-field clocks (legacy/in-memory tests). */
    fun applyOpsToSnapshot(snapshot: Snapshot, ops: List<StoredOp>): Snapshot {
        val state = ReducerState.fromSnapshot(snapshot)
        state.applyAll(ops)
        // Keep maxSeq semantics: snapshot seq + newer ops.
        val maxSeq = maxOf(snapshot.seq, ops.maxOfOrNull { it.seq } ?: 0L)
        return state.snapshot().copy(seq = maxSeq)
    }
}

internal fun seed(track: Track, clocksByKey: Map<Pair<String, String>, FieldClock>): TrackState {
    val state = TrackState(track.id)
    val fallbackTs = track.updatedAt.ifEmpty { "0000-01-01T00:00:00.000Z" }
    val fallback = Stamp(fallbackTs, track.updatedBy, "")
    if (track.updatedAt.isNotEmpty()) state.last = fallback

    fun explicitStamp(field: String): Stamp? =
        clocksByKey[track.id to field]?.let { Stamp(it.ts, it.deviceId, it.opId) }

    fun putRaw(field: String, value: Any?, stamp: Stamp) {
        state.fields.getOrPut(field) { Reg() }.put(value, stamp)
    }

    /** Seed a field only when a real clock exists or the snapshot carries a non-default value. */
    fun put(field: String, value: Any?, default: Any? = null) {
        val explicit = explicitStamp(field)
        if (explicit != null) {
            putRaw(field, value, explicit)
        } else if (value != default) {
            putRaw(field, value, fallback)
        }
    }

    put("isrc", track.isrc)
    put("title", track.title)
    put("artists", track.artists, emptyList<String>())
    put("album", track.album)
    put("album_artist", track.albumArtist)
    put("release_date", track.releaseDate)
    put("duration_ms", track.durationMs)
    put("track_no", track.trackNo)
    put("disc_no", track.discNo)
    put("label", track.label)
    put("path", track.path)
    put("format", track.format)
    put("size_bytes", track.sizeBytes)
    put("sha256", track.sha256)
    put("source", track.source)
    put("ids", track.ids, emptyMap<String, String?>())
    put("contexts", track.contexts, emptyList<String>())
    put("top_rank", track.topRank)
    put("added_at", track.addedAt)
    put("album_completion", track.albumCompletion)
    put("artwork_url", track.artworkUrl)
    put("lyrics", track.lyrics)
    put("synced_lyrics", track.syncedLyrics)
    put("deleted", track.deleted, false)
    put("deleted_at", track.deletedAt)

    // Alt sources are a set without a per-field LWW clock in the reference reducer.
    for (obj in track.altSources) state.altSources[CanonicalJson.compact(obj)] = obj

    for (alias in track.aliases) {
        val ast = state.aliases.getOrPut(alias.spotifyUri) { AliasState() }
        fun aliasPut(name: String, value: Any?, default: Any? = null) {
            val key = "aliases:${alias.spotifyUri}:$name"
            val explicit = explicitStamp(key)
            if (explicit != null) {
                ast.scalars.getOrPut(name) { Reg() }.put(value, explicit)
            } else if (value != default) {
                ast.scalars.getOrPut(name) { Reg() }.put(value, fallback)
            }
        }
        aliasPut("spotify_track_id", alias.spotifyTrackId)
        aliasPut("title", alias.title)
        aliasPut("artists", alias.artists, emptyList<String>())
        aliasPut("album", alias.album)
        aliasPut("duration_ms", alias.durationMs)
        aliasPut("top_rank", alias.topRank)
        ast.contexts.addAll(alias.contexts)
    }
    return state
}

private fun putReg(state: TrackState, name: String, value: Any?, stamp: Stamp) {
    state.fields.getOrPut(name) { Reg() }.put(value, stamp)
}

private fun applyField(state: TrackState, name: String, value: Any?, stamp: Stamp) {
    when (name) {
        "aliases" -> {
            @Suppress("UNCHECKED_CAST")
            val aliases = value as? List<Alias> ?: return
            for (alias in aliases) {
                val aliasState = state.aliases.getOrPut(alias.spotifyUri) { AliasState() }
                alias.spotifyTrackId?.let { aliasState.scalars.getOrPut("spotify_track_id") { Reg() }.put(it, stamp) }
                alias.title?.let { aliasState.scalars.getOrPut("title") { Reg() }.put(it, stamp) }
                if (alias.artists.isNotEmpty()) {
                    aliasState.scalars.getOrPut("artists") { Reg() }.put(alias.artists, stamp)
                }
                alias.album?.let { aliasState.scalars.getOrPut("album") { Reg() }.put(it, stamp) }
                alias.durationMs?.let { aliasState.scalars.getOrPut("duration_ms") { Reg() }.put(it, stamp) }
                alias.topRank?.let { aliasState.scalars.getOrPut("top_rank") { Reg() }.put(it, stamp) }
                aliasState.contexts.addAll(alias.contexts)
            }
        }
        "alt_sources" -> {
            @Suppress("UNCHECKED_CAST")
            val sources = value as? List<JsonObject> ?: return
            for (source in sources) state.altSources[CanonicalJson.compact(source)] = source
        }
        else -> putReg(state, name, value, stamp)
    }
}

private fun buildTrack(state: TrackState): Track {
    fun reg(name: String): Reg? = state.fields[name]?.takeIf { it.set }
    fun str(name: String): String? = reg(name)?.value as? String
    fun long(name: String): Long? = reg(name)?.value as? Long
    @Suppress("UNCHECKED_CAST")
    fun strings(name: String): List<String> = (reg(name)?.value as? List<String>) ?: emptyList()
    @Suppress("UNCHECKED_CAST")
    val ids = (reg("ids")?.value as? Map<String, String?>) ?: emptyMap()

    val aliases = state.aliases.keys.sortedWith(CanonicalJson::compareUtf8).map { key ->
        val st = state.aliases.getValue(key)
        fun aliasStr(name: String): String? = st.scalars[name]?.takeIf { it.set }?.value as? String
        fun aliasLong(name: String): Long? = st.scalars[name]?.takeIf { it.set }?.value as? Long
        @Suppress("UNCHECKED_CAST")
        val artists = (st.scalars["artists"]?.takeIf { it.set }?.value as? List<String>) ?: emptyList()
        Alias(
            spotifyUri = key,
            spotifyTrackId = aliasStr("spotify_track_id"),
            title = aliasStr("title"),
            artists = artists,
            album = aliasStr("album"),
            durationMs = aliasLong("duration_ms"),
            contexts = st.contexts.sortedWith(CanonicalJson::compareUtf8),
            topRank = aliasLong("top_rank"),
        )
    }
    val altSources = state.altSources.keys.sortedWith(CanonicalJson::compareUtf8).map { state.altSources.getValue(it) }
    val last = state.last
    return Track(
        id = state.id,
        isrc = str("isrc"),
        title = str("title"),
        artists = strings("artists"),
        album = str("album"),
        albumArtist = str("album_artist"),
        releaseDate = str("release_date"),
        durationMs = long("duration_ms"),
        trackNo = long("track_no"),
        discNo = long("disc_no"),
        label = str("label"),
        path = str("path"),
        format = str("format"),
        sizeBytes = long("size_bytes"),
        sha256 = str("sha256"),
        source = reg("source")?.value as? JsonObject,
        altSources = altSources,
        ids = ids,
        contexts = strings("contexts"),
        topRank = long("top_rank"),
        addedAt = str("added_at"),
        aliases = aliases,
        albumCompletion = reg("album_completion")?.value as? AlbumCompletion,
        artworkUrl = str("artwork_url"),
        lyrics = str("lyrics"),
        syncedLyrics = str("synced_lyrics"),
        deleted = (reg("deleted")?.value as? Boolean) ?: false,
        deletedAt = str("deleted_at"),
        updatedAt = last?.ts ?: "",
        updatedBy = last?.device ?: "",
    )
}

private fun parseSet(set: JsonObject): ParsedSet {
    val keys = set.keys
    if (keys == setOf("add")) {
        val obj = set.getValue("add") as? JsonObject
            ?: throw IllegalArgumentException("add must be an object")
        return ParsedSet.Add(parseFields(obj, isAdd = true))
    }
    if (keys == setOf("update")) {
        val obj = set.getValue("update") as? JsonObject
            ?: throw IllegalArgumentException("update must be an object")
        return ParsedSet.Update(parseFields(obj, isAdd = false))
    }
    if ("deleted" in keys) {
        if (keys.any { it != "deleted" && it != "deleted_at" }) {
            throw IllegalArgumentException("unexpected key in delete set")
        }
        if ((set.getValue("deleted") as? JsonPrimitive)?.content != "true") {
            throw IllegalArgumentException("deleted must be true")
        }
        val at = set["deleted_at"]?.takeUnless { it is JsonNull }?.let { (it as JsonPrimitive).content }
        return ParsedSet.Delete(at)
    }
    if (keys == setOf("restore")) {
        if ((set.getValue("restore") as? JsonPrimitive)?.content != "true") {
            throw IllegalArgumentException("restore must be true")
        }
        return ParsedSet.Restore
    }
    throw IllegalArgumentException("set must contain exactly one of add, update, deleted, restore")
}

private fun parseFields(obj: JsonObject, isAdd: Boolean): Map<String, Any?> {
    if (obj.isEmpty()) throw IllegalArgumentException("add/update must not be empty")
    val fields = LinkedHashMap<String, Any?>()
    for ((name, element) in obj) fields[name] = parseField(name, element)
    if (isAdd && ((fields["title"] as? String).isNullOrEmpty())) {
        throw IllegalArgumentException("add requires non-empty title")
    }
    return fields
}

private fun parseField(name: String, element: JsonElement): Any? = when (name) {
    "isrc", "title", "path", "format", "sha256", "added_at" -> requireString(element, name, allowNull = false)
    "album", "album_artist", "label", "release_date" -> if (element is JsonNull) "" else requireString(element, name, allowNull = false)
    "artwork_url", "lyrics", "synced_lyrics" -> if (element is JsonNull) null else requireString(element, name, allowNull = false)
    "artists" -> parseStringList(element, sortUnique = false)
    "contexts" -> parseStringList(element, sortUnique = true)
    "duration_ms", "track_no", "disc_no", "size_bytes" -> requireLong(element, name, allowNull = false)
    "top_rank" -> if (element is JsonNull) null else requireLong(element, name, allowNull = false)
    "source" -> element as? JsonObject ?: throw IllegalArgumentException("source must be an object")
    "ids" -> parseIds(element)
    "aliases" -> parseAliases(element)
    "alt_sources" -> parseAltSources(element)
    "album_completion" -> parseAlbumCompletion(element)
    else -> throw IllegalArgumentException("unknown field $name")
}

private fun parseAlbumCompletion(element: JsonElement): AlbumCompletion? {
    if (element is JsonNull) return null
    val obj = element as? JsonObject ?: throw IllegalArgumentException("album_completion must be an object or null")
    val required = setOf("album", "album_artist", "complete", "expected_total", "expected_track_ids")
    val extra = obj.keys - required
    val missing = required - obj.keys
    if (missing.isNotEmpty()) throw IllegalArgumentException("album_completion: missing field ${missing.first()}")
    if (extra.isNotEmpty()) throw IllegalArgumentException("album_completion: unknown field ${extra.first()}")
    val album = requireString(obj.getValue("album"), "album", false)!!
    if (album.isEmpty()) throw IllegalArgumentException("album_completion: album must not be empty")
    val albumArtist = requireString(obj.getValue("album_artist"), "album_artist", true)?.also {
        if (it.isEmpty()) throw IllegalArgumentException("album_completion: album_artist must not be empty")
    }
    val complete = (obj.getValue("complete") as? JsonPrimitive)?.let {
        if (it.isString) throw IllegalArgumentException("album_completion: complete must be boolean")
        it.content.toBooleanStrictOrNull()
    } ?: throw IllegalArgumentException("album_completion: complete must be boolean")
    val total = (obj.getValue("expected_total") as? JsonPrimitive)?.let {
        if (it.isString) throw IllegalArgumentException("album_completion: expected_total must be integer")
        it.content.toIntOrNull()
    } ?: throw IllegalArgumentException("album_completion: expected_total must be integer")
    if (total !in 1..500) throw IllegalArgumentException("album_completion: expected_total out of range")
    val idsRaw = obj.getValue("expected_track_ids") as? JsonArray
        ?: throw IllegalArgumentException("album_completion: expected_track_ids must be array")
    val ids = idsRaw.map { item ->
        val p = item as? JsonPrimitive
        if (p == null || p is JsonNull || !p.isString) throw IllegalArgumentException("album_completion: expected_track_ids must be strings")
        p.content
    }.sortedWith(CanonicalJson::compareUtf8).distinct()
    if (ids.any { !Regex("^trk_[A-Za-z0-9_-]{1,64}$").matches(it) }) {
        throw IllegalArgumentException("album_completion: invalid track id")
    }
    if (ids.size != total) throw IllegalArgumentException("album_completion: expected_total (${total}) != unique expected_track_ids (${ids.size})")
    return AlbumCompletion(album, albumArtist, complete, total, ids)
}

private fun requireString(element: JsonElement, name: String, allowNull: Boolean): String? {
    if (element is JsonNull) {
        if (allowNull) return null
        throw IllegalArgumentException("$name must not be null")
    }
    val primitive = element as? JsonPrimitive ?: throw IllegalArgumentException("$name must be a string")
    if (!primitive.isString) throw IllegalArgumentException("$name must be a string")
    return primitive.content
}

private fun requireLong(element: JsonElement, name: String, allowNull: Boolean): Long? {
    if (element is JsonNull) {
        if (allowNull) return null
        throw IllegalArgumentException("$name must not be null")
    }
    val primitive = element as? JsonPrimitive ?: throw IllegalArgumentException("$name must be an integer")
    if (primitive.isString) throw IllegalArgumentException("$name must be an integer")
    return primitive.content.toLongOrNull() ?: throw IllegalArgumentException("$name must be an integer")
}

private fun parseStringList(element: JsonElement, sortUnique: Boolean): List<String> {
    val array = element as? JsonArray ?: throw IllegalArgumentException("expected array of strings")
    val list = array.map { item ->
        val p = item as? JsonPrimitive ?: throw IllegalArgumentException("expected string")
        if (p is JsonNull || !p.isString) throw IllegalArgumentException("expected string")
        p.content
    }
    return if (sortUnique) list.sortedWith(CanonicalJson::compareUtf8).distinct() else list
}

private fun parseIds(element: JsonElement): Map<String, String?> {
    val obj = element as? JsonObject ?: throw IllegalArgumentException("ids must be an object")
    val result = LinkedHashMap<String, String?>()
    for ((key, value) in obj) {
        result[key] = when (value) {
            is JsonNull -> null
            is JsonPrimitive -> if (value.isString) value.content else throw IllegalArgumentException("ids value must be string")
            else -> throw IllegalArgumentException("ids value must be string")
        }
    }
    return result
}

private fun parseAltSources(element: JsonElement): List<JsonObject> {
    val array = element as? JsonArray ?: throw IllegalArgumentException("alt_sources must be an array")
    val objects = array.map { it as? JsonObject ?: throw IllegalArgumentException("recipe must be an object") }
    return CanonicalJson.canonicalRecipeList(objects)
}

private fun parseAliases(element: JsonElement): List<Alias> {
    val array = element as? JsonArray ?: throw IllegalArgumentException("aliases must be an array")
    val merged = LinkedHashMap<String, Alias>()
    for (item in array) {
        val obj = item as? JsonObject ?: throw IllegalArgumentException("alias must be an object")
        val alias = parseAlias(obj)
        val existing = merged[alias.spotifyUri]
        merged[alias.spotifyUri] = if (existing == null) alias else mergeAlias(existing, alias)
    }
    return merged.keys.sortedWith(CanonicalJson::compareUtf8).map { merged.getValue(it) }
}

private fun parseAlias(obj: JsonObject): Alias {
    val uri = requireString(obj["spotify_uri"] ?: throw IllegalArgumentException("alias requires spotify_uri"), "spotify_uri", false)!!
    fun optString(key: String): String? {
        val element = obj[key] ?: return null
        if (element is JsonNull) return null
        return requireString(element, key, allowNull = true)
    }
    val artists = obj["artists"]?.takeUnless { it is JsonNull }?.let { parseStringList(it, false) } ?: emptyList()
    val contexts = obj["contexts"]?.takeUnless { it is JsonNull }?.let { parseStringList(it, true) } ?: emptyList()
    val duration = obj["duration_ms"]?.takeUnless { it is JsonNull }?.let { requireLong(it, "duration_ms", false) }
    val topRank = obj["top_rank"]?.takeUnless { it is JsonNull }?.let { requireLong(it, "top_rank", false) }
    return Alias(
        spotifyUri = uri,
        spotifyTrackId = optString("spotify_track_id"),
        title = optString("title"),
        artists = artists,
        album = optString("album"),
        durationMs = duration,
        contexts = contexts,
        topRank = topRank,
    )
}

private fun mergeAlias(dst: Alias, src: Alias): Alias = Alias(
    spotifyUri = dst.spotifyUri,
    spotifyTrackId = src.spotifyTrackId ?: dst.spotifyTrackId,
    title = src.title ?: dst.title,
    artists = if (src.artists.isNotEmpty()) src.artists else dst.artists,
    album = src.album ?: dst.album,
    durationMs = src.durationMs ?: dst.durationMs,
    contexts = (dst.contexts + src.contexts).sortedWith(CanonicalJson::compareUtf8).distinct(),
    topRank = src.topRank ?: dst.topRank,
)
