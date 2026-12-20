package com.arcalinki.ai.client.claude

import com.arcalinki.ai.dto.AiSummaryClientFailureKind

internal enum class ClaudeFetchError(
    val kind: AiSummaryClientFailureKind,
) {
    URL_NOT_ACCESSIBLE(AiSummaryClientFailureKind.SOURCE_FETCH_FAILED),
    URL_TOO_LONG(AiSummaryClientFailureKind.SOURCE_URL_INVALID),
    URL_NOT_ALLOWED(AiSummaryClientFailureKind.SOURCE_RESTRICTED_OTHER),
    UNSUPPORTED_CONTENT_TYPE(AiSummaryClientFailureKind.SOURCE_UNSUPPORTED_TYPE),
    CONTENT_TOO_LARGE(AiSummaryClientFailureKind.SOURCE_TOO_LARGE),
    TOO_MANY_REQUESTS(AiSummaryClientFailureKind.PROVIDER_RATE_LIMITED),
    UNAVAILABLE(AiSummaryClientFailureKind.PROVIDER_SERVER_ERROR),
    UNKNOWN(AiSummaryClientFailureKind.RESPONSE_INCOMPLETE),
    ;

    companion object {
        fun from(value: String?): ClaudeFetchError =
            entries.firstOrNull {
                it.name
                    .lowercase() == value
            } ?: UNKNOWN
    }
}
