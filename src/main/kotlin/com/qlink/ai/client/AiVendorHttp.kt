package com.qlink.ai.client

import com.qlink.ai.dto.AiSummaryClientFailureKind
import com.qlink.ai.dto.AiSummaryClientResponse
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

internal suspend fun <T> executeApiKeyValidation(request: suspend () -> T): T =
    try {
        request()
    } catch (_: IOException) {
        currentCoroutineContext().ensureActive()
        throw BusinessException(ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE)
    }

internal fun apiKeyHttpError(
    status: Int,
    quotaExhausted: Boolean = false,
): ErrorCode =
    when {
        status == 401 -> ErrorCode.AI_API_KEY_INVALID
        status == 403 -> ErrorCode.AI_VENDOR_PERMISSION_DENIED
        status == 408 || status in 500..599 -> ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE
        quotaExhausted && status in 400..499 -> ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED
        status == 429 -> ErrorCode.AI_VENDOR_RATE_LIMITED
        else -> ErrorCode.AI_VENDOR_REQUEST_REJECTED
    }

internal suspend fun HttpResponse.verifyApiKeyStatus(classify: (Int, String) -> ErrorCode) {
    val statusCode = status.value
    if (statusCode !in 200..299) throw BusinessException(classify(statusCode, vendorErrorBody(statusCode)))
}

internal suspend fun HttpResponse.summaryHttpFailure(
    classify: (Int, String) -> AiSummaryClientFailureKind,
): AiSummaryClientResponse.Failure? {
    val statusCode = status.value
    if (statusCode in 200..299) return null
    return AiSummaryClientResponse.Failure(classify(statusCode, vendorErrorBody(statusCode)))
}

private suspend fun HttpResponse.vendorErrorBody(statusCode: Int): String = if (statusCode in 400..499) bodyAsText() else ""

internal fun vendorErrorObject(body: String): JsonObject? {
    if (body.isBlank()) {
        return null
    }
    return try {
        (Json.parseToJsonElement(body) as? JsonObject)?.get("error") as? JsonObject
    } catch (_: IllegalArgumentException) {
        null
    }
}

internal fun JsonObject.errorString(field: String): String? = (get(field) as? JsonPrimitive)?.takeIf { it.isString }?.content
