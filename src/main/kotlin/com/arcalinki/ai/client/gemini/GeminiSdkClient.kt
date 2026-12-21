package com.arcalinki.ai.client.gemini

import com.arcalinki.ai.client.AiClient
import com.arcalinki.ai.client.AiClientReply
import com.arcalinki.ai.client.AiClientReply.Failure
import com.arcalinki.ai.client.summaryTransportFailure
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.dto.AiApiKeyClientFailureKind
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.dto.AiSummaryClientRequest
import com.arcalinki.config.AiSdkHttpTransport
import com.arcalinki.config.GeminiConfig
import com.arcalinki.config.GeminiConfig.Companion.GEMINI_API_KEY_HEADER
import com.fasterxml.jackson.databind.ObjectMapper
import com.google.genai.Client
import com.google.genai.errors.ApiException
import com.google.genai.errors.GenAiIOException
import com.google.genai.types.AutomaticFunctionCallingConfig
import com.google.genai.types.Content
import com.google.genai.types.GenerateContentConfig
import com.google.genai.types.HttpOptions
import com.google.genai.types.ListModelsConfig
import com.google.genai.types.Part
import com.google.genai.types.Tool
import com.google.genai.types.UrlContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

internal class GeminiSdkClient(
    private val client: Client,
    private val transport: AiSdkHttpTransport,
    private val config: GeminiConfig,
) : AiClient {
    override val providerType: AiProviderType = AiProviderType.GEMINI
    private val mapper = ObjectMapper()

    override suspend fun send(request: AiSummaryClientRequest): AiClientReply {
        val content =
            Content
                .builder()
                .parts(
                    Part
                        .builder()
                        .text(request.prompt),
                ).build()
        val options = summaryConfig(request)
        var errorBody = ""
        val response =
            try {
                transport.execute {
                    config.withHttpErrorBody(onFailure = { errorBody = it }) {
                        client.models
                            .generateContent(request.model, content, options)
                    }
                }
            } catch (failure: ApiException) {
                currentCoroutineContext().ensureActive()
                return Failure(
                    geminiSummaryHttpFailure(
                        status = failure.code(),
                        body = errorBody,
                    ),
                )
            } catch (failure: GenAiIOException) {
                currentCoroutineContext().ensureActive()
                return Failure(summaryTransportFailure(failure))
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                return Failure(summaryTransportFailure(failure))
            }

        val body =
            response
                .sdkHttpResponse()
                .flatMap { it.body() }
                .orElse("")
        return geminiSummaryReply(body = body, requestedUrl = request.requestedUrl)
    }

    override suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse {
        val options =
            ListModelsConfig
                .builder()
                .httpOptions(keyOptions(request.apiKey))
                .build()
        var errorBody = ""
        return try {
            transport.execute {
                config.withHttpErrorBody(onFailure = { errorBody = it }) {
                    client.models
                        .list(options)
                }
            }
            AiApiKeyClientResponse.Success
        } catch (failure: ApiException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(
                geminiApiKeyFailure(
                    status = failure.code(),
                    body = errorBody,
                ),
            )
        } catch (_: GenAiIOException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE)
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE)
        }
    }

    private fun summaryConfig(request: AiSummaryClientRequest): GenerateContentConfig =
        GenerateContentConfig
            .builder()
            .systemInstruction(
                Content
                    .builder()
                    .parts(
                        Part
                            .builder()
                            .text(request.systemPrompt),
                    ),
            ).tools(
                listOf(
                    Tool
                        .builder()
                        .urlContext(UrlContext.builder())
                        .build(),
                ),
            ).responseMimeType("application/json")
            .responseJsonSchema(mapper.readTree(request.outputSchema))
            .automaticFunctionCalling(
                AutomaticFunctionCallingConfig
                    .builder()
                    .disable(true),
            ).shouldReturnHttpResponse(true)
            .httpOptions(keyOptions(request.apiKey))
            .build()

    private fun keyOptions(apiKey: String): HttpOptions =
        HttpOptions
            .builder()
            .headers(
                mapOf(GEMINI_API_KEY_HEADER to apiKey),
            ).build()
}
