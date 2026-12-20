package com.arcalinki.config

import com.google.genai.Client
import com.google.genai.types.ClientOptions
import com.google.genai.types.HttpOptions
import com.google.genai.types.HttpRetryOptions
import io.ktor.server.config.ApplicationConfig
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.blackholeSink

internal class GeminiConfig(
    config: ApplicationConfig,
) {
    private val errorBodyListener = ThreadLocal<(String) -> Unit>()

    val sdkEndpoint by lazy {
        (config.optionalString("ai.gemini.sdkEndpoint") ?: System.getenv("AI_GEMINI_SDK_ENDPOINT"))
            ?.takeIf(String::isNotBlank) ?: "https://generativelanguage.googleapis.com/v1beta"
    }

    fun client(transport: AiSdkHttpTransport): Client =
        Client
            .builder()
            .apiKey("")
            .vertexAI(false)
            .clientOptions(
                ClientOptions
                    .builder()
                    .customHttpClient(authenticatedTransport(transport))
                    .build(),
            ).httpOptions(
                HttpOptions
                    .builder()
                    .baseUrl(sdkEndpoint)
                    .apiVersion("")
                    .retryOptions(
                        HttpRetryOptions
                            .builder()
                            .attempts(1),
                    ).build(),
            ).build()

    fun <T> withHttpErrorBody(
        onFailure: (String) -> Unit,
        request: () -> T,
    ): T {
        errorBodyListener.set(onFailure)
        try {
            return request()
        } finally {
            errorBodyListener.remove()
        }
    }

    private fun authenticatedTransport(transport: AiSdkHttpTransport) =
        transport.client
            .newBuilder()
            .addInterceptor(::authenticate)
            .build()

    private fun authenticate(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val apiKey =
            request
                .tag(HttpOptions::class.java)
                ?.headers()
                ?.orElse(emptyMap())
                ?.get(GEMINI_API_KEY_HEADER)
                ?: return missingKeyResponse(request)

        val response =
            chain.proceed(
                request
                    .newBuilder()
                    .header(GEMINI_API_KEY_HEADER, apiKey)
                    .build(),
            )
        if (!response.isSuccessful) return rejectedResponse(response)
        if (request.method == "GET") {
            response.use {
                it.body
                    ?.source()
                    ?.readAll(blackholeSink())
            }
            return response
                .newBuilder()
                .body(
                    """{"models":[]}""".toResponseBody("application/json".toMediaType()),
                ).build()
        }
        return response
    }

    private fun rejectedResponse(response: Response): Response =
        response.use {
            if (it.code in 400..499) {
                errorBodyListener
                    .get()
                    ?.invoke(
                        it
                            .peekBody(MAX_ERROR_BODY_BYTES)
                            .string(),
                    )
            }
            it
                .newBuilder()
                .body("".toResponseBody())
                .build()
        }

    private fun missingKeyResponse(request: Request): Response =
        Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .body("".toResponseBody())
            .build()

    companion object {
        const val GEMINI_API_KEY_HEADER = "x-goog-api-key"
        private const val MAX_ERROR_BODY_BYTES = 64L * 1024
    }
}
