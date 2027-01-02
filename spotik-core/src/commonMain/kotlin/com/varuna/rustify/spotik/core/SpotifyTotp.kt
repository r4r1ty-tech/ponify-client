package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal const val SPOTIFY_OPEN_BASE_URL = "https://open.spotify.com"
internal const val SPOTIFY_NUANCE_GIST_URL = "https://api.github.com/gists/22ed9c6ba463899e933427f7de1f0eef"
internal const val SPOTIFY_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

/** Access token minted by Spotify's web-player `/api/token` endpoint from an `sp_dc` cookie. */
data class SpotifyTokenInfo(
    val accessToken: String,
    val clientId: String,
    val expiresAtMs: Long,
) {
    override fun toString(): String =
        "SpotifyTokenInfo(accessToken=[REDACTED], clientId=$clientId, expiresAtMs=$expiresAtMs)"
}

/** Secret material and version extracted from the web-player JS bundle (or gist fallback). */
data class SpotifyTotpNuance(
    val version: Int,
    val secretBytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpotifyTotpNuance) return false
        return version == other.version && secretBytes.contentEquals(other.secretBytes)
    }

    override fun hashCode(): Int = 31 * version + secretBytes.contentHashCode()

    override fun toString(): String = "SpotifyTotpNuance(version=$version, secretBytes=[REDACTED])"
}

/**
 * Pure Kotlin multiplatform RFC 6238 TOTP (HMAC-SHA1) and Spotify web-player secret decoder.
 * Zero JVM-only dependencies so it runs identically on Android, Desktop, iOS, and Wasm.
 */
object SpotifyTotp {
    private val scriptSrcRegex = Regex("""src=["']([^"']*web-player/web-player\.[^"']+\.js)["']""")
    private val singleQuoteSecretRegex = Regex("""\{secret:'((?:\\.|[^'\\])*)',version:(\d+)\}""")
    private val doubleQuoteSecretRegex = Regex("""\{secret:"((?:\\.|[^"\\])*)",version:(\d+)\}""")
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** Pure SHA-1 (FIPS 180-4) digest returning 20 bytes. */
    fun sha1(input: ByteArray): ByteArray {
        val totalBits = input.size.toLong() * 8L
        val padRemainder = (input.size + 1) % 64
        val zeroBytes = if (padRemainder <= 56) 56 - padRemainder else 64 - padRemainder + 56
        val padded = ByteArray(input.size + 1 + zeroBytes + 8)
        input.copyInto(padded)
        padded[input.size] = 0x80.toByte()

        val lenOffset = padded.size - 8
        for (i in 0 until 8) {
            padded[lenOffset + i] = ((totalBits ushr (56 - i * 8)) and 0xFFL).toByte()
        }

        var h0 = 0x67452301
        var h1 = 0xEFCDAB89.toInt()
        var h2 = 0x98BADCFE.toInt()
        var h3 = 0x10325476
        var h4 = 0xC3D2E1F0.toInt()

        val w = IntArray(80)
        var offset = 0
        while (offset < padded.size) {
            for (i in 0 until 16) {
                val base = offset + i * 4
                w[i] = ((padded[base].toInt() and 0xFF) shl 24) or
                    ((padded[base + 1].toInt() and 0xFF) shl 16) or
                    ((padded[base + 2].toInt() and 0xFF) shl 8) or
                    (padded[base + 3].toInt() and 0xFF)
            }
            for (i in 16 until 80) {
                w[i] = (w[i - 3] xor w[i - 8] xor w[i - 14] xor w[i - 16]).rotateLeft(1)
            }

            var a = h0
            var b = h1
            var c = h2
            var d = h3
            var e = h4

            for (i in 0 until 80) {
                val f: Int
                val k: Int
                when {
                    i < 20 -> {
                        f = (b and c) or (b.inv() and d)
                        k = 0x5A827999
                    }
                    i < 40 -> {
                        f = b xor c xor d
                        k = 0x6ED9EBA1
                    }
                    i < 60 -> {
                        f = (b and c) or (b and d) or (c and d)
                        k = 0x8F1BBCDC.toInt()
                    }
                    else -> {
                        f = b xor c xor d
                        k = 0xCA62C1D6.toInt()
                    }
                }
                val temp = a.rotateLeft(5) + f + e + k + w[i]
                e = d
                d = c
                c = b.rotateLeft(30)
                b = a
                a = temp
            }

            h0 += a
            h1 += b
            h2 += c
            h3 += d
            h4 += e
            offset += 64
        }

        val out = ByteArray(20)
        writeIntBe(out, 0, h0)
        writeIntBe(out, 4, h1)
        writeIntBe(out, 8, h2)
        writeIntBe(out, 12, h3)
        writeIntBe(out, 16, h4)
        return out
    }

