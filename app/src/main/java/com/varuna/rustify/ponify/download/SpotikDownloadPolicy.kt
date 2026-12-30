package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.Track
import java.util.Locale
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed interface SpotikExpectedContract {
    data class Strict(val sha256: String?, val sizeBytes: Long?) : SpotikExpectedContract
    data object RejectFormat : SpotikExpectedContract
    data object None : SpotikExpectedContract
}

/** Pure lossy/lossless, recipe and sha256/size policy shared by resolver, verifier and worker. */
object SpotikDownloadPolicy {
    private val LOSSLESS_CODECS = setOf(
        "flac", "alac", "wav", "wave", "aiff", "aif", "ape", "wv", "wavpack",
    )
    private val LOSSY_CODECS = setOf("opus", "mp3", "aac", "m4a", "vorbis", "ogg")
    private val NEGATIVE_QUALITY = Regex("""(^|[_-])-\s*\d""")
    private val HEX40 = Regex("""^[0-9a-f]{40}$""")
    private val YTSEARCH = Regex("""^ytsearch(\d+)?:.+""", RegexOption.IGNORE_CASE)

    fun isLosslessFormat(format: String?): Boolean =
        SpotikDigest.isLosslessFormat(format)

    /** Parses the codec part of quality like `fetcher`'s `parseQuality`. */
    fun parseQualityCodec(raw: String?): String? {
        val q = raw?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (q.isEmpty() || isNegativeQuality(raw)) return null
        if (q.toIntOrNull() != null || (q.endsWith("k") && q.dropLast(1).toIntOrNull() != null)) return null
        val first = q.split('_', '-', ' ').firstOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        return first.takeIf { it in LOSSLESS_CODECS || it in LOSSY_CODECS }
    }

    fun isNegativeQuality(raw: String?): Boolean {
        val t = raw?.trim() ?: return false
        return t.startsWith("-") || NEGATIVE_QUALITY.containsMatchIn(t)
    }

    fun recipePromisesLossless(quality: String?): Boolean =
        parseQualityCodec(quality)?.let { it in LOSSLESS_CODECS } == true

    fun isRecipeLossless(track: Track, recipe: RecipeDto): Boolean {
        val r = recipe.normalize()
        if (r.type == "youtube") return false
        if (recipePromisesLossless(r.quality)) return true
        if (parseQualityCodec(r.quality) != null) return false
        val pathHint = r.url?.substringBefore('?')?.substringBefore('#')
            ?: r.files?.firstOrNull()
        val ext = pathHint?.substringAfterLast('.', "")
            ?.trim()?.lowercase(Locale.ROOT)
        if (!ext.isNullOrEmpty()) {
            if (ext in LOSSLESS_CODECS) return true
            if (ext in LOSSY_CODECS) return false
        }
        return expectsLossless(track)
    }

    fun isLossyFormat(format: String?): Boolean {
        val f = format?.trim()?.lowercase(Locale.ROOT)?.removePrefix(".") ?: return true
        return f !in LOSSLESS_CODECS
    }

    private fun normalizeFormatToken(raw: String?): String? {
        val token = raw?.trim()?.lowercase(Locale.ROOT)?.removePrefix(".")?.takeIf { it.isNotEmpty() }
            ?: return null
        return when (token) {
            "wv" -> "wavpack"
            "wave" -> "wav"
            "aif" -> "aiff"
            "oga" -> "ogg"
            "mp4" -> "m4a"
            else -> token
        }
    }

    fun formatMatches(expected: String?, actualFormat: String, actualCodec: String? = null): Boolean {
        val e = normalizeFormatToken(expected) ?: return true
        val actual = normalizeFormatToken(actualFormat) ?: ""
        val codec = normalizeFormatToken(actualCodec)
        return when (e) {
            "flac" -> actual == "flac"
            "mp3" -> actual == "mp3"
            "opus" -> actual == "opus" || codec == "opus"
            "aac" -> actual == "aac" || codec == "aac" || actual == "m4a"
            "m4a" -> codec == "aac" || codec == "alac" ||
                actual == "aac" || actual == "alac" || actual == "m4a"
            "vorbis" -> codec == "vorbis" || actual == "vorbis" || actual == "ogg"
            "ogg" -> codec == "vorbis" || codec == "opus" ||
                actual == "vorbis" || actual == "opus" || actual == "ogg"
            "wav" -> actual == "wav"
            "alac" -> actual == "alac" || actual == "m4a" || codec == "alac"
            "aiff" -> actual == "aiff"
            "wavpack" -> actual == "wavpack" || codec == "wavpack" || codec == "wv"
            "wma" -> actual == "wma"
            else -> e == actual || e == codec
        }
    }

