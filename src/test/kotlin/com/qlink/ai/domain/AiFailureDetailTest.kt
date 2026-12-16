package com.qlink.ai.domain

import com.qlink.ai.domain.AiFailureDetail.APP_CONFIG_MISSING
import com.qlink.ai.domain.AiFailureDetail.APP_DAILY_LIMIT_REACHED
import com.qlink.ai.domain.AiFailureDetail.JOB_CONTEXT_LOST
import com.qlink.ai.domain.AiFailureDetail.JOB_EXPIRED
import com.qlink.ai.domain.AiFailureDetail.MODEL_INACTIVE
import com.qlink.ai.domain.AiFailureDetail.OUTPUT_BLOCKED
import com.qlink.ai.domain.AiFailureDetail.PROMPT_BLOCKED
import com.qlink.ai.domain.AiFailureDetail.PROVIDER_AUTH_FAILED
import com.qlink.ai.domain.AiFailureDetail.PROVIDER_PERMISSION_DENIED
import com.qlink.ai.domain.AiFailureDetail.PROVIDER_QUOTA_EXHAUSTED
import com.qlink.ai.domain.AiFailureDetail.PROVIDER_RATE_LIMITED
import com.qlink.ai.domain.AiFailureDetail.PROVIDER_REQUEST_REJECTED
import com.qlink.ai.domain.AiFailureDetail.PROVIDER_SERVER_ERROR
import com.qlink.ai.domain.AiFailureDetail.REFUSED
import com.qlink.ai.domain.AiFailureDetail.RESPONSE_EMPTY
import com.qlink.ai.domain.AiFailureDetail.RESPONSE_INCOMPLETE
import com.qlink.ai.domain.AiFailureDetail.RESPONSE_LINK_MISMATCH
import com.qlink.ai.domain.AiFailureDetail.RESPONSE_MALFORMED
import com.qlink.ai.domain.AiFailureDetail.RESPONSE_OUTPUT_LIMIT
import com.qlink.ai.domain.AiFailureDetail.RESPONSE_USAGE_INVALID
import com.qlink.ai.domain.AiFailureDetail.SAVE_FAILED
import com.qlink.ai.domain.AiFailureDetail.SOURCE_BOT_BLOCKED
import com.qlink.ai.domain.AiFailureDetail.SOURCE_FETCH_FAILED
import com.qlink.ai.domain.AiFailureDetail.SOURCE_LOGIN_REQUIRED
import com.qlink.ai.domain.AiFailureDetail.SOURCE_NOT_FOUND
import com.qlink.ai.domain.AiFailureDetail.SOURCE_PAYWALL
import com.qlink.ai.domain.AiFailureDetail.SOURCE_RESTRICTED_OTHER
import com.qlink.ai.domain.AiFailureDetail.SOURCE_TOO_LARGE
import com.qlink.ai.domain.AiFailureDetail.SOURCE_UNSUPPORTED_TYPE
import com.qlink.ai.domain.AiFailureDetail.SOURCE_URL_INVALID
import com.qlink.ai.domain.AiFailureDetail.UNCLASSIFIED
import com.qlink.common.error.ErrorCode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AiFailureDetailTest :
    BehaviorSpec({
        Given("AI 정리 오류 코드") {
            val mappings =
                mapOf(
                    AiFailureReason.SOURCE_UNREADABLE to
                        mapOf(
                            ErrorCode.AI_SUMMARY_SOURCE_URL_INVALID to SOURCE_URL_INVALID,
                            ErrorCode.AI_SUMMARY_FETCH_FAILED to SOURCE_FETCH_FAILED,
                            ErrorCode.AI_SUMMARY_FETCH_URL_MISMATCH to SOURCE_FETCH_FAILED,
                            ErrorCode.AI_SUMMARY_INPUT_LIMIT_REACHED to SOURCE_TOO_LARGE,
                        ),
                    AiFailureReason.CONTENT_BLOCKED to
                        mapOf(
                            ErrorCode.AI_SUMMARY_PROMPT_BLOCKED to PROMPT_BLOCKED,
                            ErrorCode.AI_SUMMARY_OUTPUT_BLOCKED to OUTPUT_BLOCKED,
                            ErrorCode.AI_SUMMARY_REFUSED to REFUSED,
                        ),
                    AiFailureReason.APP_DAILY_LIMIT to mapOf(ErrorCode.AI_SUMMARY_DAILY_LIMIT_REACHED to APP_DAILY_LIMIT_REACHED),
                    AiFailureReason.APP_MODEL_UNAVAILABLE to
                        mapOf(
                            ErrorCode.AI_PROVIDER_INACTIVE to MODEL_INACTIVE,
                            ErrorCode.AI_MODEL_INACTIVE to MODEL_INACTIVE,
                            ErrorCode.AI_PROVIDER_NOT_FOUND to MODEL_INACTIVE,
                            ErrorCode.AI_MODEL_NOT_FOUND to MODEL_INACTIVE,
                            ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED to APP_CONFIG_MISSING,
                            ErrorCode.AI_PROVIDER_NOT_SUPPORTED to APP_CONFIG_MISSING,
                            ErrorCode.AI_SUMMARY_OUTPUT_LIMIT_UNAVAILABLE to APP_CONFIG_MISSING,
                            ErrorCode.AI_PROVIDER_BASE_URL_INVALID to APP_CONFIG_MISSING,
                            ErrorCode.AI_SUMMARY_INPUT_EMPTY to APP_CONFIG_MISSING,
                        ),
                    AiFailureReason.REQUEST_REJECTED to
                        mapOf(
                            ErrorCode.AI_API_KEY_INVALID to PROVIDER_AUTH_FAILED,
                            ErrorCode.AI_VENDOR_PERMISSION_DENIED to PROVIDER_PERMISSION_DENIED,
                            ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED to PROVIDER_QUOTA_EXHAUSTED,
                            ErrorCode.AI_VENDOR_RATE_LIMITED to PROVIDER_RATE_LIMITED,
                            ErrorCode.AI_VENDOR_REQUEST_REJECTED to PROVIDER_REQUEST_REJECTED,
                        ),
                    AiFailureReason.PROVIDER_UNAVAILABLE to mapOf(ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE to PROVIDER_SERVER_ERROR),
                    AiFailureReason.RESPONSE_INVALID to
                        mapOf(
                            ErrorCode.AI_SUMMARY_INCOMPLETE to RESPONSE_INCOMPLETE,
                            ErrorCode.AI_SUMMARY_OUTPUT_LIMIT_REACHED to RESPONSE_OUTPUT_LIMIT,
                            ErrorCode.AI_EMPTY_RESPONSE to RESPONSE_EMPTY,
                            ErrorCode.AI_SUMMARY_RESPONSE_INVALID to RESPONSE_MALFORMED,
                            ErrorCode.AI_SUMMARY_USAGE_INVALID to RESPONSE_USAGE_INVALID,
                            ErrorCode.AI_SUMMARY_LINK_MISMATCH to RESPONSE_LINK_MISMATCH,
                        ),
                    AiFailureReason.UNKNOWN to mapOf(ErrorCode.USER_NOT_FOUND to UNCLASSIFIED, null to UNCLASSIFIED),
                )

            mappings.forEach { (reason, details) ->
                details.forEach { (errorCode, expected) ->
                    When("오류 코드가 ${errorCode?.name ?: "없음"}이면") {
                        Then("소분류는 $expected, 대분류는 $reason 이다") {
                            val detail = AiFailureDetail.from(errorCode)
                            detail shouldBe expected
                            detail.reason shouldBe reason
                        }
                    }
                }
            }
        }

        Given("AI 정리 실패의 소분류") {
            val sourceDetails =
                mapOf(
                    AiFailureReason.SOURCE_UNREADABLE to
                        setOf(SOURCE_URL_INVALID, SOURCE_FETCH_FAILED, SOURCE_UNSUPPORTED_TYPE, SOURCE_TOO_LARGE, SOURCE_NOT_FOUND),
                    AiFailureReason.SOURCE_RESTRICTED to
                        setOf(SOURCE_LOGIN_REQUIRED, SOURCE_BOT_BLOCKED, SOURCE_PAYWALL, SOURCE_RESTRICTED_OTHER),
                )
            val stopsRetry =
                sourceDetails.values.flatten().toSet() +
                    setOf(PROVIDER_AUTH_FAILED, PROVIDER_PERMISSION_DENIED, PROVIDER_QUOTA_EXHAUSTED)

            When("원문 접근 문제이거나 제공자 인증·권한·쿼터 문제이면") {
                Then("재시도를 중단하는 소분류에 속한다") {
                    AiFailureDetail.entries.filter { it.stopsRetry }.toSet() shouldBe stopsRetry
                    sourceDetails.forEach { (reason, details) ->
                        details.map { it.reason }.toSet() shouldBe setOf(reason)
                    }
                }
            }

            When("작업 만료, 문맥 손실, 저장 실패 또는 분류 불가이면") {
                Then("대분류는 UNKNOWN이다") {
                    setOf(JOB_EXPIRED, JOB_CONTEXT_LOST, SAVE_FAILED, UNCLASSIFIED).map { it.reason }.toSet() shouldBe
                        setOf(AiFailureReason.UNKNOWN)
                }
            }
        }
    })
