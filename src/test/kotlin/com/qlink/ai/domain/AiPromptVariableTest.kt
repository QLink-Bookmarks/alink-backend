package com.qlink.ai.domain

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.fixture.AiPromptFixture
import com.qlink.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AiPromptVariableTest :
    BehaviorSpec({
        Given("추가 변수나 공통 변수의 입력") {
            When("영문자로 시작하고 숫자와 밑줄이 있는 이름에 값을 주면") {
                val input = AiPromptFixture.variableInput()
                Then("이름과 값을 그대로 담는다") {
                    val variable = AiPromptVariable.create(name = input.name, value = input.value)
                    variable.name shouldBe input.name
                    variable.value shouldBe input.value
                }
            }

            When("값을 비우면") {
                val input = AiPromptFixture.variableInput(value = "")
                Then("빈 값을 담는다") {
                    AiPromptVariable.create(name = input.name, value = input.value).value shouldBe ""
                }
            }

            When("이름이 50자면") {
                val input = AiPromptFixture.variableInput(name = "a".repeat(50))
                Then("이름을 담는다") {
                    AiPromptVariable.create(name = input.name, value = input.value).name shouldBe input.name
                }
            }

            listOf("", "2tone", "한글", "a b", "a-b", "a.b", "a".repeat(51)).forEach { name ->
                When("사용할 수 없는 변수 이름 '$name'을 주면") {
                    val input = AiPromptFixture.variableInput(name = name)
                    val create = { AiPromptVariable.create(name = input.name, value = input.value) }
                    Then("변수 이름 오류가 난다") {
                        shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID.message) { create() }
                    }
                }
            }

            When("값이 2,000자면") {
                val input = AiPromptFixture.variableInput(value = RandomFixture.randomFixedSentence(2_000))
                Then("값을 담는다") {
                    AiPromptVariable.create(name = input.name, value = input.value).value shouldBe input.value
                }
            }

            When("값이 2,001자면") {
                val input = AiPromptFixture.variableInput(value = RandomFixture.randomFixedSentence(2_001))
                val create = { AiPromptVariable.create(name = input.name, value = input.value) }
                Then("변수 값 길이 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX.message) { create() }
                }
            }
        }
    })