    /** Pure RFC 2104 HMAC-SHA1 returning 20 bytes. */
    fun hmacSha1(key: ByteArray, message: ByteArray): ByteArray {
        val blockSize = 64
        val normalizedKey = if (key.size > blockSize) sha1(key) else key
        val kPad = ByteArray(blockSize)
        normalizedKey.copyInto(kPad)

        val inner = ByteArray(blockSize + message.size)
        val outer = ByteArray(blockSize + 20)
        for (i in 0 until blockSize) {
            val kb = kPad[i].toInt() and 0xFF
            inner[i] = (kb xor 0x36).toByte()
            outer[i] = (kb xor 0x5C).toByte()
        }
        message.copyInto(inner, destinationOffset = blockSize)
        val innerHash = sha1(inner)
        innerHash.copyInto(outer, destinationOffset = blockSize)
        return sha1(outer)
    }

    /** RFC 6238 TOTP generator (HMAC-SHA1, default 6 digits, 30s period). */
    fun generate(
        secret: ByteArray,
        timestampSeconds: Long,
        periodSeconds: Long = 30L,
        digits: Int = 6,
    ): String {
        require(periodSeconds > 0L) { "periodSeconds must be positive" }
        require(digits in 1..10) { "digits must be in 1..10" }
        val counter = if (timestampSeconds >= 0L) {
            timestampSeconds / periodSeconds
        } else {
            (timestampSeconds - periodSeconds + 1L) / periodSeconds
        }
        val counterBytes = ByteArray(8)
        for (i in 0 until 8) {
            counterBytes[i] = ((counter ushr (56 - i * 8)) and 0xFFL).toByte()
        }
        val mac = hmacSha1(secret, counterBytes)
        val offset = mac[mac.size - 1].toInt() and 0x0F
        val binary = ((mac[offset].toInt() and 0x7F) shl 24) or
            ((mac[offset + 1].toInt() and 0xFF) shl 16) or
            ((mac[offset + 2].toInt() and 0xFF) shl 8) or
            (mac[offset + 3].toInt() and 0xFF)

        var modulus = 1L
        repeat(digits) { modulus *= 10L }
        val code = (binary.toLong() % modulus).toString()
        return code.padStart(digits, '0')
    }