    fun sourceQuality(track: Track): String? =
        (track.source?.get("quality") as? JsonPrimitive)?.contentOrNull

    fun sourcePromisesLossless(track: Track): Boolean =
        recipePromisesLossless(sourceQuality(track))

    /** True when the manifest promises lossless: lossless format or empty format + lossless source quality. */
    fun expectsLossless(track: Track): Boolean {
        if (isLosslessFormat(track.format)) return true
        return track.format.isNullOrBlank() && sourcePromisesLossless(track)
    }

    /**
     * Checks that can reject a recipe before any network request. Returns a manual reason code or null.
     */
    fun checkBeforeDownload(
        track: Track,
        recipe: RecipeDto,
        allowInsecureLocalHttp: Boolean,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.LOSSLESS_ONLY,
    ): String? {
        val r = recipe.normalize()
        if (isNegativeQuality(r.quality)) return "manual_required"
        return when (r.type) {
            "http", "youtube", "torrent" -> {
                if (r.type == "youtube") {
                    val url = r.url.orEmpty()
                    if (url.isNotEmpty() && url.startsWith("ytsearch", ignoreCase = true)) {
                        if (!YTSEARCH.matches(url)) return "manual_required"
                    } else if (url.isNotEmpty()) {
                        val http = url.toHttpUrlOrNull() ?: return "manual_required"
                        val host = http.host.lowercase(Locale.ROOT)
                        if (host != "youtu.be" && host != "youtube.com" && !host.endsWith(".youtube.com")) {
                            return "manual_required"
                        }
                        if (http.username.isNotEmpty() || http.password.isNotEmpty()) return "manual_required"
                        when (http.scheme.lowercase(Locale.ROOT)) {
                            "https" -> Unit
                            "http" -> return "insecure_http_recipe"
                            else -> return "manual_required"
                        }
                        val queryVideo = http.queryParameter("v")
                        if (queryVideo != null && !RecipeDto.VIDEO_ID_REGEX.matches(queryVideo)) {
                            return "manual_required"
                        }
                        val urlVideoId = youtubeIdFromUrl(http)
                        if (urlVideoId != null) {
                            if (!RecipeDto.VIDEO_ID_REGEX.matches(urlVideoId)) return "manual_required"
                        } else {
                            val explicitId = r.videoId
                            if (explicitId.isNullOrBlank() || !RecipeDto.VIDEO_ID_REGEX.matches(explicitId)) {
                                return "manual_required"
                            }
                        }
                    }
                    r.videoId?.let { if (!RecipeDto.VIDEO_ID_REGEX.matches(it)) return "manual_required" }
                    if (url.isBlank() && r.videoId.isNullOrBlank() && r.query.isNullOrBlank()) {
                        return "manual_required"
                    }
                    if (quality == PonifyDownloadQuality.LOSSLESS_ONLY) {
                        if (isLosslessFormat(track.format)) return "lossy_refused_lossless"
                        if (recipePromisesLossless(r.quality)) return "lossy_refused_lossless"
                    }
                    null
                } else if (r.type == "torrent") {
                    r.infohash?.let { if (!HEX40.matches(it)) return "manual_required" }
                    val magnet = r.magnet
                    if (magnet != null && RecipeDto.sanitizeMagnet(magnet) == null) return "manual_required"
                    val url = r.url
                    if (url != null) {
                        if (url.startsWith("magnet:", ignoreCase = true)) {
                            if (RecipeDto.sanitizeMagnet(url) == null) return "manual_required"
                        } else {
                            val http = url.toHttpUrlOrNull() ?: return "manual_required"
                            if (http.username.isNotEmpty() || http.password.isNotEmpty()) return "manual_required"
                            when (http.scheme.lowercase(Locale.ROOT)) {
                                "https" -> Unit
                                "http" -> if (!(allowInsecureLocalHttp && SpotikUrlSafety.isLocalHost(url))) {
                                    return "insecure_http_recipe"
                                }
                                else -> return "manual_required"
                            }
                        }
                    }
                    val hasSource = !r.infohash.isNullOrBlank() || magnet != null || !url.isNullOrBlank()
                    if (!hasSource) return "manual_required"
                    null
                } else {
                    val url = r.url ?: return "manual_required"
                    val http = url.toHttpUrlOrNull() ?: return "manual_required"
                    if (http.username.isNotEmpty() || http.password.isNotEmpty()) return "manual_required"
                    when (http.scheme.lowercase(Locale.ROOT)) {
                        "https" -> null
                        "http" -> if (allowInsecureLocalHttp && SpotikUrlSafety.isLocalHost(url)) null
                        else "insecure_http_recipe"
                        else -> "manual_required"
                    }
                }
            }
            else -> "manual_required"
        }
    }

