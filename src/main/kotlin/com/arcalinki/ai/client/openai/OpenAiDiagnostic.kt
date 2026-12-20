package com.arcalinki.ai.client.openai

import com.arcalinki.ai.dto.AiApiKeyClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientFailureKind

internal enum class OpenAiDiagnostic(
    private val codes: Set<String>,
    private val summary: AiSummaryClientFailureKind,
    private val validation: AiApiKeyClientFailureKind? = null,
) {
    AUTHENTICATION(
        codes = setOf("invalid_api_key"),
        summary = AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED,
        validation = AiApiKeyClientFailureKind.API_KEY_INVALID,
    ),
    QUOTA(
        codes = setOf("insufficient_quota", "billing_hard_limit_reached", "billing_not_active"),
        summary = AiSummaryClientFailureKind.PROVIDER_QUOTA_EXHAUSTED,
        validation = AiApiKeyClientFailureKind.QUOTA_EXHAUSTED,
    ),
    CONTEXT_LIMIT(codes = setOf("context_length_exceeded"), summary = AiSummaryClientFailureKind.SOURCE_TOO_LARGE),
    RATE_LIMIT(
        codes = setOf("rate_limit_exceeded"),
        summary = AiSummaryClientFailureKind.PROVIDER_RATE_LIMITED,
        validation = AiApiKeyClientFailureKind.RATE_LIMITED,
    ),
    SERVER(
        codes = setOf("server_error", "vector_store_timeout"),
        summary = AiSummaryClientFailureKind.PROVIDER_SERVER_ERROR,
        validation = AiApiKeyClientFailureKind.TEMPORARY_UNAVAILABLE,
    ),
    PROMPT_POLICY(
        codes = setOf("invalid_prompt", "bio_policy", "misalignment_policy_violation", "content_policy_violation"),
        summary = AiSummaryClientFailureKind.PROMPT_BLOCKED,
    ),
    REQUEST_REJECTED(
        codes = setOf("invalid_prompt", "data_residency_mismatch"),
        summary = AiSummaryClientFailureKind.PROVIDER_REQUEST_REJECTED,
        validation = AiApiKeyClientFailureKind.REQUEST_REJECTED,
    ),
    ;

    companion object {
        fun summaryKind(diagnostics: List<String>): AiSummaryClientFailureKind? =
            entries
                .firstOrNull { diagnostic -> diagnostics.any { it in diagnostic.codes } }
                ?.summary

        fun apiKeyFailure(diagnostics: List<String>): AiApiKeyClientFailureKind? =
            entries.firstNotNullOfOrNull { diagnostic ->
                diagnostic.validation
                    ?.takeIf { diagnostics.any { it in diagnostic.codes } }
            }
    }
}
