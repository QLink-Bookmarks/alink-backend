package com.qlink.ai.service

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.toDomainInput
import com.qlink.ai.repository.AiPromptSpecRepository
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.common.error.BusinessException
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiFixture
import com.qlink.support.fixture.AiPromptFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class GetAiPromptSpecsServiceTest :
    BaseServiceTest({
        val service = koinGet<GetAiPromptSpecsService>()
        val providers = koinGet<AiProviderRepository>()
        val specs = koinGet<AiPromptSpecRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자와 마이그레이션이 만든 세 제공자 종류의 설정") {
            var adminId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
            }

            When("세 종류가 모두 등록되어 있으면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    AiProviderType.entries.forEach { providers.insert(AiFixture.createRandomValidAiProvider(type = it)) }
                }

                Then("세 설정에 서버 변수와 필수 schema 경로가 표시된다") {
                    val responses = service.getPromptSpecs(adminId).promptSpecs
                    responses.map { it.type }.toSet() shouldBe AiProviderType.entries.toSet()
                    val stored = specs.findAll().associateBy { it.id }
                    responses.forEach { response ->
                        response.systemPrompt shouldBe stored.getValue(response.id).systemPrompt
                        response.userPromptTemplate shouldBe stored.getValue(response.id).userPromptTemplate
                        response.outputSchema shouldBe stored.getValue(response.id).outputSchema
                        response.updatedAt shouldBe stored.getValue(response.id).updatedAt
                        response.variables shouldBe emptyList()
                        response.serverVariables.associate { it.name to it.description } shouldBe
                            mapOf(
                                "linkId" to "링크 ID",
                                "url" to "요약할 링크 주소",
                                "titleInstruction" to "제목 고정·자동에 따른 지시문",
                                "todoInstruction" to "액션 생성 여부에 따른 지시문",
                                "folderInstruction" to "폴더 고정·자동에 따른 지시문",
                                "titleSection" to "고정 제목 섹션(없으면 빈 글)",
                                "folderSection" to "고정 폴더 또는 폴더 목록 섹션",
                            )
                        response.serverVariables.all { it.isRequired } shouldBe true
                        response.requiredSchemaFields shouldBe
                            listOf("id", "title", "summary", "folderId", "tags", "todos", "todos[].title", "todos[].reminderAt")
                    }
                }
            }

            When("OpenAI와 Gemini만 등록되어 있으면") {
                val registeredTypes = setOf(AiProviderType.OPENAI, AiProviderType.GEMINI)
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    registeredTypes.forEach { providers.insert(AiFixture.createRandomValidAiProvider(type = it)) }
                }

                Then("두 종류의 설정만 나온다") {
                    service
                        .getPromptSpecs(adminId)
                        .promptSpecs
                        .map { it.type }
                        .toSet() shouldBe registeredTypes
                }
            }

            When("등록된 제공자가 비활성이면") {
                val type = AiProviderType.entries.random()
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    providers.insert(AiFixture.createRandomValidAiProvider(type = type, isActive = false))
                }

                Then("그 종류의 설정이 나온다") {
                    service
                        .getPromptSpecs(adminId)
                        .promptSpecs
                        .single()
                        .type shouldBe type
                }
            }

            When("등록된 제공자가 없으면") {
                Then("빈 목록을 반환한다") {
                    service.getPromptSpecs(adminId).promptSpecs shouldBe emptyList()
                }
            }

            When("등록된 종류의 설정을 변경한 뒤 조회하면") {
                val type = AiProviderType.entries.random()
                val request =
                    AiPromptFixture.updateRequest(
                        variables = List(2) { AiPromptFixture.variableRequest() },
                        outputSchema = AiPromptFixture.schema(pretty = true),
                    )
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    providers.insert(AiFixture.createRandomValidAiProvider(type = type))
                    val spec = specs.findByType(type)!!
                    specs.update(
                        spec.update(
                            systemPrompt = request.systemPrompt,
                            userPromptTemplate = request.userPromptTemplate,
                            variables = request.variables.map { it.toDomainInput() },
                            outputSchema = request.outputSchema,
                            commonVariableNames = emptySet(),
                            now = RandomFixture.randomPastInstant(),
                        ),
                    )
                }

                Then("저장한 값과 시각을 반환한다") {
                    val response = service.getPromptSpecs(adminId).promptSpecs.single()
                    val stored = specs.findByType(type)!!
                    response.id shouldBe stored.id
                    response.systemPrompt shouldBe request.systemPrompt
                    response.userPromptTemplate shouldBe request.userPromptTemplate
                    response.outputSchema shouldBe request.outputSchema
                    response.variables.map { it.name to it.value } shouldBe request.variables.map { it.name to it.value }
                    response.updatedAt shouldBe stored.updatedAt
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = users.insert(UserFixture.createRandomValidUser()).id!!
            }

            When("설정 목록을 요청하면") {
                val get =
                    suspend {
                        listOf(userId, RandomFixture.randomId()).forEach { id ->
                            shouldThrow<BusinessException> { service.getPromptSpecs(id) }
                        }
                    }
                Then("각 요청을 거절한다") {
                    get()
                }
            }
        }
    })
