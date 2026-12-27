package jp.co.soramitsu.iroha2.testengine

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class WithIrohaConfigTest {
    @Test
    fun `values can contain delimiters and whitespace`() {
        val values = WithIroha(configs = arrayOf("LOG_LEVEL=info,iroha_core=debug", "FILTER= module=info,other=debug "))

        val environment = values.peerEnvironment()
        assertEquals("info,iroha_core=debug", environment["LOG_LEVEL"])
        assertEquals(" module=info,other=debug ", environment["FILTER"])
    }

    @Test
    fun `an empty value can override an earlier assignment`() {
        assertEquals(emptyMap(), WithIroha().peerEnvironment())
        val values = WithIroha(configs = arrayOf("FILTER=default", "FILTER="))

        assertEquals(mapOf("FILTER" to ""), values.peerEnvironment())
    }

    @Test
    fun `malformed entries fail without disclosing their contents`() {
        for (entry in listOf("missing-delimiter", "=value", "  =value")) {
            val error =
                assertFailsWith<IllegalArgumentException> {
                    WithIroha(configs = arrayOf(entry)).peerEnvironment()
                }
            assertFalse(error.message.orEmpty().contains(entry))
        }
    }
}
