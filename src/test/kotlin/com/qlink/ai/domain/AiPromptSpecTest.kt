package com.qlink.ai.domain

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.fixture.AiPromptFixture
import com.qlink.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AiPromptSpecTest :
    BehaviorSpec({
        Given("제공자 종류 하나의 프롬프트 설정") {
            val spec = AiPromptFixture.spec()
            val now = RandomFixture.randomPastInstant()
            val template = AiPromptFixture.userTemplate()

            fun update(
                systemPrompt: String = spec.systemPrompt,
                userPromptTemplate: String = template,
                variables: List<AiPromptVariableInput> = AiPromptFixture.variableInputs(1),
                outputSchema: String = spec.outputSchema,
                commonVariableNames: Set<String> = emptySet(),
            ): AiPromptSpec =
                spec.update(
                    systemPrompt = systemPrompt,
                    userPromptTemplate = userPromptTemplate,
                    variables = variables,
                    outputSchema = outputSchema,
                    commonVariableNames = commonVariableNames,
                    now = now,
                )

            When("유효한 설정으로 교체하면") {
                val system = RandomFixture.randomSentenceWithMax(100)
                val variables = AiPromptFixture.variableInputs(2)
                val schema = AiPromptFixture.schema()
                Then("종류와 id를 유지하고 새 값과 시각을 담는다") {
                    val updated = update(systemPrompt = system, variables = variables, outputSchema = schema)
                    updated.id shouldBe spec.id
                    updated.type shouldBe spec.type
                    updated.systemPrompt shouldBe system
                    updated.userPromptTemplate shouldBe template
                    updated.variables.map { it.name to it.value } shouldBe variables.map { it.name to it.value }
                    updated.outputSchema shouldBe schema
                    updated.updatedAt shouldBe now
                }
            }

            When("추가 변수를 비우면") {
                Then("추가 변수 없는 설정을 만든다") {
                    update(variables = emptyList()).variables shouldBe emptyList()
                }
            }

            When("틀에서 추가 변수를 사용하지 않으면") {
                val input = AiPromptFixture.variableInput()
                Then("변수와 틀을 그대로 담는다") {
                    val updated = update(variables = listOf(input))
                    updated.userPromptTemplate shouldBe template
                    updated.variables.single().name shouldBe input.name
                }
            }

            When("두 프롬프트에 추가 변수와 저장된 공통 변수를 넣으면") {
                val variables = listOf(AiPromptFixture.variableInput(name = "tone"))
                val placeholders = "{{tone}} {{common.language}}"
                Then("두 프롬프트를 저장할 수 있다") {
                    val updated =
                        update(
                            systemPrompt = placeholders,
                            userPromptTemplate = "$template $placeholders",
                            variables = variables,
                            commonVariableNames = setOf("language"),
                        )
                    updated.systemPrompt shouldBe placeholders
                    updated.userPromptTemplate shouldBe "$template $placeholders"
                }
            }

            When("자리표시 문법에 맞지 않는 중괄호 글을 넣으면") {
                val literal = "{{ linkId }} {{1a}} {단일} {{common.}} {{common. tone}}"
                Then("글자를 그대로 담는다") {
                    val updated = update(systemPrompt = literal, userPromptTemplate = "$template $literal")
                    updated.systemPrompt shouldBe literal
                    updated.userPromptTemplate shouldBe "$template $literal"
                }
            }

            When("시스템 프롬프트가 10,000자면") {
                val system = RandomFixture.randomFixedSentence(10_000)
                Then("시스템 프롬프트를 담는다") {
                    update(systemPrompt = system).systemPrompt shouldBe system
                }
            }

            When("사용자 프롬프트 틀이 10,000자면") {
                val longTemplate = template.padEnd(10_000)
                Then("사용자 프롬프트 틀을 담는다") {
                    update(userPromptTemplate = longTemplate).userPromptTemplate shouldBe longTemplate
                }
            }

            When("추가 변수가 20개면") {
                val inputs = AiPromptFixture.variableInputs(20)
                Then("추가 변수를 모두 담는다") {
                    update(variables = inputs).variables.size shouldBe 20
                }
            }

            When("이름이 대소문자만 다르면") {
                val variables = listOf(AiPromptFixture.variableInput(name = "tone"), AiPromptFixture.variableInput(name = "Tone"))
                Then("각 이름을 별도로 담는다") {
                    update(variables = variables).variables.map { it.name } shouldBe variables.map { it.name }
                }
            }

            When("추가 변수와 공통 변수의 이름이 같으면") {
                val input = AiPromptFixture.variableInput(name = "tone")
                val common = AiPromptFixture.variable(name = "tone")
                Then("두 자리표시를 각각의 값으로 바꾼다") {
                    val updated =
                        update(systemPrompt = "{{tone}} {{common.tone}}", variables = listOf(input), commonVariableNames = setOf("tone"))
                    updated.renderSystemPrompt(listOf(common)) shouldBe "${input.value} ${common.value}"
                }
            }

            When("필수 필드가 다른 타입이고 required 배열이 없으면") {
                val schema = AiPromptFixture.schema().replaceFirst("\"description\"", "\"type\"")
                Then("키의 존재만 검사하고 입력을 보존한다") {
                    update(outputSchema = schema).outputSchema shouldBe schema
                }
            }

            When("schema가 20,000자면") {
                val schema = spec.outputSchema.padEnd(20_000)
                Then("schema를 담는다") {
                    update(outputSchema = schema).outputSchema shouldBe schema
                }
            }

            When("schema에 줄바꿈과 들여쓰기가 있으면") {
                val schema = "\n" + AiPromptFixture.schema(pretty = true) + "\n "
                Then("줄바꿈, 들여쓰기와 키 순서를 그대로 보존한다") {
                    update(outputSchema = schema).outputSchema shouldBe schema
                }
            }

            val duplicate = AiPromptFixture.variableInput()
            val reserved = AiPromptFixture.variableInput(name = "url")
            val missingUrl = template.replace("{{url}}", "")
            val invalidCases =
                listOf<Pair<String, Pair<ErrorCode, () -> AiPromptSpec>>>(
                    "시스템 프롬프트가 비었으면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK to {
                            update(systemPrompt = "")
                        }
                    ),
                    "시스템 프롬프트가 공백뿐이면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK to {
                            update(systemPrompt = " \n ")
                        }
                    ),
                    "시스템 프롬프트가 10,001자면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_OVER_MAX to {
                            update(systemPrompt = RandomFixture.randomFixedSentence(10_001))
                        }
                    ),
                    "사용자 프롬프트 틀이 10,001자면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_OVER_MAX to {
                            update(userPromptTemplate = template.padEnd(10_001))
                        }
                    ),
                    "시스템 프롬프트가 서버 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_SERVER_VARIABLE to {
                            update(systemPrompt = "{{url}}")
                        }
                    ),
                    "시스템 프롬프트가 없는 추가 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE to {
                            update(systemPrompt = "{{brand}}")
                        }
                    ),
                    "시스템 프롬프트가 없는 공통 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE to {
                            update(systemPrompt = "{{common.brand}}")
                        }
                    ),
                    "틀에 필수 서버 변수가 빠졌으면" to (
                        ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING to {
                            update(userPromptTemplate = missingUrl)
                        }
                    ),
                    "틀에 없는 추가 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to {
                            update(userPromptTemplate = "$template {{brand}}")
                        }
                    ),
                    "틀에 없는 공통 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to {
                            update(userPromptTemplate = "$template {{common.brand}}")
                        }
                    ),
                    "틀이 서버 변수 이름으로 저장되지 않은 공통 변수를 쓰면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to {
                            update(userPromptTemplate = "$template {{common.url}}")
                        }
                    ),
                    "추가 변수가 21개면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX to {
                            update(variables = AiPromptFixture.variableInputs(21))
                        }
                    ),
                    "추가 변수 이름이 중복이면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE to {
                            update(variables = listOf(duplicate, duplicate))
                        }
                    ),
                    "추가 변수 이름이 서버 변수 이름과 같으면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED to {
                            update(variables = listOf(reserved))
                        }
                    ),
                    "schema가 비었으면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON to {
                            update(outputSchema = "")
                        }
                    ),
                    "schema의 JSON 문법이 틀리면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON to {
                            update(outputSchema = """{"id": invalid}""")
                        }
                    ),
                    "schema 뒤에 다른 JSON 값이 있으면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON to {
                            update(outputSchema = spec.outputSchema + " true")
                        }
                    ),
                    "schema의 최상위가 배열이면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON to {
                            update(outputSchema = "[]")
                        }
                    ),
                    "schema의 최상위가 문자열이면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON to {
                            update(outputSchema = "\"schema\"")
                        }
                    ),
                    "schema에 최상위 필드가 빠졌으면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_FIELD_MISSING to {
                            update(outputSchema = AiPromptFixture.schema(withoutRoot = "id"))
                        }
                    ),
                    "schema에 액션의 reminderAt이 빠졌으면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_FIELD_MISSING to {
                            update(outputSchema = AiPromptFixture.schema(withoutTodo = "reminderAt"))
                        }
                    ),
                    "schema가 20,001자면" to (
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_OVER_MAX to {
                            update(outputSchema = spec.outputSchema.padEnd(20_001))
                        }
                    ),
                    "시스템 프롬프트가 비고 schema의 문법도 틀리면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK to {
                            update(systemPrompt = "", outputSchema = "{")
                        }
                    ),
                    "추가 변수가 21개이고 한 이름의 형식도 틀리면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX to {
                            update(variables = AiPromptFixture.variableInputs(20) + AiPromptFixture.variableInput(name = ""))
                        }
                    ),
                    "첫 변수 값이 2,001자이고 둘째 이름이 서버 변수와 같으면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX to {
                            update(variables = listOf(AiPromptFixture.variableInput(value = "x".repeat(2_001)), reserved))
                        }
                    ),
                    "추가 변수 이름이 서버 변수와 같고 시스템 프롬프트에도 서버 변수가 있으면" to (
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED to {
                            update(systemPrompt = "{{url}}", variables = listOf(reserved))
                        }
                    ),
                    "두 프롬프트에 모두 모르는 변수가 있으면" to (
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE to {
                            update(systemPrompt = "{{brand}}", userPromptTemplate = "$template {{common.brand}}")
                        }
                    ),
                    "사용자 프롬프트 틀에 모르는 변수가 있고 필수 변수도 빠졌으면" to (
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE to {
                            update(userPromptTemplate = "$missingUrl {{brand}}")
                        }
                    ),
                )
            invalidCases.forEach { (scenario, failure) ->
                val (code, action) = failure
                When(scenario) {
                    Then("계약에서 정한 첫 오류로 거절한다") {
                        shouldThrowWithMessage<BusinessException>(code.message) { action() }
                    }
                }
            }
        }

        Given("저장된 프롬프트 설정을 조립할 때") {
            val serverVariables = AiServerPromptVariable.entries.associateWith { RandomFixture.randomSentenceWithMax(100) }
            val tone = AiPromptFixture.variable(name = "tone")
            val language = AiPromptFixture.variable(name = "language")
            val text = RandomFixture.randomSentenceWithMax(100)

            When("사용자 프롬프트에 서버 변수, 추가 변수와 공통 변수가 있으면") {
                val spec =
                    AiPromptFixture.spec(
                        userPromptTemplate = "{{url}} {{tone}} {{common.language}}",
                        variables = listOf(tone),
                    )
                Then("각 자리표시를 해당 값으로 바꾼다") {
                    val rendered = spec.renderUserPrompt(serverVariables = serverVariables, commonVariables = listOf(language))
                    rendered shouldBe "${serverVariables.getValue(AiServerPromptVariable.URL)} ${tone.value} ${language.value}"
                }
            }

            When("서버 변수 값에 자리표시가 있으면") {
                val spec = AiPromptFixture.spec(userPromptTemplate = "{{titleSection}} {{folderSection}}")
                val values =
                    serverVariables +
                        mapOf(
                            AiServerPromptVariable.TITLE_SECTION to "$text {{url}}",
                            AiServerPromptVariable.FOLDER_SECTION to "{{url}} $text",
                        )
                Then("제목과 폴더에 들어 있는 글자를 보존한다") {
                    spec.renderUserPrompt(serverVariables = values, commonVariables = emptyList()) shouldBe "$text {{url}} {{url}} $text"
                }
            }

            When("사용자 프롬프트의 추가 변수와 공통 변수 값에 자리표시가 있으면") {
                val spec =
                    AiPromptFixture.spec(
                        userPromptTemplate = "{{tone}} {{common.language}}",
                        variables = listOf(AiPromptFixture.variable(name = tone.name, value = "{{linkId}}")),
                    )
                val common = listOf(AiPromptFixture.variable(name = language.name, value = "{{common.language}}"))
                Then("삽입한 값은 그대로 보존한다") {
                    val rendered = spec.renderUserPrompt(serverVariables = serverVariables, commonVariables = common)
                    rendered shouldBe "{{linkId}} {{common.language}}"
                }
            }

            When("변수 값이 빈 글이면") {
                val spec =
                    AiPromptFixture.spec(
                        userPromptTemplate = "$text{{tone}}{{common.language}}",
                        variables = listOf(AiPromptFixture.variable(name = tone.name, value = "")),
                    )
                val common = listOf(AiPromptFixture.variable(name = language.name, value = ""))
                Then("각 자리를 빈 글로 바꾼다") {
                    spec.renderUserPrompt(serverVariables = serverVariables, commonVariables = common) shouldBe text
                }
            }

            When("틀이 같은 변수를 두 번 쓰면") {
                val spec = AiPromptFixture.spec(userPromptTemplate = "{{tone}} {{tone}}", variables = listOf(tone))
                Then("모든 자리를 바꾼다") {
                    val rendered = spec.renderUserPrompt(serverVariables = serverVariables, commonVariables = emptyList())
                    rendered shouldBe "${tone.value} ${tone.value}"
                }
            }

            When("공통 변수의 값이 없어지면") {
                val spec = AiPromptFixture.spec(userPromptTemplate = "$text {{common.language}}")
                Then("자리표시가 그대로 남는다") {
                    val rendered = spec.renderUserPrompt(serverVariables = serverVariables, commonVariables = emptyList())
                    rendered shouldBe "$text {{common.language}}"
                }
            }

            When("시스템 프롬프트에 추가 변수와 공통 변수가 있으면") {
                val spec = AiPromptFixture.spec(systemPrompt = "{{tone}} {{common.language}}", variables = listOf(tone))
                Then("각 자리표시의 값을 채운다") {
                    spec.renderSystemPrompt(listOf(language)) shouldBe "${tone.value} ${language.value}"
                }
            }

            When("시스템 프롬프트에 자리표시가 없으면") {
                val spec = AiPromptFixture.spec(systemPrompt = text)
                Then("시스템 프롬프트를 반환한다") {
                    spec.renderSystemPrompt(listOf(language)) shouldBe text
                }
            }

            When("시스템 프롬프트의 추가 변수와 공통 변수 값에 자리표시가 있으면") {
                val spec =
                    AiPromptFixture.spec(
                        systemPrompt = "{{tone}} {{common.language}}",
                        variables = listOf(AiPromptFixture.variable(name = tone.name, value = "{{common.language}}")),
                    )
                val common = listOf(AiPromptFixture.variable(name = language.name, value = "{{tone}}"))
                Then("삽입한 값은 그대로 보존한다") {
                    spec.renderSystemPrompt(common) shouldBe "{{common.language}} {{tone}}"
                }
            }
        }
    })
