package com.arcalinki.ai.client.gemini

internal enum class GeminiErrorReason(
    val isQuota: Boolean,
) {
    API_KEY_INVALID(false),
    QUOTA_EXCEEDED(true),
    BILLING_DISABLED(true),
    BILLING_NOT_ACTIVE(true),
}
