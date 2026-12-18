package com.qlink.ai.client

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.ai.dto.GeminiContent
import com.qlink.ai.dto.GeminiGenerateContentRequest
import com.qlink.ai.dto.GeminiGenerationConfig
import com.qlink.ai.dto.GeminiPart
import com.qlink.ai.dto.GeminiTool
import com.qlink.plugin.omitExternalHttpResponseDetails
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class GeminiCurlClient(
    private val httpClient: HttpClient,
) : AiClient {
    override val providerType: AiProviderType = AiProviderType.GEMINI

    override suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse =
        captureSummaryTransport {
            if (request.prompt.isBlank()) {
                return@captureSummaryTransport AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.APP_CONFIG_MISSING)
            }
            val response =
                httpClient.post("${request.baseUrl}/models/${request.model}:generateContent") {
                    attributes.put(omitExternalHttpResponseDetails, Unit)
                    parameter("key", request.apiKey)
                    contentType(ContentType.Application.Json)
                    setBody(request.toGeminiRequest())
                }
            response.summaryHttpFailure(::geminiSummaryHttpFailure)
                ?: parseGeminiSummary(body = response.bodyAsText(), requestedUrl = request.requestedUrl)
        }

    override suspend fun validateApiKey(request: AiApiKeyValidationRequest) {
        executeApiKeyValidation {
            httpClient
                .get("${request.baseUrl}/models") {
                    attributes.put(omitExternalHttpResponseDetails, Unit)
                    parameter("key", request.apiKey)
                }.verifyApiKeyStatus(::geminiApiKeyError)
        }
    }
}

private fun AiSummaryClientRequest.toGeminiRequest(): GeminiGenerateContentRequest =
    GeminiGenerateContentRequest(
        systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = systemPrompt))),
        contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
        tools = listOf(GeminiTool(urlContext = emptyMap())),
        generationConfig = GeminiGenerationConfig(responseJsonSchema = Json.parseToJsonElement(outputSchema).jsonObject),
    )
