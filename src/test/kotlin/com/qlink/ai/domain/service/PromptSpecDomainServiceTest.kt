package com.qlink.ai.domain.service

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.domain.PromptVariable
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
        Given("제공자 하나의 프롬프트 설정을 검증할 때") {
            val providerId = RandomFixture.randomId()
            val system = PromptFixture.spec(providerId = providerId)
            val template = PromptFixture.userTemplate()
            val initialOutputFields = PromptFixture.outputFields(providerId = providerId)

            fun validate(
                systemContent: String = system.content,
                userContent: String = template,
                variables: List<PromptVariable> = PromptFixture.variables(count = 1, providerId = providerId),
                commonVariables: List<PromptVariable> = emptyList(),
                outputFields: List<PromptSpecOutputField> = initialOutputFields,
            ) = PromptSpecDomainService.validateProviderSettings(
                systemPrompt = PromptFixture.spec(providerId = providerId, content = systemContent),
                userPrompt = PromptFixture.spec(providerId = providerId, type = PromptSpecType.USER, content = userContent),
                variables = variables,
                commonVariables = commonVariables,
                outputFields = outputFields,
            )

            When("추가 변수를 비우면") {
                val validate = { validate(variables = emptyList()) }
                Then("설정을 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("틀에서 추가 변수를 사용하지 않으면") {
                val validate = { validate() }
                Then("설정을 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("두 프롬프트에 추가 변수와 저장된 공통 변수를 넣으면") {
                val own = PromptFixture.variable(name = "tone", providerId = providerId)
                val common = PromptFixture.variable(name = "language")
                val placeholders = "{{tone}} {{common.language}}"
                val validate = {
                    validate(
                        systemContent = placeholders,
                        userContent = "$template $placeholders",
                        variables = listOf(own),
                        commonVariables = listOf(common),
                    )
                }
                Then("두 프롬프트를 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("자리표시 문법에 맞지 않는 중괄호 글을 넣으면") {
                val literal = "{{ linkId }} {{1a}} {단일} {{common.}} {{common. tone}}"
                val validate = { validate(systemContent = literal, userContent = "$template $literal") }
                Then("글자를 그대로 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("추가 변수가 20개면") {
                val variables = PromptFixture.variables(count = 20, providerId = providerId)
                val validate = { validate(variables = variables) }
                Then("설정을 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("이름이 대소문자만 다르면") {
                val variables = listOf("tone", "Tone").map { PromptFixture.variable(name = it, providerId = providerId) }
                val validate = { validate(variables = variables) }
                Then("각 이름을 별도로 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("추가 변수와 공통 변수의 이름이 같으면") {
                val own = PromptFixture.variable(name = "tone", providerId = providerId)
                val common = PromptFixture.variable(name = own.name)
                val prompt = PromptFixture.spec(providerId = providerId, content = "{{tone}} {{common.tone}}")
                val validate = {
                    validate(systemContent = prompt.content, variables = listOf(own), commonVariables = listOf(common))
                }
                Then("두 이름을 허용하고 각각의 값으로 바꾼다") {
                    shouldNotThrow<BusinessException> { validate() }
                    prompt.render(variables = listOf(own), commonVariables = listOf(common)) shouldBe "${own.value} ${common.value}"
                }
            }

            When("출력 필드를 응답 순서와 다르게 보내면") {
                val validate = { validate(outputFields = initialOutputFields.reversed()) }
                Then("모든 필드를 허용한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            val duplicate = PromptFixture.variable()
            val reserved = PromptFixture.variable(name = "url")
            val missingUrl = template.replace("{{url}}", "")
            val missingField = initialOutputFields.filterNot { it.field == SummaryOutputField.TODO_REMINDER_AT }
            val longDescriptionFields =
                PromptFixture.outputFields(
                    providerId = providerId,
                    descriptions =
                        mapOf(SummaryOutputField.TITLE to RandomFixture.randomFixedSentence(2_001)),
                )
            val invalidCases =
                listOf<Triple<String, ErrorCode, () -> Unit>>(
                    Triple(
                        "시스템 프롬프트가 서버 변수를 쓰면",
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_SERVER_VARIABLE,
                    ) { validate(systemContent = "{{url}}") },
                    Triple(
                        "시스템 프롬프트가 없는 추가 변수를 쓰면",
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE,
                    ) { validate(systemContent = "{{brand}}") },
                    Triple(
                        "시스템 프롬프트가 없는 공통 변수를 쓰면",
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE,
                    ) { validate(systemContent = "{{common.brand}}") },
                    Triple("틀에 필수 서버 변수가 빠졌으면", ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING) { validate(userContent = missingUrl) },
                    Triple(
                        "틀에 없는 추가 변수를 쓰면",
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE,
                    ) { validate(userContent = "$template {{brand}}") },
                    Triple(
                        "틀에 없는 공통 변수를 쓰면",
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE,
                    ) { validate(userContent = "$template {{common.brand}}") },
                    Triple("틀이 서버 변수 이름으로 저장되지 않은 공통 변수를 쓰면", ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE) {
                        validate(userContent = "$template {{common.url}}")
                    },
                    Triple("추가 변수가 21개면", ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX) {
                        validate(variables = PromptFixture.variables(count = 21, providerId = providerId))
                    },
                    Triple(
                        "추가 변수 이름이 중복이면",
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE,
                    ) { validate(variables = listOf(duplicate, duplicate)) },
                    Triple(
                        "추가 변수 이름이 서버 변수 이름과 같으면",
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED,
                    ) { validate(variables = listOf(reserved)) },
                    Triple(
                        "출력 필드에서 TODO_REMINDER_AT이 빠졌으면",
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELDS_MISMATCH,
                    ) { validate(outputFields = missingField) },
                    Triple("출력 필드 하나가 두 번 나오면", ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELDS_MISMATCH) {
                        validate(
                            outputFields =
                                initialOutputFields + initialOutputFields.first(),
                        )
                    },
                    Triple("시스템 프롬프트가 비고 출력 필드도 빠지면", ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK) {
                        validate(systemContent = "", outputFields = missingField)
                    },
                    Triple("틀에 필수 서버 변수가 빠졌고 출력 필드 설명도 2,001자면", ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING) {
                        validate(userContent = missingUrl, outputFields = longDescriptionFields)
                    },
                    Triple("출력 필드가 빠졌고 다른 필드 설명도 2,001자면", ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELDS_MISMATCH) {
                        validate(
                            outputFields =
                                longDescriptionFields.filterNot {
                                    it.field ==
                                        SummaryOutputField.TODO_REMINDER_AT
                                },
                        )
                    },
                    Triple("추가 변수가 21개이고 한 이름의 형식도 틀리면", ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX) {
                        validate(
                            variables =
                                PromptFixture.variables(count = 20, providerId = providerId) + PromptFixture.variable(name = ""),
                        )
                    },
                    Triple("첫 변수 값이 2,001자이고 둘째 이름이 서버 변수와 같으면", ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX) {
                        validate(variables = listOf(PromptFixture.variable(value = "x".repeat(2_001)), reserved))
                    },
                    Triple("추가 변수 이름이 서버 변수와 같고 시스템 프롬프트에도 서버 변수가 있으면", ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED) {
                        validate(systemContent = "{{url}}", variables = listOf(reserved))
                    },
                    Triple("두 프롬프트에 모두 모르는 변수가 있으면", ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE) {
                        validate(systemContent = "{{brand}}", userContent = "$template {{common.brand}}")
                    },
                    Triple("사용자 프롬프트 틀에 모르는 변수가 있고 필수 변수도 빠졌으면", ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE) {
                        validate(userContent = "$missingUrl {{brand}}")
                    },
                )
            invalidCases.forEach { (scenario, code, validate) ->
                When(scenario) {
                    Then("계약에서 정한 첫 오류로 거절한다") {
                        shouldThrowWithMessage<BusinessException>(code.message) { validate() }
                    }
                }
            }
        }

        Given("공통 변수 목록을 교체할 때") {
            val language = PromptFixture.variable(name = "language")
            val unused = PromptFixture.variable()
            val currentVariables = listOf(language, unused)
            val prompt = PromptFixture.spec(content = "{{common.${language.name}}}")

            fun validate(
                variables: List<PromptVariable>,
                prompts: List<PromptSpec> = emptyList(),
            ) = PromptSpecDomainService.validateCommonVariables(
                currentVariables = currentVariables,
                variables = variables,
                prompts = prompts,
            )

            val validCases =
                listOf(
                    Triple("유효한 변수들을 주면", PromptFixture.variables(2), emptyList()),
                    Triple("참조되는 이름이 없고 빈 목록을 주면", emptyList(), emptyList()),
                    Triple("변수 20개를 주면", PromptFixture.variables(20), emptyList()),
                    Triple("서버 변수 이름을 공통 변수 이름으로 주면", listOf(PromptFixture.variable(name = "url")), emptyList()),
                    Triple("쓰는 변수의 값만 바꾸면", listOf(PromptFixture.variable(name = language.name)), listOf(prompt)),
                    Triple("아무도 쓰지 않는 변수만 빼면", listOf(language), listOf(prompt)),
                )
            validCases.forEach { (scenario, variables, prompts) ->
                When(scenario) {
                    val validate = { validate(variables = variables, prompts = prompts) }
                    Then("교체를 허용한다") {
                        shouldNotThrow<BusinessException> { validate() }
                    }
                }
            }

            val duplicate = PromptFixture.variable()
            listOf(
                Triple("변수가 21개면", PromptFixture.variables(21), ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX),
                Triple("이름이 같은 변수가 있으면", listOf(duplicate, duplicate), ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE),
            ).forEach { (scenario, variables, expected) ->
                When(scenario) {
                    val validate = { validate(variables) }
                    Then("변수 목록 검증에서 거절한다") {
                        shouldThrowWithMessage<BusinessException>(expected.message) { validate() }
                    }
                }

                When("${scenario.removeSuffix("면")}고 쓰는 변수도 빠졌으면") {
                    val validate = { validate(variables = variables, prompts = listOf(prompt)) }
                    Then("삭제 검사 전에 변수 목록 검증에서 거절한다") {
                        shouldThrowWithMessage<BusinessException>(expected.message) { validate() }
                    }
                }
            }

            When("쓰는 변수를 빼면") {
                val validate = { validate(variables = emptyList(), prompts = listOf(prompt)) }
                Then("사용 중인 공통 변수 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message) { validate() }
                }
            }

            When("쓰는 변수의 이름을 바꾸면") {
                val renamed = PromptFixture.variable(name = "renamed", value = language.value)
                val validate = { validate(variables = listOf(renamed), prompts = listOf(prompt)) }
                Then("사용 중인 공통 변수 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message) { validate() }
                }
            }
        }
    })
