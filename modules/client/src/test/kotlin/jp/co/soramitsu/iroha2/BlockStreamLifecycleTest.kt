package jp.co.soramitsu.iroha2

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import jp.co.soramitsu.iroha2.client.blockstream.BlockStreamContext
import jp.co.soramitsu.iroha2.client.blockstream.BlockStreamStorage
import jp.co.soramitsu.iroha2.client.blockstream.BlockStreamSubscription
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import java.net.URI
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class BlockStreamLifecycleTest {
    private val endpoint = URI("http://localhost:8080").toURL()

    @Test
    fun `repeated subscriptions have independent channels and close exactly once before start`() {
        HttpClient(CIO).use { client ->
            val closed = AtomicInteger()
            val firstStorage = BlockStreamStorage({ it })
            val secondStorage = BlockStreamStorage({ it })
            val firstContext = BlockStreamContext(endpoint, client, 1, listOf(firstStorage)) { closed.incrementAndGet() }
            val secondContext = firstContext.copy(storages = listOf(secondStorage))
            val first = BlockStreamSubscription.getInstance(firstContext)
            val second = BlockStreamSubscription.getInstance(secondContext)
            assertNotSame(first, second)
            val flow = second.receive<Any>(secondStorage.id)
            assertFailsWith<IrohaSdkException> { first.receive<Any>(secondStorage.id) }
            first.close()
            first.close()
            assertEquals(1, closed.get())
            assertFailsWith<IllegalStateException> { first.start() }
            second.close()
            assertEquals(2, closed.get())
            assertTrue(runBlocking { withTimeout(5000) { flow.toList() } }.isEmpty())
        }
    }

    @Test
    fun `closing from onClose does not wait for its own subscription`() {
        assertTimeoutPreemptively(Duration.ofSeconds(10)) {
            HttpClient(CIO).use { client ->
                val closed = AtomicInteger()
                val storage = BlockStreamStorage({ it }, onFailure = {})
                lateinit var subscription: BlockStreamSubscription
                val context =
                    BlockStreamContext(endpoint, client, 1, listOf(storage)) {
                        closed.incrementAndGet()
                        subscription.close()
                    }
                subscription = BlockStreamSubscription.getInstance(context)
                val flow = subscription.receive<Any>(storage.id)
                subscription.start()
                runBlocking { withTimeout(5000) { flow.toList() } }
                assertEquals(1, closed.get())
                assertFalse(subscription.isRunning())
            }
        }
    }

    @Test
    fun `a reused storage has a new channel for each connection`() {
        HttpClient(CIO).use { client ->
            val storage = BlockStreamStorage({ it })
            val context = BlockStreamContext(endpoint, client, 1, listOf(storage)) {}
            val first = BlockStreamSubscription.getInstance(context)
            val second = BlockStreamSubscription.getInstance(context)
            first.close()
            // Rejecting the request locally must deliver a failure even though
            // the first instance has already closed its channel.
            second.use {
                second.start()
                val error =
                    assertFailsWith<IllegalStateException> {
                        runBlocking { withTimeout(5000) { second.receive<Any>(storage.id).toList() } }
                    }
                assertTrue(error.message.orEmpty().contains("WebSocket", ignoreCase = true))
            }
        }
    }

    @Test
    fun `a failed connection signals collectors and allows a new subscription`() {
        // Omitting WebSockets makes Ktor reject the request before performing network I/O.
        HttpClient(CIO).use { client ->
            val closed = AtomicInteger()
            val failed = AtomicInteger()
            val storage = BlockStreamStorage({ it }, onFailure = { failed.incrementAndGet() })
            repeat(2) {
                val context = BlockStreamContext(endpoint, client, 1, listOf(storage)) { closed.incrementAndGet() }
                val subscription = BlockStreamSubscription.getInstance(context)
                subscription.use {
                    val flow = subscription.receive<Any>(storage.id)
                    subscription.start()
                    assertTrue(runBlocking { withTimeout(5000) { flow.toList() } }.isEmpty())
                    assertFalse(subscription.isRunning())
                }
            }
            assertEquals(2, failed.get())
            assertEquals(2, closed.get())
        }
    }
}
