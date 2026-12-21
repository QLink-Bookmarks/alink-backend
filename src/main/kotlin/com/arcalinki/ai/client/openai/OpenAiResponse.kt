package com.arcalinki.ai.client.openai

import com.arcalinki.ai.client.AiClientReply
import com.arcalinki.ai.client.AiClientReply.Failure
import com.arcalinki.ai.client.AiVendorHttpFailure
import com.arcalinki.ai.client.apiKeyHttpFailure
import com.arcalinki.ai.client.summaryReply
import com.arcalinki.ai.dto.AiApiKeyClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.DeserializationFeature
import com.openai.core.JsonValue
import com.openai.core.jsonMapper
import com.openai.errors.OpenAIInvalidDataException
import com.openai.models.responses.Response
import com.openai.models.responses.ResponseOutputMessage
import com.openai.models.responses.ResponseStatus
import kotlin.jvm.optionals.getOrNull

private val responseReader =
    jsonMapper()
        .readerFor(Response::class.java)
        .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)

internal fun openAiSummaryReply(body: String): AiClientReply {
    if (body.isBlank()) return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
    return try {
        val response =
            responseReader.readValue<Response>(body) ?: return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        response
            .completionFailure()
            ?.let { return Failure(it) }
        val messages = response.summaryMessages() ?: return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        if (messages.any { message ->
                message
                    .content()
                    .any {
                        it
                            .refusal()
                            .isPresent
                    }
            }
        ) {
            return Failure(AiSummaryClientFailureKind.REFUSED)
        }

        val text =
            when (val text = firstSummaryText(messages)) {
                is OpenAiSummaryText.Invalid -> return Failure(text.kind)
                is OpenAiSummaryText.Valid -> text.text
            }
        val total =
            try {
                response.totalTokens()
            } catch (_: OpenAIInvalidDataException) {
                return Failure(AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID)
            }
        summaryReply(text = text, totalTokens = total)
    } catch (_: JsonProcessingException) {
        Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    } catch (_: OpenAIInvalidDataException) {
        Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    } catch (_: IllegalArgumentException) {
        Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    }
}

private fun Response.summaryMessages(): List<ResponseOutputMessage>? {
    if (_output().isMissing()) return emptyList()
    return output().mapNotNull { item ->
        val message =
            item
                .message()
                .getOrNull()
        if (message != null) return@mapNotNull message
        val raw =
            item
                ._json()
                .getOrNull() ?: return@mapNotNull null
        val fields =
            raw
                .asObject()
                .getOrNull() ?: return null
        if (fields["type"] != null || "content" !in fields) return@mapNotNull null
        raw.convert(ResponseOutputMessage::class.java) ?: return null
    }
}

private fun firstSummaryText(messages: List<ResponseOutputMessage>): OpenAiSummaryText {
    messages
        .firstNotNullOfOrNull { it.summaryText() }
        ?.let { return it }
    val kind =
        if (messages.any { it.isUnfinished() }) {
            AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        } else {
            AiSummaryClientFailureKind.RESPONSE_EMPTY
        }
    return OpenAiSummaryText.Invalid(kind)
}

private fun ResponseOutputMessage.summaryText(): OpenAiSummaryText? {
    for (part in content()) {
        var text =
            part
                .outputText()
                .getOrNull()
                ?.text()
        if (text == null) {
            val raw =
                part
                    ._json()
                    .getOrNull() ?: continue
            val fields =
                raw
                    .asObject()
                    .getOrNull()
                    ?: return OpenAiSummaryText.Invalid(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
            val type = fields["type"]
            if (type != null && type
                    .asString()
                    .getOrNull() != "output_text"
            ) {
                continue
            }
            val field = fields["text"]?.takeUnless(JsonValue::isNull) ?: continue
            text = field
                .asString()
                .getOrNull()
                ?: return OpenAiSummaryText.Invalid(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        }
        if (text.isBlank()) continue
        if (isUnfinished()) return OpenAiSummaryText.Invalid(AiSummaryClientFailureKind.RESPONSE_INCOMPLETE)
        return OpenAiSummaryText.Valid(text.trim())
    }
    return null
}

private fun ResponseOutputMessage.isUnfinished(): Boolean =
    !_status().isMissing() && status() != ResponseOutputMessage.Status.COMPLETED

private fun Response.totalTokens(): Long? =
    usage()
        .getOrNull()
        ?.let { usage ->
            if (usage
                    ._totalTokens()
                    .isMissing()
            ) {
                0L
            } else {
                usage.totalTokens()
            }
        }

private fun Response.completionFailure(): AiSummaryClientFailureKind? {
    val reason =
        incompleteDetails()
            .getOrNull()
            ?.reason()
            ?.getOrNull()
    val error =
        error()
            .getOrNull()
            ?.code()
            ?.asString()
    return when {
        error != null -> {
            OpenAiDiagnostic.summaryKind(listOf(error)) ?: AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        }

        reason == Response.IncompleteDetails.Reason.MAX_OUTPUT_TOKENS -> {
            AiSummaryClientFailureKind.RESPONSE_OUTPUT_LIMIT
        }

        reason == Response.IncompleteDetails.Reason.CONTENT_FILTER -> {
            AiSummaryClientFailureKind.OUTPUT_BLOCKED
        }

        reason != null -> {
            AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        }

        status()
            .getOrNull()
            ?.let { it != ResponseStatus.COMPLETED } == true -> {
            AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        }

        else -> {
            null
        }
    }
}

internal fun openAiSummaryHttpFailure(
    status: Int,
    diagnostics: List<String>,
): AiSummaryClientFailureKind =
    if (status in 400..499 && status !in setOf(401, 403, 404, 408, 413)) {
        OpenAiDiagnostic.summaryKind(diagnostics) ?: AiVendorHttpFailure
            .from(status)
            .kind
    } else {
        AiVendorHttpFailure
            .from(status)
            .kind
    }

internal fun openAiApiKeyFailure(
    status: Int,
    diagnostics: List<String>,
): AiApiKeyClientFailureKind =
    if (status in 400..499 && status !in setOf(401, 403, 408)) {
        OpenAiDiagnostic.apiKeyFailure(diagnostics) ?: apiKeyHttpFailure(status)
    } else {
        apiKeyHttpFailure(status)
    }
