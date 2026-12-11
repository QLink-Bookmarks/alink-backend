package com.qlink.ai.service

import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiPromptVariableRequest
import com.qlink.ai.dto.UpdateAiCommonPromptVariablesRequest
import com.qlink.ai.repository.AiCommonPromptVariableChangeRepository
import com.qlink.ai.repository.AiCommonPromptVariablesRepository
import com.qlink.ai.repository.AiPromptSpecChangeRepository
import com.qlink.ai.repository.AiPromptSpecRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiPromptFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.test.TestType
import io.kotest.matchers.equality.shouldBeEqualUsingFields
import io.kotest.matchers.shouldBe

class UpdateAiCommonPromptVariablesServiceTest :
    BaseServiceTest({
        val service = koinGet<UpdateAiCommonPromptVariablesService>()
        val specs = koinGet<AiPromptSpecRepository>()
        val commonVariables = koinGet<AiCommonPromptVariablesRepository>()
        val history = koinGet<AiCommonPromptVariableChangeRepository>()
        val specHistory = koinGet<AiPromptSpecChangeRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자와 공통 변수 language, brandName을 저장한 상태에서 OpenAI 시스템 프롬프트가 language를 참조할 때") {
            var adminId = 0L
            lateinit var initial: AiCommonPromptVariables
            val language = AiPromptFixture.variable(name = "language")
            val brandName = AiPromptFixture.variable(name = "brandName")
            val retainedLanguage = AiPromptFixture.variableRequest(name = language.name, value = language.value)
            val retainedBrand = AiPromptFixture.variableRequest(name = brandName.name, value = brandName.value)

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                commonVariables.update(AiPromptFixture.commonVariables(variables = listOf(language, brandName)))
                initial = commonVariables.find()!!
                val openAi = specs.findByType(AiProviderType.OPENAI)!!
                specs.update(
                    openAi.update(
                        systemPrompt = "${openAi.systemPrompt} {{common.language}}",
                        userPromptTemplate = openAi.userPromptTemplate,
                        variables = emptyList(),
                        outputFields = AiPromptFixture.outputFieldInputsFrom(openAi.outputFields),
                        commonVariableNames = initial.variableNames(),
                        now = openAi.updatedAt,
                    ),
                )
            }

            suspend fun update(variables: List<AiPromptVariableRequest>) =
                service.updateCommonPromptVariables(loginId = adminId, request = UpdateAiCommonPromptVariablesRequest(variables))

            When("공통 변수를 추가하고 기존 변수 값을 고치면") {
                val variables =
                    listOf(retainedBrand, AiPromptFixture.variableRequest(name = language.name), AiPromptFixture.variableRequest())
                Then("공통 변수 순서와 값, 수정 시각이 저장된다") {
                    val response = update(variables)
                    val stored = commonVariables.find()!!
                    stored.variables.map { it.name to it.value } shouldBe variables.map { it.name to it.value }
                    (stored.updatedAt > initial.updatedAt) shouldBe true
                    response.updatedAt shouldBe stored.updatedAt
                }
            }

            When("사용하지 않는 brandName을 빼면") {
                Then("공통 변수에서 brandName이 빠진다") {
                    update(listOf(retainedLanguage))
                    commonVariables.find()!!.variables shouldBe listOf(language)
                }
            }

            When("사용 중인 language를 빼면") {
                val action = suspend { update(listOf(retainedBrand)) }
                Then("삭제를 거절하고 공통 변수는 그대로다") {
                    shouldThrow<BusinessException> { action() }.errorCode shouldBe ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE
                    commonVariables.find()!!.shouldBeEqualUsingFields(initial)
                }
            }

            When("사용 중인 language의 이름을 바꾸면") {
                val renamed = AiPromptFixture.variableRequest(value = language.value)
                val action = suspend { update(listOf(retainedBrand, renamed)) }
                Then("이름 변경을 거절하고 공통 변수는 그대로다") {
                    shouldThrow<BusinessException> { action() }.errorCode shouldBe ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE
                    commonVariables.find()!!.shouldBeEqualUsingFields(initial)
                }
            }

            When("등록되지 않은 Claude의 사용자 틀에서만 쓰는 brandName을 빼면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val claude = specs.findByType(AiProviderType.CLAUDE)!!
                    specs.update(
                        claude.update(
                            systemPrompt = claude.systemPrompt,
                            userPromptTemplate = "${claude.userPromptTemplate} {{common.brandName}}",
                            variables = emptyList(),
                            outputFields = AiPromptFixture.outputFieldInputsFrom(claude.outputFields),
                            commonVariableNames = initial.variableNames(),
                            now = claude.updatedAt,
                        ),
                    )
                }
                val action = suspend { update(listOf(retainedLanguage)) }
                Then("삭제를 거절하고 공통 변수와 이력은 그대로다") {
                    shouldThrow<BusinessException> { action() }.errorCode shouldBe ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE
                    commonVariables.find()!!.shouldBeEqualUsingFields(initial)
                    history.findAll() shouldBe emptyList()
                }
            }

            When("사용 중인 language의 값만 바꾸면") {
                val changed = AiPromptFixture.variableRequest(name = language.name)
                Then("새 값이 저장된다") {
                    update(listOf(changed, retainedBrand))
                    commonVariables
                        .find()!!
                        .variables
                        .first()
                        .value shouldBe changed.value
                }
            }

            When("공통 변수 저장에 성공하면") {
                val variables = listOf(retainedLanguage, AiPromptFixture.variableRequest())
                Then("저장한 관리자, 시각과 공통 변수 전체를 이력으로 한 건 기록한다") {
                    update(variables)
                    val stored = commonVariables.find()!!
                    val snapshot = history.findAll().single()
                    snapshot.adminId shouldBe adminId
                    snapshot.changedAt shouldBe stored.updatedAt
                    snapshot.variables shouldBe stored.variables
                    specHistory.findAll() shouldBe emptyList()
                }
            }

            When("검증 오류로 저장이 거절되면") {
                val action = suspend { update(listOf(retainedLanguage, retainedLanguage)) }
                Then("공통 변수와 이력은 그대로다") {
                    shouldThrow<BusinessException> { action() }
                    commonVariables.find()!!.shouldBeEqualUsingFields(initial)
                    history.findAll() shouldBe emptyList()
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            lateinit var initial: AiCommonPromptVariables
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = users.insert(UserFixture.createRandomValidUser()).id!!
                initial = commonVariables.find()!!
            }

            When("공통 변수 변경을 요청하면") {
                val request = UpdateAiCommonPromptVariablesRequest(listOf(AiPromptFixture.variableRequest()))
                val action: suspend (Long) -> Unit = { id -> service.updateCommonPromptVariables(loginId = id, request = request) }
                Then("요청을 거절하고 공통 변수와 이력은 그대로다") {
                    listOf(userId, RandomFixture.randomId()).forEach { id -> shouldThrow<BusinessException> { action(id) } }
                    commonVariables.find()!!.shouldBeEqualUsingFields(initial)
                    history.findAll() shouldBe emptyList()
                }
            }
        }
    })