    /** RFC 4648 Base32 decoder (case-insensitive, ignores `=` padding and whitespace). */
    fun base32Decode(encoded: String): ByteArray {
        val out = ArrayList<Byte>((encoded.length * 5) / 8 + 1)
        var buffer = 0
        var bitsLeft = 0
        for (raw in encoded) {
            if (raw == '=' || raw.isWhitespace()) continue
            val idx = BASE32_ALPHABET.indexOf(raw.uppercaseChar())
            if (idx < 0) continue
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out += ((buffer ushr bitsLeft) and 0xFF).toByte()
            }
        }
        return out.toByteArray()
    }

    /** Finds the main `web-player/web-player.*.js` script URL inside `open.spotify.com` HTML. */
    fun extractWebPlayerScriptUrl(html: String, baseUrl: String = SPOTIFY_OPEN_BASE_URL): String? {
        val raw = scriptSrcRegex.find(html)?.groupValues?.getOrNull(1)?.trim() ?: return null
        if (raw.isEmpty()) return null
        val resolved = when {
            raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true) -> raw
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> "${baseUrl.trimEnd('/')}$raw"
            else -> "${baseUrl.trimEnd('/')}/$raw"
        }
        return validateScriptUrl(resolved, baseUrl)
    }

    /**
     * Reads `[{secret:'…',version:N},…]` from the web-player bundle, selects the highest version,
     * unescapes JS string escapes, XOR-decodes each code point with `(i % 33 + 9)`, concatenates
     * the decimal numbers, and returns the UTF-8 bytes of that decimal string.
     */
    fun extractTotpNuance(js: String): SpotifyTotpNuance? {
        var best: SpotifyTotpNuance? = null
        for (regex in listOf(singleQuoteSecretRegex, doubleQuoteSecretRegex)) {
            for (match in regex.findAll(js)) {
                val version = match.groupValues[2].toIntOrNull() ?: continue
                if (best != null && best.version >= version) continue
                val unescaped = jsUnescape(match.groupValues[1])
                val decodedDigits = StringBuilder(unescaped.length * 3)
                var charIndex = 0
                var i = 0
                while (i < unescaped.length) {
                    val ch = unescaped[i]
                    val codePoint: Int
                    if (ch.isHighSurrogate() && i + 1 < unescaped.length && unescaped[i + 1].isLowSurrogate()) {
                        codePoint = 0x10000 +
                            ((ch.code - 0xD800) shl 10) +
                            (unescaped[i + 1].code - 0xDC00)
                        i += 2
                    } else {
                        codePoint = ch.code
                        i += 1
                    }
                    decodedDigits.append(codePoint xor (charIndex % 33 + 9))
                    charIndex += 1
                }
                val secretBytes = decodedDigits.toString().encodeToByteArray()
                if (secretBytes.isNotEmpty()) {
                    best = SpotifyTotpNuance(version = version, secretBytes = secretBytes)
                }
            }
        }
        return best
    }

    private fun jsUnescape(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch != '\\' || i + 1 >= s.length) {
                out.append(ch)
                i += 1
                continue
            }
            val next = s[i + 1]
            when (next) {
                'n' -> {
                    out.append('\n')
                    i += 2
                }
                't' -> {
                    out.append('\t')
                    i += 2
                }
                'r' -> {
                    out.append('\r')
                    i += 2
                }
                '0' -> {
                    out.append('\u0000')
                    i += 2
                }
                'x' -> {
                    val hex = s.substring(i + 2, (i + 4).coerceAtMost(s.length))
                    val code = hex.toIntOrNull(16)
                    if (hex.length == 2 && code != null) {
                        out.append(code.toChar())
                        i += 4
                    } else {
                        out.append(next)
                        i += 2
                    }
                }
                'u' -> {
                    val hex = s.substring(i + 2, (i + 6).coerceAtMost(s.length))
                    val code = hex.toIntOrNull(16)
                    if (hex.length == 4 && code != null) {
                        out.append(code.toChar())
                        i += 6
                    } else {
                        out.append(next)
                        i += 2
                    }
                }
                else -> {
                    out.append(next)
                    i += 2
                }
            }
        }
        return out.toString()
    }

    private fun validateScriptUrl(candidate: String, baseUrl: String): String? {
        val parsed = runCatching { Url(candidate) }.getOrNull() ?: return null
        val base = runCatching { Url(baseUrl) }.getOrNull()
        val scheme = parsed.protocol.name.lowercase()
        val host = parsed.host.lowercase()
        if (host.isBlank()) return null
        if (!parsed.user.isNullOrEmpty() || !parsed.password.isNullOrEmpty()) return null
        val matchesBase = base != null &&
            scheme == base.protocol.name.lowercase() &&
            host == base.host.lowercase() &&
            parsed.port == base.port
        if (matchesBase) return candidate
        if (scheme != "https") return null
        val allowedHost = host == "open.spotify.com" ||
            host == "open.spotifycdn.com" ||
            host == "spotifycdn.com" ||
            host.endsWith(".spotifycdn.com") ||
            host.endsWith(".scdn.co")
        return candidate.takeIf { allowedHost }
    }

    private fun writeIntBe(dest: ByteArray, offset: Int, value: Int) {
        dest[offset] = ((value ushr 24) and 0xFF).toByte()
        dest[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        dest[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        dest[offset + 3] = (value and 0xFF).toByte()
    }
}

/**
 * Exchanges a Spotify `sp_dc` cookie for a short-lived web-player `accessToken`:
 * 1. Fetches the TOTP secret from `open.spotify.com`'s web-player JS bundle (falling back to the
 *    GitHub gist `nuances.json`).
 * 2. Fetches `GET /api/server-time`.
 * 3. Generates `totp` (local clock) and `totpServer` (`serverTime * 1000` ms / 1000s).
 * 4. Calls `GET /api/token?reason=transport&productType=web-player&...`.
 */
suspend fun exchangeSpDcForAccessToken(
    client: HttpClient,
    spDc: String,
    tokenBaseUrl: String = SPOTIFY_OPEN_BASE_URL,
    gistUrl: String = SPOTIFY_NUANCE_GIST_URL,
    nowMs: () -> Long = ::spotikNowMs,
): SpotifyTokenInfo {
    SpotikLog.registerSecret(spDc)
    val cleanSpDc = spDc.trim().removePrefix("sp_dc=").trimEnd(';').trim()
    SpotikLog.registerSecret(cleanSpDc)
    if (cleanSpDc.isEmpty()) {
        throw ExternalImportException("auth_expired", "Spotify session cookie sp_dc is missing")
    }

    val base = tokenBaseUrl.trimEnd('/')
    val nuance = fetchTotpNuance(client, base, gistUrl)
        ?: throw ExternalImportException("auth_expired", "Unable to obtain Spotify TOTP secret")

    val serverTimeSec = try {
        val resp = client.get("$base/api/server-time") {
            header(HttpHeaders.UserAgent, SPOTIFY_CHROME_UA)
            header(HttpHeaders.Accept, "application/json")
        }
        if (resp.status.value !in 200..299) {
            throw ExternalImportException("auth_expired", "Spotify server-time returned HTTP ${resp.status.value}")
        }
        val obj = SpotikJson.parseToJsonElement(resp.bodyAsText()).jsonObject
        val rawTime = obj["serverTime"]?.jsonPrimitive?.longOrNull
            ?: throw ExternalImportException("auth_expired", "Spotify server-time missing serverTime field")
        // Normalize in case an endpoint ever returns milliseconds directly.
        if (rawTime > 10_000_000_000L) rawTime / 1000L else rawTime
    } catch (e: CancellationException) {
        throw e
    } catch (e: ExternalImportException) {
        throw e
    } catch (e: Exception) {
        throw ExternalImportException("auth_expired", "Failed to fetch Spotify server time", cause = e)
    }

    val localSeconds = nowMs() / 1000L
    val serverTimeMs = serverTimeSec * 1000L
    val totpLocal = SpotifyTotp.generate(nuance.secretBytes, localSeconds)
    val totpServer = SpotifyTotp.generate(nuance.secretBytes, serverTimeMs / 1000L)

    val tokenUrl = "$base/api/token?reason=transport&productType=web-player" +
        "&totp=$totpLocal&totpServer=$totpServer&totpVer=${nuance.version}"

    val response = try {
        client.get(tokenUrl) {
            header("App-Platform", "WebPlayer")
            header(HttpHeaders.Cookie, "sp_dc=$cleanSpDc;")
            header(HttpHeaders.UserAgent, SPOTIFY_CHROME_UA)
            header(HttpHeaders.Accept, "application/json")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw ExternalImportException("auth_expired", "Failed to exchange Spotify session", cause = e)
    }

    if (response.status.value !in 200..299) {
        throw ExternalImportException(
            code = "auth_expired",
            message = "Spotify token exchange failed with HTTP ${response.status.value}",
            recoverableHint = "Войдите в Spotify заново.",
        )
    }

    val payload = runCatching {
        SpotikJson.parseToJsonElement(response.bodyAsText()).jsonObject
    }.getOrElse { e ->
        throw ExternalImportException("auth_expired", "Invalid Spotify token response", cause = e)
    }

    val isAnonymous = payload["isAnonymous"]?.jsonPrimitive?.booleanOrNull == true
    val accessToken = payload["accessToken"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (isAnonymous || accessToken.isEmpty()) {
        throw ExternalImportException(
            code = "auth_expired",
            message = "Spotify returned an anonymous or empty access token",
            recoverableHint = "Сессия Spotify истекла — войдите заново.",
        )
    }
    SpotikLog.registerSecret(accessToken)
    val clientId = payload["clientId"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val expiresAtMs = payload["accessTokenExpirationTimestampMs"]?.jsonPrimitive?.longOrNull ?: 0L
    return SpotifyTokenInfo(
        accessToken = accessToken,
        clientId = clientId,
        expiresAtMs = expiresAtMs,
    )
}

private suspend fun fetchTotpNuance(
    client: HttpClient,
    tokenBaseUrl: String,
    gistUrl: String,
): SpotifyTotpNuance? {
    val scraped = try {
        val htmlResp = client.get(tokenBaseUrl) {
            header(HttpHeaders.UserAgent, SPOTIFY_CHROME_UA)
            header(HttpHeaders.Accept, "text/html")
        }
        if (htmlResp.status.value in 200..299) {
            val scriptUrl = SpotifyTotp.extractWebPlayerScriptUrl(htmlResp.bodyAsText(), tokenBaseUrl)
            if (scriptUrl != null) {
                val jsResp = client.get(scriptUrl) {
                    header(HttpHeaders.UserAgent, SPOTIFY_CHROME_UA)
                }
                if (jsResp.status.value in 200..299) {
                    SpotifyTotp.extractTotpNuance(jsResp.bodyAsText())
                } else null
            } else null
        } else null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    if (scraped != null) return scraped

    return try {
        val gistResp = client.get(gistUrl) {
            header(HttpHeaders.UserAgent, SPOTIFY_CHROME_UA)
            header(HttpHeaders.Accept, "application/vnd.github.v3+json")
        }
        if (gistResp.status.value !in 200..299) return null
        val root = SpotikJson.parseToJsonElement(gistResp.bodyAsText()).jsonObject
        val content = (((root["files"] as? JsonObject)?.get("nuances.json")) as? JsonObject)
            ?.get("content")?.jsonPrimitive?.contentOrNull
            ?: return null
        val arr = SpotikJson.parseToJsonElement(content) as? JsonArray ?: return null
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val v = obj["v"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val s = obj["s"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val decoded = SpotifyTotp.base32Decode(s)
            if (decoded.isEmpty()) null else SpotifyTotpNuance(version = v, secretBytes = decoded)
        }.maxByOrNull { it.version }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
