package com.qlink.ai.client

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.common.coroutines.catchingFailure
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode

class AiClientRouter(
    clients: List<AiClient>,
) {
    private val clientsByProvider = clients.associateBy { it.providerType }

    fun isExecutable(providerType: AiProviderType): Boolean = providerType in clientsByProvider

    suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse {
        val client =
            clientsByProvider[request.providerType]
                ?: return AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
        return captureSummaryTransport { client.summarize(request) }
    }

    fun requireSupported(providerType: AiProviderType): AiClient =
        clientsByProvider[providerType] ?: throw BusinessException(ErrorCode.AI_PROVIDER_NOT_SUPPORTED)

    suspend fun validateApiKey(
        providerType: AiProviderType,
        baseUrl: String,
        apiKey: String,
    ) {
        catchingFailure {
            requireSupported(providerType).validateApiKey(
                AiApiKeyValidationRequest(baseUrl = baseUrl, apiKey = apiKey),
            )
        }.onFailure {
            throw when (it) {
                is BusinessException -> it
                is AiApiKeyValidationException -> BusinessException(apiKeyHttpError(it.statusCode))
                else -> BusinessException(ErrorCode.COMMON_INTERNAL_SERVER_ERROR)
            }
        }
    }
}
