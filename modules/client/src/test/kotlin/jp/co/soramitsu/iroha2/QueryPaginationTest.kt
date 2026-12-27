package jp.co.soramitsu.iroha2

import com.sun.net.httpserver.HttpServer
import jp.co.soramitsu.iroha2.client.Iroha2Client
import jp.co.soramitsu.iroha2.generated.Domain
import jp.co.soramitsu.iroha2.generated.ForwardCursor
import jp.co.soramitsu.iroha2.generated.Metadata
import jp.co.soramitsu.iroha2.generated.NonZeroOfu64
import jp.co.soramitsu.iroha2.generated.QueryOutput
import jp.co.soramitsu.iroha2.generated.QueryOutputBatchBox
import jp.co.soramitsu.iroha2.generated.QueryOutputBatchBoxTuple
import jp.co.soramitsu.iroha2.generated.QueryRequest
import jp.co.soramitsu.iroha2.generated.QueryRequestWithAuthority
import jp.co.soramitsu.iroha2.generated.QueryResponse
import jp.co.soramitsu.iroha2.generated.SignedQuery
import jp.co.soramitsu.iroha2.generated.SignedQueryV1
import jp.co.soramitsu.iroha2.query.QueryAndExtractor
import jp.co.soramitsu.iroha2.query.QueryBuilder
import jp.co.soramitsu.iroha2.testengine.ALICE_ACCOUNT_ID
import jp.co.soramitsu.iroha2.testengine.ALICE_KEYPAIR
import jp.co.soramitsu.iroha2.testengine.BOB_ACCOUNT_ID
import jp.co.soramitsu.iroha2.testengine.BOB_KEYPAIR
import kotlinx.coroutines.runBlocking
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.URI
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class QueryPaginationTest {
    @Test
    fun `pages use the original peer and signer while the next query rotates`(): Unit =
        runBlocking {
            val first = page("first", cursor(1), remaining = 1)
            // A full last batch can have a cursor even when no items remain.
            Peer(first, page("second", cursor(2)), page(null)).use { one ->
                Peer(page("third")).use { two ->
                    client(one, two).use { client ->
                        val query = QueryBuilder.findDomains().fetchSize(BigInteger.ONE).signAs(BOB_ACCOUNT_ID, BOB_KEYPAIR)
                        assertEquals(listOf("first".asDomainId(), "second".asDomainId()), client.submit(query).map { it.id })
                        assertEquals("third".asDomainId(), client.submit(QueryBuilder.findDomains()).single().id)
                    }
                    assertEquals(3, one.requests.size)
                    assertTrue(one.requests[0].payload.request is QueryRequest.Start)
                    assertEquals(QueryRequest.Continue(cursor(1)), one.requests[1].payload.request)
                    assertEquals(QueryRequest.Continue(cursor(2)), one.requests[2].payload.request)
                    for (request in one.requests) {
                        assertEquals(BOB_ACCOUNT_ID, request.payload.authority)
                        val signature = request.signature.signatureOfOfQueryRequestWithAuthority.signature.payload
                        assertTrue(BOB_KEYPAIR.public.verify(signature, QueryRequestWithAuthority.encode(request.payload)))
                    }
                    val nextQuery = two.requests.single()
                    assertTrue(nextQuery.payload.request is QueryRequest.Start)
                }
            }
        }

    @Test
    fun `a custom extractor can inspect the cursor without consuming the next batch`(): Unit =
        runBlocking {
            Peer(page("first", cursor(1), remaining = 1)).use { peer ->
                val signed = QueryBuilder.findDomains().signAs(ALICE_ACCOUNT_ID, ALICE_KEYPAIR)
                val extractor =
                    object : ResultExtractor<ForwardCursor?> {
                        override fun extract(result: QueryResponse) = (result as QueryResponse.Iterable).queryOutput.continueCursor
                    }
                client(peer).use { client ->
                    assertEquals(cursor(1), client.submit(QueryAndExtractor(signed.query, extractor)))
                }
                assertEquals(1, peer.requests.size)
            }
        }

    @Test
    fun `a cursor may not repeat or switch queries`(): Unit =
        runBlocking {
            for (invalid in listOf(cursor(1), cursor(2, "different"))) {
                Peer(page("first", cursor(1)), page("second", invalid)).use { peer ->
                    client(peer).use { client ->
                        assertFailsWith<QueryPayloadExtractionException> { client.submit(QueryBuilder.findDomains()) }
                    }
                    assertEquals(2, peer.requests.size)
                }
            }
        }

    @Test
    fun `a detached cursor requires one peer and the original authority`(): Unit =
        runBlocking {
            Peer(page("last")).use { peer ->
                val signed = QueryBuilder.findDomains().signAs(ALICE_ACCOUNT_ID, ALICE_KEYPAIR)
                val detached = QueryAndExtractor(signed.query, signed.extractor)
                client(peer, peer).use { client ->
                    assertFailsWith<IllegalArgumentException> { client.submit(detached, cursor(1)) }
                }
                client(peer).use { client ->
                    val other = QueryBuilder.findDomains().signAs(BOB_ACCOUNT_ID, BOB_KEYPAIR)
                    assertFailsWith<IllegalArgumentException> {
                        client.submit(QueryAndExtractor(other.query, other.extractor), cursor(1))
                    }
                    assertEquals("last".asDomainId(), client.submit(detached, cursor(1)).single().id)
                }
                val continuation = peer.requests.single()
                assertEquals(QueryRequest.Continue(cursor(1)), continuation.payload.request)
            }
        }

    private fun cursor(
        index: Long,
        query: String = "query",
    ) = ForwardCursor(query, NonZeroOfu64(BigInteger.valueOf(index)))

    private fun page(
        name: String?,
        next: ForwardCursor? = null,
        remaining: Long = 0,
    ): QueryResponse {
        val domains = listOfNotNull(name?.let { Domain(it.asDomainId(), metadata = Metadata(emptyMap()), ownedBy = ALICE_ACCOUNT_ID) })
        val batch = QueryOutputBatchBoxTuple(listOf(QueryOutputBatchBox.Domain(domains)))
        return QueryResponse.Iterable(QueryOutput(batch, BigInteger.valueOf(remaining), next))
    }

    private fun client(vararg peers: Peer) = Iroha2Client(peers.map { it.url }, UUID(0, 0), ALICE_ACCOUNT_ID, ALICE_KEYPAIR)

    private class Peer(
        vararg pages: QueryResponse,
    ) : AutoCloseable {
        val requests = CopyOnWriteArrayList<SignedQueryV1>()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val url = URI.create("http://127.0.0.1:${server.address.port}").toURL()

        init {
            server.createContext("/query") { exchange ->
                try {
                    if (exchange.requestMethod != "POST" || exchange.requestURI.query != null || requests.size >= pages.size) {
                        exchange.sendResponseHeaders(400, -1)
                    } else {
                        val request = SignedQuery.decode(exchange.requestBody.readBytes()) as SignedQuery.V1
                        val body = QueryResponse.encode(pages[requests.size])
                        requests.add(request.signedQueryV1)
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.write(body)
                    }
                } finally {
                    exchange.close()
                }
            }
            server.start()
        }

        override fun close() = server.stop(0)
    }
}
