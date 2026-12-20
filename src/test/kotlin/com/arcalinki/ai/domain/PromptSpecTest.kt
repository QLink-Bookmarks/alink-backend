package com.arcalinki.ai.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class PromptSpecTest :
    BehaviorSpec({
        Given("종류별 프롬프트의 내용") {
            val providerId = RandomFixture.randomId()
            val now = RandomFixture.randomPastInstant()
            PromptSpecType.entries.forEach { type ->
                When("$type 프롬프트가 10,000자면") {
                    val content =
                        PromptFixture
                            .spec(type = type)
                            .content
                            .padEnd(10_000)
                    Then("제공자와 유형, 내용과 수정 시각을 담는다") {
                        val spec = PromptSpec.create(providerId = providerId, type = type, content = content, now = now)
                        spec.providerId shouldBe providerId
                        spec.type shouldBe type
                        spec.content shouldBe content
                        spec.updatedAt shouldBe now
                    }
                }
            }

            val invalidCases =
                listOf(
                    "시스템 프롬프트가 비었으면" to ("" to ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK),
                    "시스템 프롬프트가 공백뿐이면" to (" \n " to ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK),
                    "시스템 프롬프트가 10,001자면" to (
                        RandomFixture.randomFixedSentence(10_001) to ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_OVER_MAX
                    ),
                )
            invalidCases.forEach { (scenario, failure) ->
                val (content, code) = failure
                When(scenario) {
                    val create = {
                        PromptSpec.create(
                            providerId = providerId,
                            type = PromptSpecType.SYSTEM,
                            content = content,
                            now = now,
                        )
                    }
                    Then("내용 검증 오류가 난다") {
                        shouldThrowWithMessage<BusinessException>(code.message) { create() }
                    }
                }
            }

            When("사용자 프롬프트 틀이 10,001자면") {
                val content =
                    PromptFixture
                        .userTemplate()
                        .padEnd(10_001)
                val create = {
                    PromptSpec.create(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = content,
                        now = now,
                    )
                }
                Then("사용자 프롬프트 길이 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_OVER_MAX.message,
                    ) { create() }
                }
            }
        }

        Given("저장된 프롬프트를 조립할 때") {
            val serverVariables =
                ServerPromptVariable.entries.associateWith {
                    RandomFixture.randomSentenceWithMax(
                        100,
                    )
                }
            val providerId = RandomFixture.randomId()
            val tone = PromptFixture.variable(name = "tone", providerId = providerId)
            val language = PromptFixture.variable(name = "language")
            val text = RandomFixture.randomSentenceWithMax(100)

            When("사용자 프롬프트에 서버 변수, 추가 변수와 공통 변수가 있으면") {
                val spec =
                    PromptFixture.spec(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = "{{url}} {{tone}} {{common.language}}",
                    )
                val variables = listOf(tone)
                Then("각 자리표시를 해당 값으로 바꾼다") {
                    val rendered =
                        spec.render(
                            variables = variables,
                            commonVariables = listOf(language),
                            serverVariables = serverVariables,
                        )
                    rendered shouldBe
                        "${serverVariables.getValue(ServerPromptVariable.URL)} ${tone.value} ${language.value}"
                }
            }

            When("서버 변수 값에 자리표시가 있으면") {
                val spec =
                    PromptFixture.spec(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = "{{titleSection}} {{folderSection}}",
                    )
                val values =
                    serverVariables +
                        mapOf(
                            ServerPromptVariable.TITLE_SECTION to "$text {{url}}",
                            ServerPromptVariable.FOLDER_SECTION to "{{url}} $text",
                        )
                Then("제목과 폴더에 들어 있는 글자를 보존한다") {
                    spec.render(
                        variables = emptyList(),
                        commonVariables = emptyList(),
                        serverVariables = values,
                    ) shouldBe
                        "$text {{url}} {{url}} $text"
                }
            }

            When("사용자 프롬프트의 추가 변수와 공통 변수 값에 자리표시가 있으면") {
                val spec =
                    PromptFixture.spec(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = "{{tone}} {{common.language}}",
                    )
                val variables =
                    listOf(PromptFixture.variable(name = tone.name, providerId = providerId, value = "{{linkId}}"))
                val common = listOf(PromptFixture.variable(name = language.name, value = "{{common.language}}"))
                Then("삽입한 값은 그대로 보존한다") {
                    val rendered =
                        spec.render(
                            variables = variables,
                            commonVariables = common,
                            serverVariables = serverVariables,
                        )
                    rendered shouldBe "{{linkId}} {{common.language}}"
                }
            }

            When("변수 값이 빈 글이면") {
                val spec =
                    PromptFixture.spec(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = "$text{{tone}}{{common.language}}",
                    )
                val variables = listOf(PromptFixture.variable(name = tone.name, providerId = providerId, value = ""))
                val common = listOf(PromptFixture.variable(name = language.name, value = ""))
                Then("각 자리를 빈 글로 바꾼다") {
                    spec.render(
                        variables = variables,
                        commonVariables = common,
                        serverVariables = serverVariables,
                    ) shouldBe
                        text
                }
            }

            When("틀이 같은 변수를 두 번 쓰면") {
                val spec =
                    PromptFixture.spec(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = "{{tone}} {{tone}}",
                    )
                val variables = listOf(tone)
                Then("모든 자리를 바꾼다") {
                    val rendered =
                        spec.render(
                            variables = variables,
                            commonVariables = emptyList(),
                            serverVariables = serverVariables,
                        )
                    rendered shouldBe "${tone.value} ${tone.value}"
                }
            }

            When("공통 변수의 값이 없어지면") {
                val spec =
                    PromptFixture.spec(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = "$text {{common.language}}",
                    )
                Then("자리표시가 그대로 남는다") {
                    val rendered =
                        spec.render(
                            variables = emptyList(),
                            commonVariables = emptyList(),
                            serverVariables = serverVariables,
                        )
                    rendered shouldBe "$text {{common.language}}"
                }
            }

            When("시스템 프롬프트에 추가 변수와 공통 변수가 있으면") {
                val spec = PromptFixture.spec(providerId = providerId, content = "{{tone}} {{common.language}}")
                val variables = listOf(tone)
                Then("각 자리표시의 값을 채운다") {
                    spec.render(variables = variables, commonVariables = listOf(language)) shouldBe
                        "${tone.value} ${language.value}"
                }
            }

            When("시스템 프롬프트에 자리표시가 없으면") {
                val spec = PromptFixture.spec(providerId = providerId, content = text)
                Then("시스템 프롬프트를 반환한다") {
                    spec.render(variables = emptyList(), commonVariables = listOf(language)) shouldBe text
                }
            }

            When("시스템 프롬프트의 추가 변수와 공통 변수 값에 자리표시가 있으면") {
                val spec = PromptFixture.spec(providerId = providerId, content = "{{tone}} {{common.language}}")
                val variables =
                    listOf(
                        PromptFixture.variable(
                            name = tone.name,
                            providerId = providerId,
                            value = "{{common.language}}",
                        ),
                    )
                val common = listOf(PromptFixture.variable(name = language.name, value = "{{tone}}"))
                Then("삽입한 값은 그대로 보존한다") {
                    spec.render(variables = variables, commonVariables = common) shouldBe "{{common.language}} {{tone}}"
                }
            }
        }
        Given("저장된 프롬프트") {
            val current =
                PromptFixture.spec(
                    id = RandomFixture.randomId(),
                    createdAt = RandomFixture.randomPastInstant(),
                )
            val now = RandomFixture.randomPastInstant()

            When("같은 내용을 보내면") {
                Then("현재 행을 유지한다") {
                    current.changeContent(content = current.content, now = now) shouldBe current
                }
            }

            When("내용을 바꾸면") {
                val content =
                    PromptFixture
                        .spec()
                        .content
                Then("새 내용과 변경 시각을 담고 식별자와 생성 시각을 유지한다") {
                    val updated = current.changeContent(content = content, now = now)
                    updated.content shouldBe content
                    updated.updatedAt shouldBe now
                    updated.id shouldBe current.id
                    updated.createdAt shouldBe current.createdAt
                }
            }
        }
    })
