package com.arcalinki.ai.client

import com.arcalinki.ai.dto.AiSummaryClientFailureKind

sealed interface AiClientReply {
    data class Success(
        val text: String,
        val usedTokens: Int,
    ) : AiClientReply

    data class Failure(
        val kind: AiSummaryClientFailureKind,
    ) : AiClientReply
}

internal fun summaryReply(
    text: String,
    totalTokens: Long?,
): AiClientReply {
    if (totalTokens != null && totalTokens !in 0..Int.MAX_VALUE
            .toLong()
    ) {
        return AiClientReply.Failure(AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID)
    }
    return AiClientReply.Success(text = text, usedTokens = totalTokens?.toInt() ?: text.length)
}
