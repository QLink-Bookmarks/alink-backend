package com.arcalinki.ai.client.openai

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
import com.fasterxml.jackson.databind.ObjectMapper
import com.openai.client.OpenAIClient
import com.openai.core.JsonMissing
import com.openai.core.JsonValue
import com.openai.errors.OpenAIInvalidDataException
import com.openai.errors.OpenAIIoException
import com.openai.errors.OpenAIServiceException
import com.openai.models.models.ModelListParams
import com.openai.models.responses.EasyInputMessage
import com.openai.models.responses.ResponseCreateParams
import com.openai.models.responses.ResponseFormatTextJsonSchemaConfig
import com.openai.models.responses.ResponseInputContent
import com.openai.models.responses.ResponseInputItem
import com.openai.models.responses.ResponseInputText
import com.openai.models.responses.ResponseTextConfig
import com.openai.models.responses.WebSearchTool
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okio.blackholeSink
import okio.buffer
import okio.source
import java.io.IOException

internal const val OPENAI_SUMMARY_SCHEMA_NAME = "arcalinki_bookmark_summary_result"

internal class OpenAiSdkClient(
    private val client: OpenAIClient,
    private val transport: AiSdkHttpTransport,
    private val webSearch: WebSearchTool,
) : AiClient {
    override val providerType: AiProviderType = AiProviderType.OPENAI
    private val mapper = ObjectMapper()

    override suspend fun send(request: AiSummaryClientRequest): AiClientReply {
        val input =
            EasyInputMessage
                .builder()
                .role(EasyInputMessage.Role.USER)
                .type(JsonMissing.of())
                .contentOfResponseInputMessageContentList(
                    listOf(
                        ResponseInputContent.ofInputText(
                            ResponseInputText
                                .builder()
                                .text(request.prompt)
                                .build(),
                        ),
                    ),
                ).build()
        val params =
            ResponseCreateParams
                .builder()
                .model(request.model)
                .instructions(request.systemPrompt)
                .inputOfResponse(listOf(ResponseInputItem.ofEasyInputMessage(input)))
                .addTool(webSearch)
                .putAdditionalHeader("Authorization", "Bearer ${request.apiKey}")
                .text(textConfig(request.outputSchema))
                .build()
        val body =
            try {
                transport.execute {
                    client
                        .responses()
                        .withRawResponse()
                        .create(params)
                        .use {
                            it
                                .body()
                                .bufferedReader(Charsets.UTF_8)
                                .readText()
                        }
                }
            } catch (failure: OpenAIServiceException) {
                currentCoroutineContext().ensureActive()
                return Failure(
                    openAiSummaryHttpFailure(
                        status = failure.statusCode(),
                        diagnostics = diagnostics(failure),
                    ),
                )
            } catch (failure: OpenAIIoException) {
                currentCoroutineContext().ensureActive()
                return Failure(summaryTransportFailure(failure))
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                return Failure(summaryTransportFailure(failure))
            }
        return openAiSummaryReply(body)
    }

    override suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse {
        val params =
            ModelListParams
                .builder()
                .putAdditionalHeader("Authorization", "Bearer ${request.apiKey}")
                .build()
        return try {
            transport.execute {
                client
                    .models()
                    .withRawResponse()
                    .list(params)
                    .use {
                        it
                            .body()
                            .source()
                            .buffer()
                            .readAll(blackholeSink())
                    }
            }
            AiApiKeyClientResponse.Success
        } catch (failure: OpenAIServiceException) {
            AiApiKeyClientResponse.Failure(
                openAiApiKeyFailure(
                    status = failure.statusCode(),
                    diagnostics = diagnostics(failure),
                ),
            )
        } catch (_: OpenAIIoException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE)
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            AiApiKeyClientResponse.Failure(AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE)
        }
    }

    private fun textConfig(outputSchema: String): ResponseTextConfig {
        val schema =
            ResponseFormatTextJsonSchemaConfig.Schema
                .builder()
        mapper.readTree(outputSchema).properties().forEach { (key, value) ->
            schema.putAdditionalProperty(key, JsonValue.fromJsonNode(value))
        }
        return ResponseTextConfig
            .builder()
            .format(
                ResponseFormatTextJsonSchemaConfig
                    .builder()
                    .name(OPENAI_SUMMARY_SCHEMA_NAME)
                    .strict(true)
                    .schema(schema.build())
                    .build(),
            ).build()
    }

    private fun diagnostics(failure: OpenAIServiceException): List<String> =
        listOfNotNull(
            readDiagnostic {
                failure
                    .code()
                    .orElse(null)
            },
            readDiagnostic {
                failure
                    .type()
                    .orElse(null)
            },
        )

    private fun readDiagnostic(read: () -> String?): String? =
        try {
            read()
        } catch (_: OpenAIInvalidDataException) {
            null
        }
}
