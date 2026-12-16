package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode

enum class AiFailureDetail(
    val reason: AiFailureReason,
    val stopsRetry: Boolean = false,
) {
    SOURCE_URL_INVALID(reason = AiFailureReason.SOURCE_UNREADABLE, stopsRetry = true),
    SOURCE_FETCH_FAILED(reason = AiFailureReason.SOURCE_UNREADABLE, stopsRetry = true),
    SOURCE_UNSUPPORTED_TYPE(reason = AiFailureReason.SOURCE_UNREADABLE, stopsRetry = true),
    SOURCE_TOO_LARGE(reason = AiFailureReason.SOURCE_UNREADABLE, stopsRetry = true),
    SOURCE_NOT_FOUND(reason = AiFailureReason.SOURCE_UNREADABLE, stopsRetry = true),
    SOURCE_LOGIN_REQUIRED(reason = AiFailureReason.SOURCE_RESTRICTED, stopsRetry = true),
    SOURCE_BOT_BLOCKED(reason = AiFailureReason.SOURCE_RESTRICTED, stopsRetry = true),
    SOURCE_PAYWALL(reason = AiFailureReason.SOURCE_RESTRICTED, stopsRetry = true),
    SOURCE_RESTRICTED_OTHER(reason = AiFailureReason.SOURCE_RESTRICTED, stopsRetry = true),
    PROMPT_BLOCKED(AiFailureReason.CONTENT_BLOCKED),
    OUTPUT_BLOCKED(AiFailureReason.CONTENT_BLOCKED),
    REFUSED(AiFailureReason.CONTENT_BLOCKED),
    APP_DAILY_LIMIT_REACHED(AiFailureReason.APP_DAILY_LIMIT),
    MODEL_INACTIVE(AiFailureReason.APP_MODEL_UNAVAILABLE),
    APP_CONFIG_MISSING(AiFailureReason.APP_MODEL_UNAVAILABLE),
    PROVIDER_AUTH_FAILED(reason = AiFailureReason.REQUEST_REJECTED, stopsRetry = true),
    PROVIDER_PERMISSION_DENIED(reason = AiFailureReason.REQUEST_REJECTED, stopsRetry = true),
    PROVIDER_QUOTA_EXHAUSTED(reason = AiFailureReason.REQUEST_REJECTED, stopsRetry = true),
    PROVIDER_RATE_LIMITED(AiFailureReason.REQUEST_REJECTED),
    PROVIDER_MODEL_NOT_FOUND(AiFailureReason.REQUEST_REJECTED),
    PROVIDER_REQUEST_REJECTED(AiFailureReason.REQUEST_REJECTED),
    PROVIDER_SERVER_ERROR(AiFailureReason.PROVIDER_UNAVAILABLE),
    PROVIDER_TIMEOUT(AiFailureReason.PROVIDER_UNAVAILABLE),
    PROVIDER_CONNECTION_FAILED(AiFailureReason.PROVIDER_UNAVAILABLE),
    RESPONSE_INCOMPLETE(AiFailureReason.RESPONSE_INVALID),
    RESPONSE_OUTPUT_LIMIT(AiFailureReason.RESPONSE_INVALID),
    RESPONSE_EMPTY(AiFailureReason.RESPONSE_INVALID),
    RESPONSE_MALFORMED(AiFailureReason.RESPONSE_INVALID),
    RESPONSE_USAGE_INVALID(AiFailureReason.RESPONSE_INVALID),
    RESPONSE_LINK_MISMATCH(AiFailureReason.RESPONSE_INVALID),
    JOB_EXPIRED(AiFailureReason.UNKNOWN),
    JOB_CONTEXT_LOST(AiFailureReason.UNKNOWN),
    SAVE_FAILED(AiFailureReason.UNKNOWN),
    UNCLASSIFIED(AiFailureReason.UNKNOWN),
    ;

    companion object {
        fun from(errorCode: ErrorCode?): AiFailureDetail =
            when (errorCode) {
                ErrorCode.AI_SUMMARY_SOURCE_URL_INVALID -> SOURCE_URL_INVALID

                ErrorCode.AI_SUMMARY_FETCH_FAILED, ErrorCode.AI_SUMMARY_FETCH_URL_MISMATCH -> SOURCE_FETCH_FAILED

                ErrorCode.AI_SUMMARY_INPUT_LIMIT_REACHED -> SOURCE_TOO_LARGE

                ErrorCode.AI_SUMMARY_PROMPT_BLOCKED -> PROMPT_BLOCKED

                ErrorCode.AI_SUMMARY_OUTPUT_BLOCKED -> OUTPUT_BLOCKED

                ErrorCode.AI_SUMMARY_REFUSED -> REFUSED

                ErrorCode.AI_SUMMARY_DAILY_LIMIT_REACHED -> APP_DAILY_LIMIT_REACHED

                ErrorCode.AI_PROVIDER_INACTIVE,
                ErrorCode.AI_MODEL_INACTIVE,
                ErrorCode.AI_PROVIDER_NOT_FOUND,
                ErrorCode.AI_MODEL_NOT_FOUND,
                -> MODEL_INACTIVE

                ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED,
                ErrorCode.AI_PROVIDER_NOT_SUPPORTED,
                ErrorCode.AI_SUMMARY_OUTPUT_LIMIT_UNAVAILABLE,
                ErrorCode.AI_PROVIDER_BASE_URL_INVALID,
                ErrorCode.AI_SUMMARY_INPUT_EMPTY,
                -> APP_CONFIG_MISSING

                ErrorCode.AI_API_KEY_INVALID -> PROVIDER_AUTH_FAILED

                ErrorCode.AI_VENDOR_PERMISSION_DENIED -> PROVIDER_PERMISSION_DENIED

                ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED -> PROVIDER_QUOTA_EXHAUSTED

                ErrorCode.AI_VENDOR_RATE_LIMITED -> PROVIDER_RATE_LIMITED

                ErrorCode.AI_VENDOR_REQUEST_REJECTED -> PROVIDER_REQUEST_REJECTED

                ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE -> PROVIDER_SERVER_ERROR

                ErrorCode.AI_SUMMARY_INCOMPLETE -> RESPONSE_INCOMPLETE

                ErrorCode.AI_SUMMARY_OUTPUT_LIMIT_REACHED -> RESPONSE_OUTPUT_LIMIT

                ErrorCode.AI_EMPTY_RESPONSE -> RESPONSE_EMPTY

                ErrorCode.AI_SUMMARY_RESPONSE_INVALID -> RESPONSE_MALFORMED

                ErrorCode.AI_SUMMARY_USAGE_INVALID -> RESPONSE_USAGE_INVALID

                ErrorCode.AI_SUMMARY_LINK_MISMATCH -> RESPONSE_LINK_MISMATCH

                else -> UNCLASSIFIED
            }
    }
}
