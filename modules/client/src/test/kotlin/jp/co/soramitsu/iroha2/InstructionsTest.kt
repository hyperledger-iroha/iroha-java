package jp.co.soramitsu.iroha2

import io.qameta.allure.Feature
import io.qameta.allure.Owner
import io.qameta.allure.Story
import jp.co.soramitsu.iroha2.annotations.Permission
import jp.co.soramitsu.iroha2.annotations.Sdk
import jp.co.soramitsu.iroha2.annotations.SdkTestId
import jp.co.soramitsu.iroha2.client.Iroha2Client
import jp.co.soramitsu.iroha2.generated.AccountId
import jp.co.soramitsu.iroha2.generated.AccountIdPredicateAtom
import jp.co.soramitsu.iroha2.generated.AccountIdProjectionOfPredicateMarker
import jp.co.soramitsu.iroha2.generated.Asset
import jp.co.soramitsu.iroha2.generated.AssetDefinitionId
import jp.co.soramitsu.iroha2.generated.AssetDefinitionIdProjectionOfPredicateMarker
import jp.co.soramitsu.iroha2.generated.AssetId
import jp.co.soramitsu.iroha2.generated.AssetIdProjectionOfPredicateMarker
import jp.co.soramitsu.iroha2.generated.AssetProjectionOfPredicateMarker
import jp.co.soramitsu.iroha2.generated.AssetType
import jp.co.soramitsu.iroha2.generated.AssetValue
import jp.co.soramitsu.iroha2.generated.CanBurnAssetWithDefinition
import jp.co.soramitsu.iroha2.generated.CanModifyAccountMetadata
import jp.co.soramitsu.iroha2.generated.CanModifyAssetMetadata
import jp.co.soramitsu.iroha2.generated.CanModifyDomainMetadata
import jp.co.soramitsu.iroha2.generated.CanTransferAsset
import jp.co.soramitsu.iroha2.generated.CompoundPredicateOfAsset
import jp.co.soramitsu.iroha2.generated.DomainId
import jp.co.soramitsu.iroha2.generated.DomainIdPredicateAtom
import jp.co.soramitsu.iroha2.generated.DomainIdProjectionOfPredicateMarker
import jp.co.soramitsu.iroha2.generated.Json
import jp.co.soramitsu.iroha2.generated.Metadata
import jp.co.soramitsu.iroha2.generated.RoleId
import jp.co.soramitsu.iroha2.query.QueryBuilder
import jp.co.soramitsu.iroha2.testengine.ALICE_ACCOUNT_ID
import jp.co.soramitsu.iroha2.testengine.ALICE_KEYPAIR
import jp.co.soramitsu.iroha2.testengine.AliceAndBobEachHave100Xor
import jp.co.soramitsu.iroha2.testengine.AliceHas100XorAndPermissionToMintAndBurn
import jp.co.soramitsu.iroha2.testengine.AliceHasPermissionToRegisterDomain
import jp.co.soramitsu.iroha2.testengine.AliceHasPermissionToUnregisterDomain
import jp.co.soramitsu.iroha2.testengine.AliceHasRoleWithAccessToBobsMetadata
import jp.co.soramitsu.iroha2.testengine.AliceWithTestAssets
import jp.co.soramitsu.iroha2.testengine.BOB_ACCOUNT_ID
import jp.co.soramitsu.iroha2.testengine.BOB_KEYPAIR
import jp.co.soramitsu.iroha2.testengine.BobCanManageRoles
import jp.co.soramitsu.iroha2.testengine.BobHasPermissionToRegisterDomain
import jp.co.soramitsu.iroha2.testengine.DEFAULT_ASSET_DEFINITION_ID
import jp.co.soramitsu.iroha2.testengine.DEFAULT_ASSET_ID
import jp.co.soramitsu.iroha2.testengine.DEFAULT_DOMAIN_ID
import jp.co.soramitsu.iroha2.testengine.DefaultGenesis
import jp.co.soramitsu.iroha2.testengine.FatGenesis
import jp.co.soramitsu.iroha2.testengine.IROHA_CONFIG_DELIMITER
import jp.co.soramitsu.iroha2.testengine.IrohaTest
import jp.co.soramitsu.iroha2.testengine.NewAccountWithMetadata
import jp.co.soramitsu.iroha2.testengine.NewDomainWithMetadata
import jp.co.soramitsu.iroha2.testengine.RubbishToTestMultipleGenesis
import jp.co.soramitsu.iroha2.testengine.StoreAssetWithMetadata
import jp.co.soramitsu.iroha2.testengine.WithDomainTransferredToBob
import jp.co.soramitsu.iroha2.testengine.WithIroha
import jp.co.soramitsu.iroha2.testengine.WithIrohaManual
import jp.co.soramitsu.iroha2.testengine.XorAndValAssets
import jp.co.soramitsu.iroha2.transaction.Burn
import jp.co.soramitsu.iroha2.transaction.Grant
import jp.co.soramitsu.iroha2.transaction.Instruction
import jp.co.soramitsu.iroha2.transaction.Mint
import jp.co.soramitsu.iroha2.transaction.Register
import jp.co.soramitsu.iroha2.transaction.RemoveKeyValue
import jp.co.soramitsu.iroha2.transaction.Revoke
import jp.co.soramitsu.iroha2.transaction.SetKeyValue
import jp.co.soramitsu.iroha2.transaction.Transfer
import jp.co.soramitsu.iroha2.transaction.Unregister
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.time.withTimeout
import org.apache.commons.lang3.RandomStringUtils.randomAlphabetic
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** Named regions in these tests supply examples for the Java SDK documentation. */
@Owner("akostyuchenko")
@Sdk("Java/Kotlin")
class InstructionsTest : IrohaTest<Iroha2Client>() {
    @Test
    @Disabled // EXAMPLE
    @WithIrohaManual(
        ["http://localhost:8080", "http://localhost:8081", "http://localhost:8082", "http://localhost:8083"],
        account = "7233bfc89dcbd68c19fde6ce6158225298ec1131b6a130d1aeb454c1ab5183c0${ACCOUNT_ID_DELIMITER}wonderland",
        "7233bfc89dcbd68c19fde6ce6158225298ec1131b6a130d1aeb454c1ab5183c0",
        "9ac47abf59b356e0bd7dcbbbb4dec080e302156a48ca907e47cb6aea1d32719e",
    )
    fun `register domain with manual initialized Iroha`(): Unit =
        runBlocking {
            val domainId = "new_domain_name".asDomainId()

            client.submit(Register.domain(domainId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            client
                .submit(QueryBuilder.findDomainById(domainId))!!
                .also { result -> assertEquals(result.id, domainId) }
        }

    @Test
    @Disabled // EXAMPLE
    @WithIrohaManual(
        account = "7233bfc89dcbd68c19fde6ce6158225298ec1131b6a130d1aeb454c1ab5183c0${ACCOUNT_ID_DELIMITER}wonderland",
        publicKey = "7233bfc89dcbd68c19fde6ce6158225298ec1131b6a130d1aeb454c1ab5183c0",
        privateKey = "9ac47abf59b356e0bd7dcbbbb4dec080e302156a48ca907e47cb6aea1d32719e",
        dockerComposeFile = "../../docker-compose/docker-compose.yaml",
    )
    fun `register domain with manual initialized Iroha via docker-compose`(): Unit =
        runBlocking {
            val domainId = "new_domain_name".asDomainId()

            client.submit(Register.domain(domainId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            client
                .submit(QueryBuilder.findDomainById(domainId))!!
                .also { result -> assertEquals(result.id, domainId) }
        }

    // #region java_register_domain
    @Test
    @WithIroha([AliceHasPermissionToRegisterDomain::class])
    @Feature("Domains")
    @Story("Account registers a domain")
    @Permission("no_permission_required")
    @SdkTestId("register_domain")
    fun `register domain`(): Unit =
        runBlocking {
            val domainId = "new_domain_name".asDomainId()

            client.submit(Register.domain(domainId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            client
                .submit(QueryBuilder.findDomainById(domainId))!!
                .also { result -> assertEquals(result.id, domainId) }
        }
    // #endregion java_register_domain

    // #region java_register_account
    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Accounts")
    @Story("Account registers an account")
    @Permission("no_permission_required")
    @SdkTestId("register_account")
    fun `register account`(): Unit =
        runBlocking {
            val accountId = AccountId(DEFAULT_DOMAIN_ID, generatePublicKey())

            client.submit(Register.account(accountId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            client
                .submit(QueryBuilder.findAccountById(accountId))!!
                .also { account -> assertEquals(account.id, accountId) }
        }
    // #endregion java_register_account

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Accounts")
    @Story("Account unregisters an account")
    @Permission("no_permission_required")
    @SdkTestId("unregister_account")
    fun `unregister account`(): Unit =
        runBlocking {
            val joeKeyPair = generateKeyPair()
            val joeId = AccountId(DEFAULT_DOMAIN_ID, joeKeyPair.public.toIrohaPublicKey())
            client.submit(Register.account(joeId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            client
                .submit(QueryBuilder.findAccountById(joeId))!!
                .also { account -> assertEquals(account.id, joeId) }

            client.submitAs(joeId, joeKeyPair, Unregister.account(joeId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            client
                .submit(QueryBuilder.findAccountById(joeId))
                .also { account -> assertNull(account) }
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account unregisters an asset")
    @Permission("no_permission_required")
    @SdkTestId("unregister_asset")
    fun `unregister asset`(): Unit =
        runBlocking {
            val assetDefinitionId = AssetDefinitionId(DEFAULT_DOMAIN_ID, "XSTUSD".asName())
            client
                .submit(Register.assetDefinition(assetDefinitionId, AssetType.numeric()))
                .also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            val assetId = AssetId(ALICE_ACCOUNT_ID, assetDefinitionId)
            client
                .submit(Register.asset(assetId, AssetValue.Numeric(0.asNumeric())))
                .also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            client
                .submit(QueryBuilder.findAssetById(assetId))!!
                .also { asset -> assertEquals(asset.id, assetId) }

            client
                .submit(Unregister.asset(assetId))
                .also { d ->
                    withTimeout(txTimeout) { d.await() }
                }
            client
                .submit(QueryBuilder.findAssetById(assetId))
                .also { asset -> assertNull(asset) }
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account unregisters an asset definition")
    @Permission("no_permission_required")
    @SdkTestId("unregister_asset_definition")
    fun `unregister asset definition`(): Unit =
        runBlocking {
            val assetDefinitionId = AssetDefinitionId(DEFAULT_DOMAIN_ID, "XSTUSD".asName())
            withTimeout(txTimeout) {
                client.submit(Register.assetDefinition(assetDefinitionId, AssetType.numeric())).await()
            }
            client
                .submit(Unregister.assetDefinition(assetDefinitionId))
                .also { d ->
                    withTimeout(txTimeout) { d.await() }
                }
            client
                .submit(
                    QueryBuilder.findAssetDefinitionById(assetDefinitionId),
                ).also { definition -> assertNull(definition) }
        }

    @Test
    @WithIroha([AliceHasPermissionToUnregisterDomain::class])
    @Feature("Domains")
    @Story("Account unregisters a domain")
    @Permission("CanUnregisterDomain")
    @SdkTestId("unregister_domain")
    fun `unregister domain`(): Unit =
        runBlocking {
            client
                .submit(Unregister.domain(AliceHasPermissionToUnregisterDomain.NEW_DOMAIN_ID))
                .also { d ->
                    withTimeout(txTimeout) { d.await() }
                }
            client
                .submit(
                    QueryBuilder.findDomainById(AliceHasPermissionToUnregisterDomain.NEW_DOMAIN_ID),
                ).also { domain -> assertNull(domain) }
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Accounts")
    @Story("Account registers an account")
    @Permission("no_permission_required")
    @SdkTestId("register_account_with_metadata")
    fun `register account with metadata`(): Unit =
        runBlocking {
            val addressKey = "address".asName()
            val phoneKey = "phone".asName()
            val emailKey = "email".asName()
            val cityKey = "city".asName()
            val addressValue = "address"
            val phoneValue = "phone"
            val emailValue = "email"
            val cityValue = "city"
            val metadata =
                Metadata(
                    mapOf(
                        Pair(addressKey, Json.writeValue(addressValue)),
                        Pair(phoneKey, Json.writeValue(phoneValue)),
                        Pair(emailKey, Json.writeValue(emailValue)),
                        Pair(cityKey, Json.writeValue(cityValue)),
                    ),
                )
            val newAccountId = AccountId(DEFAULT_DOMAIN_ID, generatePublicKey())
            client.submit(Register.account(newAccountId, metadata)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            val accountMetadata =
                client
                    .submit(
                        QueryBuilder.findAccountById(newAccountId),
                    )!!
                    .also { account -> assertEquals(account.id, newAccountId) }
                    .metadata
            assertEquals(4, accountMetadata.sortedMapOfName.size)
            assertEquals(addressValue, accountMetadata.sortedMapOfName[addressKey]!!.readValue())
            assertEquals(phoneValue, accountMetadata.sortedMapOfName[phoneKey]!!.readValue())
            assertEquals(emailValue, accountMetadata.sortedMapOfName[emailKey]!!.readValue())
            assertEquals(cityValue, accountMetadata.sortedMapOfName[cityKey]!!.readValue())
        }

    // #region java_register_asset
    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account registers an asset definition")
    @Permission("no_permission_required")
    @SdkTestId("register_asset_definition")
    fun `register asset`(): Unit =
        runBlocking {
            client.submit(Register.assetDefinition(DEFAULT_ASSET_DEFINITION_ID, AssetType.numeric())).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            val assetDefinitions =
                client.submit(
                    QueryBuilder.findAssetsDefinitions(),
                )

            assetDefinitions.find { it.id == DEFAULT_ASSET_DEFINITION_ID } ?: fail(
                "Expected query response contains assetDefinition $DEFAULT_ASSET_DEFINITION_ID, " +
                    "but it is not. Response was $assetDefinitions",
            )
        }
    // #endregion java_register_asset

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account registers an asset definition")
    @Permission("no_permission_required")
    @SdkTestId("register_asset_definition_with_store_value_type")
    fun `store asset`(): Unit =
        runBlocking {
            val pair1 = "key1".asName() to "bar"
            val pair2 = "key2".asName() to true
            val pair3 = "key3".asName() to 12345

            client
                .submit(
                    Register.assetDefinition(DEFAULT_ASSET_DEFINITION_ID, AssetType.Store()),
                    SetKeyValue.asset(DEFAULT_ASSET_ID, pair1.first, pair1.second),
                    SetKeyValue.asset(DEFAULT_ASSET_ID, pair2.first, pair2.second),
                    SetKeyValue.asset(DEFAULT_ASSET_ID, pair3.first, pair3.second),
                ).also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            val asset =
                client.submit(
                    QueryBuilder.findAssetById(DEFAULT_ASSET_ID),
                )

            assertEquals(DEFAULT_ASSET_ID.definition.name, asset?.id?.definition?.name)
            assertEquals(DEFAULT_ASSET_ID.definition.domain, asset?.id?.definition?.domain)
            when (val value = asset?.value) {
                is AssetValue.Store -> {
                    assertEquals(pair1.second, value.metadata.sortedMapOfName[pair1.first]!!.readValue())
                    assertEquals(pair2.second, value.metadata.sortedMapOfName[pair2.first]!!.readValue())
                    assertEquals(pair3.second, value.metadata.sortedMapOfName[pair3.first]!!.readValue())
                }

                else -> fail("Expected result asset value has type `AssetValue.Store`, but it was `${asset!!.value::class.simpleName}`")
            }

            // try to find saved assets by domain name
            val domainPredicate =
                CompoundPredicateOfAsset.Atom(
                    AssetProjectionOfPredicateMarker.Id(
                        AssetIdProjectionOfPredicateMarker.Definition(
                            AssetDefinitionIdProjectionOfPredicateMarker.Domain(
                                DomainIdProjectionOfPredicateMarker.Atom(
                                    DomainIdPredicateAtom.Equals(DEFAULT_DOMAIN_ID),
                                ),
                            ),
                        ),
                    ),
                )

            val assetsByDomainName = client.submit(QueryBuilder.findAssets(domainPredicate))
            assertEquals(1, assetsByDomainName.size)
            assertEquals(asset.id, assetsByDomainName.first().id)
        }

    @Test
    @WithIroha(
        [DefaultGenesis::class],
        configs = ["WSV_ACCOUNT_METADATA_LIMITS$IROHA_CONFIG_DELIMITER{\"max_entry_byte_size\": 65536, \"max_len\": 1048576}"],
    )
    @Feature("Accounts")
    @Story("Account metadata limit adjustment")
    @Permission("no_permission_required")
    @SdkTestId("account_metadata_limit_increased")
    fun `account metadata limit increased`(): Unit =
        runBlocking {
            val key = "key".asName()
            val value = randomAlphabetic(5000)

            // 5000 characters string would be rejected by Iroha with default WSV_ACCOUNT_METADATA_LIMITS config
            client
                .submit(SetKeyValue.account(ALICE_ACCOUNT_ID, key, Json.writeValue(value)))
                .also { d ->
                    withTimeout(txTimeout) { d.await() }
                }
        }

    @Test
    @Feature("Accounts")
    @Story("Account sets key value pair")
    @Permission("CanModifyDomainMetadata")
    @SdkTestId("modify_metadata_for_another_account_domain_definition")
    @WithIroha([BobHasPermissionToRegisterDomain::class])
    fun `domain metadata set key value with permissions`(): Unit =
        runBlocking {
            val domainId = DomainId(randomAlphabetic(10).asName())

            client
                .submitAs(
                    BOB_ACCOUNT_ID,
                    BOB_KEYPAIR,
                    Register.domain(domainId),
                    Grant.accountPermission(CanModifyDomainMetadata(domainId), ALICE_ACCOUNT_ID),
                ).also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            client.submit(SetKeyValue.domain(domainId, randomAlphabetic(10).asName(), Json.writeValue(randomAlphabetic(10)))).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Accounts")
    @Story("Account sets key value pair")
    @Permission("CanModifyAssetMetadata")
    @SdkTestId("modify_metadata_for_another_account_asset_definition")
    fun `grant access to asset key-value and then revoke`(): Unit =
        runBlocking {
            val aliceAssetId = DEFAULT_ASSET_ID
            val permission = CanModifyAssetMetadata(aliceAssetId)

            client
                .submit(
                    Register.assetDefinition(aliceAssetId.definition, AssetType.Store()),
                    // grant by Alice to Bob permissions to set key value in Asset.Store
                    Grant.accountPermission(
                        permission,
                        BOB_ACCOUNT_ID,
                    ),
                ).also { d ->
                    withTimeout(txTimeout) { d.await() }
                }
            client.submitAs(BOB_ACCOUNT_ID, BOB_KEYPAIR, SetKeyValue.asset(aliceAssetId, "foo".asName(), "bar")).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            val asset = client.submit(QueryBuilder.findAssetById(aliceAssetId))

            assertEquals(aliceAssetId.definition.name, asset?.id?.definition?.name)
            assertEquals(aliceAssetId.definition.domain, asset?.id?.definition?.domain)
            when (val value = asset?.value) {
                is AssetValue.Store -> assertEquals("bar", value.metadata.sortedMapOfName["foo".asName()]!!.readValue())
                else -> fail("Expected result asset value has type `AssetValue.Store`, but it was `${asset!!.value::class.simpleName}`")
            }

            client.submit(Revoke.accountPermission(permission, BOB_ACCOUNT_ID)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            client
                .submit(
                    QueryBuilder.findPermissionsByAccountId(BOB_ACCOUNT_ID).signAs(BOB_ACCOUNT_ID, BOB_KEYPAIR),
                ).also { permissions -> assertTrue { permissions.isEmpty() } }
        }

    // #region java_mint_asset
    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account mints an asset")
    @Permission("no_permission_required")
    @SdkTestId("mint_asset_for_account_in_same_domain")
    fun `mint asset`(): Unit =
        runBlocking {
            client
                .submit(
                    Register.assetDefinition(DEFAULT_ASSET_DEFINITION_ID, AssetType.numeric()),
                    Mint.asset(DEFAULT_ASSET_ID, BigDecimal(5)),
                ).also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            val byAccountIdFilter =
                CompoundPredicateOfAsset.Atom(
                    AssetProjectionOfPredicateMarker.Id(
                        AssetIdProjectionOfPredicateMarker.Account(
                            AccountIdProjectionOfPredicateMarker.Atom(
                                AccountIdPredicateAtom.Equals(
                                    ALICE_ACCOUNT_ID,
                                ),
                            ),
                        ),
                    ),
                )
            client.submit(QueryBuilder.findAssets(byAccountIdFilter)).also { result ->
                assertEquals(
                    5,
                    result
                        .get(DEFAULT_ASSET_ID)!!
                        .value
                        .cast<AssetValue.Numeric>()
                        .numeric
                        .asInt(),
                )
            }
        }
    // #endregion java_mint_asset

    @Test
    @WithIroha([AliceHas100XorAndPermissionToMintAndBurn::class])
    @Feature("Assets")
    @Story("Account burns an asset")
    @Permission("no_permission_required")
    @SdkTestId("burn_asset_for_account_in_same_domain")
    fun `burn asset`(): Unit =
        runBlocking {
            val byAccountIdFilter =
                CompoundPredicateOfAsset.Atom(
                    AssetProjectionOfPredicateMarker.Id(
                        AssetIdProjectionOfPredicateMarker.Account(
                            AccountIdProjectionOfPredicateMarker.Atom(
                                AccountIdPredicateAtom.Equals(
                                    ALICE_ACCOUNT_ID,
                                ),
                            ),
                        ),
                    ),
                )
            // check balance before burn
            val query =
                QueryBuilder
                    .findAssets(byAccountIdFilter)
                    .signAs(client.authority, client.keyPair)
            var result = client.submit(query)
            assertEquals(
                100,
                result
                    .get(DEFAULT_ASSET_ID)!!
                    .value
                    .cast<AssetValue.Numeric>()
                    .numeric
                    .asInt(),
            )

            client.submit(Burn.asset(DEFAULT_ASSET_ID, BigDecimal(50))).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            // check balance after burn
            result = client.submit(query)
            assertEquals(
                50,
                result
                    .get(DEFAULT_ASSET_ID)!!
                    .value
                    .cast<AssetValue.Numeric>()
                    .numeric
                    .asInt(),
            )
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account burns an asset")
    @Permission("CanBurnAssetsWithDefinition")
    @SdkTestId("burn_other_user_xasset")
    fun `burn other user asset`(): Unit =
        runBlocking {
            client
                .submit(
                    Register.assetDefinition(DEFAULT_ASSET_DEFINITION_ID, AssetType.numeric()),
                    Mint.asset(DEFAULT_ASSET_ID, BigDecimal(100)),
                    Grant.accountPermission(
                        CanBurnAssetWithDefinition(DEFAULT_ASSET_DEFINITION_ID),
                        BOB_ACCOUNT_ID,
                    ),
                ).also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            client.submit(Burn.asset(DEFAULT_ASSET_ID, BigDecimal(50))).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            val byAccountIdFilter =
                CompoundPredicateOfAsset.Atom(
                    AssetProjectionOfPredicateMarker.Id(
                        AssetIdProjectionOfPredicateMarker.Account(
                            AccountIdProjectionOfPredicateMarker.Atom(
                                AccountIdPredicateAtom.Equals(
                                    ALICE_ACCOUNT_ID,
                                ),
                            ),
                        ),
                    ),
                )
            val result = client.submit(QueryBuilder.findAssets(byAccountIdFilter))
            assertEquals(
                50,
                result
                    .get(DEFAULT_ASSET_ID)!!
                    .value
                    .cast<AssetValue.Numeric>()
                    .numeric
                    .asInt(),
            )
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Accounts")
    @Story("Account changes account metadata")
    @Permission("CanSetKeyValueInAccount")
    @SdkTestId("change_account_metadata_by_granted_account")
    fun `change user account metadata`(): Unit =
        runBlocking {
            val saltKey = "salt"

            // grant permission to Alice to change Bob's account metadata
            client
                .submitAs(
                    BOB_ACCOUNT_ID,
                    BOB_KEYPAIR,
                    Grant.accountPermission(
                        CanModifyAccountMetadata(BOB_ACCOUNT_ID),
                        ALICE_ACCOUNT_ID,
                    ),
                ).also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            // add/update salt value in Bob's account metadata
            val salt = randomAlphabetic(10)
            client
                .submit(SetKeyValue.account(BOB_ACCOUNT_ID, saltKey.asName(), salt))
                .also { d ->
                    withTimeout(txTimeout) { d.await() }
                }

            // check new metadata in Bob's account
            val bobAccountMetadata = client.submit(QueryBuilder.findAccountById(BOB_ACCOUNT_ID))!!.metadata.sortedMapOfName
            assertEquals(salt, bobAccountMetadata["salt".asName()]!!.readValue())
        }

    @Test
    @WithIroha([AliceAndBobEachHave100Xor::class, AliceHasPermissionToRegisterDomain::class])
    @Feature("Assets")
    @Story("Account transfers assets")
    @Permission("CanTransferUserAsset")
    @SdkTestId("transfer_asset")
    fun `transfer asset`(): Unit =
        runBlocking {
            val aliceAssetId = DEFAULT_ASSET_ID
            val bobAssetId = AliceAndBobEachHave100Xor.BOB_ASSET_ID

            assertEquals(100, getAccountAmount(aliceAssetId))
            assertEquals(100, getAccountAmount(bobAssetId))

            client.submit(Transfer.asset(aliceAssetId, BigDecimal(40), BOB_ACCOUNT_ID)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            assertEquals(60, getAccountAmount(aliceAssetId))
            assertEquals(140, getAccountAmount(bobAssetId))

            client.submitAs(BOB_ACCOUNT_ID, BOB_KEYPAIR, Transfer.asset(bobAssetId, BigDecimal(40), ALICE_ACCOUNT_ID)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            assertEquals(100, getAccountAmount(aliceAssetId))
            assertEquals(100, getAccountAmount(bobAssetId))

            val joeDomain = "joe_domain".asDomainId()
            client.submit(Register.domain(joeDomain)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            val joeKeyPair = generateKeyPair()
            val joeId = AccountId(joeDomain, joeKeyPair.public.toIrohaPublicKey())
            client.submit(Register.account(joeId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            client.submit(Grant.accountPermission(CanTransferAsset(aliceAssetId), joeId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            client.submitAs(BOB_ACCOUNT_ID, BOB_KEYPAIR, Transfer.asset(aliceAssetId, BigDecimal(40), BOB_ACCOUNT_ID)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            assertEquals(60, getAccountAmount(aliceAssetId))
            assertEquals(140, getAccountAmount(bobAssetId))
        }

    @Test
    @WithIroha([StoreAssetWithMetadata::class])
    @Feature("Assets")
    @Story("Account removes asset metadata")
    @Permission("no_permission_required")
    @SdkTestId("remove_asset_metadata")
    fun `remove asset`(): Unit =
        runBlocking {
            val assetId = StoreAssetWithMetadata.ASSET_ID
            val assetKey = StoreAssetWithMetadata.ASSET_KEY

            val assetBefore = getAsset(assetId)
            val value =
                assetBefore.value
                    .cast<AssetValue.Store>()
                    .metadata.sortedMapOfName[assetKey]!!
            assertEquals(StoreAssetWithMetadata.ASSET_VALUE, value.readValue())
            client.submit(RemoveKeyValue.asset(assetId, assetKey)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            val assetAfter = getAsset(assetId)
            assert(
                assetAfter.value
                    .cast<AssetValue.Store>()
                    .metadata.sortedMapOfName
                    .isEmpty(),
            )
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account registers a fixed-scale asset definition")
    @Permission("no_permission_required")
    @SdkTestId("register_fixed_asset_definition")
    fun `register fixed asset definition`(): Unit =
        runBlocking {
            registerFixedAssetDefinition()
            val definition = client.submit(QueryBuilder.findAssetDefinitionById(DEFAULT_ASSET_DEFINITION_ID))
            assertEquals(AssetType.numeric(DEFAULT_SCALE.toLong()), assertNotNull(definition).type)
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account mints fractional amounts")
    @Permission("no_permission_required")
    @SdkTestId("mint_fixed_asset")
    fun `mint fixed asset`(): Unit =
        runBlocking {
            registerFixedAssetDefinition()
            var expected = BigDecimal.ZERO
            assertFixedBalance(expected)
            for (scale in 0..DEFAULT_SCALE) {
                val amount = BigDecimal.ONE.movePointLeft(scale)
                withTimeout(txTimeout) { client.submit(Mint.asset(DEFAULT_ASSET_ID, amount)).await() }
                expected += amount
                assertFixedBalance(expected)
            }
        }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account burns fractional amounts")
    @Permission("no_permission_required")
    @SdkTestId("burn_fixed_asset")
    fun `burn fixed asset`(): Unit =
        runBlocking {
            registerFixedAssetDefinition()
            var expected = BigDecimal.TEN
            withTimeout(txTimeout) { client.submit(Mint.asset(DEFAULT_ASSET_ID, expected)).await() }
            assertFixedBalance(expected)
            for (scale in 0..DEFAULT_SCALE) {
                val amount = BigDecimal.ONE.movePointLeft(scale)
                withTimeout(txTimeout) { client.submit(Burn.asset(DEFAULT_ASSET_ID, amount)).await() }
                expected -= amount
                assertFixedBalance(expected)
            }
        }

    private suspend fun registerFixedAssetDefinition() {
        val type = AssetType.numeric(DEFAULT_SCALE.toLong())
        withTimeout(txTimeout) { client.submit(Register.assetDefinition(DEFAULT_ASSET_DEFINITION_ID, type)).await() }
    }

    private suspend fun assertFixedBalance(expected: BigDecimal) {
        val balance =
            client
                .submit(QueryBuilder.findAssetById(DEFAULT_ASSET_ID))
                ?.value
                ?.cast<AssetValue.Numeric>()
                ?.numeric
                ?.asBigDecimal() ?: BigDecimal.ZERO
        assertTrue(expected.compareTo(balance) == 0, "Expected balance $expected, found $balance")
    }

    @Test
    @WithIroha([DefaultGenesis::class])
    @Feature("Assets")
    @Story("Account registers an asset definition")
    @Permission("no_permission_required")
    @SdkTestId("register_asset_definition_with_metadata")
    fun `register asset with metadata`(): Unit =
        runBlocking {
            val assetKey = "asset_metadata_key".asName()
            val assetValue = "some string value"
            val metadata = Metadata(mapOf(assetKey to Json.writeValue(assetValue)))

            client.submit(Register.assetDefinition(DEFAULT_ASSET_DEFINITION_ID, AssetType.Store(), metadata = metadata)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            client
                .submit(QueryBuilder.findAssetDefinitionById(DEFAULT_ASSET_DEFINITION_ID))!!
                .also { assertEquals(assetValue, it.metadata.sortedMapOfName[assetKey]!!.readValue()) }
        }

    @Test
    @WithIroha([DefaultGenesis::class, AliceHasPermissionToRegisterDomain::class])
    @Feature("Domains")
    @Story("Account registers a domain")
    @Permission("no_permission_required")
    @SdkTestId("register_existence_domain")
    fun `double domain registration should fail`(): Unit =
        runBlocking {
            val domainId = UUID.randomUUID().toString().asDomainId()
            client.submit(Register.domain(domainId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            assertThrows<TransactionRejectedException> {
                runBlocking { client.submit(Register.domain(domainId)) }
                    .also { d ->
                        withTimeout(txTimeout) { d.await() }
                    }
            }
        }

    private val bobRoleId = RoleId("BOB_ASSET_ACCESS".asName())
    private val bobStoreId = AssetId(BOB_ACCOUNT_ID, AssetDefinitionId("Kingdom".asDomainId(), "kita".asName()))

    private suspend fun submitAsBob(vararg instructions: Instruction) {
        withTimeout(txTimeout) { client.submitAs(BOB_ACCOUNT_ID, BOB_KEYPAIR, *instructions).await() }
    }

    private suspend fun registerBobStore() {
        submitAsBob(
            Register.domain(bobStoreId.definition.domain),
            Register.assetDefinition(bobStoreId.definition, AssetType.Store()),
            SetKeyValue.asset(bobStoreId, "key".asName(), "initial"),
        )
    }

    @Test
    @WithIroha([BobCanManageRoles::class])
    @Feature("Roles")
    @Story("Account registers a role")
    @Permission("no_permission_required")
    @SdkTestId("register_role")
    fun `register role`(): Unit =
        runBlocking {
            submitAsBob(Register.role(BOB_ACCOUNT_ID, bobRoleId))
            val role = client.submit(QueryBuilder.findRoles()).single { it.id == bobRoleId }
            assertTrue(role.permissions.isEmpty())
        }

    @Test
    @WithIroha([BobCanManageRoles::class, BobHasPermissionToRegisterDomain::class])
    @Feature("Roles")
    @Story("Role owner attaches a permission")
    @Permission("no_permission_required")
    @SdkTestId("attach_permissions_to_role")
    fun `attach permissions to role`(): Unit =
        runBlocking {
            registerBobStore()
            submitAsBob(Register.role(BOB_ACCOUNT_ID, bobRoleId))
            val permission = CanModifyAssetMetadata(bobStoreId)
            submitAsBob(Grant.rolePermission(permission, bobRoleId))

            val role = client.submit(QueryBuilder.findRoles()).single { it.id == bobRoleId }
            val attached = role.permissions.single()
            assertEquals(permission.asRaw().name, attached.name)
            assertEquals(permission, attached.payload.readValue<CanModifyAssetMetadata>())
        }

    @Test
    @WithIroha([BobCanManageRoles::class])
    @Feature("Roles")
    @Story("Role owner grants a role to another account")
    @Permission("no_permission_required")
    @SdkTestId("grant_role_to_account")
    fun `grant role to account`(): Unit =
        runBlocking {
            submitAsBob(Register.role(BOB_ACCOUNT_ID, bobRoleId))
            submitAsBob(Grant.accountRole(bobRoleId, ALICE_ACCOUNT_ID))
            assertTrue(bobRoleId in client.submit(QueryBuilder.findRolesByAccountId(ALICE_ACCOUNT_ID)))
        }

    @Test
    @WithIroha([BobCanManageRoles::class, BobHasPermissionToRegisterDomain::class])
    @Feature("Assets")
    @Story("Role recipient updates another account's asset metadata")
    @Permission("CanModifyAssetMetadata")
    @SdkTestId("set_key_value_in_foreign_asset_after_granting_role")
    fun `role recipient sets metadata on a foreign asset`(): Unit =
        runBlocking {
            registerBobStore()
            submitAsBob(
                Register.role(BOB_ACCOUNT_ID, bobRoleId, CanModifyAssetMetadata(bobStoreId)),
                Grant.accountRole(bobRoleId, ALICE_ACCOUNT_ID),
            )
            val key = "key".asName()
            withTimeout(txTimeout) { client.submit(SetKeyValue.asset(bobStoreId, key, "value")).await() }
            val metadata = getAsset(bobStoreId).value.cast<AssetValue.Store>().metadata
            assertEquals("value", metadata.sortedMapOfName[key]!!.readValue<String>())
        }

    @Test
    @WithIroha([BobCanManageRoles::class])
    @Feature("Roles")
    @Story("Revoking a role removes membership but keeps the role")
    @Permission("no_permission_required")
    @SdkTestId("revoke_role_from_account")
    fun `revoke role from account`(): Unit =
        runBlocking {
            submitAsBob(Register.role(BOB_ACCOUNT_ID, bobRoleId), Grant.accountRole(bobRoleId, ALICE_ACCOUNT_ID))
            submitAsBob(Revoke.accountRole(bobRoleId, ALICE_ACCOUNT_ID))
            assertTrue(client.submit(QueryBuilder.findRolesByAccountId(ALICE_ACCOUNT_ID)).isEmpty())
            assertTrue(client.submit(QueryBuilder.findRoles()).any { it.id == bobRoleId })
        }

    @Test
    @WithIroha([BobCanManageRoles::class])
    @Feature("Roles")
    @Story("Role owner unregisters a role")
    @Permission("CanManageRoles")
    @SdkTestId("unregister_role")
    fun `unregister role`(): Unit =
        runBlocking {
            submitAsBob(Register.role(BOB_ACCOUNT_ID, bobRoleId))
            submitAsBob(Unregister.role(bobRoleId))
            assertTrue(client.submit(QueryBuilder.findRoles()).none { it.id == bobRoleId })
        }

    @Test
    @WithIroha(
        [
            DefaultGenesis::class,
            AliceHas100XorAndPermissionToMintAndBurn::class,
            StoreAssetWithMetadata::class,
            AliceHasRoleWithAccessToBobsMetadata::class,
            AliceWithTestAssets::class,
            AliceAndBobEachHave100Xor::class,
            XorAndValAssets::class,
            NewAccountWithMetadata::class,
            NewDomainWithMetadata::class,
            RubbishToTestMultipleGenesis::class,
        ],
    )
    @Feature("Configurations")
    @Permission("no_permission_required")
    fun `multiple genesis`(): Unit =
        runBlocking {
            val assetId = StoreAssetWithMetadata.ASSET_ID
            val assetKey = StoreAssetWithMetadata.ASSET_KEY

            val assetBefore = getAsset(assetId)
            assertEquals(
                StoreAssetWithMetadata.ASSET_VALUE,
                assetBefore.value
                    .cast<AssetValue.Store>()
                    .metadata.sortedMapOfName[assetKey]!!
                    .readValue(),
            )
            client
                .submit(QueryBuilder.findAccountById(ALICE_ACCOUNT_ID).signAs(BOB_ACCOUNT_ID, BOB_KEYPAIR))
                .also { alice ->
                    assertEquals(
                        RubbishToTestMultipleGenesis.ALICE_KEY_VALUE,
                        alice!!.metadata.sortedMapOfName[RubbishToTestMultipleGenesis.ALICE_KEY_VALUE.asName()]!!.readValue(),
                    )
                }
            client
                .submit(QueryBuilder.findAccountById(BOB_ACCOUNT_ID).signAs(BOB_ACCOUNT_ID, BOB_KEYPAIR))
                .also { bob ->
                    assertEquals(
                        RubbishToTestMultipleGenesis.BOB_KEY_VALUE,
                        bob!!.metadata.sortedMapOfName[RubbishToTestMultipleGenesis.BOB_KEY_VALUE.asName()]!!.readValue(),
                    )
                }
            client
                .submit(QueryBuilder.findDomainById(DEFAULT_DOMAIN_ID))
                .also { domain ->
                    assertEquals(
                        RubbishToTestMultipleGenesis.DOMAIN_KEY_VALUE,
                        domain!!.metadata.sortedMapOfName[RubbishToTestMultipleGenesis.DOMAIN_KEY_VALUE.asName()]!!.readValue(),
                    )
                }
        }

    @Test
    @WithIroha([WithDomainTransferredToBob::class])
    @Feature("Domains")
    @Story("Account transfers domain ownership")
    @SdkTestId("transfer_domain_ownership_in_genesis")
    fun `transfer domain ownership in genesis`(): Unit =
        runBlocking {
            val key = randomAlphabetic(5).asName()
            val value = randomAlphabetic(5)
            client.submitAs(BOB_ACCOUNT_ID, BOB_KEYPAIR, SetKeyValue.domain(WithDomainTransferredToBob.DOMAIN_ID, key, value)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            val extractedValue: String =
                client
                    .submit(QueryBuilder.findDomainById(WithDomainTransferredToBob.DOMAIN_ID))!!
                    .metadata.sortedMapOfName[key]!!
                    .readValue()
            assertEquals(value, extractedValue)
        }

    @Test
    @WithIroha([DefaultGenesis::class, AliceHasPermissionToRegisterDomain::class])
    @Feature("Domains")
    @Story("Account transfers domain ownership")
    @SdkTestId("transfer_domain_ownership")
    fun `transfer domain ownership`(): Unit =
        runBlocking {
            val domainId = "Kingdom".asDomainId()
            client.submit(Register.domain(domainId)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            assertFailsWith(TransactionRejectedException::class) {
                client
                    .submitAs(
                        BOB_ACCOUNT_ID,
                        BOB_KEYPAIR,
                        SetKeyValue.domain(domainId, randomAlphabetic(5).asName(), randomAlphabetic(5)),
                    ).also { d ->
                        withTimeout(txTimeout) { d.await() }
                    }
            }
            val query =
                QueryBuilder
                    .findDomainById(domainId)
                    .signAs(ALICE_ACCOUNT_ID, ALICE_KEYPAIR)
            var kingdomDomainOwnedBy = client.submit(query)!!.ownedBy
            assertEquals(ALICE_ACCOUNT_ID, kingdomDomainOwnedBy)

            client.submit(Transfer.domain(ALICE_ACCOUNT_ID, domainId, BOB_ACCOUNT_ID)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }
            kingdomDomainOwnedBy = client.submit(query)!!.ownedBy
            assertEquals(BOB_ACCOUNT_ID, kingdomDomainOwnedBy)

            val key = randomAlphabetic(5).asName()
            val value = randomAlphabetic(5)
            client.submitAs(BOB_ACCOUNT_ID, BOB_KEYPAIR, SetKeyValue.domain(domainId, key, value)).also { d ->
                withTimeout(txTimeout) { d.await() }
            }

            val extractedValue: String =
                client
                    .submit(QueryBuilder.findDomainById(domainId))!!
                    .metadata.sortedMapOfName[key]!!
                    .readValue()
            assertEquals(value, extractedValue)
        }

    @Test
    @Permission("no_permission_required")
    @Feature("Сonfiguration")
    @Story("Initiator starts network with fat genesis")
    @SdkTestId("initiator_start_network_with_fat_genesis")
    @WithIroha([FatGenesis::class])
    fun `fat genesis apply`(): Unit =
        runBlocking {
            client
                .submit(QueryBuilder.findAccounts())
                .also { accounts -> assert(accounts.any { it.id == ALICE_ACCOUNT_ID }) }
                .also { accounts -> assert(accounts.any { it.id == BOB_ACCOUNT_ID }) }
        }

    private suspend fun getAccountAmount(assetId: AssetId = DEFAULT_ASSET_ID) =
        client
            .submit(
                QueryBuilder
                    .findAssetById(assetId),
            )!!
            .value
            .let { value ->
                (value as AssetValue.Numeric).numeric.asLong()
            }

    private suspend fun getAsset(assetId: AssetId? = null) =
        client.submit(
            QueryBuilder
                .findAssetById(assetId ?: DEFAULT_ASSET_ID),
        )!!

    private fun List<Asset>.get(id: AssetId) = this.find { it.id == id }
}
