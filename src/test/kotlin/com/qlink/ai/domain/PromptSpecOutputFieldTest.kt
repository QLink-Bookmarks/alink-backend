package com.qlink.ai.domain

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.fixture.PromptFixture
import com.qlink.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class PromptSpecOutputFieldTest :
    BehaviorSpec({
        Given("출력 필드의 설명") {
            val providerId = RandomFixture.randomId()
            val now = RandomFixture.randomPastInstant()
            val field = SummaryOutputField.entries.random()

            fun create(description: String): PromptSpecOutputField =
                PromptSpecOutputField.create(providerId = providerId, field = field, description = description, now = now)

            listOf(
                "빈 글이면" to "",
                "2,000자면" to RandomFixture.randomFixedSentence(2_000),
                "저장되지 않은 공통 변수와 서버 변수 자리표시가 있으면" to "{{common.brand}} {{url}}",
            ).forEach { (scenario, description) ->
                When(scenario) {
                    Then("제공자와 필드, 설명과 수정 시각을 담는다") {
                        val outputField = create(description)
                        outputField.providerId shouldBe providerId
                        outputField.field shouldBe field
                        outputField.description shouldBe description
                        outputField.updatedAt shouldBe now
                    }
                }
            }

            When("2,001자면") {
                val description = RandomFixture.randomFixedSentence(2_001)
                val createInvalid = { create(description) }
                Then("설명 길이 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELD_DESCRIPTION_OVER_MAX.message,
                    ) { createInvalid() }
                }
            }
        }
    })
