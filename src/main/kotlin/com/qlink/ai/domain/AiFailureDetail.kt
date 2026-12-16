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
    PROMPT_BLOCKED(reason = AiFailureReason.CONTENT_BLOCKED),
    OUTPUT_BLOCKED(reason = AiFailureReason.CONTENT_BLOCKED),
    REFUSED(reason = AiFailureReason.CONTENT_BLOCKED),
    APP_DAILY_LIMIT_REACHED(reason = AiFailureReason.APP_DAILY_LIMIT),
    MODEL_INACTIVE(reason = AiFailureReason.APP_MODEL_UNAVAILABLE),
    APP_CONFIG_MISSING(reason = AiFailureReason.APP_MODEL_UNAVAILABLE),
    PROVIDER_AUTH_FAILED(reason = AiFailureReason.REQUEST_REJECTED, stopsRetry = true),
    PROVIDER_PERMISSION_DENIED(reason = AiFailureReason.REQUEST_REJECTED, stopsRetry = true),
    PROVIDER_QUOTA_EXHAUSTED(reason = AiFailureReason.REQUEST_REJECTED, stopsRetry = true),
    PROVIDER_RATE_LIMITED(reason = AiFailureReason.REQUEST_REJECTED),
    PROVIDER_MODEL_NOT_FOUND(reason = AiFailureReason.REQUEST_REJECTED),
    PROVIDER_REQUEST_REJECTED(reason = AiFailureReason.REQUEST_REJECTED),
    PROVIDER_SERVER_ERROR(reason = AiFailureReason.PROVIDER_UNAVAILABLE),
    PROVIDER_TIMEOUT(reason = AiFailureReason.PROVIDER_UNAVAILABLE),
    PROVIDER_CONNECTION_FAILED(reason = AiFailureReason.PROVIDER_UNAVAILABLE),
    RESPONSE_INCOMPLETE(reason = AiFailureReason.RESPONSE_INVALID),
    RESPONSE_OUTPUT_LIMIT(reason = AiFailureReason.RESPONSE_INVALID),
    RESPONSE_EMPTY(reason = AiFailureReason.RESPONSE_INVALID),
    RESPONSE_MALFORMED(reason = AiFailureReason.RESPONSE_INVALID),
    RESPONSE_USAGE_INVALID(reason = AiFailureReason.RESPONSE_INVALID),
    RESPONSE_LINK_MISMATCH(reason = AiFailureReason.RESPONSE_INVALID),
    JOB_EXPIRED(reason = AiFailureReason.UNKNOWN),
    JOB_CONTEXT_LOST(reason = AiFailureReason.UNKNOWN),
    SAVE_FAILED(reason = AiFailureReason.UNKNOWN),
    UNCLASSIFIED(reason = AiFailureReason.UNKNOWN),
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
