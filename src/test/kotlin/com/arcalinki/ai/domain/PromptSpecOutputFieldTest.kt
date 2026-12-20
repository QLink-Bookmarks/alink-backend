package com.arcalinki.ai.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class PromptSpecOutputFieldTest :
    BehaviorSpec({
        Given("출력 필드의 설명") {
            val providerId = RandomFixture.randomId()
            val now = RandomFixture.randomPastInstant()
            val field =
                SummaryOutputField.entries
                    .random()

            fun create(description: String): PromptSpecOutputField =
                PromptSpecOutputField.create(
                    providerId = providerId,
                    field = field,
                    description = description,
                    now = now,
                )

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
        Given("저장된 출력 필드") {
            val current = PromptFixture.outputField()
            val now = RandomFixture.randomPastInstant()

            When("같은 설명을 보내면") {
                Then("현재 행을 유지한다") {
                    current.changeDescription(description = current.description, now = now) shouldBe current
                }
            }

            When("설명을 바꾸면") {
                val description =
                    PromptFixture
                        .outputField()
                        .description
                Then("새 설명과 변경 시각을 담는다") {
                    val updated = current.changeDescription(description = description, now = now)
                    updated.description shouldBe description
                    updated.updatedAt shouldBe now
                }
            }
        }
    })
