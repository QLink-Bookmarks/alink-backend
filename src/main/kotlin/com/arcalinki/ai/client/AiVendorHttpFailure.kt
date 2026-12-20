package com.arcalinki.ai.client

import com.arcalinki.ai.dto.AiSummaryClientFailureKind

internal enum class AiVendorHttpFailure(
    val kind: AiSummaryClientFailureKind,
) {
    MODEL_NOT_FOUND(AiSummaryClientFailureKind.PROVIDER_MODEL_NOT_FOUND),
    INPUT_LIMIT(AiSummaryClientFailureKind.SOURCE_TOO_LARGE),
    TIMEOUT(AiSummaryClientFailureKind.PROVIDER_TIMEOUT),
    AUTHENTICATION(AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED),
    PERMISSION(AiSummaryClientFailureKind.PROVIDER_PERMISSION_DENIED),
    SERVER(AiSummaryClientFailureKind.PROVIDER_SERVER_ERROR),
    QUOTA(AiSummaryClientFailureKind.PROVIDER_QUOTA_EXHAUSTED),
    RATE_LIMIT(AiSummaryClientFailureKind.PROVIDER_RATE_LIMITED),
    REJECTED(AiSummaryClientFailureKind.PROVIDER_REQUEST_REJECTED),
    ;

    companion object {
        fun from(
            status: Int,
            quotaExhausted: Boolean = false,
        ): AiVendorHttpFailure =
            when {
                status == 404 -> MODEL_NOT_FOUND
                status == 413 -> INPUT_LIMIT
                status == 408 || status == 504 -> TIMEOUT
                status == 401 -> AUTHENTICATION
                status == 403 -> PERMISSION
                status in 500..599 -> SERVER
                quotaExhausted && status in 400..499 -> QUOTA
                status == 429 -> RATE_LIMIT
                else -> REJECTED
            }
    }
}
