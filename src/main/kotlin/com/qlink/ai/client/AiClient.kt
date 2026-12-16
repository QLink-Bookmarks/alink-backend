package com.qlink.ai.client

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.AiSummaryResult
import com.qlink.ai.dto.AiSummaryTodo
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import kotlinx.serialization.json.Json
import kotlin.time.Instant

interface AiClient {
    val providerType: AiProviderType

    suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse

    suspend fun validateApiKey(request: AiApiKeyValidationRequest)
}

internal fun aiVendorErrorCode(
    status: Int,
    quotaExhausted: Boolean = false,
    summarizing: Boolean = false,
): ErrorCode =
    when {
        summarizing && status == 404 -> ErrorCode.AI_VENDOR_MODEL_NOT_FOUND
        summarizing && status == 413 -> ErrorCode.AI_SUMMARY_INPUT_LIMIT_REACHED
        summarizing && (status == 408 || status == 504) -> ErrorCode.AI_VENDOR_TIMEOUT
        status == 401 -> ErrorCode.AI_API_KEY_INVALID
        status == 403 -> ErrorCode.AI_VENDOR_PERMISSION_DENIED
        status == 408 || status in 500..599 -> ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE
        quotaExhausted && status in 400..499 -> ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED
        status == 429 -> ErrorCode.AI_VENDOR_RATE_LIMITED
        else -> ErrorCode.AI_VENDOR_REQUEST_REJECTED
    }

private val summaryJson = Json { ignoreUnknownKeys = true }

internal fun parseSummaryResponse(
    rawResponse: String,
    usedTokens: Int,
): AiSummaryClientResponse =
    try {
        val normalizedResponse = rawResponse.extractJsonObject()
        val result = summaryJson.decodeFromString<AiSummaryResult>(normalizedResponse)

        AiSummaryClientResponse(
            linkId = result.linkId ?: result.id,
            folderId = result.folderId,
            rawResponse = normalizedResponse,
            title = result.title,
            summary = result.summary,
            tags = result.tags,
            todos = result.todos.map { AiSummaryTodo(title = it.title, reminderAt = it.reminderAt?.let(Instant::parse)) },
            usedTokens = usedTokens,
            sourceAccess = result.sourceAccess,
        )
    } catch (_: IllegalArgumentException) {
        throw BusinessException(ErrorCode.AI_SUMMARY_RESPONSE_INVALID)
    }

private fun String.extractJsonObject(): String {
    val text = trim().removeMarkdownJsonFence().trim()
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')

    return if (start in 0..end) {
        text.substring(start, end + 1)
    } else {
        text
    }
}

private fun String.removeMarkdownJsonFence(): String =
    removePrefix("```json")
        .removePrefix("```JSON")
        .removePrefix("```")
        .removeSuffix("```")
