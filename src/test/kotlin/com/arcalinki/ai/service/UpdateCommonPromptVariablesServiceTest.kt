package com.arcalinki.ai.service

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.dto.CommonPromptVariablesQuery
import com.arcalinki.ai.dto.PromptVariableRequest
import com.arcalinki.ai.dto.UpdateCommonPromptVariablesRequest
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.table.PromptVariablesHistory
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.PromptFixture.promptOutputFieldHistory
import com.arcalinki.support.fixture.PromptFixture.promptSpecHistory
import com.arcalinki.support.fixture.PromptFixture.promptVariableHistory
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.equality.shouldBeEqualUsingFields
import io.kotest.matchers.shouldBe
import kotlin.time.toKotlinInstant

class UpdateCommonPromptVariablesServiceTest :
    BaseServiceTest({
        val service = koinGet<UpdateCommonPromptVariablesService>()
        val commonVariables = koinGet<PromptVariableRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자와 공통 변수 language, brandName을 저장한 상태에서 OpenAI 시스템 프롬프트가 language를 참조할 때") {
            var adminId = 0L
            lateinit var initial: CommonPromptVariablesQuery
            val language = PromptFixture.variable(name = "language")
            val brandName = PromptFixture.variable(name = "brandName")
            val retainedLanguage = PromptFixture.variableRequest(name = language.name, value = language.value)
            val retainedBrand = PromptFixture.variableRequest(name = brandName.name, value = brandName.value)
            var openAiProviderId = 0L
            var initialSpecHistory = 0
            var initialCommonHistory = 0
            var initialFieldHistory = 0
            val providerLanguage = PromptFixture.variable(name = "language")

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
                val updatedAt = RandomFixture.randomPastInstant()
                listOf(language, brandName).forEach {
                    val row = PromptFixture.variable(name = it.name, value = it.value, updatedAt = updatedAt)
                    commonVariables.insert(variable = row, adminId = adminId)
                }
                initial = commonVariables.findCommonQuery()
                openAiProviderId =
                    PromptFixture
                        .storeSpec(
                            adminId = adminId,
                            type = AiProviderType.OPENAI,
                            systemPrompt = "{{common.language}}",
                            variables = listOf(providerLanguage),
                        ).id!!
                initialSpecHistory = promptSpecHistory(openAiProviderId).size
                initialCommonHistory = promptVariableHistory(null).size
                initialFieldHistory = promptOutputFieldHistory(openAiProviderId).size
            }

            suspend fun update(variables: List<PromptVariableRequest>) =
                service.updateCommonPromptVariables(
                    loginId = adminId,
                    request = UpdateCommonPromptVariablesRequest(variables),
                )

            When("공통 변수를 추가하고 기존 변수 값을 고치면") {
                val variables =
                    listOf(
                        retainedBrand,
                        PromptFixture.variableRequest(name = language.name),
                        PromptFixture.variableRequest(),
                    )
                Then("이름순으로 정렬된 공통 변수와 수정 시각이 저장된다") {
                    val response = update(variables)
                    val stored = commonVariables.findCommonQuery()
                    stored.variables
                        .map { it.name to it.value } shouldBe
                        variables
                            .sortedBy { it.name }
                            .map { it.name to it.value }
                    (stored.updatedAt!! > initial.updatedAt!!) shouldBe true
                    response.updatedAt shouldBe stored.updatedAt
                }
            }

            When("사용하지 않는 brandName을 빼면") {
                Then("공통 변수에서 brandName이 빠진다") {
                    val response = update(listOf(retainedLanguage))
                    commonVariables
                        .findCommonVariables()
                        .map { it.name to it.value } shouldBe
                        listOf(language.name to language.value)
                    val snapshot = promptVariableHistory(null)
                    val deleted =
                        snapshot.drop(initialCommonHistory).single {
                            it[PromptVariablesHistory.name] ==
                                brandName.name
                        }
                    val original =
                        snapshot.take(initialCommonHistory).single {
                            it[PromptVariablesHistory.name] ==
                                brandName.name
                        }
                    deleted[PromptVariablesHistory.id] shouldBe original[PromptVariablesHistory.id]
                    deleted[PromptVariablesHistory.value] shouldBe brandName.value
                    deleted[PromptVariablesHistory.createdAt] shouldBe original[PromptVariablesHistory.createdAt]
                    response.updatedAt shouldBe initial.updatedAt
                    (deleted[PromptVariablesHistory.updatedAt].toKotlinInstant() > response.updatedAt!!) shouldBe true
                    deleted[PromptVariablesHistory.adminId] shouldBe adminId
                }
            }

            When("사용 중인 language를 빼면") {
                val action = suspend { update(listOf(retainedBrand)) }
                Then("삭제를 거절하고 공통 변수는 그대로다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message,
                    ) { action() }
                    commonVariables
                        .findCommonQuery()
                        .shouldBeEqualUsingFields(initial)
                }
            }

            When("사용 중인 language의 이름을 바꾸면") {
                val renamed = PromptFixture.variableRequest(value = language.value)
                val action = suspend { update(listOf(retainedBrand, renamed)) }
                Then("이름 변경을 거절하고 공통 변수는 그대로다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message,
                    ) { action() }
                    commonVariables
                        .findCommonQuery()
                        .shouldBeEqualUsingFields(initial)
                }
            }

            When("등록된 제공자가 없는 사용자 틀에서만 쓰는 brandName을 빼면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    PromptFixture.insertPromptRow(
                        providerId = null,
                        type = PromptSpecType.USER,
                        content = "${PromptFixture.userTemplate()} {{common.brandName}}",
                        updatedAt = RandomFixture.randomPastInstant(),
                    )
                }
                val action = suspend { update(listOf(retainedLanguage)) }
                Then("삭제를 거절하고 공통 변수와 이력은 그대로다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message,
                    ) { action() }
                    commonVariables
                        .findCommonQuery()
                        .shouldBeEqualUsingFields(initial)
                    promptVariableHistory(null).size shouldBe initialCommonHistory
                }
            }

            When("비활성 제공자의 사용자 틀에서만 쓰는 brandName을 빼면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    PromptFixture.storeSpec(
                        adminId = adminId,
                        type = AiProviderType.CLAUDE,
                        userPromptTemplate = "${PromptFixture.userTemplate()} {{common.brandName}}",
                        isActive = false,
                    )
                }

                val action = suspend { update(listOf(retainedLanguage)) }
                Then("삭제를 거절한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message,
                    ) { action() }
                    commonVariables.findCommonQuery() shouldBe initial
                }
            }

            When("사용 중인 language의 값만 바꾸면") {
                val changed = PromptFixture.variableRequest(name = language.name)
                Then("새 값이 저장된다") {
                    update(listOf(changed, retainedBrand))
                    commonVariables
                        .findCommonQuery()
                        .variables
                        .single { it.name == language.name }
                        .value shouldBe changed.value
                    commonVariables
                        .findByProviderId(openAiProviderId)
                        .map { it.name to it.value } shouldBe
                        listOf(providerLanguage.name to providerLanguage.value)
                }
            }

            When("공통 변수 저장에 성공하면") {
                val changed =
                    listOf(PromptFixture.variableRequest(name = language.name), PromptFixture.variableRequest())
                Then("새로 넣거나 고친 공통 변수만 저장한 관리자와 시각을 이력으로 기록한다") {
                    update(changed + retainedBrand)
                    val stored = commonVariables.findCommonQuery()
                    val snapshot =
                        promptVariableHistory(
                            null,
                        ).drop(initialCommonHistory).sortedBy { it[PromptVariablesHistory.name] }
                    snapshot
                        .map { it[PromptVariablesHistory.adminId] }
                        .toSet() shouldBe setOf(adminId)
                    snapshot
                        .map { it[PromptVariablesHistory.updatedAt].toKotlinInstant() }
                        .toSet() shouldBe
                        setOf(stored.updatedAt)
                    snapshot.map { it[PromptVariablesHistory.name] to it[PromptVariablesHistory.value] } shouldBe
                        changed
                            .sortedBy { it.name }
                            .map { it.name to it.value }
                    promptSpecHistory(openAiProviderId).size shouldBe initialSpecHistory
                    promptOutputFieldHistory(openAiProviderId).size shouldBe initialFieldHistory
                }
            }

            When("같은 공통 변수 목록을 다시 저장하면") {
                Then("행과 이력 및 수정 시각을 그대로 유지한다") {
                    val before = commonVariables.findCommonVariables()
                    val response = update(listOf(retainedLanguage, retainedBrand))
                    response.updatedAt shouldBe initial.updatedAt
                    commonVariables.findCommonQuery() shouldBe initial
                    commonVariables.findCommonVariables().zip(before).forEach { (saved, original) ->
                        saved.shouldBeEqualUsingFields(original)
                    }
                    promptVariableHistory(null).size shouldBe initialCommonHistory
                }
            }

            When("아무 프롬프트에서도 사용하지 않는 공통 변수를 모두 빼면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val change = PromptFixture.updateRequest()
                    koinGet<UpdatePromptSpecService>().updatePromptSpec(
                        loginId = adminId,
                        providerId = openAiProviderId,
                        request = change,
                    )
                }

                Then("빈 목록과 null 수정 시각을 반환하고 삭제 이력을 저장한다") {
                    val response = update(emptyList())
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe null
                    val deleted =
                        promptVariableHistory(
                            null,
                        ).drop(initialCommonHistory).sortedBy { it[PromptVariablesHistory.name] }
                    deleted.map { it[PromptVariablesHistory.name] to it[PromptVariablesHistory.value] } shouldBe
                        initial.variables
                            .map { it.name to it.value }
                    deleted
                        .map { it[PromptVariablesHistory.adminId] }
                        .toSet() shouldBe setOf(adminId)
                    val deletedAt =
                        deleted
                            .map { it[PromptVariablesHistory.updatedAt].toKotlinInstant() }
                            .distinct()
                            .single()
                    (deletedAt > initial.updatedAt!!) shouldBe true
                    commonVariables
                        .findCommonQuery()
                        .updatedAt shouldBe response.updatedAt
                    update(emptyList()) shouldBe response
                    promptVariableHistory(null).size shouldBe initialCommonHistory + deleted.size
                }
            }

            When("공통 변수 두 개의 이름을 서로 바꾸어 저장하면") {
                val request =
                    listOf(retainedBrand.copy(name = language.name), retainedLanguage.copy(name = brandName.name))
                Then("각 값이 바뀐 이름을 따라간다") {
                    update(request)
                    commonVariables
                        .findCommonQuery()
                        .variables
                        .map { it.name to it.value } shouldBe
                        listOf(brandName.name to language.value, language.name to brandName.value)
                }
            }

            When("검증 오류로 저장이 거절되면") {
                val action = suspend { update(listOf(retainedLanguage, retainedLanguage)) }
                Then("공통 변수와 이력은 그대로다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE.message,
                    ) { action() }
                    commonVariables
                        .findCommonQuery()
                        .shouldBeEqualUsingFields(initial)
                    promptVariableHistory(null).size shouldBe initialCommonHistory
                }
            }

            val duplicate = PromptFixture.variableRequest()
            listOf(
                "변수가 21개고 쓰는 변수도 빠졌으면" to (
                    List(21) { PromptFixture.variableRequest() } to ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX
                ),
                "이름이 같은 변수가 있고 쓰는 변수도 빠졌으면" to (
                    listOf(duplicate, duplicate) to ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE
                ),
            ).forEach { (scenario, failure) ->
                val (variables, code) = failure
                When(scenario) {
                    val action = suspend { update(variables) }
                    Then("삭제 검사 전에 목록 오류를 반환하고 공통 변수를 유지한다") {
                        shouldThrowWithMessage<BusinessException>(code.message) { action() }
                        commonVariables.findCommonQuery() shouldBe initial
                    }
                }
            }
        }

        Given("공통 변수를 저장한 적 없는 관리자") {
            var adminId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
            }

            When("처음으로 빈 공통 변수 목록을 저장하면") {
                Then("빈 목록과 null 수정 시각을 반환하고 이력은 비어 있다") {
                    val request = UpdateCommonPromptVariablesRequest(emptyList())
                    val response = service.updateCommonPromptVariables(loginId = adminId, request = request)
                    response.variables shouldBe emptyList()
                    response.updatedAt shouldBe null
                    commonVariables
                        .findCommonQuery()
                        .updatedAt shouldBe null
                    promptVariableHistory(null) shouldBe emptyList()
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            lateinit var initial: CommonPromptVariablesQuery
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId =
                    users
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                initial = commonVariables.findCommonQuery()
            }

            When("공통 변수 변경을 요청하면") {
                val request = UpdateCommonPromptVariablesRequest(listOf(PromptFixture.variableRequest()))
                val action: suspend (
                    Long,
                ) -> Unit = { id -> service.updateCommonPromptVariables(loginId = id, request = request) }
                Then("요청을 거절하고 공통 변수와 이력은 그대로다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_REQUIRED.message) { action(userId) }
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_ADMIN_USER_NOT_FOUND.message,
                    ) { action(RandomFixture.randomId()) }
                    commonVariables
                        .findCommonQuery()
                        .shouldBeEqualUsingFields(initial)
                    promptVariableHistory(null) shouldBe emptyList()
                }
            }
        }
    })
