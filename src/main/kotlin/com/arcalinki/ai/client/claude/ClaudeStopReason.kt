package com.arcalinki.ai.client.claude

import com.arcalinki.ai.dto.AiSummaryClientFailureKind

internal enum class ClaudeStopReason(
    val kind: AiSummaryClientFailureKind?,
) {
    END_TURN(null),
    REFUSAL(AiSummaryClientFailureKind.REFUSED),
    MAX_TOKENS(AiSummaryClientFailureKind.RESPONSE_OUTPUT_LIMIT),
    MODEL_CONTEXT_WINDOW_EXCEEDED(AiSummaryClientFailureKind.SOURCE_TOO_LARGE),
    UNKNOWN(AiSummaryClientFailureKind.RESPONSE_INCOMPLETE),
    ;

    companion object {
        fun from(value: String?): ClaudeStopReason =
            entries.firstOrNull {
                it.name
                    .lowercase() == value
            } ?: UNKNOWN
    }
}
