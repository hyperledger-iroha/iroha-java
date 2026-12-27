package jp.co.soramitsu.iroha2

import jp.co.soramitsu.iroha2.client.requireApprovalHeight
import jp.co.soramitsu.iroha2.client.requirePipelineEvent
import jp.co.soramitsu.iroha2.generated.EventBox
import jp.co.soramitsu.iroha2.generated.EventMessage
import jp.co.soramitsu.iroha2.generated.NonZeroOfu64
import jp.co.soramitsu.iroha2.generated.PipelineEventBox
import jp.co.soramitsu.iroha2.generated.TimeEvent
import jp.co.soramitsu.iroha2.generated.TimeInterval
import jp.co.soramitsu.iroha2.generated.TransactionEvent
import jp.co.soramitsu.iroha2.generated.TransactionStatus
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TransactionStatusEventTest {
    @Test
    fun `a time event is a protocol error on a pipeline subscription`() {
        val event = EventBox.Time(TimeEvent(TimeInterval(BigInteger.ZERO, BigInteger.ONE)))
        val message = EventMessage.decode(EventMessage.encode(EventMessage(event)))
        val error = assertFailsWith<WebSocketProtocolException> { message.requirePipelineEvent() }
        assertEquals("Expected a pipeline event, got Time", error.message)
    }

    @Test
    fun `a queued transaction needs no block height`() {
        val tx = TransactionEvent(ByteArray(32).asHashOf(), status = TransactionStatus.Queued())
        val event = PipelineEventBox.Transaction(tx)
        val message = EventMessage.decode(EventMessage.encode(EventMessage(EventBox.Pipeline(event))))
        assertEquals(event, message.requirePipelineEvent())
    }

    @Test
    fun `an approval must have a block height`() {
        val tx = TransactionEvent(ByteArray(32).asHashOf(), status = TransactionStatus.Approved())
        val error = assertFailsWith<WebSocketProtocolException> { tx.requireApprovalHeight() }
        assertEquals("Approved transaction has no block height", error.message)
        assertEquals(BigInteger.TEN, tx.copy(blockHeight = NonZeroOfu64(BigInteger.TEN)).requireApprovalHeight())
    }
}
