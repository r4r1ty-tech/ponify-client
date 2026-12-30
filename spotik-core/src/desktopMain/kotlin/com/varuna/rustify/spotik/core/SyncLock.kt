package com.varuna.rustify.spotik.core

import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

class SyncLockBusyException(message: String) : Exception(message)

/**
 * Advisory OS file lock (`FileChannel.tryLock` / `flock` on Linux) guarding one sync cycle.
 * The lock file lives in `~/.local/state/ponify/sync.lock` (or configured state dir).
 */
class SyncLock private constructor(
    private val channel: FileChannel,
    private val lock: FileLock,
) : AutoCloseable {
    override fun close() {
        runCatching { lock.release() }
        runCatching { channel.close() }
    }

    companion object {
        fun acquire(path: Path): SyncLock {
            path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
            val channel = FileChannel.open(
                path,
                StandardOpenOption.CREATE,
                StandardOpenOption.READ,
                StandardOpenOption.WRITE,
            )
            val lock = try {
                channel.tryLock()
            } catch (e: OverlappingFileLockException) {
                null
            } catch (e: Exception) {
                channel.close()
                throw e
            }
            if (lock == null) {
                channel.close()
                throw SyncLockBusyException("another sync cycle is already running (lock $path)")
            }
            return SyncLock(channel, lock)
        }

        fun <T> withLock(path: Path, block: () -> T): T = acquire(path).use { block() }
    }
}
