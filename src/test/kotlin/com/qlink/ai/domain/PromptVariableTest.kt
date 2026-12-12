package com.qlink.ai.domain

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.fixture.PromptFixture
import com.qlink.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec

class PromptVariableTest :
    BehaviorSpec({
        Given("추가 변수나 공통 변수의 입력") {
            When("영문자로 시작하고 숫자와 밑줄이 있는 이름에 값을 주면") {
                val variable = PromptFixture.variable()
                val validate = { variable.validateNameAndValue() }
                Then("이름과 값을 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("값을 비우면") {
                val variable = PromptFixture.variable(value = "")
                val validate = { variable.validateNameAndValue() }
                Then("빈 값을 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("이름이 50자면") {
                val variable = PromptFixture.variable(name = "a".repeat(50))
                val validate = { variable.validateNameAndValue() }
                Then("이름을 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            listOf("", "2tone", "한글", "a b", "a-b", "a.b", "a".repeat(51)).forEach { name ->
                When("사용할 수 없는 변수 이름 '$name'을 주면") {
                    val variable = PromptFixture.variable(name = name)
                    val validate = { variable.validateNameAndValue() }
                    Then("변수 이름 오류가 난다") {
                        shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID.message) { validate() }
                    }
                }
            }

            When("값이 2,000자면") {
                val variable = PromptFixture.variable(value = RandomFixture.randomFixedSentence(2_000))
                val validate = { variable.validateNameAndValue() }
                Then("값을 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("값이 2,001자면") {
                val variable = PromptFixture.variable(value = RandomFixture.randomFixedSentence(2_001))
                val validate = { variable.validateNameAndValue() }
                Then("변수 값 길이 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX.message) { validate() }
                }
            }
        }
    })
