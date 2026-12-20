package com.arcalinki.ai.client

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.dto.AiApiKeyClientFailureKind
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.dto.AiSummaryAction
import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientRequest
import com.arcalinki.ai.dto.AiSummaryClientResponse
import com.arcalinki.ai.dto.AiSummaryResult
import com.arcalinki.ai.dto.AiSummarySourceAccess
import kotlinx.serialization.json.Json
import kotlin.time.Instant

class AiClientRouter(
    clients: List<AiClient>,
) {
    private val clientsByProvider = clients.associateBy { it.providerType }

    fun isExecutable(providerType: AiProviderType): Boolean = providerType in clientsByProvider

    suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse {
        val client = clientsByProvider[request.providerType]
        if (client == null ||
            request.prompt
                .isBlank()
        ) {
            return AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
        }

        val summary =
            when (val reply = client.send(request)) {
                is AiClientReply.Failure -> {
                    return AiSummaryClientResponse.Failure(reply.kind)
                }

                is AiClientReply.Success -> {
                    parseSummaryResponse(
                        rawResponse = reply.text,
                        usedTokens = reply.usedTokens,
                    )
                }
            }
        if (request.providerType == AiProviderType.CLAUDE &&
            summary is AiSummaryClientResponse.Success &&
            summary.linkId == null
        ) {
            return AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.RESPONSE_LINK_MISMATCH)
        }
        return summary
    }

    suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse {
        val client =
            clientsByProvider[request.providerType]
                ?: return AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.PROVIDER_NOT_SUPPORTED)
        return client.checkApiKey(request)
    }
}

private val summaryJson = Json { ignoreUnknownKeys = true }

internal fun parseSummaryResponse(
    rawResponse: String,
    usedTokens: Int,
): AiSummaryClientResponse =
    try {
        val normalizedResponse = rawResponse.extractJsonObject()
        val result = summaryJson.decodeFromString<AiSummaryResult>(normalizedResponse)

        val actions =
            result.actions.map {
                AiSummaryAction(
                    title = it.title,
                    reminderAt =
                        it.reminderAt
                            ?.let(Instant::parse),
                )
            }
        val failure =
            result.sourceAccess
                ?.summaryFailure()
        if (failure == null) {
            AiSummaryClientResponse.Success(
                linkId = result.linkId ?: result.id,
                folderId = result.folderId,
                rawResponse = normalizedResponse,
                title = result.title,
                summary = result.summary,
                tags = result.tags,
                actions = actions,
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
    val text =
        trim()
            .removeMarkdownJsonFence()
            .trim()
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
