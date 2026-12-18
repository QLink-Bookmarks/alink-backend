package com.qlink.ai.client

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.AiSummaryResult
import com.qlink.ai.dto.AiSummarySourceAccess
import com.qlink.ai.dto.AiSummaryTodo
import kotlinx.serialization.json.Json
import kotlin.time.Instant

interface AiClient {
    val providerType: AiProviderType

    suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse

    suspend fun validateApiKey(request: AiApiKeyValidationRequest)
}

private val summaryJson = Json { ignoreUnknownKeys = true }

internal fun parseSummaryResponse(
    rawResponse: String,
    usedTokens: Int,
): AiSummaryClientResponse =
    try {
        val normalizedResponse = rawResponse.extractJsonObject()
        val result = summaryJson.decodeFromString<AiSummaryResult>(normalizedResponse)

        val todos =
            result.todos.map {
                AiSummaryTodo(
                    title = it.title,
                    reminderAt = it.reminderAt?.let(Instant::parse),
                )
            }
        val failure = result.sourceAccess?.summaryFailure()
        if (failure == null) {
            AiSummaryClientResponse.Success(
                linkId = result.linkId ?: result.id,
                folderId = result.folderId,
                rawResponse = normalizedResponse,
                title = result.title,
                summary = result.summary,
                tags = result.tags,
                todos = todos,
                usedTokens = usedTokens,
            )
        } else {
            AiSummaryClientResponse.Failure(failure)
        }
    } catch (_: IllegalArgumentException) {
        AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    }

private fun AiSummarySourceAccess.summaryFailure(): AiSummaryClientFailureKind? =
    when (this) {
        AiSummarySourceAccess.OK -> null
        AiSummarySourceAccess.LOGIN_REQUIRED -> AiSummaryClientFailureKind.SOURCE_LOGIN_REQUIRED
        AiSummarySourceAccess.BOT_BLOCKED -> AiSummaryClientFailureKind.SOURCE_BOT_BLOCKED
        AiSummarySourceAccess.PAYWALL -> AiSummaryClientFailureKind.SOURCE_PAYWALL
        AiSummarySourceAccess.UNAVAILABLE -> AiSummaryClientFailureKind.SOURCE_FETCH_FAILED
        AiSummarySourceAccess.NOT_FOUND -> AiSummaryClientFailureKind.SOURCE_NOT_FOUND
        AiSummarySourceAccess.UNSUPPORTED_CONTENT -> AiSummaryClientFailureKind.SOURCE_UNSUPPORTED_TYPE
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
