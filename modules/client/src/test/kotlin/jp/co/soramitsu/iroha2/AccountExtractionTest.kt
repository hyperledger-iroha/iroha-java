package jp.co.soramitsu.iroha2

import jp.co.soramitsu.iroha2.generated.AccountId
import jp.co.soramitsu.iroha2.generated.Algorithm
import jp.co.soramitsu.iroha2.generated.InstructionBox
import jp.co.soramitsu.iroha2.generated.Level
import jp.co.soramitsu.iroha2.generated.Log
import jp.co.soramitsu.iroha2.generated.Metadata
import jp.co.soramitsu.iroha2.generated.NewAccount
import jp.co.soramitsu.iroha2.generated.NewDomain
import jp.co.soramitsu.iroha2.generated.PublicKey
import jp.co.soramitsu.iroha2.generated.RegisterBox
import jp.co.soramitsu.iroha2.generated.RegisterOfAccount
import jp.co.soramitsu.iroha2.generated.RegisterOfDomain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class AccountExtractionTest {
    private val domain = "wonderland".asDomainId()
    private val metadata = Metadata(emptyMap())

    @Test
    fun `both receiver types return the original account`() {
        val id = AccountId(domain, PublicKey(Algorithm.Ed25519(), ByteArray(32)))
        val account = NewAccount(id, metadata)
        val registration = InstructionBox.Register(RegisterBox.Account(RegisterOfAccount(account)))
        val instruction: InstructionBox = registration
        assertSame(account, instruction.extractAccountOrNull())
        assertSame(account, instruction.extractAccount())
        assertSame(account, registration.extractAccount())
    }

    @Test
    fun `an unrelated instruction exposes its kind without leaking the payload`() {
        val instruction = InstructionBox.Log(Log(Level.INFO(), "private message"))
        assertNull(instruction.extractAccountOrNull())
        val error = assertFailsWith<ClassCastException> { instruction.extractAccount() }
        assertEquals("Expected an account registration, got Log instruction", error.message)
    }

    @Test
    fun `a domain registration is not an account for either receiver type`() {
        val other = RegisterOfDomain(NewDomain(domain, metadata = metadata))
        val registration = InstructionBox.Register(RegisterBox.Domain(other))
        val instruction: InstructionBox = registration
        assertNull(instruction.extractAccountOrNull())
        val general = assertFailsWith<ClassCastException> { instruction.extractAccount() }
        val specific = assertFailsWith<ClassCastException> { registration.extractAccount() }
        assertEquals("Expected an account registration, got registration of Domain", general.message)
        assertEquals(general.message, specific.message)
    }
}
