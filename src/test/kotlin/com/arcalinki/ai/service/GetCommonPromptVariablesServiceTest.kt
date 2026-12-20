package com.arcalinki.ai.service

import com.arcalinki.ai.dto.PromptVariableRequest
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.table.PromptVariablesHistory
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.PromptFixture.promptVariableHistory
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import kotlin.time.Clock

class GetCommonPromptVariablesServiceTest :
    BaseServiceTest({
        val service = koinGet<GetCommonPromptVariablesService>()
        val commonVariables = koinGet<PromptVariableRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자") {
            var adminId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
            }

            suspend fun storeCommonVariables(variables: List<PromptVariableRequest>) {
                val updatedAt = RandomFixture.randomPastInstant()
                variables.forEach {
                    val variable = PromptFixture.variable(name = it.name, value = it.value, updatedAt = updatedAt)
                    commonVariables.insert(variable = variable, adminId = adminId)
                }
            }

            When("저장 전 공통 변수를 조회하면") {
                Then("빈 목록과 null 수정 시각을 반환한다") {
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe null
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
                    response.variables
                        .map { it.name to it.value } shouldBe
                        variables
                            .sortedBy { it.name }
                            .map { it.name to it.value }
                    response.updatedAt shouldBe
                        commonVariables
                            .findCommonQuery()
                            .updatedAt
                }
            }

            When("저장한 공통 변수를 모두 지운 뒤 조회하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    storeCommonVariables(listOf(PromptFixture.variableRequest()))
                }

                Then("빈 목록과 null 수정 시각을 반환하고 삭제 이력은 남는다") {
                    val historyBefore = promptVariableHistory(null)
                    val original = historyBefore.single()
                    commonVariables.delete(
                        providerId = null,
                        names = setOf(original[PromptVariablesHistory.name]),
                        updatedAt =
                            Clock.System
                                .now(),
                        adminId = adminId,
                    )
                    val response = service.getCommonPromptVariables(adminId)
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe null
                    val history = promptVariableHistory(null)
                    val removed =
                        history
                            .drop(historyBefore.size)
                            .single()
                    removed[PromptVariablesHistory.id] shouldBe original[PromptVariablesHistory.id]
                    removed[PromptVariablesHistory.name] shouldBe original[PromptVariablesHistory.name]
                    removed[PromptVariablesHistory.value] shouldBe original[PromptVariablesHistory.value]
                    removed[PromptVariablesHistory.adminId] shouldBe adminId
                    (removed[PromptVariablesHistory.updatedAt] > original[PromptVariablesHistory.updatedAt]) shouldBe
                        true
                }
            }

            When("같은 이름의 공통 변수 행이 중복되면") {
                val original = PromptFixture.variableRequest()
                val replacement = PromptFixture.variableRequest(name = original.name)
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    storeCommonVariables(listOf(original, replacement))
                }

                Then("ID가 가장 큰 행의 값만 반환한다") {
                    service
                        .getCommonPromptVariables(adminId)
                        .variables
                        .single()
                        .value shouldBe replacement.value
                    commonVariables
                        .findCommonVariables()
                        .single()
                        .value shouldBe replacement.value
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId =
                    users
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
            }

            When("공통 변수를 조회하면") {
                val get: suspend (Long) -> Unit = { id -> service.getCommonPromptVariables(id) }

                Then("각 요청을 거절한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_REQUIRED.message) { get(userId) }
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_ADMIN_USER_NOT_FOUND.message,
                    ) { get(RandomFixture.randomId()) }
                }
            }
        }
    })
