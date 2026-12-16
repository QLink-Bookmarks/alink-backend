package com.qlink.ai.client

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
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyValidationRequest
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.common.error.BusinessException
import com.qlink.config.AiSdkHttpTransport
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okio.blackholeSink
import okio.buffer
import okio.source
import java.io.IOException

internal const val OPENAI_SUMMARY_SCHEMA_NAME = "qlink_bookmark_summary_result"

internal class OpenAiSdkClient(
    private val client: OpenAIClient,
    private val transport: AiSdkHttpTransport,
    private val webSearch: WebSearchTool,
) : AiClient {
    override val providerType: AiProviderType = AiProviderType.OPENAI
    private val mapper = ObjectMapper()

    override suspend fun summarize(request: AiSummaryClientRequest): AiSummaryClientResponse.Success {
        request.validatePrompt()
        val input =
            EasyInputMessage
                .builder()
                .role(EasyInputMessage.Role.USER)
                .type(JsonMissing.of())
                .contentOfResponseInputMessageContentList(
                    listOf(ResponseInputContent.ofInputText(ResponseInputText.builder().text(request.prompt).build())),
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
            execute(summarizing = true) {
                client
                    .responses()
                    .withRawResponse()
                    .create(params)
                    .use { it.body().bufferedReader(Charsets.UTF_8).readText() }
            }
        return parseOpenAiSummary(body)
    }

    override suspend fun validateApiKey(request: AiApiKeyValidationRequest) {
        val params = ModelListParams.builder().putAdditionalHeader("Authorization", "Bearer ${request.apiKey}").build()
        execute {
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
    }

    private suspend fun <T> execute(
        summarizing: Boolean = false,
        block: () -> T,
    ): T =
        try {
            transport.execute(block)
        } catch (failure: OpenAIServiceException) {
            val diagnostics =
                listOfNotNull(
                    readDiagnostic { failure.code().orElse(null) },
                    readDiagnostic { failure.type().orElse(null) },
                )
            throw BusinessException(openAiHttpError(status = failure.statusCode(), diagnostics = diagnostics, summarizing = summarizing))
        } catch (failure: OpenAIIoException) {
            currentCoroutineContext().ensureActive()
            throw BusinessException(vendorIoError(failure = failure, summarizing = summarizing))
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            throw BusinessException(vendorIoError(failure = failure, summarizing = summarizing))
        }

    private fun textConfig(outputSchema: String): ResponseTextConfig {
        val schema = ResponseFormatTextJsonSchemaConfig.Schema.builder()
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

    private fun readDiagnostic(read: () -> String?): String? =
        try {
            read()
        } catch (_: OpenAIInvalidDataException) {
            null
        }
}
