package com.qlink.ai.client

import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import java.net.URI
import java.net.URISyntaxException

private const val CONTRACT_SPEND_LIMIT_REACHED = "contract_spend_limit_reached"
private const val LINKED_ORGANIZATION_BILLING_UNAVAILABLE = "linked_organization_billing_unavailable"
private const val LINKED_ORGANIZATION_SPEND_LIMIT_REACHED = "linked_organization_spend_limit_reached"
private const val END_TURN = "end_turn"
private const val REFUSAL = "refusal"
private const val MAX_TOKENS = "max_tokens"
private const val MODEL_CONTEXT_WINDOW_EXCEEDED = "model_context_window_exceeded"

internal val claudeBillingErrorCodes =
    setOf(CONTRACT_SPEND_LIMIT_REACHED, LINKED_ORGANIZATION_BILLING_UNAVAILABLE, LINKED_ORGANIZATION_SPEND_LIMIT_REACHED)

internal fun validClaudeApiKey(apiKey: String): String {
    if (apiKey.isBlank() || apiKey.any { it !in ' '..'~' }) {
        throw BusinessException(ErrorCode.AI_API_KEY_INVALID)
    }
    return apiKey
}

internal fun AiSummaryClientRequest.claudeSource(): URI {
    val source =
        try {
            URI(requestedUrl?.trim() ?: throw BusinessException(ErrorCode.AI_SUMMARY_SOURCE_URL_INVALID))
        } catch (_: URISyntaxException) {
            throw BusinessException(ErrorCode.AI_SUMMARY_SOURCE_URL_INVALID)
        }
    return source.takeIf { it.scheme == "https" && it.rawUserInfo == null && it.host != null }
        ?: throw BusinessException(ErrorCode.AI_SUMMARY_SOURCE_URL_INVALID)
}

internal fun validateClaudeStopReason(stopReason: String?) {
    when (stopReason) {
        END_TURN -> Unit
        REFUSAL -> throw BusinessException(ErrorCode.AI_SUMMARY_REFUSED)
        MAX_TOKENS -> throw BusinessException(ErrorCode.AI_SUMMARY_OUTPUT_LIMIT_REACHED)
        MODEL_CONTEXT_WINDOW_EXCEEDED -> throw BusinessException(ErrorCode.AI_SUMMARY_INPUT_LIMIT_REACHED)
        else -> throw BusinessException(ErrorCode.AI_SUMMARY_INCOMPLETE)
    }
}

internal fun claudeTotalTokens(counts: List<Long>): Int {
    if (counts.any { it !in 0..Int.MAX_VALUE.toLong() }) {
        throw BusinessException(ErrorCode.AI_SUMMARY_USAGE_INVALID)
    }
    return counts.sum().takeIf { it <= Int.MAX_VALUE }?.toInt() ?: throw BusinessException(ErrorCode.AI_SUMMARY_USAGE_INVALID)
}

internal fun parseClaudeSummary(
    text: String,
    usedTokens: Int,
): AiSummaryClientResponse {
    val summary = parseSummaryResponse(rawResponse = text, usedTokens = usedTokens)
    if (summary.linkId == null) {
        throw BusinessException(ErrorCode.AI_SUMMARY_LINK_MISMATCH)
    }
    return summary
}

internal fun claudeFetchError(code: String?): ErrorCode =
    when (code) {
        "url_not_accessible" -> ErrorCode.AI_SUMMARY_FETCH_FAILED
        "url_too_long" -> ErrorCode.AI_SUMMARY_SOURCE_URL_INVALID
        "url_not_allowed" -> ErrorCode.AI_SUMMARY_SOURCE_RESTRICTED
        "unsupported_content_type" -> ErrorCode.AI_SUMMARY_SOURCE_UNSUPPORTED_TYPE
        "content_too_large" -> ErrorCode.AI_SUMMARY_INPUT_LIMIT_REACHED
        "too_many_requests" -> ErrorCode.AI_VENDOR_RATE_LIMITED
        "unavailable" -> ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE
        else -> ErrorCode.AI_SUMMARY_INCOMPLETE
    }
