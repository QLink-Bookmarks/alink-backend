package com.qlink.ai.client

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.AiSummaryClientResponse.Failure
import com.qlink.ai.dto.ClaudeErrorResponse
import com.qlink.ai.dto.ClaudeMessagesRequest
import com.qlink.ai.dto.ClaudeMessagesResponse
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireTrue
import com.qlink.config.CLAUDE_API_KEY_HEADER
import com.qlink.config.CLAUDE_API_VERSION
import com.qlink.config.CLAUDE_VERSION_HEADER
import com.qlink.config.ClaudeConfig
import com.qlink.config.claudeRedirectTarget
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import org.slf4j.Logger
import java.net.URI

class ClaudeCurlClient(
    private val httpClient: HttpClient,
    private val config: ClaudeConfig,
    private val log: Logger,
) : AiClient {
    override val providerType: AiProviderType = AiProviderType.CLAUDE

    override suspend fun validateApiKey(request: AiApiKeyValidationRequest) {
        providerType.isAllowedBaseUrl(request.baseUrl).requireTrue(ErrorCode.AI_PROVIDER_BASE_URL_INVALID)
        executeApiKeyValidation {
            exchange(
                url = endpoint(baseUrl = request.baseUrl, operation = "models?limit=1"),
                apiKey = validClaudeApiKey(request.apiKey),
                method = HttpMethod.Get,
            ) { response ->
                if (!response.status.isSuccess()) {
                    val status = response.status.value
                    throw BusinessException(
                        apiKeyHttpError(
                            status = status,
                            quotaExhausted = response.isQuotaExhausted(),
                        ),
                    )
                }
                response.cancel()
            }
        }
    }

    override suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse =
        captureSummaryTransport {
            val source = request.claudeSource() ?: return@captureSummaryTransport Failure(AiSummaryClientFailureKind.SOURCE_URL_INVALID)
            if (!providerType.isAllowedBaseUrl(request.baseUrl) || request.prompt.isBlank()) {
                return@captureSummaryTransport Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
            }
            val maxTokens =
                config.maxOutputTokens
                    ?: return@captureSummaryTransport Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
            if (!isValidClaudeApiKey(request.apiKey)) {
                return@captureSummaryTransport Failure(AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED)
            }
            val body =
                ClaudeMessagesRequest(
                    model = request.model,
                    system = request.systemPrompt,
                    maxTokens = maxTokens,
                    messages =
                        listOf(
                            ClaudeMessagesRequest.Message(role = "user", content = request.prompt),
                        ),
                    tools = listOf(config.curlWebFetch(source.host)),
                    outputConfig =
                        ClaudeMessagesRequest.OutputConfig(
                            ClaudeMessagesRequest.OutputFormat(
                                type = "json_schema",
                                schema = json.parseToJsonElement(request.outputSchema).jsonObject,
                            ),
                        ),
                )

            exchange(
                url = endpoint(baseUrl = request.baseUrl, operation = "messages"),
                apiKey = request.apiKey,
                method = HttpMethod.Post,
                body = json.encodeToString(body),
            ) { response ->
                if (!response.status.isSuccess()) {
                    val status = response.status.value
                    Failure(
                        AiVendorHttpFailure
                            .from(
                                status = status,
                                quotaExhausted = response.isQuotaExhausted(),
                            ).kind,
                    )
                } else {
                    parseMessages(response.bodyAsText())
                }
            }
        }

    private fun parseMessages(rawResponse: String): AiSummaryClientResponse {
        val message =
            try {
                json.decodeFromString<ClaudeMessagesResponse>(rawResponse)
            } catch (_: IllegalArgumentException) {
                return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
            }

        ClaudeStopReason.from(message.stopReason).kind?.let { return Failure(it) }
        val lastText =
            message.content.lastOrNull { it.type.stringOrNull() == "text" }
                ?: return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
        val text = lastText.text.stringOrNull() ?: return Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
        if (text.isBlank()) return Failure(AiSummaryClientFailureKind.RESPONSE_EMPTY)
        val usedTokens = message.totalTokens() ?: return Failure(AiSummaryClientFailureKind.RESPONSE_USAGE_INVALID)
        message.fetchFailure()?.let { return Failure(it) }
        return parseClaudeSummary(text = text, usedTokens = usedTokens)
    }

    private fun endpoint(
        baseUrl: String,
        operation: String,
    ): URI {
        val base = baseUrl.removeSuffix("/")
        val path = if (URI(base).rawPath.isEmpty()) "$base/v1" else base
        return URI("$path/$operation")
    }

    private suspend fun <T> exchange(
        url: URI,
        apiKey: String,
        method: HttpMethod,
        body: String? = null,
        read: suspend (HttpResponse) -> T,
    ): T {
        val statuses = if (method == HttpMethod.Get) setOf(301, 302, 303, 307, 308) else setOf(307, 308)
        val first =
            send(url = url, apiKey = apiKey, method = method, body = body) { response ->
                val target =
                    response.headers
                        .getAll(HttpHeaders.Location)
                        ?.singleOrNull()
                        ?.takeIf { response.status.value in statuses }
                        ?.let { claudeRedirectTarget(origin = url, location = it) }
                if (target != null) {
                    response.cancel()
                    ExchangeResult.Redirect(target)
                } else {
                    ExchangeResult.Received(read(response))
                }
            }
        return when (first) {
            is ExchangeResult.Received -> {
                first.value
            }

            is ExchangeResult.Redirect -> {
                send(
                    url = first.target,
                    apiKey = apiKey,
                    method = method,
                    body = body,
                    read = read,
                )
            }
        }
    }

    private suspend fun <T> send(
        url: URI,
        apiKey: String,
        method: HttpMethod,
        body: String?,
        read: suspend (HttpResponse) -> T,
    ): T =
        httpClient
            .prepareRequest(url.toASCIIString()) {
                this.method = method
                header(CLAUDE_API_KEY_HEADER, apiKey)
                header(CLAUDE_VERSION_HEADER, CLAUDE_API_VERSION)
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }.execute(read)

    private suspend fun HttpResponse.isQuotaExhausted(): Boolean {
        val code = status.value
        log.info("Claude request failed with HTTP status={}", code)
        if (code !in 400..499 || code in setOf(401, 403, 408)) {
            cancel()
            return false
        }
        val error =
            try {
                json.decodeFromString<ClaudeErrorResponse>(bodyAsText()).error
            } catch (_: IllegalArgumentException) {
                return false
            } finally {
                cancel()
            }
        return error?.type == "billing_error" || error?.details?.errorCode in claudeBillingErrorCodes
    }

    private fun ClaudeMessagesResponse.fetchFailure(): AiSummaryClientFailureKind? {
        val results =
            content
                .filter { it.type.stringOrNull() == "web_fetch_tool_result" }
                .mapNotNull { it.content as? JsonObject }
        if (results.any { it.errorString("type") == "web_fetch_result" }) return null
        val failure = results.firstOrNull { it.errorString("type") == "web_fetch_tool_result_error" } ?: return null
        return ClaudeFetchError.from(failure.errorString("error_code")).kind
    }

    private fun ClaudeMessagesResponse.totalTokens(): Int? {
        val rawUsage = usage ?: return null
        val counts =
            try {
                json.decodeFromJsonElement(ClaudeMessagesResponse.Usage.serializer(), rawUsage)
            } catch (_: IllegalArgumentException) {
                return null
            }
        return claudeTotalTokens(
            listOf(
                counts.inputTokens.tokenCount() ?: return null,
                counts.outputTokens.tokenCount() ?: return null,
                counts.cacheCreation.tokenCount(default = 0) ?: return null,
                counts.cacheRead.tokenCount(default = 0) ?: return null,
            ),
        )
    }

    private sealed interface ExchangeResult<out T> {
        data class Redirect(
            val target: URI,
        ) : ExchangeResult<Nothing>

        data class Received<T>(
            val value: T,
        ) : ExchangeResult<T>
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

        fun JsonPrimitive?.tokenCount(default: Long? = null): Long? =
            if (this == null || this == JsonNull) default else takeUnless { it.isString }?.longOrNull
    }
}
