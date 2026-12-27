package jp.co.soramitsu.iroha2.client.blockstream

import io.ktor.client.plugins.websocket.webSocket
import io.ktor.http.HttpMethod
import io.ktor.websocket.Frame
import io.ktor.websocket.readBytes
import jp.co.soramitsu.iroha2.IrohaSdkException
import jp.co.soramitsu.iroha2.cast
import jp.co.soramitsu.iroha2.client.Iroha2Client
import jp.co.soramitsu.iroha2.generated.BlockMessage
import jp.co.soramitsu.iroha2.generated.BlockSubscriptionRequest
import jp.co.soramitsu.iroha2.generated.NonZeroOfu64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.math.BigInteger
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

open class BlockStreamSubscription private constructor(
    private val context: BlockStreamContext,
) : CoroutineScope,
    AutoCloseable {
    override val coroutineContext: CoroutineContext = Dispatchers.IO

    open val logger: Logger = LoggerFactory.getLogger(javaClass)

    private class Registration(
        val storage: BlockStreamStorage,
    ) {
        val channel = Channel<Any>()
    }

    private val source = ConcurrentHashMap<UUID, Registration>()
    private val reading = ThreadLocal<Boolean>()
    private var stopped = false
    private val runJob: Job =
        launch(reading.asContextElement(true), start = CoroutineStart.LAZY) {
            try {
                readBlocks()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                finish(error)
            }
        }

    init {
        subscribe(context.storages)
        // Also runs for cancellation before the coroutine starts.
        runJob.invokeOnCompletion { cause -> finish(cause?.takeUnless { it is CancellationException }) }
    }

    @Synchronized
    fun start(): BlockStreamSubscription {
        check(!stopped) { "Closed subscription. Use blocks() to open another stream" }
        runJob.start()
        return this
    }

    @Synchronized
    fun isRunning(): Boolean = !stopped && runJob.isActive

    fun subscribe(storage: BlockStreamStorage) = subscribe(listOf(storage))

    @Synchronized
    fun subscribe(storages: Iterable<BlockStreamStorage>) {
        check(!stopped) { "Cannot add a storage to a closed subscription" }
        storages.forEach {
            source.putIfAbsent(it.id, Registration(it))?.let { existing ->
                logger.warn("Given id ${existing.storage.id} is already present in the subscription, not being added repeatedly")
            }
        }
        logger.debug("Block stream subscription has been expanded. Updated number of channels is ${source.size}")
    }

    fun <T> subscribeAndReceive(
        storage: BlockStreamStorage,
        collector: FlowCollector<T>,
    ) {
        subscribe(storage)
        receive(storage.id, collector)
    }

    fun <T> receive(
        actionId: UUID,
        collector: FlowCollector<T>,
    ) = launch {
        receive<T>(actionId).collect(collector)
    }

    fun <T> receive(actionId: UUID): Flow<T> {
        val registration = source[actionId] ?: throw IrohaSdkException("Flow#$actionId not found")
        return registration.channel.cast<Channel<T>>().receiveAsFlow().catch {
            registration.storage.onFailure?.invoke(it) ?: throw it
        }
    }

    private fun finish(cause: Throwable?) {
        synchronized(this) {
            if (stopped) return
            stopped = true
        }
        try {
            context.onClose()
        } finally {
            source.values.forEach { it.channel.close(cause) }
        }
    }

    suspend fun stop() {
        // Closing from onBlock or onClose must not wait for the reader itself.
        if (reading.get() == true) {
            runJob.cancel()
        } else {
            withContext(NonCancellable) { runJob.cancelAndJoin() }
        }
    }

    override fun close() = runBlocking { stop() }

    private suspend fun readBlocks() {
        val request =
            BlockSubscriptionRequest(
                NonZeroOfu64(
                    BigInteger.valueOf(context.from),
                ),
            )
        context.client.webSocket(
            host = context.apiUrl.host,
            port = context.apiUrl.port,
            path = Iroha2Client.WS_ENDPOINT_BLOCK_STREAM,
            method = HttpMethod.Get,
        ) {
            send(Frame.Binary(true, BlockSubscriptionRequest.encode(request)))
            for (frame in incoming) {
                val block = BlockMessage.decode(frame.readBytes())
                source.forEach { (id, registration) ->
                    val storage = registration.storage
                    registration.channel.send(storage.onBlock(block))
                    if (storage.cancelIf?.invoke(block) == true) {
                        registration.channel.close()
                        source.remove(id, registration)
                    }
                }
            }
        }
    }

    companion object {
        // Each caller owns its connection, start height, channel IDs and close callback.
        fun getInstance(context: BlockStreamContext): BlockStreamSubscription = BlockStreamSubscription(context)
    }
}
