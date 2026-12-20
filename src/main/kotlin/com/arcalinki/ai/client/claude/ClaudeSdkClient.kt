package com.arcalinki.ai.client.claude

import com.anthropic.client.AnthropicClient
import com.anthropic.core.JsonObject
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicInvalidDataException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.ErrorType
import com.anthropic.models.messages.ContentBlock
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.Usage
import com.anthropic.models.models.ModelListParams
import com.arcalinki.ai.client.AiClient
import com.arcalinki.ai.client.AiClientReply
import com.arcalinki.ai.client.AiClientReply.Failure
import com.arcalinki.ai.client.AiVendorHttpFailure
import com.arcalinki.ai.client.apiKeyHttpFailure
import com.arcalinki.ai.client.summaryTransportFailure
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.dto.AiApiKeyClientFailureKind
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientRequest
import com.arcalinki.config.CLAUDE_API_KEY_HEADER
import com.arcalinki.config.ClaudeConfig
import com.fasterxml.jackson.databind.json.JsonMapper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import org.slf4j.Logger
import java.io.IOException
import kotlin.jvm.optionals.getOrNull

class ClaudeSdkClient(
    private val client: AnthropicClient,
    private val config: ClaudeConfig,
    private val dispatcher: CoroutineDispatcher,
    private val log: Logger,
) : AiClient {
    private val mapper =
        JsonMapper
            .builder()
            .build()
    override val providerType: AiProviderType = AiProviderType.CLAUDE

    override suspend fun send(request: AiSummaryClientRequest): AiClientReply {
        val source = request.claudeSource() ?: return Failure(AiSummaryClientFailureKind.SOURCE_URL_INVALID)
        if (config.sdkEndpoint == null) return Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
        val maxTokens = config.maxOutputTokens
        if (maxTokens == null) {
            log.warn(
                "Claude summary requires a positive integer in ai.claude.maxOutputTokens or AI_CLAUDE_MAX_OUTPUT_TOKENS",
            )
            return Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
        }
        if (!isValidClaudeApiKey(request.apiKey)) return Failure(AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED)

        val params =
            MessageCreateParams
                .builder()
                .model(request.model)
                .system(request.systemPrompt)
                .maxTokens(maxTokens)
                .putAdditionalHeader(CLAUDE_API_KEY_HEADER, request.apiKey)
                .addUserMessage(request.prompt)
                .addTool(config.webFetch(source.host))
                .outputConfig(outputConfig(request.outputSchema))
                .build()
        val message =
            try {
                runInterruptible(dispatcher) {
                    client
                        .messages()
                        .create(params)
                }
            } catch (failure: AnthropicServiceException) {
                currentCoroutineContext().ensureActive()
                return Failure(
                    AiVendorHttpFailure
                        .from(status = failure.statusCode(), quotaExhausted = failure.isQuotaExhausted())
                        .kind,
                )
            } catch (failure: AnthropicIoException) {
                currentCoroutineContext().ensureActive()
                return Failure(summaryTransportFailure(failure))
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                return Failure(summaryTransportFailure(failure))
            } catch (_: AnthropicInvalidDataException) {
                currentCoroutineContext().ensureActive()
                return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
            }
        return message.summaryReply()
    }

    override suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse {
        if (config.sdkEndpoint ==
            null
        ) {
            return AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.BASE_URL_INVALID)
        }
        if (!isValidClaudeApiKey(
                request.apiKey,
            )
        ) {
            return AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.API_KEY_INVALID)
        }

        val params =
            ModelListParams
                .builder()
                .limit(1)
                .putAdditionalHeader(CLAUDE_API_KEY_HEADER, request.apiKey)
                .build()
        return try {
            runInterruptible(dispatcher) {
                client
                    .models()
                    .withRawResponse()
                    .list(params)
                    .close()
            }
            AiApiKeyClientResponse.Success
        } catch (failure: AnthropicServiceException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(
                apiKeyHttpFailure(
                    status = failure.statusCode(),
                    quotaExhausted = failure.isQuotaExhausted(),
                ),
            )
        } catch (_: AnthropicIoException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE)
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE)
        } catch (_: AnthropicInvalidDataException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.RESPONSE_INVALID)
        }
    }

    private fun outputConfig(outputSchema: String): OutputConfig =
        OutputConfig
            .builder()
            .format(JsonOutputFormat.of(mapper.readValue(outputSchema, JsonOutputFormat.Schema::class.java)))
            .build()

    private fun AnthropicServiceException.isQuotaExhausted(): Boolean {
        log.info("Claude request failed with HTTP status={}", statusCode())
        return type().getOrNull() == ErrorType.BILLING_ERROR || errorCode().getOrNull() in claudeBillingErrorCodes
    }

    private fun Message.summaryReply(): AiClientReply =
        try {
            extractSummary()
        } catch (_: AnthropicInvalidDataException) {
            Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        }

    private fun Message.extractSummary(): AiClientReply {
        val blocks: List<ContentBlock?> = content()
        val invalidBlock =
            blocks.any { block ->
                val raw =
                    block
                        ?._json()
                        ?.getOrNull()
                block == null || (raw != null && raw !is JsonObject)
            }
        if (invalidBlock) {
            return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        }
        ClaudeStopReason
            .from(
                stopReason()
                    .getOrNull()
                    ?.asString(),
            ).kind
            ?.let { return Failure(it) }
        val text =
            blocks
                .lastOrNull { it?.isText() == true }
                ?.asText()
                ?.text()
                ?.takeIf(String::isNotBlank)
                ?: return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
        val usedTokens =
            try {
                usage().totalTokens()
            } catch (_: AnthropicInvalidDataException) {
                null
            } ?: return Failure(AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID)
        fetchFailure()?.let { return Failure(it) }
        return AiClientReply.Success(text = text, usedTokens = usedTokens)
    }

    private fun Message.fetchFailure(): AiSummaryClientFailureKind? {
        var firstError: ClaudeFetchError? = null
        for (block in content()) {
            val result =
                block
                    .webFetchToolResult()
                    .getOrNull()
                    ?._content()
            val known =
                result
                    ?.asKnown()
                    ?.getOrNull()
            when (
                known
                    ?.webFetchBlock()
                    ?.getOrNull()
                    ?._type()
                    ?.asString()
                    ?.getOrNull()
            ) {
                "web_fetch_result" -> {
                    return null
                }

                "web_fetch_tool_result_error" -> {
                    firstError = firstError ?: ClaudeFetchError.UNKNOWN
                    continue
                }
            }
            val failure =
                known
                    ?.webFetchToolResultErrorBlock()
                    ?.getOrNull()
            if (failure != null) {
                firstError = firstError ?: ClaudeFetchError.from(
                    failure
                        ._errorCode()
                        .asKnown()
                        .getOrNull()
                        ?.asString(),
                )
                continue
            }
            val raw =
                known
                    ?._json()
                    ?.getOrNull()
                    ?: result
                        ?.asUnknown()
                        ?.getOrNull()
                    ?: block.rawFetchResult()
            val fields =
                raw
                    ?.asObject()
                    ?.getOrNull() ?: continue
            when (
                fields["type"]
                    ?.asString()
                    ?.getOrNull()
            ) {
                "web_fetch_result" -> {
                    return null
                }

                "web_fetch_tool_result_error" -> {
                    firstError =
                        firstError ?: ClaudeFetchError.from(
                            fields["error_code"]
                                ?.asString()
                                ?.getOrNull(),
                        )
                }
            }
        }
        return firstError?.kind
    }

    private fun ContentBlock.rawFetchResult(): JsonValue? {
        val fields =
            _json()
                .getOrNull()
                ?.asObject()
                ?.getOrNull() ?: return null
        return fields["content"].takeIf {
            fields["type"]
                ?.asString()
                ?.getOrNull() == "web_fetch_tool_result"
        }
    }

    private fun Usage.totalTokens(): Int? =
        claudeTotalTokens(
            listOf(
                inputTokens(),
                outputTokens(),
                cacheCreationInputTokens().orElse(0),
                cacheReadInputTokens().orElse(0),
            ),
        )
}
