package com.arcalinki.ai.dto

import com.arcalinki.ai.domain.AiFailureDetail
import kotlinx.serialization.Serializable
import kotlin.time.Instant

sealed interface AiSummaryClientResponse {
    data class Success(
        val linkId: Long?,
        val folderId: Long?,
        val rawResponse: String,
        val title: String,
        val summary: String,
        val tags: List<String>,
        val actions: List<AiSummaryAction>,
        val usedTokens: Int,
    ) : AiSummaryClientResponse

    data class Failure(
        val kind: AiSummaryClientFailureKind,
    ) : AiSummaryClientResponse
}

enum class AiSummaryClientFailureKind(
    val reasonDetail: AiFailureDetail,
) {
    SOURCE_URL_INVALID(AiFailureDetail.SOURCE_URL_INVALID),
    SOURCE_FETCH_FAILED(AiFailureDetail.SOURCE_FETCH_FAILED),
    SOURCE_UNSUPPORTED_TYPE(AiFailureDetail.SOURCE_UNSUPPORTED_TYPE),
    SOURCE_TOO_LARGE(AiFailureDetail.SOURCE_TOO_LARGE),
    SOURCE_NOT_FOUND(AiFailureDetail.SOURCE_NOT_FOUND),
    SOURCE_LOGIN_REQUIRED(AiFailureDetail.SOURCE_LOGIN_REQUIRED),
    SOURCE_BOT_BLOCKED(AiFailureDetail.SOURCE_BOT_BLOCKED),
    SOURCE_PAYWALL(AiFailureDetail.SOURCE_PAYWALL),
    SOURCE_RESTRICTED_OTHER(AiFailureDetail.SOURCE_RESTRICTED_OTHER),
    PROMPT_BLOCKED(AiFailureDetail.PROMPT_BLOCKED),
    OUTPUT_BLOCKED(AiFailureDetail.OUTPUT_BLOCKED),
    REFUSED(AiFailureDetail.REFUSED),
    PROVIDER_AUTH_FAILED(AiFailureDetail.PROVIDER_AUTH_FAILED),
    PROVIDER_PERMISSION_DENIED(AiFailureDetail.PROVIDER_PERMISSION_DENIED),
    PROVIDER_QUOTA_EXHAUSTED(AiFailureDetail.PROVIDER_QUOTA_EXHAUSTED),
    PROVIDER_RATE_LIMITED(AiFailureDetail.PROVIDER_RATE_LIMITED),
    PROVIDER_MODEL_NOT_FOUND(AiFailureDetail.PROVIDER_MODEL_NOT_FOUND),
    PROVIDER_REQUEST_REJECTED(AiFailureDetail.PROVIDER_REQUEST_REJECTED),
    PROVIDER_SERVER_ERROR(AiFailureDetail.PROVIDER_SERVER_ERROR),
    PROVIDER_TIMEOUT(AiFailureDetail.PROVIDER_TIMEOUT),
    PROVIDER_CONNECTION_FAILED(AiFailureDetail.PROVIDER_CONNECTION_FAILED),
    RESPONSE_INCOMPLETE(AiFailureDetail.RESPONSE_INCOMPLETE),
    RESPONSE_OUTPUT_LIMIT(AiFailureDetail.RESPONSE_OUTPUT_LIMIT),
    RESPONSE_EMPTY(AiFailureDetail.RESPONSE_EMPTY),
    RESPONSE_MALFORMED(AiFailureDetail.RESPONSE_MALFORMED),
    RESPONSE_USAGE_INVALID(AiFailureDetail.RESPONSE_USAGE_INVALID),
    RESPONSE_LINK_MISMATCH(AiFailureDetail.RESPONSE_LINK_MISMATCH),
    APP_CONFIG_MISSING(AiFailureDetail.APP_CONFIG_MISSING),
}

@Serializable
enum class AiSummarySourceAccess {
    OK,
    LOGIN_REQUIRED,
    BOT_BLOCKED,
    PAYWALL,
    UNAVAILABLE,
    NOT_FOUND,
    UNSUPPORTED_CONTENT,
}

data class AiSummaryAction(
    val title: String,
    val reminderAt: Instant?,
)
