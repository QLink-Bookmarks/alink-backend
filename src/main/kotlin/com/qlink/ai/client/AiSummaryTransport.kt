package com.qlink.ai.client

import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientResponse
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.serialization.JsonConvertException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.io.InterruptedIOException

internal suspend fun captureSummaryTransport(request: suspend () -> AiSummaryClientResponse): AiSummaryClientResponse =
    try {
        request()
    } catch (failure: Exception) {
        val kind =
            when (failure) {
                is IOException -> {
                    currentCoroutineContext().ensureActive()
                    summaryTransportFailure(failure)
                }

                is JsonConvertException, is NoTransformationFoundException, is SerializationException -> {
                    AiSummaryClientFailureKind.RESPONSE_MALFORMED
                }

                else -> {
                    throw failure
                }
            }
        AiSummaryClientResponse.Failure(kind)
    }

internal fun summaryTransportFailure(failure: Throwable): AiSummaryClientFailureKind {
    val timedOut =
        generateSequence(failure, Throwable::cause).any {
            it is InterruptedIOException || it is HttpRequestTimeoutException || it is ConnectTimeoutException
        }
    return if (timedOut) AiSummaryClientFailureKind.PROVIDER_TIMEOUT else AiSummaryClientFailureKind.PROVIDER_CONNECTION_FAILED
}
