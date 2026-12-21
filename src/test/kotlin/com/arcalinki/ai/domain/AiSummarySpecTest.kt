package com.arcalinki.ai.domain

import com.arcalinki.ai.client.AiClientReply
import com.arcalinki.ai.client.gemini.geminiSummaryReply
import com.arcalinki.ai.client.parseSummaryResponse
import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientResponse
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.GeminiSummaryFixture
import com.arcalinki.support.fixture.LegacyAiSummarySpec
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class AiSummarySpecTest :
    BehaviorSpec({
        Given("AI 요약 공통 스펙") {
            When("OpenAI용 JSON schema를 생성하면") {
                val schema = LegacyAiSummarySpec.openAiJsonSchema
                val actionItem = schema.actionItemSchema()
                val properties = schema.properties()
                val reminderAt =
                    actionItem
                        .properties()
                        .getValue("reminderAt")
                        .jsonObject

                Then("strict structured output에 필요한 제약을 포함한다") {
                    schema
                        .getValue("additionalProperties")
                        .jsonPrimitive.boolean shouldBe false
                    actionItem
                        .getValue("additionalProperties")
                        .jsonPrimitive.boolean shouldBe false
                    properties
                        .getValue("tags")
                        .jsonObject
                        .getValue("items")
                        .jsonObject
                        .getValue("type")
                        .jsonPrimitive.content shouldBe
                        "string"
                    properties
                        .getValue("folderId")
                        .jsonObject
                        .getValue("type")
                        .jsonArray shouldBe
                        JsonArray(listOf(JsonPrimitive("number"), JsonPrimitive("null")))
                    reminderAt
                        .getValue("type")
                        .jsonArray shouldBe
                        JsonArray(listOf(JsonPrimitive("string"), JsonPrimitive("null")))
                    schema.required() shouldContainAll listOf("id", "title", "summary", "folderId", "tags", "todos")
                    actionItem.required() shouldContainAll listOf("title", "reminderAt")
                }
            }

            When("Gemini용 JSON schema를 생성하면") {
                val provider = AiFixture.createRandomValidAiProvider(type = AiProviderType.GEMINI)
                val fields = PromptFixture.legacyOutputFields(AiProviderType.GEMINI)

                Then("폴더와 알림 시각의 null을 허용하고 Gemini 형식을 지킨다") {
                    val schema =
                        Json
                            .parseToJsonElement(provider.renderOutputSchema(fields))
                            .jsonObject
                    val actionItem = schema.actionItemSchema()
                    val properties = schema.properties()
                    val reminderAt =
                        actionItem
                            .properties()
                            .getValue("reminderAt")
                            .jsonObject

                    schema.containsKey("additionalProperties") shouldBe false
                    actionItem.containsKey("additionalProperties") shouldBe false
                    properties
                        .getValue("tags")
                        .jsonObject
                        .getValue("items")
                        .jsonObject
                        .getValue("type")
                        .jsonPrimitive.content shouldBe
                        "string"
                    properties
                        .getValue("folderId")
                        .jsonObject
                        .getValue("type")
                        .jsonArray shouldBe
                        JsonArray(listOf(JsonPrimitive("number"), JsonPrimitive("null")))
                    reminderAt
                        .getValue("type")
                        .jsonArray shouldBe
                        JsonArray(listOf(JsonPrimitive("string"), JsonPrimitive("null")))
                    reminderAt
                        .getValue("format")
                        .jsonPrimitive.content shouldBe "date-time"
                    schema.required() shouldContainAll listOf("id", "title", "summary", "folderId", "tags", "todos")
                    actionItem.required() shouldContainAll listOf("title", "reminderAt")
                }
            }

            When("시스템 지시문을 만들면") {
                val instruction = LegacyAiSummarySpec.systemInstruction

                Then("액션 제목을 50자 이내로 쓰라는 지시를 포함한다") {
                    instruction shouldContain "Keep each todo title within 50 characters, including spaces."
                }
            }

            When("OpenAI용 액션 제목 스키마를 만들면") {
                val title =
                    LegacyAiSummarySpec.openAiJsonSchema
                        .actionItemSchema()
                        .properties()
                        .getValue("title")
                        .jsonObject

                Then("설명에 50자 제한을 담고 strict 비호환 maxLength는 넣지 않는다") {
                    title
                        .getValue("description")
                        .jsonPrimitive.content shouldContain "within 50 characters"
                    title.containsKey("maxLength") shouldBe false
                }
            }

            When("Gemini용 액션 제목 스키마를 만들면") {
                val title =
                    LegacyAiSummarySpec.geminiResponseSchema
                        .actionItemSchema()
                        .properties()
                        .getValue("title")
                        .jsonObject

                Then("설명에 50자 제한을 담는다") {
                    title
                        .getValue("description")
                        .jsonPrimitive.content shouldContain "within 50 characters"
                }
            }

            When("fenced JSON 응답을 파싱하면") {
                val response =
                    parseSummaryResponse(
                        rawResponse =
                            """
                            ```json
                            {"linkId":1,"folderId":3,"title":"네이버","summary":"요약","tags":["포털"],"todos":[]}
                            ```
                            """.trimIndent(),
                        usedTokens = 831,
                    ).shouldBeInstanceOf<AiSummaryClientResponse.Success>()

                Then("linkId와 토큰을 공통 응답으로 정규화한다") {
                    response.linkId shouldBe 1L
                    response.folderId shouldBe 3L
                    response.title shouldBe "네이버"
                    response.summary shouldBe "요약"
                    response.tags shouldBe listOf("포털")
                    response.usedTokens shouldBe 831
                    response.actions shouldBe emptyList()
                }
            }

            When("plain JSON 응답을 파싱하면") {
                val response =
                    parseSummaryResponse(
                        rawResponse = """{"id":2,"folderId":null,"title":"제목","summary":"요약","tags":[],"todos":[]}""",
                        usedTokens = 10,
                    ).shouldBeInstanceOf<AiSummaryClientResponse.Success>()

                Then("id를 linkId로 정규화한다") {
                    response.linkId shouldBe 2L
                    response.usedTokens shouldBe 10
                }
            }

            mapOf(
                "OK" to null,
                "LOGIN_REQUIRED" to AiSummaryClientFailureKind.SOURCE_LOGIN_REQUIRED,
                "BOT_BLOCKED" to AiSummaryClientFailureKind.SOURCE_BOT_BLOCKED,
                "PAYWALL" to AiSummaryClientFailureKind.SOURCE_PAYWALL,
                "UNAVAILABLE" to AiSummaryClientFailureKind.SOURCE_FETCH_FAILED,
                "NOT_FOUND" to AiSummaryClientFailureKind.SOURCE_NOT_FOUND,
                "UNSUPPORTED_CONTENT" to AiSummaryClientFailureKind.SOURCE_UNSUPPORTED_TYPE,
                "FUTURE_STATUS" to AiSummaryClientFailureKind.RESPONSE_MALFORMED,
            ).forEach { (status, failure) ->
                When("원문 접근 상태 $status 가 있는 JSON을 파싱하면") {
                    val fixture = GeminiSummaryFixture(sourceAccess = status)
                    Then("접근 상태에 해당하는 요약 결과를 반환한다") {
                        val result =
                            parseSummaryResponse(rawResponse = fixture.summaryJson, usedTokens = fixture.usedTokens)
                        if (failure == null) {
                            result
                                .shouldBeInstanceOf<AiSummaryClientResponse.Success>()
                                .summary shouldBe
                                fixture.summary
                        } else {
                            result shouldBe AiSummaryClientResponse.Failure(failure)
                        }
                    }
                }
            }

            When("요약 JSON의 구조가 올바르지 않으면") {
                val parse = {
                    parseSummaryResponse(
                        rawResponse = "{}",
                        usedTokens =
                            RandomFixture
                                .randomId()
                                .toInt(),
                    )
                }
                Then("응답 형식 오류를 반환한다") {
                    parse() shouldBe AiSummaryClientResponse.Failure(AiSummaryClientFailureKind.RESPONSE_MALFORMED)
                }
            }
        }

        Given("Gemini의 URL 가져오기 메타데이터가 있는 요약 응답") {
            val fixture = GeminiSummaryFixture(sourceAccess = "OK")
            mapOf(
                "URL_RETRIEVAL_STATUS_ERROR" to AiSummaryClientFailureKind.SOURCE_FETCH_FAILED,
                "URL_RETRIEVAL_STATUS_PAYWALL" to AiSummaryClientFailureKind.SOURCE_PAYWALL,
                "URL_RETRIEVAL_STATUS_UNSAFE" to AiSummaryClientFailureKind.SOURCE_RESTRICTED_OTHER,
            ).forEach { (status, expected) ->
                When("모델이 OK를 반환해도 요청한 URL의 가져오기 상태가 $status 이면") {
                    val body = fixture.envelope(status)
                    val parse = { geminiSummaryReply(body = body, requestedUrl = fixture.sourceUrl) }
                    Then("URL 가져오기 오류를 반환한다") {
                        parse() shouldBe AiClientReply.Failure(expected)
                    }
                }
            }

            listOf(
                "URL_RETRIEVAL_STATUS_SUCCESS",
                "URL_RETRIEVAL_STATUS_UNSPECIFIED",
                "FUTURE_STATUS",
                null,
            ).forEach { status ->
                When("요청한 URL의 가져오기 상태가 ${status ?: "없음"}이면") {
                    val body = fixture.envelope(status)
                    Then("요약을 반환한다") {
                        val result = geminiSummaryReply(body = body, requestedUrl = fixture.sourceUrl)
                        val reply = result.shouldBeInstanceOf<AiClientReply.Success>()
                        parseSummaryResponse(rawResponse = reply.text, usedTokens = reply.usedTokens)
                            .shouldBeInstanceOf<AiSummaryClientResponse.Success>()
                            .summary shouldBe fixture.summary
                    }
                }
            }

            When("다른 URL을 가져오는 데 실패하면") {
                val body = fixture.envelope(status = "URL_RETRIEVAL_STATUS_ERROR")
                Then("요청한 URL의 요약을 반환한다") {
                    val result = geminiSummaryReply(body = body, requestedUrl = RandomFixture.randomUrl())
                    val reply = result.shouldBeInstanceOf<AiClientReply.Success>()
                    parseSummaryResponse(rawResponse = reply.text, usedTokens = reply.usedTokens)
                        .shouldBeInstanceOf<AiSummaryClientResponse.Success>()
                        .summary shouldBe fixture.summary
                }
            }

            When("모델은 유료 접근으로 응답했지만 요청 URL 가져오기에 실패하면") {
                val paywalled = GeminiSummaryFixture(sourceAccess = "PAYWALL")
                val body = paywalled.envelope(status = "URL_RETRIEVAL_STATUS_ERROR")
                Then("도구가 반환한 가져오기 실패를 우선한다") {
                    geminiSummaryReply(body = body, requestedUrl = paywalled.sourceUrl) shouldBe
                        AiClientReply.Failure(AiSummaryClientFailureKind.SOURCE_FETCH_FAILED)
                }
            }

            When("출력이 잘렸고 URL 가져오기에도 실패하면") {
                val body = fixture.envelope(status = "URL_RETRIEVAL_STATUS_ERROR", finishReason = "MAX_TOKENS")
                val parse = { geminiSummaryReply(body = body, requestedUrl = fixture.sourceUrl) }
                Then("출력 한도 오류를 우선한다") {
                    parse() shouldBe AiClientReply.Failure(AiSummaryClientFailureKind.RESPONSE_OUTPUT_LIMIT)
                }
            }
        }
    })

private fun JsonObject.properties(): JsonObject = getValue("properties").jsonObject

private fun JsonObject.required(): List<String> =
    getValue("required")
        .jsonArray
        .map { it.jsonPrimitive.content }

private fun JsonObject.actionItemSchema(): JsonObject =
    properties()
        .getValue("todos")
        .jsonObject
        .getValue("items")
        .jsonObject
