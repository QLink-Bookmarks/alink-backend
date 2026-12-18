package com.qlink.ai.dto

import kotlin.time.Instant

sealed interface AiSummaryClientResponse {
    data class Success(
        val linkId: Long?,
        val folderId: Long?,
        val rawResponse: String,
        val title: String,
        val summary: String,
        val tags: List<String>,
        val todos: List<AiSummaryTodo>,
        val usedTokens: Int,
    ) : AiSummaryClientResponse

    data class Failure(
        val kind: AiSummaryClientFailureKind,
    ) : AiSummaryClientResponse
}

enum class AiSummaryClientFailureKind {
    SOURCE_URL_INVALID,
    SOURCE_FETCH_FAILED,
    SOURCE_UNSUPPORTED_TYPE,
    SOURCE_TOO_LARGE,
    SOURCE_NOT_FOUND,
    SOURCE_LOGIN_REQUIRED,
    SOURCE_BOT_BLOCKED,
    SOURCE_PAYWALL,
    SOURCE_RESTRICTED_OTHER,
    PROMPT_BLOCKED,
    OUTPUT_BLOCKED,
    REFUSED,
    PROVIDER_AUTH_FAILED,
    PROVIDER_PERMISSION_DENIED,
    PROVIDER_QUOTA_EXHAUSTED,
    PROVIDER_RATE_LIMITED,
    PROVIDER_MODEL_NOT_FOUND,
    PROVIDER_REQUEST_REJECTED,
    PROVIDER_SERVER_ERROR,
    PROVIDER_TIMEOUT,
    PROVIDER_CONNECTION_FAILED,
    RESPONSE_INCOMPLETE,
    RESPONSE_OUTPUT_LIMIT,
    RESPONSE_EMPTY,
    RESPONSE_MALFORMED,
    RESPONSE_USAGE_INVALID,
    RESPONSE_LINK_MISMATCH,
    APP_CONFIG_MISSING,
}

data class AiSummaryTodo(
    val title: String,
    val reminderAt: Instant?,
)
