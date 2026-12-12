package com.qlink.ai.domain.service

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableInput
import com.qlink.ai.domain.SummaryOutputField
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.fixture.PromptFixture
import com.qlink.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class PromptSpecDomainServiceTest :
    BehaviorSpec({
        Given("한 제공자의 시스템 프롬프트와 사용자 프롬프트 틀") {
            val providerId = RandomFixture.randomId()
            val system = PromptFixture.spec(providerId = providerId)
            val template = PromptFixture.userTemplate()
            val own = PromptFixture.variable(name = "tone", providerId = providerId)
            val common = PromptFixture.variable(name = "language")

            fun validate(
                systemContent: String = system.content,
                userContent: String = template,
                variables: List<PromptVariable> = listOf(own),
                commonVariables: List<PromptVariable> = listOf(common),
            ) = PromptSpecDomainService.validateProviderPrompts(
                systemPrompt = PromptFixture.spec(providerId = providerId, content = systemContent),
                userPrompt = PromptFixture.spec(providerId = providerId, type = PromptSpecType.USER, content = userContent),
                variables = variables,
                commonVariables = commonVariables,
            )

            When("추가 변수가 없으면") {
                val validatePrompts = { validate(variables = emptyList()) }
                Then("프롬프트를 허용한다") {
                    shouldNotThrow<BusinessException> { validatePrompts() }
                }
            }

            When("틀에서 추가 변수를 사용하지 않으면") {
                val validatePrompts = { validate() }
                Then("프롬프트를 허용한다") {
                    shouldNotThrow<BusinessException> { validatePrompts() }
                }
            }

            When("두 프롬프트에 추가 변수와 저장된 공통 변수를 넣으면") {
                val placeholders = "{{tone}} {{common.language}}"
                val validatePrompts = { validate(systemContent = placeholders, userContent = "$template $placeholders") }
                Then("두 프롬프트를 허용한다") {
                    shouldNotThrow<BusinessException> { validatePrompts() }
                }
            }

            When("자리표시 문법에 맞지 않는 중괄호 글을 넣으면") {
                val literal = "{{ linkId }} {{1a}} {단일} {{common.}} {{common. tone}}"
                val validatePrompts = { validate(systemContent = literal, userContent = "$template $literal") }
                Then("글자를 그대로 허용한다") {
                    shouldNotThrow<BusinessException> { validatePrompts() }
                }
            }

            When("추가 변수와 공통 변수의 이름이 같으면") {
                val sameName = PromptFixture.variable(name = own.name)
                val prompt = PromptFixture.spec(providerId = providerId, content = "{{tone}} {{common.tone}}")
                val validatePrompts = { validate(systemContent = prompt.content, commonVariables = listOf(sameName)) }
                Then("두 이름을 허용하고 각각의 값으로 바꾼다") {
                    shouldNotThrow<BusinessException> { validatePrompts() }
                    prompt.render(variables = listOf(own), commonVariables = listOf(sameName)) shouldBe "${own.value} ${sameName.value}"
                }
            }

            val reserved = PromptFixture.variable(name = "url", providerId = providerId)
            val missingUrl = template.replace("{{url}}", "")
            val invalidCases =
                listOf<Pair<String, Pair<ErrorCode, () -> Unit>>>(
                    "시스템 프롬프트가 서버 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_SERVER_VARIABLE to { validate(systemContent = "{{url}}") }
                    ),
                    "시스템 프롬프트가 없는 추가 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE to { validate(systemContent = "{{brand}}") }
                    ),
                    "시스템 프롬프트가 없는 공통 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE to { validate(systemContent = "{{common.brand}}") }
                    ),
                    "틀에 필수 서버 변수가 빠졌으면" to (
                        ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING to { validate(userContent = missingUrl) }
                    ),
                    "틀에 없는 추가 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to { validate(userContent = "$template {{brand}}") }
                    ),
                    "틀에 없는 공통 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to { validate(userContent = "$template {{common.brand}}") }
                    ),
                    "틀이 서버 변수 이름으로 저장되지 않은 공통 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to { validate(userContent = "$template {{common.url}}") }
                    ),
                    "추가 변수 이름이 서버 변수 이름과 같으면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED to { validate(variables = listOf(reserved)) }
                    ),
                    "추가 변수 이름이 서버 변수와 같고 시스템 프롬프트에도 서버 변수가 있으면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED to { validate(systemContent = "{{url}}", variables = listOf(reserved)) }
                    ),
                    "두 프롬프트에 모두 모르는 변수가 있으면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE to {
                            validate(systemContent = "{{brand}}", userContent = "$template {{common.brand}}")
                        }
                    ),
                    "사용자 프롬프트 틀에 모르는 변수가 있고 필수 변수도 빠졌으면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to { validate(userContent = "$missingUrl {{brand}}") }
                    ),
                )
            invalidCases.forEach { (scenario, failure) ->
                val (code, validatePrompts) = failure
                When(scenario) {
                    Then("계약에서 정한 첫 오류로 거절한다") {
                        shouldThrowWithMessage<BusinessException>(code.message) { validatePrompts() }
                    }
                }
            }
        }

        Given("추가 변수와 공통 변수의 목록") {
            val now = RandomFixture.randomPastInstant()
            val providerId = RandomFixture.randomId()
            val duplicate = PromptFixture.variableInput()

            listOf("추가" to providerId, "공통" to null).forEach { (scope, owner) ->
                fun create(inputs: List<PromptVariableInput>) =
                    PromptSpecDomainService.createVariables(providerId = owner, inputs = inputs, now = now)

                When("$scope 변수가 20개면") {
                    val inputs = List(20) { PromptFixture.variableInput() }
                    Then("제공자와 값, 순서, 수정 시각을 담는다") {
                        val variables = create(inputs)
                        variables.map { it.name to it.value } shouldBe inputs.map { it.name to it.value }
                        variables.map { it.providerId }.toSet() shouldBe setOf(owner)
                        variables.map { it.updatedAt }.toSet() shouldBe setOf(now)
                    }
                }

                val invalidCases =
                    listOf(
                        "변수가 21개면" to (List(21) { PromptFixture.variableInput() } to ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX),
                        "이름이 같으면" to (listOf(duplicate, duplicate) to ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE),
                    )
                invalidCases.forEach { (scenario, failure) ->
                    val (inputs, code) = failure
                    When("$scope $scenario") {
                        val createInvalid = { create(inputs) }
                        Then("목록 검증 오류가 난다") {
                            shouldThrowWithMessage<BusinessException>(code.message) { createInvalid() }
                        }
                    }
                }
            }

            When("추가 변수 이름이 대소문자만 다르면") {
                val inputs = listOf("tone", "Tone").map { PromptFixture.variableInput(name = it) }
                Then("각 이름을 별도로 담는다") {
                    PromptSpecDomainService.createVariables(providerId = providerId, inputs = inputs, now = now).map { it.name } shouldBe
                        inputs.map { it.name }
                }
            }

            When("공통 변수의 이름이 서버 변수와 같으면") {
                val input = PromptFixture.variableInput(name = "url")
                Then("공통 변수 행에 그 이름을 담는다") {
                    PromptSpecDomainService.createVariables(providerId = null, inputs = listOf(input), now = now).single().name shouldBe
                        input.name
                }
            }

            When("추가 변수가 21개이고 한 이름의 형식도 틀리면") {
                val inputs = List(20) { PromptFixture.variableInput() } + PromptFixture.variableInput(name = "")
                val create = { PromptSpecDomainService.createVariables(providerId = providerId, inputs = inputs, now = now) }
                Then("이름 검사 전에 개수 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX.message) { create() }
                }
            }
        }

        Given("제공자의 출력 필드 목록") {
            val providerId = RandomFixture.randomId()
            val now = RandomFixture.randomPastInstant()
            val inputs = PromptFixture.outputFieldInputs()
            val missingField = inputs.filterNot { it.field == SummaryOutputField.TODO_REMINDER_AT }
            val longDescription = RandomFixture.randomFixedSentence(2_001)

            When("출력 필드를 응답 순서와 다르게 보내면") {
                Then("각 필드의 설명을 고정 순서로 담는다") {
                    val fields = PromptSpecDomainService.createOutputFields(providerId = providerId, inputs = inputs.reversed(), now = now)
                    fields.map { it.field to it.description } shouldBe inputs.map { it.field to it.description }
                }
            }

            listOf(
                "출력 필드에서 TODO_REMINDER_AT이 빠졌으면" to missingField,
                "출력 필드 하나가 두 번 나오면" to inputs + inputs.first(),
                "출력 필드가 빠졌고 다른 필드 설명도 2,001자면" to
                    (missingField.drop(1) + missingField.first().copy(description = longDescription)),
            ).forEach { (scenario, invalid) ->
                When(scenario) {
                    val create = { PromptSpecDomainService.createOutputFields(providerId = providerId, inputs = invalid, now = now) }
                    Then("설명 검사 전에 목록 불일치 오류가 난다") {
                        shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELDS_MISMATCH.message) { create() }
                    }
                }
            }
        }

        Given("사용 중인 공통 변수를 교체할 때") {
            val language = PromptFixture.variable(name = "language")
            val unused = PromptFixture.variable()
            val current = listOf(language, unused)
            val prompt = PromptFixture.spec(content = "{{common.${language.name}}}")

            fun validate(
                variables: List<PromptVariable>,
                prompts: List<PromptSpec> = listOf(prompt),
            ) = PromptSpecDomainService.validateCommonVariables(currentVariables = current, variables = variables, prompts = prompts)

            listOf(
                "참조되는 이름이 없고 빈 목록을 주면" to (emptyList<PromptVariable>() to emptyList<PromptSpec>()),
                "쓰는 변수의 값만 바꾸면" to (listOf(PromptFixture.variable(name = language.name)) to listOf(prompt)),
                "아무도 쓰지 않는 변수만 빼면" to (listOf(language) to listOf(prompt)),
            ).forEach { (scenario, data) ->
                val (variables, prompts) = data
                When(scenario) {
                    val validateReplacement = { validate(variables = variables, prompts = prompts) }
                    Then("교체를 허용한다") {
                        shouldNotThrow<BusinessException> { validateReplacement() }
                    }
                }
            }

            listOf(
                "쓰는 변수를 빼면" to emptyList(),
                "쓰는 변수의 이름을 바꾸면" to listOf(PromptFixture.variable(name = "renamed", value = language.value)),
            ).forEach { (scenario, variables) ->
                When(scenario) {
                    val validateReplacement = { validate(variables) }
                    Then("사용 중인 공통 변수 오류가 난다") {
                        shouldThrowWithMessage<BusinessException>(
                            ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message,
                        ) { validateReplacement() }
                    }
                }
            }
        }
    })
