package com.qlink.ai.service

import com.qlink.ai.dto.PromptVariableRequest
import com.qlink.ai.dto.UpdateCommonPromptVariablesRequest
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.PromptFixture
import com.qlink.support.fixture.PromptFixture.promptVariableHistory
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import kotlin.time.toKotlinInstant

class GetCommonPromptVariablesServiceTest :
    BaseServiceTest({
        val service = koinGet<GetCommonPromptVariablesService>()
        val updateService = koinGet<UpdateCommonPromptVariablesService>()
        val commonVariables = koinGet<PromptVariableRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자") {
            var adminId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
            }

            suspend fun storeCommonVariables(variables: List<PromptVariableRequest>) {
                val updatedAt = RandomFixture.randomPastInstant()
                commonVariables.replaceCommonVariables(
                    variables = variables.map { PromptFixture.variable(name = it.name, value = it.value, updatedAt = updatedAt) },
                    updatedAt = updatedAt,
                    adminId = adminId,
                )
            }

            When("저장 전 공통 변수를 조회하면") {
                Then("빈 목록과 null 수정 시각을 반환한다") {
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe null
                }
            }

            When("처음으로 빈 공통 변수 목록을 저장하면") {
                Then("빈 목록과 null 수정 시각을 반환하고 이력은 비어 있다") {
                    val response = updateService.updateCommonPromptVariables(adminId, UpdateCommonPromptVariablesRequest(emptyList()))
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe null
                    promptVariableHistory(null) shouldBe emptyList()
                }
            }

            When("공통 변수를 저장한 뒤 조회하면") {
                val variables = listOf("tone", "brand").map { PromptFixture.variableRequest(name = it) }
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    storeCommonVariables(variables)
                }

                Then("이름순으로 변수와 수정 시각을 반환한다") {
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables.map { it.name to it.value } shouldBe variables.sortedBy { it.name }.map { it.name to it.value }
                    response.updatedAt shouldBe commonVariables.findCommonQuery().updatedAt
                }
            }

            When("저장한 공통 변수를 모두 지운 뒤 조회하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    storeCommonVariables(listOf(PromptFixture.variableRequest()))
                }

                Then("삭제 시각을 반환하고 빈 목록을 다시 저장해도 시각과 이력은 유지된다") {
                    val historyBefore = promptVariableHistory(null)
                    val saved = updateService.updateCommonPromptVariables(adminId, UpdateCommonPromptVariablesRequest(emptyList()))
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe saved.updatedAt
                    val history = promptVariableHistory(null)
                    val removed = history.drop(historyBefore.size).single()
                    val original = historyBefore.single()
                    removed[PromptVariablesHistory.id] shouldBe original[PromptVariablesHistory.id]
                    removed[PromptVariablesHistory.name] shouldBe original[PromptVariablesHistory.name]
                    removed[PromptVariablesHistory.value] shouldBe original[PromptVariablesHistory.value]
                    removed[PromptVariablesHistory.adminId] shouldBe adminId
                    response.updatedAt shouldBe removed[PromptVariablesHistory.updatedAt].toKotlinInstant()
                    (removed[PromptVariablesHistory.updatedAt] > original[PromptVariablesHistory.updatedAt]) shouldBe true
                    val repeated = updateService.updateCommonPromptVariables(adminId, UpdateCommonPromptVariablesRequest(emptyList()))
                    repeated.updatedAt shouldBe response.updatedAt
                    val repeatedHistory = promptVariableHistory(null)
                    PromptVariablesHistory.columns.forEach { column ->
                        repeatedHistory.map { it[column] } shouldBe history.map { it[column] }
                    }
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
                val get: suspend (Long) -> Unit = { id -> service.getCommonPromptVariables(id) }

                Then("각 요청을 거절한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_REQUIRED.message) { get(userId) }
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_USER_NOT_FOUND.message) { get(RandomFixture.randomId()) }
                }
            }
        }
    })
