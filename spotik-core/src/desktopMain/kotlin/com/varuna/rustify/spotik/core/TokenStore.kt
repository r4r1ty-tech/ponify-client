package com.varuna.rustify.spotik.core

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest

/**
 * Token storage for the headless CLI and the GUI fallback when Secret Service is unavailable
 * (`docs/spec/06-LINUX-APP.md` §12): `~/.config/ponify/token`, mode 0600, never passed via argv.
 */
object TokenStore {
    /** Exact file mode expected for token files: owner read+write only. */
    private val OWNER_ONLY = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
    private val DIR_OWNER_ONLY = setOf(
        PosixFilePermission.OWNER_READ,
        PosixFilePermission.OWNER_WRITE,
        PosixFilePermission.OWNER_EXECUTE,
    )

    /** Writes [token] atomically with mode 0600; newly created parent directories are chmod 0700. */
    fun writeTokenFile(path: Path, token: String): Path {
        require(token.isNotBlank()) { "token must not be empty" }
        val absolute = path.toAbsolutePath()
        val parent = absolute.parent
        if (parent != null) createParentsSecure(parent)
        val temp = Files.createTempFile(parent, ".token-", ".tmp")
        try {
            Files.setPosixFilePermissions(temp, OWNER_ONLY)
            Files.writeString(temp, token.trim() + "\n")
            Files.setPosixFilePermissions(temp, OWNER_ONLY)
            Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(temp)
        }
        Files.setPosixFilePermissions(absolute, OWNER_ONLY)
        return absolute
    }

    /**
     * Creates missing directories and restricts only the ones this call created to 0700; existing
     * parents (e.g. `~/.config`) keep their current permissions.
     */
    private fun createParentsSecure(parent: Path) {
        val missing = generateSequence(parent) { it.parent }
            .takeWhile { !Files.exists(it) }
            .toList()
            .asReversed()
        Files.createDirectories(parent)
        for (dir in missing) Files.setPosixFilePermissions(dir, DIR_OWNER_ONLY)
    }

    /** Reads a token file, requiring exact mode 0600 (owner read+write only). */
    fun readTokenFile(path: Path): String {
        val absolute = path.toAbsolutePath()
        if (!Files.exists(absolute)) throw IllegalArgumentException("token file not found: $absolute. ${SpotikPaths.MISSING_TOKEN_HINT}")
        val perms = Files.getPosixFilePermissions(absolute)
        if (perms != OWNER_ONLY) {
            throw IllegalStateException("token file $absolute has unsafe permissions $perms; expected 0600 (rw-------)")
        }
        val token = Files.readString(absolute).trim()
        if (token.isEmpty()) throw IllegalStateException("token file $absolute is empty")
        SpotikLog.registerSecret(token)
        return token
    }

    /** Safe description for logs: length and short sha256 prefix, never the token itself. */
    fun fingerprint(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "len=${token.length} sha256=${hex.take(8)}"
    }
}
