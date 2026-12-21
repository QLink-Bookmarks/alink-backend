package com.arcalinki.config

import com.openai.client.OpenAIClient
import com.openai.client.okhttp.OpenAIOkHttpClient
import com.openai.core.LogLevel
import com.openai.core.http.HttpRequest
import com.openai.core.http.HttpRequestAuthenticator
import com.openai.models.responses.WebSearchTool
import io.ktor.server.config.ApplicationConfig

internal class OpenAiConfig(
    config: ApplicationConfig,
) {
    val sdkEndpoint by lazy {
        (config.optionalString("ai.openai.sdkEndpoint") ?: System.getenv("AI_OPENAI_SDK_ENDPOINT"))
            ?.takeIf(String::isNotBlank) ?: "https://api.openai.com/v1"
    }

    val webSearch by lazy {
        WebSearchTool
            .builder()
            .type(WebSearchTool.Type.WEB_SEARCH)
            .build()
    }

    fun client(transport: AiSdkHttpTransport): OpenAIClient =
        OpenAIOkHttpClient
            .builder()
            .baseUrl(sdkEndpoint)
            .httpRequestAuthenticator(
                object : HttpRequestAuthenticator {
                    override fun authenticate(request: HttpRequest): HttpRequest = request
                },
            ).okHttpClient(transport.client)
            .maxRetries(0)
            .logLevel(LogLevel.OFF)
            .build()
}
