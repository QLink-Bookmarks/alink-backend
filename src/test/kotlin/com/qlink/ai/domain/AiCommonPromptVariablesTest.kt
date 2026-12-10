package com.qlink.ai.domain

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.fixture.AiPromptFixture
import com.qlink.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AiCommonPromptVariablesTest :
    BehaviorSpec({
        Given("공통 변수 목록을 교체할 때") {
            val language = AiPromptFixture.variable(name = "language")
            val unused = AiPromptFixture.variable()
            val common = AiPromptFixture.commonVariables(variables = listOf(language, unused))
            val now = RandomFixture.randomPastInstant()

            When("유효한 변수들을 주면") {
                val inputs = AiPromptFixture.variableInputs(2)
                Then("입력 순서와 수정 시각을 보존한다") {
                    val updated = common.update(variables = inputs, namesInUse = emptySet(), now = now)
                    updated.variables.map { it.name to it.value } shouldBe inputs.map { it.name to it.value }
                    updated.updatedAt shouldBe now
                }
            }

            When("참조되는 이름이 없고 빈 목록을 주면") {
                Then("목록이 빈다") {
                    common.update(variables = emptyList(), namesInUse = emptySet(), now = now).variables shouldBe emptyList()
                }
            }

            When("변수 20개를 주면") {
                val inputs = AiPromptFixture.variableInputs(20)
                Then("모두 담는다") {
                    common.update(variables = inputs, namesInUse = emptySet(), now = now).variables.size shouldBe 20
                }
            }

            When("서버 변수 이름을 공통 변수 이름으로 주면") {
                val input = AiPromptFixture.variableInput(name = "url")
                Then("그 이름을 담는다") {
                    common
                        .update(variables = listOf(input), namesInUse = emptySet(), now = now)
                        .variables
                        .single()
                        .name shouldBe "url"
                }
            }

            When("쓰는 변수의 값만 바꾸면") {
                val input = AiPromptFixture.variableInput(name = language.name)
                Then("새 값을 담는다") {
                    val updated = common.update(variables = listOf(input), namesInUse = setOf(language.name), now = now)
                    updated.variables.single().value shouldBe input.value
                }
            }

            When("아무도 쓰지 않는 변수만 빼면") {
                val retained = AiPromptFixture.variableInput(name = language.name, value = language.value)
                Then("그 변수가 빠진다") {
                    val updated = common.update(variables = listOf(retained), namesInUse = setOf(language.name), now = now)
                    updated.variables shouldBe listOf(language)
                }
            }

            val duplicate = AiPromptFixture.variableInput()
            listOf(
                Triple("변수가 21개면", AiPromptFixture.variableInputs(21), ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX),
                Triple("이름이 같은 변수가 있으면", listOf(duplicate, duplicate), ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE),
            ).forEach { (scenario, variables, expected) ->
                When(scenario) {
                    val update = { common.update(variables = variables, namesInUse = emptySet(), now = now) }
                    Then("변수 목록 검증에서 거절한다") {
                        shouldThrowWithMessage<BusinessException>(expected.message) { update() }
                    }
                }

                When("${scenario.removeSuffix("면")}고 쓰는 변수도 빠졌으면") {
                    val update = { common.update(variables = variables, namesInUse = setOf(language.name), now = now) }
                    Then("삭제 검사 전에 변수 목록 검증에서 거절한다") {
                        shouldThrowWithMessage<BusinessException>(expected.message) { update() }
                    }
                }
            }

            When("쓰는 변수를 빼면") {
                val update = { common.update(variables = emptyList(), namesInUse = setOf(language.name), now = now) }
                Then("사용 중인 공통 변수 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message) { update() }
                }
            }

            When("쓰는 변수의 이름을 바꾸면") {
                val renamed = AiPromptFixture.variableInput(name = "renamed", value = language.value)
                val update = { common.update(variables = listOf(renamed), namesInUse = setOf(language.name), now = now) }
                Then("사용 중인 공통 변수 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message) { update() }
                }
            }
        }
    })
