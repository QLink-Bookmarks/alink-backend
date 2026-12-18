package com.qlink.ai.client

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.DeserializationFeature
import com.openai.core.JsonValue
import com.openai.core.jsonMapper
import com.openai.errors.OpenAIInvalidDataException
import com.openai.models.responses.Response
import com.openai.models.responses.ResponseOutputMessage
import com.openai.models.responses.ResponseStatus
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.AiSummaryClientResponse.Failure
import com.qlink.common.error.ErrorCode
import kotlin.jvm.optionals.getOrNull

private val responseReader =
    jsonMapper()
        .readerFor(Response::class.java)
        .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)

internal fun parseOpenAiSummary(body: String): AiSummaryClientResponse {
    if (body.isBlank()) return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
    return try {
        val response = responseReader.readValue<Response>(body) ?: return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        response.completionFailure()?.let { return Failure(it) }
        val messages = mutableListOf<ResponseOutputMessage>()
        if (!response._output().isMissing()) {
            for (item in response.output()) {
                val message = item.message().getOrNull()
                if (message != null) {
                    messages.add(message)
                    continue
                }
                val raw = item._json().getOrNull() ?: continue
                val fields = raw.asObject().getOrNull() ?: return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
                if (fields["type"] == null && "content" in fields) {
                    val legacyMessage =
                        raw.convert(ResponseOutputMessage::class.java)
                            ?: return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
                    messages.add(legacyMessage)
                }
            }
        }
        if (messages.any { message -> message.content().any { it.refusal().isPresent } }) {
            return Failure(AiSummaryClientFailureKind.REFUSED)
        }

        when (val text = firstSummaryText(messages)) {
            is OpenAiSummaryText.Valid -> {
                val total =
                    try {
                        response.totalTokens()
                    } catch (_: OpenAIInvalidDataException) {
                        return Failure(AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID)
                    }
                parseVendorSummary(rawResponse = text.text, totalTokens = total)
            }

            is OpenAiSummaryText.Invalid -> {
                Failure(text.kind)
            }
        }
    } catch (_: JsonProcessingException) {
        Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    } catch (_: OpenAIInvalidDataException) {
        Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    } catch (_: IllegalArgumentException) {
        Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
    }
}

private fun firstSummaryText(messages: List<ResponseOutputMessage>): OpenAiSummaryText {
    for (message in messages) {
        for (part in message.content()) {
            var text = part.outputText().getOrNull()?.text()
            if (text == null) {
                val raw = part._json().getOrNull() ?: continue
                val fields =
                    raw.asObject().getOrNull()
                        ?: return OpenAiSummaryText.Invalid(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
                val type = fields["type"]
                if (type != null && type.asString().getOrNull() != "output_text") continue
                val field = fields["text"]?.takeUnless(JsonValue::isNull) ?: continue
                text =
                    field.asString().getOrNull()
                        ?: return OpenAiSummaryText.Invalid(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
            }
            if (text.isBlank()) continue
            if (message.isUnfinished()) return OpenAiSummaryText.Invalid(AiSummaryClientFailureKind.RESPONSE_INCOMPLETE)
            return OpenAiSummaryText.Valid(text.trim())
        }
    }
    val kind =
        if (messages.any {
                it.isUnfinished()
            }
        ) {
            AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        } else {
            AiSummaryClientFailureKind.RESPONSE_EMPTY
        }
    return OpenAiSummaryText.Invalid(kind)
}

private fun ResponseOutputMessage.isUnfinished(): Boolean = !_status().isMissing() && status() != ResponseOutputMessage.Status.COMPLETED

private fun Response.totalTokens(): Long? =
    usage()
        .getOrNull()
        ?.let { usage -> if (usage._totalTokens().isMissing()) 0L else usage.totalTokens() }

private fun Response.completionFailure(): AiSummaryClientFailureKind? {
    val reason = incompleteDetails().getOrNull()?.reason()?.getOrNull()
    val error = error().getOrNull()?.code()?.asString()
    return when {
        error != null -> OpenAiDiagnostic.summaryKind(listOf(error)) ?: AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        reason == Response.IncompleteDetails.Reason.MAX_OUTPUT_TOKENS -> AiSummaryClientFailureKind.RESPONSE_OUTPUT_LIMIT
        reason == Response.IncompleteDetails.Reason.CONTENT_FILTER -> AiSummaryClientFailureKind.OUTPUT_BLOCKED
        reason != null -> AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        status().getOrNull()?.let { it != ResponseStatus.COMPLETED } == true -> AiSummaryClientFailureKind.RESPONSE_INCOMPLETE
        else -> null
    }
}

internal fun openAiSummaryHttpFailure(
    status: Int,
    body: String,
): AiSummaryClientFailureKind =
    openAiSummaryHttpFailure(
        status = status,
        diagnostics = openAiErrorDiagnostics(body),
    )

internal fun openAiSummaryHttpFailure(
    status: Int,
    diagnostics: List<String>,
): AiSummaryClientFailureKind =
    if (status in 400..499 && status !in setOf(401, 403, 404, 408, 413)) {
        OpenAiDiagnostic.summaryKind(diagnostics) ?: AiVendorHttpFailure.from(status).kind
    } else {
        AiVendorHttpFailure.from(status).kind
    }

internal fun openAiApiKeyError(
    status: Int,
    body: String,
): ErrorCode =
    openAiApiKeyError(
        status = status,
        diagnostics = openAiErrorDiagnostics(body),
    )

internal fun openAiApiKeyError(
    status: Int,
    diagnostics: List<String>,
): ErrorCode =
    if (status in 400..499 && status !in setOf(401, 403, 408)) {
        OpenAiDiagnostic.validationError(diagnostics) ?: apiKeyHttpError(status)
    } else {
        apiKeyHttpError(status)
    }

private fun openAiErrorDiagnostics(body: String): List<String> {
    val failure = vendorErrorObject(body)
    return listOfNotNull(failure?.errorString("code"), failure?.errorString("type"))
}

internal fun parseVendorSummary(
    rawResponse: String,
    totalTokens: Long?,
): AiSummaryClientResponse {
    if (totalTokens != null && totalTokens !in 0..Int.MAX_VALUE.toLong()) {
        return Failure(AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID)
    }
    return parseSummaryResponse(rawResponse = rawResponse, usedTokens = totalTokens?.toInt() ?: rawResponse.length)
}
