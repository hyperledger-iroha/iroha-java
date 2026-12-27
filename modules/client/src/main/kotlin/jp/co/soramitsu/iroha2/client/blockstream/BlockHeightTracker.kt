package jp.co.soramitsu.iroha2.client.blockstream

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/** Storage for the last successfully processed height of one chain and consumer. */
interface BlockHeightTracker {
    /** Return null if this consumer has never acknowledged a block. */
    fun lastProcessed(): Long?

    /** Persist a completed height or throw so that the caller can retry it. */
    fun save(height: Long)
}

/** Start each new subscription at its configured first height. */
object NoBlockHeightTracking : BlockHeightTracker {
    override fun lastProcessed(): Long? = null

    override fun save(height: Long) = Unit
}

/**
 * Single-writer checkpoint in an existing directory. Use a separate file per
 * chain and consumer. A malformed checkpoint or failed atomic move is an error.
 */
class FileBlockHeightTracker(
    path: Path,
) : BlockHeightTracker {
    private val file = path.toAbsolutePath()

    override fun lastProcessed(): Long? {
        if (Files.notExists(file)) return null
        val text = String(Files.readAllBytes(file), Charsets.US_ASCII)
        val height = text.toLongOrNull()
        require(height != null && height > 0 && height.toString() == text) {
            "Invalid block height checkpoint at $file"
        }
        return height
    }

    override fun save(height: Long) {
        require(height > 0) { "Block heights start at one" }
        val temporary = Files.createTempFile(file.parent, ".height-", ".tmp")
        try {
            Files.write(
                temporary,
                height.toString().toByteArray(Charsets.US_ASCII),
                StandardOpenOption.WRITE,
                StandardOpenOption.SYNC,
            )
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}

/**
 * Sequential, at-least-once processing for one block stream. Pass [nextHeight]
 * to blocks(from = ...) on each connection. The handler must finish its own
 * work before returning. A crash between that work and save can replay a block.
 */
class BlockStreamProgress(
    private val tracker: BlockHeightTracker = NoBlockHeightTracking,
    firstHeight: Long = 1,
) {
    /** First unacknowledged height, including after a failed handler or save. */
    var nextHeight: Long = tracker.lastProcessed()?.let { Math.addExact(it, 1L) } ?: firstHeight
        private set

    init {
        require(firstHeight > 0 && nextHeight > 0) { "Block heights start at one" }
    }

    /** Reject gaps before invoking the handler. Advance only when both operations succeed. */
    fun <T> process(
        height: Long,
        handle: () -> T,
    ): T {
        require(height == nextHeight) { "Expected block $nextHeight, received $height" }
        val following = Math.addExact(height, 1L)
        val result = handle()
        tracker.save(height)
        nextHeight = following
        return result
    }
}
