package com.qlink.ai.client

import com.fasterxml.jackson.databind.ObjectMapper
import com.google.genai.Client
import com.google.genai.errors.GenAiIOException
import com.google.genai.types.AutomaticFunctionCallingConfig
import com.google.genai.types.Content
import com.google.genai.types.GenerateContentConfig
import com.google.genai.types.HttpOptions
import com.google.genai.types.ListModelsConfig
import com.google.genai.types.Part
import com.google.genai.types.Tool
import com.google.genai.types.UrlContext
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.common.error.BusinessException
import com.qlink.config.AiSdkHttpTransport
import com.qlink.config.GeminiConfig.Companion.GEMINI_API_KEY_HEADER
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

internal class GeminiSdkClient(
    private val client: Client,
    private val transport: AiSdkHttpTransport,
) : AiClient {
    override val providerType: AiProviderType = AiProviderType.GEMINI
    private val mapper = ObjectMapper()

    override suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse.Success {
        request.validatePrompt()
        val body =
            execute(summarizing = true) {
                client.models
                    .generateContent(
                        request.model,
                        Content.builder().parts(Part.builder().text(request.prompt)).build(),
                        summaryConfig(request),
                    ).sdkHttpResponse()
                    .flatMap { it.body() }
                    .orElse("")
            }

        return parseGeminiSummary(body = body, requestedUrl = request.requestedUrl)
    }

    override suspend fun validateApiKey(request: AiApiKeyValidationRequest) {
        execute {
            client.models.list(ListModelsConfig.builder().httpOptions(keyOptions(request.apiKey)).build())
        }
    }

    private fun summaryConfig(request: AiSummaryClientRequest): GenerateContentConfig =
        GenerateContentConfig
            .builder()
            .systemInstruction(Content.builder().parts(Part.builder().text(request.systemPrompt)))
            .tools(listOf(Tool.builder().urlContext(UrlContext.builder()).build()))
            .responseMimeType("application/json")
            .responseJsonSchema(mapper.readTree(request.outputSchema))
            .automaticFunctionCalling(AutomaticFunctionCallingConfig.builder().disable(true))
            .shouldReturnHttpResponse(true)
            .httpOptions(keyOptions(request.apiKey))
            .build()

    private fun keyOptions(apiKey: String): HttpOptions = HttpOptions.builder().headers(mapOf(GEMINI_API_KEY_HEADER to apiKey)).build()

    private suspend fun <T> execute(
        summarizing: Boolean = false,
        block: () -> T,
    ): T =
        try {
            transport.execute(block)
        } catch (failure: GenAiIOException) {
            currentCoroutineContext().ensureActive()
            throw BusinessException(vendorIoError(failure = failure, summarizing = summarizing))
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            throw BusinessException(vendorIoError(failure = failure, summarizing = summarizing))
        }
}
