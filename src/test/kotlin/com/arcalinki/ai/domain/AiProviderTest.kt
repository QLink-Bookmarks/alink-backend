package com.arcalinki.ai.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class AiProviderTest :
    BehaviorSpec({
        Given("공식 주소를 사용하는 제공자") {
            When("공식 주소로 생성하면") {
                val action = { AiProvider.create(type = AiProviderType.OPENAI, baseUrl = "https://api.openai.com/v1/") }
                Then("규칙에 맞게 처리한다") {
                    val result = action()
                    result.isActive shouldBe false
                    result.activeAt shouldBe null
                    result.baseUrl shouldBe "https://api.openai.com/v1"
                }
            }
            When("주소가 255자이면") {
                val base = "https://api.openai.com/"
                val url = base + "a".repeat(255 - base.length)
                val action = { AiProvider.create(type = AiProviderType.OPENAI, baseUrl = url) }
                Then("규칙에 맞게 처리한다") {
                    action()
                        .baseUrl.length shouldBe 255
                }
            }
            When("주소가 256자이면") {
                val base = "https://api.openai.com/"
                val url = base + "a".repeat(256 - base.length)
                val action = { AiProvider.create(type = AiProviderType.OPENAI, baseUrl = url) }
                Then("규칙에 맞게 처리한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROVIDER_BASE_URL_INVALID.message,
                    ) { action() }
                }
            }
            When("잘못된 주소로 생성하면") {
                val action = { AiProvider.create(type = AiProviderType.OPENAI, baseUrl = RandomFixture.randomUrl()) }
                Then("규칙에 맞게 처리한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROVIDER_BASE_URL_INVALID.message,
                    ) { action() }
                }
            }
            When("주소를 변경하면 식별자가 유지된다") {
                val original =
                    AiFixture.createRandomValidAiProvider(
                        type = AiProviderType.OPENAI,
                        id = RandomFixture.randomId(),
                    )
                val now = RandomFixture.randomFutureInstantAfterTomorrow()
                val action = { original.changeBaseUrl(baseUrl = "https://api.openai.com/v2/", now = now) }
                Then("규칙에 맞게 처리한다") {
                    val changed = action()
                    changed.id shouldBe original.id
                    changed.type shouldBe original.type
                    changed.baseUrl shouldBe "https://api.openai.com/v2"
                    changed.activeAt shouldBe original.activeAt
                    changed.updatedAt shouldBe now
                    original.updatedAt shouldBe null
                }
            }
            When("잘못된 주소로 변경하면") {
                val original = AiFixture.createRandomValidAiProvider()
                val action = {
                    original.changeBaseUrl(
                        baseUrl = "http://localhost",
                        now = RandomFixture.randomPastInstant(),
                    )
                }
                Then("규칙에 맞게 처리한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROVIDER_BASE_URL_INVALID.message,
                    ) { action() }
                }
            }
            When("상태 false에서 true, 실행 어댑터 true") {
                val original = AiFixture.createRandomValidAiProvider(isActive = false, id = RandomFixture.randomId())
                val now = RandomFixture.randomFutureInstantAfterTomorrow()
                val action = { original.changeActive(isActive = true, isExecutable = true, now = now) }
                Then("규칙에 맞게 처리한다") {
                    val changed = action()
                    changed.isActive shouldBe true
                    changed.activeAt shouldBe now
                    changed.id shouldBe original.id
                    changed.type shouldBe original.type
                    changed.updatedAt shouldBe now
                }
            }
            When("상태 false에서 true, 실행 어댑터 false") {
                val original = AiFixture.createRandomValidAiProvider(isActive = false, id = RandomFixture.randomId())
                val now = RandomFixture.randomFutureInstantAfterTomorrow()
                val action = { original.changeActive(isActive = true, isExecutable = false, now = now) }
                Then("규칙에 맞게 처리한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROVIDER_CLIENT_MISSING.message) { action() }
                }
            }
            When("상태 false에서 false, 실행 어댑터 false") {
                val original = AiFixture.createRandomValidAiProvider(isActive = false, id = RandomFixture.randomId())
                val now = RandomFixture.randomFutureInstantAfterTomorrow()
                val action = { original.changeActive(isActive = false, isExecutable = false, now = now) }
                Then("규칙에 맞게 처리한다") {
                    val changed = action()
                    changed.isActive shouldBe false
                    changed.id shouldBe original.id
                    changed.type shouldBe original.type
                    changed shouldBeSameInstanceAs original
                }
            }
            When("상태 true에서 false, 실행 어댑터 false") {
                val original = AiFixture.createRandomValidAiProvider(isActive = true, id = RandomFixture.randomId())
                val now = RandomFixture.randomFutureInstantAfterTomorrow()
                val action = { original.changeActive(isActive = false, isExecutable = false, now = now) }
                Then("규칙에 맞게 처리한다") {
                    val changed = action()
                    changed.isActive shouldBe false
                    changed.activeAt shouldBe null
                    changed.id shouldBe original.id
                    changed.type shouldBe original.type
                    changed.updatedAt shouldBe now
                }
            }
            When("기존 활성 제공자에 같은 상태를 보내면 어댑터가 없어도 변경하지 않는다") {
                val original = AiFixture.createRandomValidAiProvider(isActive = true, id = RandomFixture.randomId())
                val action = {
                    original.changeActive(
                        isActive = true,
                        isExecutable = false,
                        now = RandomFixture.randomFutureInstantAfterTomorrow(),
                    )
                }
                Then("원래 상태와 변경 시각을 유지한다") {
                    action() shouldBeSameInstanceAs original
                }
            }
            When("활성 상태 false를 검증하면") {
                val original = AiFixture.createRandomValidAiProvider(isActive = false)
                val action = { original.validateActive() }
                Then("규칙에 맞게 처리한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROVIDER_INACTIVE.message) { action() }
                }
            }
            When("활성 상태 true를 검증하면") {
                val original = AiFixture.createRandomValidAiProvider(isActive = true)
                val action = { original.validateActive() }
                Then("규칙에 맞게 처리한다") {
                    shouldNotThrowAny { action() }
                }
            }
        }

        Given("저장된 출력 필드 설명으로 제공자별 schema를 만들 때") {
            AiProviderType.entries.forEach { type ->
                When("${type.name}에 기본 설명을 사용하면") {
                    val provider = AiFixture.createRandomValidAiProvider(type = type)
                    val outputFields = PromptFixture.legacyOutputFields(type)
                    Then("기존 schema와 JSON 문자열이 같다") {
                        provider.renderOutputSchema(outputFields) shouldBe
                            PromptFixture
                                .legacyOutputSchema(type)
                                .toString()
                    }
                }
                When("${type.name}에 원문 접근 상태 설명이 있으면") {
                    val provider = AiFixture.createRandomValidAiProvider(type = type, id = RandomFixture.randomId())
                    val sourceAccess =
                        PromptFixture.outputField(
                            providerId = provider.id!!,
                            field = SummaryOutputField.SOURCE_ACCESS,
                            description = RandomFixture.randomSentenceWithMax(100),
                        )
                    Then("필수 문자열에 일곱 가지 원문 접근 상태를 선언한다") {
                        val schema =
                            Json
                                .parseToJsonElement(
                                    provider.renderOutputSchema(listOf(sourceAccess)),
                                ).jsonObject
                        val field =
                            schema
                                .getValue("properties")
                                .jsonObject
                                .getValue("sourceAccess")
                                .jsonObject
                        field.getValue("type") shouldBe JsonPrimitive("string")
                        field
                            .getValue("enum")
                            .jsonArray
                            .map { it.jsonPrimitive.content } shouldBe
                            listOf(
                                "OK",
                                "LOGIN_REQUIRED",
                                "BOT_BLOCKED",
                                "PAYWALL",
                                "UNAVAILABLE",
                                "NOT_FOUND",
                                "UNSUPPORTED_CONTENT",
                            )
                        schema
                            .getValue("required")
                            .jsonArray
                            .map { it.jsonPrimitive.content } shouldBe
                            listOf("sourceAccess")
                    }
                }
            }

            val field = SummaryOutputField.ACTION_TITLE
            val type =
                AiProviderType.entries
                    .random()
            val provider = AiFixture.createRandomValidAiProvider(type = type)
            val defaults = PromptFixture.legacyOutputFields(type)
            val defaultDescription =
                defaults
                    .single { it.field == field }
                    .description

            fun outputFieldsWithActionTitle(description: String): List<PromptSpecOutputField> =
                defaults.map {
                    if (it.field ==
                        field
                    ) {
                        PromptFixture.outputField(providerId = it.providerId, field = field, description = description)
                    } else {
                        it
                    }
                }

            fun actionTitle(schema: String): JsonObject =
                Json
                    .parseToJsonElement(schema)
                    .jsonObject
                    .getValue("properties")
                    .jsonObject
                    .getValue("todos")
                    .jsonObject
                    .getValue("items")
                    .jsonObject
                    .getValue("properties")
                    .jsonObject
                    .getValue("title")
                    .jsonObject

            When("액션 제목 설명 하나만 바꾸면") {
                val description = RandomFixture.randomSentenceWithMax(100)
                Then("해당 필드의 설명만 바뀐다") {
                    provider.renderOutputSchema(outputFieldsWithActionTitle(description)) shouldBe
                        PromptFixture
                            .legacyOutputSchema(type)
                            .toString()
                            .replaceFirst(
                                JsonPrimitive(defaultDescription).toString(),
                                JsonPrimitive(description).toString(),
                            )
                }
            }

            When("액션 제목 설명이 빈 글이면") {
                Then("해당 필드의 schema에는 description이 없다") {
                    actionTitle(provider.renderOutputSchema(outputFieldsWithActionTitle(""))).keys shouldBe
                        setOf("type")
                }
            }

            When("설명에 자리표시, 따옴표와 줄바꿈이 들어 있으면") {
                val description = "\"{{common.language}}\"\n${RandomFixture.randomSentenceWithMax(100)}"
                Then("JSON description 값에 글이 그대로 담긴다") {
                    actionTitle(provider.renderOutputSchema(outputFieldsWithActionTitle(description)))
                        .getValue("description")
                        .jsonPrimitive.content shouldBe description
                }
            }
        }
    })
