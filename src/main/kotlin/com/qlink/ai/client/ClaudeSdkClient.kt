package com.qlink.ai.client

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
import com.fasterxml.jackson.databind.json.JsonMapper
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.AiSummaryClientResponse.Failure
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.config.CLAUDE_API_KEY_HEADER
import com.qlink.config.ClaudeConfig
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
    private val mapper = JsonMapper.builder().build()
    override val providerType: AiProviderType = AiProviderType.CLAUDE

    override suspend fun validateApiKey(request: AiApiKeyValidationRequest) {
        validateEndpoint()
        val params =
            ModelListParams
                .builder()
                .limit(1)
                .putAdditionalHeader(CLAUDE_API_KEY_HEADER, validClaudeApiKey(request.apiKey))
                .build()
        executeApiKeyValidation {
            try {
                runInterruptible(dispatcher) {
                    client
                        .models()
                        .withRawResponse()
                        .list(params)
                        .close()
                }
            } catch (failure: AnthropicServiceException) {
                currentCoroutineContext().ensureActive()
                throw BusinessException(
                    apiKeyHttpError(
                        status = failure.statusCode(),
                        quotaExhausted = failure.isQuotaExhausted(),
                    ),
                )
            } catch (_: AnthropicIoException) {
                currentCoroutineContext().ensureActive()
                throw BusinessException(ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE)
            } catch (_: AnthropicInvalidDataException) {
                currentCoroutineContext().ensureActive()
                throw BusinessException(ErrorCode.AI_SUMMARY_RESPONSE_INVALID)
            }
        }
    }

    override suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse {
        val source = request.claudeSource() ?: return Failure(AiSummaryClientFailureKind.SOURCE_URL_INVALID)
        if (config.sdkEndpoint == null || request.prompt.isBlank()) return Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
        val maxTokens = config.maxOutputTokens
        if (maxTokens == null) {
            log.warn("Claude summary requires a positive integer in ai.claude.maxOutputTokens or AI_CLAUDE_MAX_OUTPUT_TOKENS")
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
        return try {
            val message = runInterruptible(dispatcher) { client.messages().create(params) }
            message.summaryResponse()
        } catch (failure: AnthropicServiceException) {
            currentCoroutineContext().ensureActive()
            Failure(
                AiVendorHttpFailure
                    .from(status = failure.statusCode(), quotaExhausted = failure.isQuotaExhausted())
                    .kind,
            )
        } catch (failure: AnthropicIoException) {
            currentCoroutineContext().ensureActive()
            Failure(summaryTransportFailure(failure))
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            Failure(summaryTransportFailure(failure))
        } catch (_: AnthropicInvalidDataException) {
            currentCoroutineContext().ensureActive()
            Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        }
    }

    private fun outputConfig(outputSchema: String): OutputConfig =
        OutputConfig
            .builder()
            .format(JsonOutputFormat.of(mapper.readValue(outputSchema, JsonOutputFormat.Schema::class.java)))
            .build()

    private fun validateEndpoint() {
        if (config.sdkEndpoint == null) {
            throw BusinessException(ErrorCode.AI_PROVIDER_BASE_URL_INVALID)
        }
    }

    private fun AnthropicServiceException.isQuotaExhausted(): Boolean {
        log.info("Claude request failed with HTTP status={}", statusCode())
        return type().getOrNull() == ErrorType.BILLING_ERROR || errorCode().getOrNull() in claudeBillingErrorCodes
    }

    private fun Message.summaryResponse(): AiSummaryClientResponse {
        val blocks: List<ContentBlock?> = content()
        val invalidBlock =
            blocks.any { block ->
                val raw = block?._json()?.getOrNull()
                block == null || (raw != null && raw !is JsonObject)
            }
        if (invalidBlock) {
            return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        }
        ClaudeStopReason
            .from(stopReason().getOrNull()?.asString())
            .kind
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
        return parseClaudeSummary(text = text, usedTokens = usedTokens)
    }

    private fun Message.fetchFailure(): AiSummaryClientFailureKind? {
        var firstError: ClaudeFetchError? = null
        for (block in content()) {
            val result = block.webFetchToolResult().getOrNull()?._content()
            val known = result?.asKnown()?.getOrNull()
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
            val failure = known?.webFetchToolResultErrorBlock()?.getOrNull()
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
                known?._json()?.getOrNull()
                    ?: result?.asUnknown()?.getOrNull()
                    ?: block.rawFetchResult()
            val fields = raw?.asObject()?.getOrNull() ?: continue
            when (fields["type"]?.asString()?.getOrNull()) {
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
        val fields = _json().getOrNull()?.asObject()?.getOrNull() ?: return null
        return fields["content"].takeIf {
            fields["type"]?.asString()?.getOrNull() == "web_fetch_tool_result"
        }
    }

    private fun Usage.totalTokens(): Int? =
        claudeTotalTokens(listOf(inputTokens(), outputTokens(), cacheCreationInputTokens().orElse(0), cacheReadInputTokens().orElse(0)))
}
