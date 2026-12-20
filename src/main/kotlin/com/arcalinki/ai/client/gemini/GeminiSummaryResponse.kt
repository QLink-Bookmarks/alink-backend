package com.arcalinki.ai.client.gemini

import com.arcalinki.ai.client.AiClientReply
import com.arcalinki.ai.client.AiClientReply.Failure
import com.arcalinki.ai.client.AiVendorHttpFailure
import com.arcalinki.ai.client.apiKeyHttpFailure
import com.arcalinki.ai.client.errorString
import com.arcalinki.ai.client.summaryReply
import com.arcalinki.ai.client.vendorErrorObject
import com.arcalinki.ai.dto.AiApiKeyClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import com.arcalinki.ai.dto.GeminiSummaryResponse
import com.google.genai.types.BlockedReason
import com.google.genai.types.FinishReason
import com.google.genai.types.UrlRetrievalStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

private val geminiResponseJson = Json { ignoreUnknownKeys = true }

internal fun geminiSummaryReply(
    body: String,
    requestedUrl: String?,
): AiClientReply {
    if (body.isBlank()) return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
    val response =
        try {
            geminiResponseJson.decodeFromString<GeminiSummaryResponse>(body)
        } catch (_: IllegalArgumentException) {
            return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        }
    if (response.error != null) return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    val blockReason =
        response.promptFeedback
            ?.blockReason
            ?.takeIf(String::isNotBlank)
    if (blockReason != null && blockReason != BlockedReason.Known.BLOCKED_REASON_UNSPECIFIED.name) {
        return Failure(AiSummaryClientFailureKind.PROMPT_BLOCKED)
    }

    val candidate =
        response.candidates
            .firstOrNull() ?: return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
    candidate.finishReason
        ?.takeIf(String::isNotBlank)
        ?.geminiFinishFailure()
        ?.let { return Failure(it) }
    val text =
        candidate.content?.parts?.firstNotNullOfOrNull { part ->
            part.text
                ?.trim()
                ?.takeIf { !part.thought && it.isNotBlank() }
        } ?: return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
    val totalTokens =
        response.usageMetadata?.let {
            it.geminiTotalTokens()
                ?: return Failure(AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID)
        }
    candidate.urlContextMetadata
        ?.retrievalFailure(requestedUrl)
        ?.let { return Failure(it) }
    return summaryReply(text = text, totalTokens = totalTokens)
}

private fun GeminiSummaryResponse.UrlContextMetadata.retrievalFailure(
    requestedUrl: String?,
): AiSummaryClientFailureKind? {
    val url = requestedUrl?.trim() ?: return null
    return urlMetadata.firstNotNullOfOrNull { metadata ->
        val status =
            metadata.urlRetrievalStatus
                ?.takeIf { metadata.retrievedUrl == url } ?: return@firstNotNullOfOrNull null
        when (UrlRetrievalStatus(status).knownEnum()) {
            UrlRetrievalStatus.Known.URL_RETRIEVAL_STATUS_ERROR -> AiSummaryClientFailureKind.SOURCE_FETCH_FAILED
            UrlRetrievalStatus.Known.URL_RETRIEVAL_STATUS_PAYWALL -> AiSummaryClientFailureKind.SOURCE_PAYWALL
            UrlRetrievalStatus.Known.URL_RETRIEVAL_STATUS_UNSAFE -> AiSummaryClientFailureKind.SOURCE_RESTRICTED_OTHER
            else -> null
        }
    }
}

private fun String.geminiFinishFailure(): AiSummaryClientFailureKind? =
    when (FinishReason(this).knownEnum()) {
        FinishReason.Known.STOP -> {
            null
        }

        FinishReason.Known.FINISH_REASON_UNSPECIFIED -> {
            AiSummaryClientFailureKind.RESPONSE_INCOMPLETE.takeUnless {
                this ==
                    FinishReason.Known.FINISH_REASON_UNSPECIFIED.name
            }
        }

        FinishReason.Known.MAX_TOKENS, FinishReason.Known.CONTINUATION -> {
            AiSummaryClientFailureKind.RESPONSE_OUTPUT_LIMIT
        }

        FinishReason.Known.SAFETY,
        FinishReason.Known.RECITATION,
        FinishReason.Known.BLOCKLIST,
        FinishReason.Known.PROHIBITED_CONTENT,
        FinishReason.Known.SPII,
        FinishReason.Known.IMAGE_SAFETY,
        FinishReason.Known.IMAGE_PROHIBITED_CONTENT,
        FinishReason.Known.IMAGE_RECITATION,
        FinishReason.Known.ESCALATION,
        FinishReason.Known.MODEL_ARMOR,
        -> {
            AiSummaryClientFailureKind.OUTPUT_BLOCKED
        }

        FinishReason.Known.PUP_LIMITED_DISABLED -> {
            AiSummaryClientFailureKind.PROVIDER_PERMISSION_DENIED
        }

        FinishReason.Known.MALFORMED_RESPONSE -> {
            AiSummaryClientFailureKind.RESPONSE_MALFORMED
        }

        else -> {
            AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        }
    }

private fun JsonElement.geminiTotalTokens(): Long? {
    val usage = this as? JsonObject ?: return null
    val total = usage["totalTokenCount"] ?: return 0L
    return (total as? JsonPrimitive)
        ?.takeUnless { it.isString }
        ?.longOrNull
}

internal fun geminiSummaryHttpFailure(
    status: Int,
    body: String,
): AiSummaryClientFailureKind {
    val reasons = geminiErrorReasons(body)
    if (status in 400..499 && status !in setOf(404, 408, 413) && GeminiErrorReason.API_KEY_INVALID in reasons) {
        return AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED
    }
    return AiVendorHttpFailure
        .from(status = status, quotaExhausted = reasons.any { it.isQuota })
        .kind
}

internal fun geminiApiKeyFailure(
    status: Int,
    body: String,
): AiApiKeyClientFailureKind {
    val reasons = geminiErrorReasons(body)
    if (status in 400..499 &&
        GeminiErrorReason.API_KEY_INVALID in reasons
    ) {
        return AiApiKeyClientFailureKind.API_KEY_INVALID
    }
    return apiKeyHttpFailure(status = status, quotaExhausted = reasons.any { it.isQuota })
}

private fun geminiErrorReasons(body: String): List<GeminiErrorReason> =
    (vendorErrorObject(body)?.get("details") as? JsonArray)
        .orEmpty()
        .mapNotNull { detail ->
            val info =
                (detail as? JsonObject)?.takeIf {
                    it.errorString("@type") == "type.googleapis.com/google.rpc.ErrorInfo"
                }
            val reason = info?.errorString("reason")
            GeminiErrorReason.entries
                .firstOrNull { it.name == reason }
        }
