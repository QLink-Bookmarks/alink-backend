package com.arcalinki.ai.client

import com.arcalinki.ai.dto.AiApiKeyClientFailureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun apiKeyHttpFailure(
    status: Int,
    quotaExhausted: Boolean = false,
): AiApiKeyClientFailureKind =
    when {
        status == 401 -> AiApiKeyClientFailureKind.API_KEY_INVALID
        status == 403 -> AiApiKeyClientFailureKind.PERMISSION_DENIED
        status == 408 || status in 500..599 -> AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE
        quotaExhausted && status in 400..499 -> AiApiKeyClientFailureKind.QUOTA_EXHAUSTED
        status == 429 -> AiApiKeyClientFailureKind.RATE_LIMITED
        else -> AiApiKeyClientFailureKind.REQUEST_REJECTED
    }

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

internal fun JsonObject.errorString(field: String): String? =
    (get(field) as? JsonPrimitive)
        ?.takeIf {
            it.isString
        }?.content
