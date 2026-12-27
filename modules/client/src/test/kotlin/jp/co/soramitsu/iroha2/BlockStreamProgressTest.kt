package jp.co.soramitsu.iroha2

import jp.co.soramitsu.iroha2.client.blockstream.BlockHeightTracker
import jp.co.soramitsu.iroha2.client.blockstream.BlockStreamProgress
import jp.co.soramitsu.iroha2.client.blockstream.FileBlockHeightTracker
import jp.co.soramitsu.iroha2.client.blockstream.NoBlockHeightTracking
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class BlockStreamProgressTest {
    @Test
    fun `a fresh consumer resumes at the first unacknowledged block`(
        @TempDir dir: Path,
    ) {
        val path = dir.resolve("height")
        val tracker = FileBlockHeightTracker(path)
        assertNull(tracker.lastProcessed())
        val stream = BlockStreamProgress(tracker, firstHeight = 7)
        assertEquals("done", stream.process(7) { "done" })
        stream.process(8) { assertEquals(7L, tracker.lastProcessed()) }
        assertEquals(9L, stream.nextHeight)
        assertFailsWith<IllegalStateException> { stream.process(9) { error("unprocessed") } }
        val restarted = BlockStreamProgress(FileBlockHeightTracker(path))
        assertEquals(9L, restarted.nextHeight)
        restarted.process(9) { Unit }
        assertEquals(9L, tracker.lastProcessed())
    }

    @Test
    fun `an untracked stream checks order but does not share progress`() {
        val stream = BlockStreamProgress()
        assertFailsWith<IllegalArgumentException> { stream.process(2) { error("gap") } }
        stream.process(1) { Unit }
        assertFailsWith<IllegalArgumentException> { stream.process(1) { error("duplicate") } }
        assertEquals(2L, stream.nextHeight)
        assertNull(NoBlockHeightTracking.lastProcessed())
        assertEquals(1L, BlockStreamProgress().nextHeight)
    }

    @Test
    fun `save failure keeps the same height available for replay`() {
        val failing =
            object : BlockHeightTracker {
                override fun lastProcessed() = 4L

                override fun save(height: Long): Unit = throw IOException("full")
            }
        val stream = BlockStreamProgress(failing)
        assertFailsWith<IOException> { stream.process(5) { Unit } }
        assertEquals(5L, stream.nextHeight)
    }

    @Test
    fun `invalid checkpoints cannot silently restart from the beginning`(
        @TempDir dir: Path,
    ) {
        val path = dir.resolve("height")
        val tracker = FileBlockHeightTracker(path)
        assertFailsWith<IllegalArgumentException> { tracker.save(0) }
        assertFailsWith<IllegalArgumentException> { BlockStreamProgress(firstHeight = -1) }
        for (value in listOf("", "-1", "0", "02", "broken")) {
            Files.write(path, value.toByteArray())
            assertFailsWith<IllegalArgumentException> { BlockStreamProgress(tracker) }
        }
        tracker.save(Long.MAX_VALUE)
        assertFailsWith<ArithmeticException> { BlockStreamProgress(tracker) }
    }
}
