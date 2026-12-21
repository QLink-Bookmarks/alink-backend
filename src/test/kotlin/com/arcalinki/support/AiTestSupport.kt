package com.arcalinki.support

import com.arcalinki.ai.client.AiClient
import com.arcalinki.ai.client.AiClientReply
import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.client.apiKeyHttpFailure
import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientRequest
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.crypto.ApiKeyCipher
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.koin.dsl.module

fun aiTestModule() =
    module {
        single {
            ApiKeyCipher(
                keyBase64 = TEST_AI_API_KEY_ENCRYPTION_KEY_BASE64,
                invalidKeyErrorCode = ErrorCode.CONFIG_AI_API_KEY_ENCRYPTION_KEY_INVALID,
            )
        }

        single {
            FakeAiClient()
        }

        single<AiClientRouter> {
            AiClientRouter(
                clients = listOf(get<FakeAiClient>()),
            )
        }
    }

class FakeAiClient : AiClient {
    override val providerType: AiProviderType = AiProviderType.OPENAI
    var linkId: Long? = null
    var folderId: Long? = null
    var title: String = "AI 제목"
    var tags: List<String> = listOf("AI 태그")
    var usedTokens: Int = 11
    var failureKindsByModel: Map<String, AiSummaryClientFailureKind> = emptyMap()
    var answerSummary: ((AiSummaryClientRequest) -> AiClientReply?)? = null
    val requestedModels: MutableList<String> = mutableListOf()
    val requestedApiKeys: MutableList<String> = mutableListOf()
    var validationStatusCode: Int? = null
    var beforeSummary: (suspend (AiSummaryClientRequest) -> Unit)? = null

    override suspend fun send(request: AiSummaryClientRequest): AiClientReply {
        requestedModels.add(request.model)
        requestedApiKeys.add(request.apiKey)
        beforeSummary?.invoke(request)
        answerSummary
            ?.invoke(request)
            ?.let { return it }
        failureKindsByModel[request.model]?.let { return AiClientReply.Failure(it) }

        val text =
            buildJsonObject {
                put("linkId", linkId?.let(::JsonPrimitive) ?: JsonNull)
                put("folderId", folderId?.let(::JsonPrimitive) ?: JsonNull)
                put("title", title)
                put("summary", "AI 요약")
                putJsonArray("tags") { tags.forEach { add(it) } }
                putJsonArray("todos") {
                    addJsonObject {
                        put("title", "AI 할 일")
                        put("reminderAt", JsonNull)
                    }
                }
            }.toString()
        return AiClientReply.Success(text = text, usedTokens = usedTokens)
    }

    override suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse {
        requestedApiKeys.add(request.apiKey)
        val status = validationStatusCode ?: return AiApiKeyClientResponse.Success
        return AiApiKeyClientResponse.Failure(apiKeyHttpFailure(status))
    }

    fun reset() {
        linkId = null
        folderId = null
        title = "AI 제목"
        tags = listOf("AI 태그")
        usedTokens = 11
        failureKindsByModel = emptyMap()
        answerSummary = null
        requestedModels.clear()
        requestedApiKeys.clear()
        validationStatusCode = null
        beforeSummary = null
    }
}

suspend fun insertAiContext(
    userId: Long,
    aiProviderRepository: AiProviderRepository,
    availableModelRepository: AvailableModelRepository,
    userProviderRepository: UserProviderRepository,
    role: Role = Role.NORMAL,
    type: AiProviderType = AiProviderType.OPENAI,
    withPromptSpec: Boolean = true,
): Pair<UserProvider, AvailableModel> {
    val provider =
        aiProviderRepository.insert(
            AiProvider(
                type = type,
                baseUrl = "https://example.com",
                activeAt = RandomFixture.randomPastInstant(),
            ),
        )
    val model =
        availableModelRepository.insert(
            AvailableModel(
                providerId = provider.id!!,
                model = "test-model-${provider.id}",
                priority = 1,
                rpdLimit = 20,
                tpdLimit = 2_000_000,
                activeAt = RandomFixture.randomPastInstant(),
            ),
        )
    if (withPromptSpec) {
        PromptFixture.insertSeededSummarySpec(providerId = provider.id, type = provider.type)
    }
    val userProvider =
        userProviderRepository.insert(
            UserProvider(
                userId = userId,
                providerId = provider.id,
                userRole = role,
                apiKey =
                    ApiKeyCipher(
                        keyBase64 = TEST_AI_API_KEY_ENCRYPTION_KEY_BASE64,
                        invalidKeyErrorCode = ErrorCode.CONFIG_AI_API_KEY_ENCRYPTION_KEY_INVALID,
                    ).encrypt("api-key"),
            ),
        )

    return userProvider to model
}

const val TEST_AI_API_KEY_ENCRYPTION_KEY_BASE64 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