    private fun youtubeIdFromUrl(http: HttpUrl): String? {
        val host = http.host.lowercase(Locale.ROOT)
        val segments = http.pathSegments
        return if (host == "youtu.be") {
            segments.firstOrNull()?.takeIf { it.isNotEmpty() }
        } else {
            http.queryParameter("v") ?: when (segments.firstOrNull()?.lowercase(Locale.ROOT)) {
                "shorts", "embed", "v", "live" -> segments.getOrNull(1)?.takeIf { it.isNotEmpty() }
                else -> null
            }
        }
    }

    /**
     * Policy after audio verification and before MediaStore publication.
     */
    fun checkAfterVerify(
        track: Track,
        recipe: RecipeDto,
        actualFormat: String,
        actualCodec: String?,
        actualLossy: Boolean,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.LOSSLESS_ONLY,
    ): String? {
        val r = recipe.normalize()
        val lossy = actualLossy || r.type == "youtube"
        val effectiveQuality = quality.resolveEffective()
        if (effectiveQuality == PonifyDownloadQuality.LOSSLESS_ONLY) {
            if (r.type == "youtube" && recipePromisesLossless(r.quality) && lossy) return "lossy_refused_lossless"
            if (expectsLossless(track) && lossy) return "lossy_refused_lossless"
        }
        val expectedFormat = track.format?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (expectedFormat.isNotEmpty() && isLosslessFormat(expectedFormat)) {
            if (!lossy && !formatMatches(expectedFormat, actualFormat, actualCodec)) return "format_mismatch"
        } else if (expectedFormat.isNotEmpty() && isLossyFormat(expectedFormat)) {
            if (!formatMatches(expectedFormat, actualFormat, actualCodec)) return "format_mismatch"
        }
        return null
    }

    /**
     * Strict sha256/size contract:
     * (a) lossless contract with matching format uses track.sha256/size_bytes;
     * (b) empty track.format with non-empty track.sha256/size_bytes uses them;
     * (c) runtime pinned recipe always uses its pinned values.
     */
    fun expectedContract(
        track: Track,
        pinned: PinnedRecipe?,
        resultFormat: String,
        resultCodec: String? = null,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.LOSSLESS_ONLY,
    ): SpotikExpectedContract {
        if (pinned != null && (pinned.pinnedSha256 != null || pinned.pinnedSizeBytes != null)) {
            return SpotikExpectedContract.Strict(pinned.pinnedSha256, pinned.pinnedSizeBytes)
        }
        val trackFormat = track.format?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (isLosslessFormat(trackFormat)) {
            if (!formatMatches(trackFormat, resultFormat, resultCodec)) {
                return if (quality.resolveEffective() != PonifyDownloadQuality.LOSSLESS_ONLY &&
                    isLossyFormat(resultFormat)
                ) {
                    SpotikExpectedContract.None
                } else {
                    SpotikExpectedContract.RejectFormat
                }
            }
            return strictOrNone(track.sha256, track.sizeBytes)
        }
        if (trackFormat.isEmpty()) {
            return strictOrNone(track.sha256, track.sizeBytes)
        }
        return SpotikExpectedContract.None
    }

    private fun strictOrNone(sha256: String?, sizeBytes: Long?): SpotikExpectedContract {
        val sha = sha256?.trim()?.takeIf { it.isNotEmpty() }
        val size = sizeBytes?.takeIf { it > 0L }
        return if (sha == null && size == null) SpotikExpectedContract.None
        else SpotikExpectedContract.Strict(sha, size)
    }
}
