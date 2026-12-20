package com.arcalinki.ai.dto

import com.arcalinki.common.error.ErrorCode

sealed interface AiApiKeyClientResponse {
    data object Success : AiApiKeyClientResponse

    data class Failure(
        val kind: AiApiKeyClientFailureKind,
    ) : AiApiKeyClientResponse
}

enum class AiApiKeyClientFailureKind(
    val errorCode: ErrorCode,
) {
    API_KEY_INVALID(ErrorCode.AI_API_KEY_INVALID),
    PERMISSION_DENIED(ErrorCode.AI_VENDOR_PERMISSION_DENIED),
    QUOTA_EXHAUSTED(ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED),
    RATE_LIMITED(ErrorCode.AI_VENDOR_RATE_LIMITED),
    TEMPORARY_UNAVAILABLE(ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE),
    REQUEST_REJECTED(ErrorCode.AI_VENDOR_REQUEST_REJECTED),
    RESPONSE_INVALID(ErrorCode.AI_SUMMARY_RESPONSE_INVALID),
    PROVIDER_NOT_SUPPORTED(ErrorCode.AI_PROVIDER_NOT_SUPPORTED),
    BASE_URL_INVALID(ErrorCode.AI_PROVIDER_BASE_URL_INVALID),
}
