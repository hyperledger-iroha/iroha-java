package jp.co.soramitsu.iroha2.testengine

import jp.co.soramitsu.iroha2.Genesis
import jp.co.soramitsu.iroha2.generated.ChainId
import jp.co.soramitsu.iroha2.generated.RawGenesisTransaction
import org.junit.jupiter.api.Test
import java.lang.annotation.Inherited
import java.util.UUID
import kotlin.reflect.KClass

/**
 * A test marked with this annotation awaits Iroha's deployment
 *
 * @param sources Genesis will be composed of the sources unique instructions
 * @param configs Peer environment entries in `NAME=value` form. Only the first `=`
 * separates the name and value, so `LOG_LEVEL=info,iroha_core=debug` keeps both directives.
 * Empty values are allowed. If a name occurs more than once, the last entry wins.
 * @param amount Number of peers
 */
@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Test
@Inherited
annotation class WithIroha(
    val sources: Array<KClass<out Genesis>> = [EmptyGenesis::class],
    val configs: Array<String> = [],
    val source: String = "",
    val amount: Int = 1,
    val executorSource: String = "",
)

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Test
@Inherited
annotation class WithIrohaManual(
    val apiUrls: Array<String> = [],
    val account: String = "",
    val publicKey: String = "",
    val privateKey: String = "",
    val dockerComposeFile: String = "",
)

/**
 * Empty genesis with no instructions
 */
open class EmptyGenesis :
    Genesis(
        RawGenesisTransaction(ChainId(UUID.randomUUID().toString()), EXECUTOR_FILE_NAME, null, emptyList(), "", emptyList(), emptyList()),
    )

const val IROHA_CONFIG_DELIMITER = "="

internal fun WithIroha.peerEnvironment(): Map<String, String> =
    configs.associate { config ->
        val parts = config.split(IROHA_CONFIG_DELIMITER, limit = 2)
        require(parts.size == 2 && parts[0].isNotBlank()) {
            "Each @WithIroha config must have a nonblank name followed by '=' and a value."
        }
        parts[0] to parts[1]
    }
