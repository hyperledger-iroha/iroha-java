package jp.co.soramitsu.iroha2.client

import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.DeserializationContext
import com.fasterxml.jackson.databind.JsonDeserializer
import com.fasterxml.jackson.databind.JsonMappingException
import com.fasterxml.jackson.databind.module.SimpleModule
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BasicAuthCredentials
import io.ktor.client.plugins.auth.providers.basic
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.serialization.jackson.jackson
import io.ktor.websocket.Frame
import io.ktor.websocket.readBytes
import jp.co.soramitsu.iroha2.IrohaClientException
import jp.co.soramitsu.iroha2.IrohaSdkException
import jp.co.soramitsu.iroha2.PagedResultExtractor
import jp.co.soramitsu.iroha2.QueryPayloadExtractionException
import jp.co.soramitsu.iroha2.TransactionRejectedException
import jp.co.soramitsu.iroha2.WebSocketProtocolException
import jp.co.soramitsu.iroha2.asHashOf
import jp.co.soramitsu.iroha2.cast
import jp.co.soramitsu.iroha2.client.balancing.RoundRobinStrategy
import jp.co.soramitsu.iroha2.client.blockstream.BlockStreamContext
import jp.co.soramitsu.iroha2.client.blockstream.BlockStreamStorage
import jp.co.soramitsu.iroha2.client.blockstream.BlockStreamSubscription
import jp.co.soramitsu.iroha2.extract
import jp.co.soramitsu.iroha2.extractBlock
import jp.co.soramitsu.iroha2.generated.AccountId
import jp.co.soramitsu.iroha2.generated.BlockEventFilter
import jp.co.soramitsu.iroha2.generated.BlockMessage
import jp.co.soramitsu.iroha2.generated.BlockStatus
import jp.co.soramitsu.iroha2.generated.EventFilterBox
import jp.co.soramitsu.iroha2.generated.EventMessage
import jp.co.soramitsu.iroha2.generated.EventSubscriptionRequest
import jp.co.soramitsu.iroha2.generated.ForwardCursor
import jp.co.soramitsu.iroha2.generated.PipelineEventBox
import jp.co.soramitsu.iroha2.generated.PipelineEventFilterBox
import jp.co.soramitsu.iroha2.generated.QueryRequest
import jp.co.soramitsu.iroha2.generated.QueryResponse
import jp.co.soramitsu.iroha2.generated.SignedQuery
import jp.co.soramitsu.iroha2.generated.SignedTransaction
import jp.co.soramitsu.iroha2.generated.TransactionEventFilter
import jp.co.soramitsu.iroha2.generated.TransactionRejectionReason
import jp.co.soramitsu.iroha2.generated.TransactionStatus
import jp.co.soramitsu.iroha2.hash
import jp.co.soramitsu.iroha2.height
import jp.co.soramitsu.iroha2.query.QueryAndExtractor
import jp.co.soramitsu.iroha2.query.QueryBuilder
import jp.co.soramitsu.iroha2.toHex
import jp.co.soramitsu.iroha2.transaction.Instruction
import jp.co.soramitsu.iroha2.transaction.TransactionBuilder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.math.BigInteger
import java.net.URL
import java.security.KeyPair
import java.time.Duration
import java.util.UUID
import kotlin.coroutines.CoroutineContext

/**
 * Iroha2 Client
 *
 * @param credentials <username>:<password>
 */
