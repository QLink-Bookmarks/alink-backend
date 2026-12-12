package com.qlink.ai.domain

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.fixture.PromptFixture
import com.qlink.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class PromptVariableTest :
    BehaviorSpec({
        Given("추가 변수나 공통 변수의 입력") {
            val providerId = RandomFixture.randomId()
            val now = RandomFixture.randomPastInstant()

            fun create(input: PromptVariableInput): PromptVariable =
                PromptVariable.create(providerId = providerId, name = input.name, value = input.value, now = now)

            When("영문자로 시작하고 숫자와 밑줄이 있는 이름에 값을 주면") {
                val input = PromptFixture.variableInput()
                Then("제공자와 이름, 값, 수정 시각을 담는다") {
                    val variable = create(input)
                    variable.providerId shouldBe providerId
                    variable.name shouldBe input.name
                    variable.value shouldBe input.value
                    variable.updatedAt shouldBe now
                }
            }

            When("값을 비우면") {
                val input = PromptFixture.variableInput(value = "")
                Then("빈 값을 담는다") {
                    create(input).value shouldBe ""
                }
            }

            When("이름이 50자면") {
                val input = PromptFixture.variableInput(name = "a".repeat(50))
                Then("이름을 담는다") {
                    create(input).name shouldBe input.name
                }
            }

            listOf("", "2tone", "한글", "a b", "a-b", "a.b", "a".repeat(51)).forEach { name ->
                When("사용할 수 없는 변수 이름 '$name'을 주면") {
                    val input = PromptFixture.variableInput(name = name)
                    val createInvalid = { create(input) }
                    Then("변수 이름 오류가 난다") {
                        shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID.message) { createInvalid() }
                    }
                }
            }

            When("값이 2,000자면") {
                val input = PromptFixture.variableInput(value = RandomFixture.randomFixedSentence(2_000))
                Then("값을 담는다") {
                    create(input).value shouldBe input.value
                }
            }

            When("값이 2,001자면") {
                val input = PromptFixture.variableInput(value = RandomFixture.randomFixedSentence(2_001))
                val createInvalid = { create(input) }
                Then("변수 값 길이 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX.message) { createInvalid() }
                }
            }
        }
    })
