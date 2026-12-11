package com.qlink.ai.service

import com.qlink.ai.domain.AiCommonPromptVariableChange
import com.qlink.ai.dto.AiPromptVariableRequest
import com.qlink.ai.dto.UpdateAiCommonPromptVariablesRequest
import com.qlink.ai.repository.AiCommonPromptVariableChangeRepository
import com.qlink.ai.repository.AiCommonPromptVariablesRepository
import com.qlink.ai.repository.AiPromptSpecRepository
import com.qlink.common.error.BusinessException
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiPromptFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class GetAiCommonPromptVariablesServiceTest :
    BaseServiceTest({
        val service = koinGet<GetAiCommonPromptVariablesService>()
        val updateService = koinGet<UpdateAiCommonPromptVariablesService>()
        val commonVariables = koinGet<AiCommonPromptVariablesRepository>()
        val history = koinGet<AiCommonPromptVariableChangeRepository>()
        val promptSpecs = koinGet<AiPromptSpecRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자") {
            var adminId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
            }

            suspend fun storeCommonVariables(variables: List<AiPromptVariableRequest>): AiCommonPromptVariableChange {
                val common =
                    AiPromptFixture.commonVariables(
                        variables = variables.map { AiPromptFixture.variable(name = it.name, value = it.value) },
                    )
                commonVariables.update(common)
                return history.insert(
                    AiCommonPromptVariableChange(adminId = adminId, changedAt = common.updatedAt, variables = common.variables),
                )
            }

            When("저장 전 공통 변수를 조회하면") {
                Then("빈 목록과 마이그레이션 시각을 반환한다") {
                    val seeds = promptSpecs.findAll()
                    val migrationTime = seeds.map { it.updatedAt }.distinct().single()
                    val spec = seeds.first()
                    promptSpecs.update(
                        spec.update(
                            systemPrompt = spec.systemPrompt,
                            userPromptTemplate = spec.userPromptTemplate,
                            variables = emptyList(),
                            outputFields = AiPromptFixture.outputFieldInputsFrom(spec.outputFields),
                            commonVariableNames = emptySet(),
                            now = RandomFixture.randomPastInstant(),
                        ),
                    )
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe migrationTime
                }
            }

            When("공통 변수를 저장한 뒤 조회하면") {
                val variables = List(2) { AiPromptFixture.variableRequest() }
                lateinit var saved: AiCommonPromptVariableChange
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    saved = storeCommonVariables(variables)
                }

                Then("저장 순서와 수정 시각을 반환한다") {
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables.map { it.name to it.value } shouldBe variables.map { it.name to it.value }
                    response.updatedAt shouldBe saved.changedAt
                    response.updatedAt shouldBe commonVariables.find()!!.updatedAt
                }
            }

            When("저장한 공통 변수를 모두 지운 뒤 조회하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    storeCommonVariables(listOf(AiPromptFixture.variableRequest()))
                }

                Then("빈 목록과 가장 최근에 저장한 시각을 반환한다") {
                    val saved = updateService.updateCommonPromptVariables(adminId, UpdateAiCommonPromptVariablesRequest(emptyList()))
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe saved.updatedAt
                    commonVariables.find()!!.updatedAt shouldBe saved.updatedAt
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = users.insert(UserFixture.createRandomValidUser()).id!!
            }

            When("공통 변수를 조회하면") {
                val get =
                    suspend {
                        listOf(userId, RandomFixture.randomId()).forEach { id ->
                            shouldThrow<BusinessException> { service.getCommonPromptVariables(id) }
                        }
                    }
                Then("각 요청을 거절한다") {
                    get()
                }
            }
        }
    })
