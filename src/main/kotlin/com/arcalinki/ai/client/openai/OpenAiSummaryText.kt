package com.arcalinki.ai.client.openai

import com.arcalinki.ai.dto.AiSummaryClientFailureKind

internal sealed interface OpenAiSummaryText {
    data class Valid(
        val text: String,
    ) : OpenAiSummaryText

    data class Invalid(
        val kind: AiSummaryClientFailureKind,
    ) : OpenAiSummaryText
}
