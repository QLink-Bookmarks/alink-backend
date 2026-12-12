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
            val sample = PromptFixture.variable()

            fun create(
                name: String = sample.name,
                value: String = sample.value,
            ): PromptVariable = PromptVariable.create(providerId = providerId, name = name, value = value, now = now)

            When("영문자로 시작하고 숫자와 밑줄이 있는 이름에 값을 주면") {
                Then("제공자와 이름, 값, 수정 시각을 담는다") {
                    val variable = create()
                    variable.providerId shouldBe providerId
                    variable.name shouldBe sample.name
                    variable.value shouldBe sample.value
                    variable.updatedAt shouldBe now
                }
            }

            When("값을 비우면") {
                Then("빈 값을 담는다") {
                    create(value = "").value shouldBe ""
                }
            }

            When("이름이 50자면") {
                val name = "a".repeat(50)
                Then("이름을 담는다") {
                    create(name = name).name shouldBe name
                }
            }

            listOf("", "2tone", "한글", "a b", "a-b", "a.b", "a".repeat(51)).forEach { name ->
                When("사용할 수 없는 변수 이름 '$name'을 주면") {
                    val createInvalid = { create(name = name) }
                    Then("변수 이름 오류가 난다") {
                        shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID.message) { createInvalid() }
                    }
                }
            }

            When("값이 2,000자면") {
                val value = RandomFixture.randomFixedSentence(2_000)
                Then("값을 담는다") {
                    create(value = value).value shouldBe value
                }
            }

            When("값이 2,001자면") {
                val value = RandomFixture.randomFixedSentence(2_001)
                val createInvalid = { create(value = value) }
                Then("변수 값 길이 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX.message) { createInvalid() }
                }
            }
        }
        Given("저장된 변수") {
            val current = PromptFixture.variable()

            When("같은 이름과 값을 보내면") {
                val requested = PromptFixture.variable(name = current.name, value = current.value)
                Then("저장할 행이 없다") {
                    PromptVariable.rowsToSave(current = listOf(current), requested = listOf(requested)) shouldBe emptyList()
                }
            }

            When("값을 바꾸고 새 이름을 보내면") {
                val changed = PromptFixture.variable(name = current.name)
                val added = PromptFixture.variable()
                Then("바뀐 값과 추가할 변수를 반환한다") {
                    val rows = PromptVariable.rowsToSave(current = listOf(current), requested = listOf(changed, added))
                    rows.map { it.name to it.value } shouldBe listOf(changed.name to changed.value, added.name to added.value)
                }
            }
        }
    })
