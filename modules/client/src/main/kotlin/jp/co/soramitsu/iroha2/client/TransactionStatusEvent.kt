package jp.co.soramitsu.iroha2.client

import jp.co.soramitsu.iroha2.WebSocketProtocolException
import jp.co.soramitsu.iroha2.generated.EventBox
import jp.co.soramitsu.iroha2.generated.EventMessage
import jp.co.soramitsu.iroha2.generated.PipelineEventBox
import jp.co.soramitsu.iroha2.generated.TransactionEvent
import java.math.BigInteger

internal fun EventMessage.requirePipelineEvent(): PipelineEventBox {
    val event = eventBox
    if (event !is EventBox.Pipeline) {
        throw WebSocketProtocolException("Expected a pipeline event, got ${event::class.simpleName}")
    }
    return event.pipelineEventBox
}

internal fun TransactionEvent.requireApprovalHeight(): BigInteger =
    blockHeight?.u64 ?: throw WebSocketProtocolException("Approved transaction has no block height")
