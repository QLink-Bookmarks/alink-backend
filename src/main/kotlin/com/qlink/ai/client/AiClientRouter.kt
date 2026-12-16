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

    suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse.Success {
        val client = clientsByProvider[request.providerType] ?: throw BusinessException(ErrorCode.AI_PROVIDER_NOT_SUPPORTED)

        val response = executeVendorHttp(summarizing = true) { client.summarize(request) }
        val errorCode =
            when (response.sourceAccess) {
                null, "OK" -> null
                "LOGIN_REQUIRED" -> ErrorCode.AI_SUMMARY_SOURCE_LOGIN_REQUIRED
                "BOT_BLOCKED" -> ErrorCode.AI_SUMMARY_SOURCE_BOT_BLOCKED
                "PAYWALL" -> ErrorCode.AI_SUMMARY_SOURCE_PAYWALL
                "UNAVAILABLE" -> ErrorCode.AI_SUMMARY_FETCH_FAILED
                "NOT_FOUND" -> ErrorCode.AI_SUMMARY_SOURCE_NOT_FOUND
                "UNSUPPORTED_CONTENT" -> ErrorCode.AI_SUMMARY_SOURCE_UNSUPPORTED_TYPE
                else -> ErrorCode.AI_SUMMARY_RESPONSE_INVALID
            }
        if (errorCode != null) throw BusinessException(errorCode)
        return response
    }

    internal suspend fun summarizeJob(request: AiSummaryClientRequest): AiSummaryClientResponse =
        try {
            captureSummaryTransport { summarize(request) }
        } catch (exception: BusinessException) {
            val kind = legacySummaryFailure(exception.errorCode) ?: throw exception
            AiSummaryClientResponse.Failure(kind)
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
                is AiApiKeyValidationException -> BusinessException(aiVendorErrorCode(it.statusCode))
                else -> BusinessException(ErrorCode.COMMON_INTERNAL_SERVER_ERROR)
            }
        }
    }
}

private fun legacySummaryFailure(error: ErrorCode): AiSummaryClientFailureKind? =
    when (error) {
        ErrorCode.AI_SUMMARY_SOURCE_URL_INVALID -> AiSummaryClientFailureKind.SOURCE_URL_INVALID

        ErrorCode.AI_SUMMARY_FETCH_FAILED, ErrorCode.AI_SUMMARY_FETCH_URL_MISMATCH -> AiSummaryClientFailureKind.SOURCE_FETCH_FAILED

        ErrorCode.AI_SUMMARY_INPUT_LIMIT_REACHED -> AiSummaryClientFailureKind.SOURCE_TOO_LARGE

        ErrorCode.AI_SUMMARY_PROMPT_BLOCKED -> AiSummaryClientFailureKind.PROMPT_BLOCKED

        ErrorCode.AI_SUMMARY_OUTPUT_BLOCKED -> AiSummaryClientFailureKind.OUTPUT_BLOCKED

        ErrorCode.AI_SUMMARY_REFUSED -> AiSummaryClientFailureKind.REFUSED

        ErrorCode.AI_API_KEY_INVALID -> AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED

        ErrorCode.AI_VENDOR_PERMISSION_DENIED -> AiSummaryClientFailureKind.PROVIDER_PERMISSION_DENIED

        ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED -> AiSummaryClientFailureKind.PROVIDER_QUOTA_EXHAUSTED

        ErrorCode.AI_VENDOR_RATE_LIMITED -> AiSummaryClientFailureKind.PROVIDER_RATE_LIMITED

        ErrorCode.AI_VENDOR_REQUEST_REJECTED -> AiSummaryClientFailureKind.PROVIDER_REQUEST_REJECTED

        ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE -> AiSummaryClientFailureKind.PROVIDER_SERVER_ERROR

        ErrorCode.AI_SUMMARY_INCOMPLETE -> AiSummaryClientFailureKind.RESPONSE_INCOMPLETE

        ErrorCode.AI_SUMMARY_OUTPUT_LIMIT_REACHED -> AiSummaryClientFailureKind.RESPONSE_OUTPUT_LIMIT

        ErrorCode.AI_EMPTY_RESPONSE -> AiSummaryClientFailureKind.RESPONSE_EMPTY

        ErrorCode.AI_SUMMARY_RESPONSE_INVALID -> AiSummaryClientFailureKind.RESPONSE_MALFORMED

        ErrorCode.AI_SUMMARY_USAGE_INVALID -> AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID

        ErrorCode.AI_SUMMARY_LINK_MISMATCH -> AiSummaryClientFailureKind.RESPONSE_LINK_MISMATCH

        ErrorCode.AI_PROVIDER_NOT_SUPPORTED,
        ErrorCode.AI_SUMMARY_OUTPUT_LIMIT_UNAVAILABLE,
        ErrorCode.AI_PROVIDER_BASE_URL_INVALID,
        ErrorCode.AI_SUMMARY_INPUT_EMPTY,
        -> AiSummaryClientFailureKind.APP_CONFIG_MISSING

        else -> null
    }
