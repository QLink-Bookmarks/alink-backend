package com.arcalinki.ai.service

import com.arcalinki.ai.client.AiClient
import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.ai.repository.table.AiProviders
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.crypto.ApiKeyCipher
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.config.SecurityConfig
import com.arcalinki.di.pluginModule
import com.arcalinki.di.repositoryModule
import com.arcalinki.di.serviceModule
import com.arcalinki.plugin.configureDocs
import com.arcalinki.plugin.configureRequestValidation
import com.arcalinki.plugin.configureResources
import com.arcalinki.plugin.configureRouting
import com.arcalinki.plugin.configureSecurity
import com.arcalinki.plugin.configureSerialization
import com.arcalinki.plugin.configureStatusPages
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.FakeAiClient
import com.arcalinki.support.ServiceTestEnvironment
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.koin.dsl.module
import org.koin.ktor.plugin.KoinIsolated
import java.util.concurrent.atomic.AtomicInteger

class AiAdminHttpContractTest :
    BaseServiceTest({
        val tx = koinGet<TransactionRunner>()
        val users = koinGet<UserRepository>()
        val providers = koinGet<AiProviderRepository>()
        val keys = koinGet<UserProviderRepository>()

        Given("Ktor, PostgreSQL과 테스트 제공자") {
            lateinit var admin: User
            lateinit var nonAdmin: User
            lateinit var nextAdmin: User
            lateinit var provider: AiProvider

            beforeTest {
                if (it.type != TestType.Test) {
                    return@beforeTest
                }
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            nonAdmin = users.insert(UserFixture.createRandomValidUser())
                            admin = users.insert(UserFixture.createRandomValidSuperAdmin())
                            nextAdmin = users.insert(UserFixture.createRandomValidSuperAdmin())
                            provider =
                                providers.insert(AiFixture.createRandomValidAiProvider(type = AiProviderType.OPENAI))
                        }
                    }.await()
            }

            afterTest { (test, _) ->
                if (test.type != TestType.Test) {
                    return@afterTest
                }
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            AiProviders.deleteWhere { AiProviders.id eq provider.id!! }
                            users.deleteById(admin.id!!)
                            users.deleteById(nonAdmin.id!!)
                            users.deleteById(nextAdmin.id!!)
                        }
                    }.await()
            }

            When("공용 키를 HTTP로 요청하면") {
                Then("관리자 권한을 확인하고 계약의 응답 구조를 반환한다") {
                    val config = ServiceTestEnvironment.applicationConfig()
                    val jwt =
                        Algorithm.HMAC256(
                            SecurityConfig
                                .from(config)
                                .jwtSecret,
                        )

                    fun token(user: User) =
                        JWT
                            .create()
                            .withSubject(
                                user.id
                                    .toString(),
                            ).withClaim("role", Role.SUPER_ADMIN.name)
                            .sign(jwt)

                    val providerId = provider.id!!
                    val keyPath = "/api/ai/providers/$providerId/shared-key"
                    val apiKey = "dummy-http-key-${RandomFixture.randomId()}"
                    val vendor = FakeAiClient()
                    val adminToken = token(admin)

                    testApplication {
                        environment { this.config = MapApplicationConfig() }
                        application { configureAiHttpContract(config = config, vendor = vendor) }

                        client
                            .get(keyPath)
                            .status shouldBe HttpStatusCode.Unauthorized
                        client
                            .get(keyPath) { bearerAuth(token(nonAdmin)) }
                            .status shouldBe HttpStatusCode.Forbidden
                        client
                            .get(keyPath) { bearerAuth(adminToken) }
                            .successData() shouldBe
                            Json
                                .parseToJsonElement("""{"lastFour":null}""")
                                .jsonObject

                        val malformed =
                            client.put(keyPath) {
                                bearerAuth(adminToken)
                                contentType(ContentType.Application.Json)
                                setBody("""{"apiKey":"$apiKey" """)
                            }
                        malformed.status shouldBe HttpStatusCode.BadRequest
                        malformed
                            .bodyAsText()
                            .contains(apiKey) shouldBe false

                        val masked = buildJsonObject { put("lastFour", apiKey.takeLast(4)) }
                        client
                            .put(keyPath) {
                                bearerAuth(adminToken)
                                contentType(ContentType.Application.Json)
                                setBody(buildJsonObject { put("apiKey", apiKey) }.toString())
                            }.successData() shouldBe masked
                        client
                            .get(keyPath) { bearerAuth(adminToken) }
                            .successData() shouldBe masked
                        (
                            vendor.requestedApiKeys
                                .single() == apiKey
                        ) shouldBe true
                    }
                }
            }

            When("두 관리자의 최초 등록 요청이 같은 제공자에서 겹치면") {
                Then("공용 행 한 건을 만들고 첫 관리자와 행 ID를 유지한다") {
                    val config = ServiceTestEnvironment.applicationConfig()
                    val jwt =
                        Algorithm.HMAC256(
                            SecurityConfig
                                .from(config)
                                .jwtSecret,
                        )

                    fun token(user: User) =
                        JWT
                            .create()
                            .withSubject(
                                user.id
                                    .toString(),
                            ).withClaim("role", user.role.name)
                            .sign(jwt)

                    val providerId = provider.id!!
                    val keyPath = "/api/ai/providers/$providerId/shared-key"
                    val validatingRequests = AtomicInteger()
                    val firstValidating = CompletableDeferred<Unit>()
                    val finishFirstValidation = CompletableDeferred<Unit>()
                    val secondValidating = CompletableDeferred<Unit>()
                    val vendor =
                        object : AiClient by FakeAiClient() {
                            override suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse {
                                if (validatingRequests.incrementAndGet() == 1) {
                                    firstValidating.complete(Unit)
                                    withTimeout(10_000) { finishFirstValidation.await() }
                                } else {
                                    secondValidating.complete(Unit)
                                }
                                return AiApiKeyClientResponse.Success
                            }
                        }

                    testApplication {
                        environment { this.config = MapApplicationConfig() }
                        application { configureAiHttpContract(config = config, vendor = vendor) }

                        suspend fun putKey(
                            user: User,
                            key: String,
                        ) = client
                            .put(keyPath) {
                                bearerAuth(token(user))
                                contentType(ContentType.Application.Json)
                                setBody(buildJsonObject { put("apiKey", key) }.toString())
                            }.successData()

                        suspend fun sharedIds() =
                            CoroutineScope(Dispatchers.IO)
                                .async {
                                    tx.readOnly {
                                        keys
                                            .findAllByRole(Role.SUPER_ADMIN)
                                            .filter { it.providerId == providerId }
                                            .map { it.userId to it.id }
                                    }
                                }.await()

                        val submitted = List(2) { "dummy-concurrent-${RandomFixture.randomId()}" }
                        val responses =
                            coroutineScope {
                                val first = async { putKey(user = admin, key = submitted[0]) }
                                withTimeout(10_000) { firstValidating.await() }
                                val second =
                                    async(start = CoroutineStart.UNDISPATCHED) {
                                        putKey(user = nextAdmin, key = submitted[1])
                                    }
                                try {
                                    withTimeoutOrNull(250) { secondValidating.await() } shouldBe null
                                } finally {
                                    finishFirstValidation.complete(Unit)
                                }
                                listOf(first, second).awaitAll()
                            }
                        responses shouldBe submitted.map { key -> buildJsonObject { put("lastFour", key.takeLast(4)) } }

                        val first = sharedIds().single()
                        first.first shouldBe admin.id
                        putKey(user = nextAdmin, key = "dummy-rotation-${RandomFixture.randomId()}")
                        sharedIds() shouldBe listOf(first)
                    }
                }
            }
        }
    })

private fun Application.configureAiHttpContract(
    config: ApplicationConfig,
    vendor: AiClient,
) {
    val tx = koinGet<TransactionRunner>()
    val cipher = koinGet<ApiKeyCipher>()
    install(KoinIsolated) {
        modules(
            pluginModule(config),
            repositoryModule(),
            serviceModule(),
            module {
                single { tx }
                single { cipher }
                single { AiClientRouter(clients = listOf(vendor)) }
            },
        )
    }
    configureSerialization()
    configureSecurity()
    configureResources()
    configureDocs()
    configureStatusPages()
    configureRequestValidation()
    configureRouting()
}

private suspend fun HttpResponse.successData(): JsonObject {
    status shouldBe HttpStatusCode.OK
    val envelope =
        Json
            .parseToJsonElement(bodyAsText())
            .jsonObject
    envelope.getValue("success") shouldBe JsonPrimitive(true)
    return envelope
        .getValue("data")
        .jsonObject
}