open class Iroha2Client(
    open val apiURL: List<URL>,
    open val chain: UUID,
    open val authority: AccountId,
    open val keyPair: KeyPair,
    open val credentials: String? = null,
    open val httpLogLevel: LogLevel = LogLevel.NONE,
    open val eventReadTimeoutInMills: Long = 250,
    open val eventReadMaxAttempts: Int = 10,
    override val coroutineContext: CoroutineContext = Dispatchers.IO + SupervisorJob(),
) : RoundRobinStrategy(apiURL),
    AutoCloseable,
    CoroutineScope {
    companion object {
        const val TRANSACTION_ENDPOINT = "/transaction"
        const val QUERY_ENDPOINT = "/query"
        const val WS_ENDPOINT = "/events"
        const val WS_ENDPOINT_BLOCK_STREAM = "/block/stream"
        const val HEALTH_ENDPOINT = "/health"
        const val STATUS_ENDPOINT = "/status"
        const val PEERS_ENDPOINT = "/peers"
        const val SCHEMA_ENDPOINT = "/schema"
        const val METRICS_ENDPOINT = "/metrics"
        const val CONFIGURATION_ENDPOINT = "/configuration"
    }

    open val logger: Logger = LoggerFactory.getLogger(javaClass)

    open val client by lazy {
        HttpClient(CIO) {
            expectSuccess = true
            install(Logging) {
                level = httpLogLevel
            }
            install(WebSockets)
            install(ContentNegotiation) {
                jackson {
                    registerModule(
                        SimpleModule().apply {
                            addDeserializer(Duration::class.java, DurationDeserializer)
                        },
                    )
                }
            }
            credentials?.split(":")?.takeIf { it.size == 2 }?.let { pair ->
                install(Auth) {
                    basic {
                        credentials {
                            BasicAuthCredentials(pair[0], pair[1])
                        }
                        sendWithoutRequest {
                            true
                        }
                    }
                }
            }
            HttpResponseValidator {
                handleResponseExceptionWithRequest { exception, _ ->
                    val err = exception.takeIf { it is ClientRequestException }?.cast<ClientRequestException>()
                    val status = err?.response?.status
                    throw IrohaClientException(cause = exception, status = status)
                }
            }
        }
    }

    suspend fun submit(vararg instructions: Instruction): Deferred<ByteArray> =
        coroutineScope {
            submit(TransactionBuilder(chain).addInstructions(*instructions).signAs(authority, keyPair))
        }

    suspend fun submit(signedTransaction: SignedTransaction): Deferred<ByteArray> =
        coroutineScope {
            val lock = Mutex(locked = true)
            subscribeToTransactionStatus(signedTransaction.hash()) {
                lock.unlock() // 2. unlock after subscription
            }.also {
                lock.lock() // 1. waiting for unlock
                fireAndForget(signedTransaction)
            }
        }

    /**
     * Read all pages of a list query from the peer that created its cursor.
     */
    suspend fun <R> submit(query: QueryBuilder<R>): R = submit(query.signAs(authority, keyPair))

    /**
     * Read all pages of a list query from the peer that created its cursor.
     * A bare [cursor] does not identify its peer. Resume one with a client
     * configured for the originating peer alone.
     */
    suspend fun <T> submit(
        queryAndExtractor: QueryAndExtractor<T>,
        cursor: ForwardCursor? = null,
    ): T {
        logger.debug("Sending query")
        val query = queryAndExtractor.query
        val initialRequest = (query as SignedQuery.V1).signedQueryV1.payload.request
        val previous = cursor ?: (initialRequest as? QueryRequest.Continue)?.forwardCursor
        require(previous == null || apiURL.size == 1) {
            "Resuming an external cursor requires a single originating peer"
        }

        val peer = getApiURL()
        val request = cursor?.let { queryAndExtractor.continuation(it, authority, keyPair) } ?: query
        val response = sendQueryRequest(peer, request)
        val extractor = queryAndExtractor.extractor
        if (extractor !is PagedResultExtractor<T> || response !is QueryResponse.Iterable) {
            return extractor.extract(response)
        }

        var next = response.queryOutput.continueCursor ?: return extractor.extract(response)
        val pages = mutableListOf(extractor.extract(response))
        var current = previous
        while (true) {
            if (current != null && (next.query != current.query || next.cursor.u64 <= current.cursor.u64)) {
                throw QueryPayloadExtractionException("Query cursor changed identity or did not advance")
            }
            val continuation = queryAndExtractor.continuation(next, authority, keyPair)
            val page =
                sendQueryRequest(peer, continuation) as? QueryResponse.Iterable
                    ?: throw QueryPayloadExtractionException("Expected an iterable query continuation")
            pages.add(extractor.extract(page))
            current = next
            next = page.queryOutput.continueCursor ?: break
        }
        return extractor.combine(pages)
    }

    /**
     * Send a transaction to an Iroha peer without waiting for the final transaction status (committed or rejected).
     *
     * With this method, the state of the transaction is not tracked after the peer responses with 2xx status code,
     * which means that the peer accepted the transaction and the transaction passed the stateless validation.
     */
    private suspend fun fireAndForget(signedTransaction: SignedTransaction): ByteArray {
        val hash = signedTransaction.hash()
        logger.debug("Sending transaction with hash {}", hash.toHex())
        val response: HttpResponse =
            client.post("${getApiURL()}${TRANSACTION_ENDPOINT}") {
                setBody(SignedTransaction.encode(signedTransaction))
            }
        response.body<Unit>()
        return hash
    }

    /**
     * Read the message from the frame
     */
    private fun readMessage(frame: Frame): EventMessage =
        when (frame) {
            is Frame.Binary -> {
                frame.readBytes().let {
                    EventMessage.decode(it)
                }
            }

            else -> throw WebSocketProtocolException(
                "Expected server will `${Frame.Binary::class.qualifiedName}` frame, but was `${frame::class.qualifiedName}`",
            )
        }

    private fun eventSubscriberMessageOf(hash: ByteArray) =
        EventSubscriptionRequest(
            listOf(
                EventFilterBox.Pipeline(PipelineEventFilterBox.Transaction(TransactionEventFilter(hash.asHashOf()))),
                EventFilterBox.Pipeline(PipelineEventFilterBox.Block(BlockEventFilter(status = BlockStatus.Applied()))),
            ),
        )

    /**
     * Extract the rejection reason
     */
    private fun TransactionRejectionReason.message(): String =
        when (this) {
            is TransactionRejectionReason.InstructionExecution -> this.instructionExecutionFail.reason
            is TransactionRejectionReason.WasmExecution -> this.wasmExecutionFail.reason
            is TransactionRejectionReason.LimitCheck -> this.transactionLimitError.reason
            is TransactionRejectionReason.AccountDoesNotExist -> this.findError.extract()
            is TransactionRejectionReason.Validation -> this.validationFail.toString()
        }

    /**
     * @param hash - Signed transaction hash
     * @param afterSubscription - Expression that is invoked after subscription
     */
    private fun subscribeToTransactionStatus(
        hash: ByteArray,
        afterSubscription: (() -> Unit)? = null,
    ): Deferred<ByteArray> {
        val hexHash = hash.toHex()
        logger.debug("Creating subscription to transaction status: {}", hexHash)

        val subscriptionRequest = eventSubscriberMessageOf(hash)
        val payload = EventSubscriptionRequest.encode(subscriptionRequest)
        val result: CompletableDeferred<ByteArray> = CompletableDeferred()
        val currApiURL = getApiURL()

        launch {
            client.webSocket(
                host = currApiURL.host,
                port = currApiURL.port,
                path = WS_ENDPOINT,
            ) {
                logger.debug("WebSocket opened")
                send(Frame.Binary(true, payload))

                afterSubscription?.invoke()
                logger.debug("Subscription was accepted by peer")

                var blockHeight: BigInteger? = null
                for (i in 1..eventReadMaxAttempts) {
                    try {
                        val event = readMessage(incoming.receive()).requirePipelineEvent()

                        if (event is PipelineEventBox.Block) {
                            if (event.blockEvent.status is BlockStatus.Applied && blockHeight == event.blockEvent.header.height.u64) {
                                logger.debug("Transaction {} applied", hexHash)
                                result.complete(hash)
                                break
                            }
                        } else if (event is PipelineEventBox.Transaction) {
                            when (val status = event.transactionEvent.status) {
                                is TransactionStatus.Queued -> logger.debug("Transaction {} is queued", hexHash)

                                is TransactionStatus.Rejected -> {
                                    val reason = status.transactionRejectionReason.message()
                                    logger.error("Transaction {} was rejected by reason: `{}`", hexHash, reason)
                                    throw TransactionRejectedException("$hexHash: $reason")
                                }

                                is TransactionStatus.Approved -> {
                                    if (hash.contentEquals(event.transactionEvent.hash.hash.arrayOfU8)) {
                                        blockHeight = event.transactionEvent.requireApprovalHeight()
                                        logger.debug("Transaction {} approved", hexHash)
                                    }
                                }

                                is TransactionStatus.Expired -> throw TransactionRejectedException("Transaction expired")
                            }
                        }
                    } catch (e: IrohaSdkException) {
                        // A protocol or decoding failure must also wake the caller awaiting the transaction.
                        result.completeExceptionally(e)
                        break
                    }

                    delay(eventReadTimeoutInMills)
                }
            }
        }

        return result
    }

    /**
     * @see blocks below
     */
    @JvmOverloads
    fun blocks(
        from: Long = 1,
        count: Long,
        autoStart: Boolean = true,
    ): Pair<Iterable<BlockStreamStorage>, BlockStreamSubscription> =
        blocks(
            from,
            onBlock = { block -> block },
            cancelIf = { block -> block.extractBlock().height().u64 == BigInteger.valueOf(from + count - 1) },
            autoStart = autoStart,
        )

    /**
     * Open an independent subscription starting at the requested height.
     *
     * @param from - block number to start from
     * @param onBlock - the code that will be invoked after a new block received
     * @param onFailure - the code that will be invoked on exception throwing
     * @param cancelIf - if the condition returns true then the channel will be closed
     * @param onClose - the code that will be invoked right before closing
     */
    @JvmOverloads
    fun blocks(
        from: Long = 1,
        onBlock: (block: BlockMessage) -> Any,
        onFailure: suspend (t: Throwable) -> Unit = { throwable ->
            logger.error("Block stream was closed with an exception: {}", throwable.message)
        },
        cancelIf: suspend (block: BlockMessage) -> Boolean = { false },
        onClose: () -> Unit = { logger.info("Block stream subscription execution was finished") },
        autoStart: Boolean = true,
    ): Pair<Iterable<BlockStreamStorage>, BlockStreamSubscription> =
        blocks(
            from,
            listOf(
                BlockStreamStorage(
                    onBlock,
                    cancelIf,
                    onFailure,
                ),
            ),
            onClose,
            autoStart,
        )

    /**
     * Open an independent subscription starting at the requested height.
     *
     * @param from - block number to start from
     * @param blockStreamStorages - wrapper for the code blocks that represent logic
     * of a block received processing, cancellation condition and error processing
     * @param onClose - the code that will be invoked right before closing
     * @param autoStart - whether websocket is going to be receiving blocks immediately,
     * otherwise calling 'start' method required
     */
    @JvmOverloads
    fun blocks(
        from: Long = 1,
        blockStreamStorages: Iterable<BlockStreamStorage>,
        onClose: () -> Unit = { logger.info("Block stream subscription execution was finished") },
        autoStart: Boolean = true,
    ): Pair<Iterable<BlockStreamStorage>, BlockStreamSubscription> {
        val context =
            BlockStreamContext(
                getApiURL(),
                client,
                from,
                blockStreamStorages,
                onClose,
            )
        return blockStreamStorages to
            BlockStreamSubscription
                .getInstance(context)
                .apply { if (autoStart) start() }
    }

    private suspend fun sendQueryRequest(
        peer: URL,
        query: SignedQuery,
    ): QueryResponse {
        val response = client.post("$peer$QUERY_ENDPOINT") { setBody(SignedQuery.encode(query)) }
        return QueryResponse.decode(response.body<ByteArray>())
    }

    private object DurationDeserializer : JsonDeserializer<Duration>() {
        override fun deserialize(
            p: JsonParser,
            ctxt: DeserializationContext,
        ): Duration {
            val pairs: Map<String, Long> =
                p.readValueAs(object : TypeReference<Map<String, Long>>() {})
            val seconds =
                pairs["secs"] ?: throw JsonMappingException.from(
                    p,
                    "Expected `secs` item for duration deserialization",
                )
            val nanos =
                pairs["nanos"] ?: throw JsonMappingException.from(
                    p,
                    "Expected `nanos` item for duration deserialization",
                )
            return Duration.ofSeconds(seconds, nanos)
        }
    }

    override fun close() = client.close()
}
