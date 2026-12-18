package com.qlink.ai.client

import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import java.net.URI
import java.net.URISyntaxException

internal val claudeBillingErrorCodes =
    setOf("contract_spend_limit_reached", "linked_organization_billing_unavailable", "linked_organization_spend_limit_reached")

internal fun isValidClaudeApiKey(apiKey: String): Boolean = apiKey.isNotBlank() && apiKey.all { it in ' '..'~' }

internal fun validClaudeApiKey(apiKey: String): String {
    if (!isValidClaudeApiKey(apiKey)) throw BusinessException(ErrorCode.AI_API_KEY_INVALID)
    return apiKey
}

internal fun AiSummaryClientRequest.claudeSource(): URI? {
    val url = requestedUrl?.trim() ?: return null
    val source =
        try {
            URI(url)
        } catch (_: URISyntaxException) {
            return null
        }
    return source.takeIf { it.scheme == "https" && it.rawUserInfo == null && it.host != null }
}

internal fun claudeTotalTokens(counts: List<Long>): Int? {
    if (counts.any { it !in 0..Int.MAX_VALUE.toLong() }) return null
    return counts.sum().takeIf { it <= Int.MAX_VALUE }?.toInt()
}

internal fun parseClaudeSummary(
    text: String,
    usedTokens: Int,
): AiSummaryClientResponse {
    val summary = parseSummaryResponse(rawResponse = text, usedTokens = usedTokens)
    if (summary is AiSummaryClientResponse.Success && summary.linkId == null) {
        return AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.RESPONSE_LINK_MISMATCH)
    }
    return summary
}
