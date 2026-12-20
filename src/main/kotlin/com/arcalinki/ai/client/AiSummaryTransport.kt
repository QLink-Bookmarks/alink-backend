package com.arcalinki.ai.client

import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.InterruptedIOException

internal fun summaryTransportFailure(failure: Throwable): AiSummaryClientFailureKind {
    val timedOut =
        generateSequence(failure, Throwable::cause).any {
            it is InterruptedIOException || it is HttpRequestTimeoutException || it is ConnectTimeoutException
        }
    return if (timedOut) {
        AiSummaryClientFailureKind.PROVIDER_TIMEOUT
    } else {
        AiSummaryClientFailureKind.PROVIDER_CONNECTION_FAILED
    }
}
