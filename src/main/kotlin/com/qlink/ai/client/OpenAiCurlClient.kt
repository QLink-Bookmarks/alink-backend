package com.qlink.ai.client

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.OpenAiContent
import com.qlink.ai.dto.OpenAiFormat
import com.qlink.ai.dto.OpenAiInput
import com.qlink.ai.dto.OpenAiResponsesRequest
import com.qlink.ai.dto.OpenAiText
import com.qlink.ai.dto.OpenAiTool
import com.qlink.plugin.omitExternalHttpResponseDetails
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class OpenAiCurlClient(
    private val httpClient: HttpClient,
) : AiClient {
    override val providerType: AiProviderType = AiProviderType.OPENAI

    override suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse =
        captureSummaryTransport {
            if (request.prompt.isBlank()) {
                return@captureSummaryTransport AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
            }
            val response =
                httpClient.post(request.baseUrl.openAiResponsesUrl()) {
                    attributes.put(omitExternalHttpResponseDetails, Unit)
                    bearerAuth(request.apiKey)
                    contentType(ContentType.Application.Json)
                    setBody(request.toOpenAiRequest())
                }
            response.summaryHttpFailure(::openAiSummaryHttpFailure) ?: parseOpenAiSummary(response.bodyAsText())
        }

    override suspend fun validateApiKey(request: AiApiKeyValidationRequest) {
        executeApiKeyValidation {
            httpClient
                .get(request.baseUrl.openAiModelsUrl()) {
                    attributes.put(omitExternalHttpResponseDetails, Unit)
                    bearerAuth(request.apiKey)
                }.verifyApiKeyStatus(::openAiApiKeyError)
        }
    }
}

private fun String.openAiModelsUrl(): String =
    removeSuffix("/")
        .let { "$it/models" }

private fun String.openAiResponsesUrl(): String =
    removeSuffix("/")
        .let { "$it/responses" }

private fun AiSummaryClientRequest.toOpenAiRequest(): OpenAiResponsesRequest =
    OpenAiResponsesRequest(
        model = model,
        instructions = systemPrompt,
        input =
            listOf(
                OpenAiInput(
                    role = "user",
                    content = listOf(OpenAiContent(type = "input_text", text = prompt)),
                ),
            ),
        tools = listOf(OpenAiTool(type = "web_search")),
        text =
            OpenAiText(
                format = OpenAiFormat(name = OPENAI_SUMMARY_SCHEMA_NAME, schema = Json.parseToJsonElement(outputSchema).jsonObject),
            ),
    )
