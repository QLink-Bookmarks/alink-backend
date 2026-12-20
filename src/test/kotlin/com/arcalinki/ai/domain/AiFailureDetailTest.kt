package com.arcalinki.ai.domain

import com.arcalinki.ai.domain.AiFailureDetail.APP_CONFIG_MISSING
import com.arcalinki.ai.domain.AiFailureDetail.APP_DAILY_LIMIT_REACHED
import com.arcalinki.ai.domain.AiFailureDetail.JOB_CONTEXT_LOST
import com.arcalinki.ai.domain.AiFailureDetail.JOB_EXPIRED
import com.arcalinki.ai.domain.AiFailureDetail.MODEL_INACTIVE
import com.arcalinki.ai.domain.AiFailureDetail.OUTPUT_BLOCKED
import com.arcalinki.ai.domain.AiFailureDetail.PROMPT_BLOCKED
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_AUTH_FAILED
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_CONNECTION_FAILED
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_MODEL_NOT_FOUND
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_PERMISSION_DENIED
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_QUOTA_EXHAUSTED
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_RATE_LIMITED
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_REQUEST_REJECTED
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_SERVER_ERROR
import com.arcalinki.ai.domain.AiFailureDetail.PROVIDER_TIMEOUT
import com.arcalinki.ai.domain.AiFailureDetail.REFUSED
import com.arcalinki.ai.domain.AiFailureDetail.RESPONSE_EMPTY
import com.arcalinki.ai.domain.AiFailureDetail.RESPONSE_INCOMPLETE
import com.arcalinki.ai.domain.AiFailureDetail.RESPONSE_LINK_MISMATCH
import com.arcalinki.ai.domain.AiFailureDetail.RESPONSE_MALFORMED
import com.arcalinki.ai.domain.AiFailureDetail.RESPONSE_OUTPUT_LIMIT
import com.arcalinki.ai.domain.AiFailureDetail.RESPONSE_USAGE_INVALID
import com.arcalinki.ai.domain.AiFailureDetail.SAVE_FAILED
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_BOT_BLOCKED
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_FETCH_FAILED
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_LOGIN_REQUIRED
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_NOT_FOUND
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_PAYWALL
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_RESTRICTED_OTHER
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_TOO_LARGE
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_UNSUPPORTED_TYPE
import com.arcalinki.ai.domain.AiFailureDetail.SOURCE_URL_INVALID
import com.arcalinki.ai.domain.AiFailureDetail.UNCLASSIFIED
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AiFailureDetailTest :
    BehaviorSpec({
        Given("AI 정리 실패의 소분류와 대분류") {
            val classifications =
                mapOf(
                    AiFailureReason.SOURCE_UNREADABLE to
                        setOf(
                            SOURCE_URL_INVALID,
                            SOURCE_FETCH_FAILED,
                            SOURCE_UNSUPPORTED_TYPE,
                            SOURCE_TOO_LARGE,
                            SOURCE_NOT_FOUND,
                        ),
                    AiFailureReason.SOURCE_RESTRICTED to
                        setOf(SOURCE_LOGIN_REQUIRED, SOURCE_BOT_BLOCKED, SOURCE_PAYWALL, SOURCE_RESTRICTED_OTHER),
                    AiFailureReason.CONTENT_BLOCKED to setOf(PROMPT_BLOCKED, OUTPUT_BLOCKED, REFUSED),
                    AiFailureReason.APP_DAILY_LIMIT to setOf(APP_DAILY_LIMIT_REACHED),
                    AiFailureReason.APP_MODEL_UNAVAILABLE to setOf(MODEL_INACTIVE, APP_CONFIG_MISSING),
                    AiFailureReason.REQUEST_REJECTED to
                        setOf(
                            PROVIDER_AUTH_FAILED,
                            PROVIDER_PERMISSION_DENIED,
                            PROVIDER_QUOTA_EXHAUSTED,
                            PROVIDER_RATE_LIMITED,
                            PROVIDER_MODEL_NOT_FOUND,
                            PROVIDER_REQUEST_REJECTED,
                        ),
                    AiFailureReason.PROVIDER_UNAVAILABLE to
                        setOf(PROVIDER_SERVER_ERROR, PROVIDER_TIMEOUT, PROVIDER_CONNECTION_FAILED),
                    AiFailureReason.RESPONSE_INVALID to
                        setOf(
                            RESPONSE_INCOMPLETE,
                            RESPONSE_OUTPUT_LIMIT,
                            RESPONSE_EMPTY,
                            RESPONSE_MALFORMED,
                            RESPONSE_USAGE_INVALID,
                            RESPONSE_LINK_MISMATCH,
                        ),
                    AiFailureReason.UNKNOWN to setOf(JOB_EXPIRED, JOB_CONTEXT_LOST, SAVE_FAILED, UNCLASSIFIED),
                    AiFailureReason.LEGACY to emptySet(),
                )

            classifications.forEach { (reason, details) ->
                When("대분류가 ${reason.name}이면") {
                    Then("분류표의 소분류만 해당한다") {
                        AiFailureDetail.entries
                            .filter { it.reason == reason }
                            .toSet() shouldBe details
                    }
                }
            }
        }

        Given("AI 정리 실패의 소분류") {
            val sourceDetails =
                mapOf(
                    AiFailureReason.SOURCE_UNREADABLE to
                        setOf(
                            SOURCE_URL_INVALID,
                            SOURCE_FETCH_FAILED,
                            SOURCE_UNSUPPORTED_TYPE,
                            SOURCE_TOO_LARGE,
                            SOURCE_NOT_FOUND,
                        ),
                    AiFailureReason.SOURCE_RESTRICTED to
                        setOf(SOURCE_LOGIN_REQUIRED, SOURCE_BOT_BLOCKED, SOURCE_PAYWALL, SOURCE_RESTRICTED_OTHER),
                )
            val stopsRetry =
                sourceDetails.values
                    .flatten()
                    .toSet() +
                    setOf(
                        PROVIDER_AUTH_FAILED,
                        PROVIDER_PERMISSION_DENIED,
                        PROVIDER_QUOTA_EXHAUSTED,
                        RESPONSE_LINK_MISMATCH,
                    )

            When("원문 접근, 제공자 인증·권한·쿼터 또는 링크 불일치 문제이면") {
                Then("재시도를 중단하는 소분류에 속한다") {
                    AiFailureDetail.entries
                        .filter { it.stopsRetry }
                        .toSet() shouldBe stopsRetry
                    sourceDetails.forEach { (reason, details) ->
                        details
                            .map { it.reason }
                            .toSet() shouldBe setOf(reason)
                    }
                }
            }

            When("작업 만료, 문맥 손실, 저장 실패 또는 분류 불가이면") {
                Then("대분류는 UNKNOWN이다") {
                    setOf(JOB_EXPIRED, JOB_CONTEXT_LOST, SAVE_FAILED, UNCLASSIFIED)
                        .map { it.reason }
                        .toSet() shouldBe
                        setOf(AiFailureReason.UNKNOWN)
                }
            }
        }
    })
