package com.arcalinki.ai.service

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.dto.CommonPromptVariablesQuery
import com.arcalinki.ai.dto.PromptSpecQuery
import com.arcalinki.ai.dto.UpdatePromptSpecRequest
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.table.PromptSpecOutputFieldsHistory
import com.arcalinki.ai.repository.table.PromptSpecsHistory
import com.arcalinki.ai.repository.table.PromptVariablesHistory
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.AiFixture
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

class UpdatePromptSpecServiceTest :
    BaseServiceTest({
        val service = koinGet<UpdatePromptSpecService>()
        val specs = koinGet<PromptSpecRepository>()
        val variables = koinGet<PromptVariableRepository>()
        val outputFields = koinGet<PromptSpecOutputFieldRepository>()
        val providers = koinGet<AiProviderRepository>()
        val users = koinGet<UserRepository>()

        suspend fun findSpecQuery(providerId: Long): PromptSpecQuery =
            specs.findRegisteredQueries().single {
                it.providerId ==
                    providerId
            }

        Given("관리자, 세 제공자 종류의 설정과 공통 변수 language") {
            var adminId = 0L
            lateinit var initial: PromptSpecQuery
            lateinit var otherSpecs: List<PromptSpecQuery>
            lateinit var common: CommonPromptVariablesQuery
            val type =
                AiProviderType.entries
                    .random()
            val initialVariables = listOf("brand", "tone").map { PromptFixture.variable(name = it) }
            var initialSpecHistory = 0
            var initialVariableHistory = 0
            var initialFieldHistory = 0

            suspend fun unchangedSpecs() =
                specs
                    .findRegisteredQueries()
                    .filterNot { it.providerId == initial.providerId }

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
                AiProviderType.entries.forEach { entry ->
                    PromptFixture.storeSpec(
                        adminId = adminId,
                        type = entry,
                        variables = if (entry == type) initialVariables else emptyList(),
                    )
                }
                val seeded = specs.findRegisteredQueries()
                initial = seeded.single { it.type == type }
                otherSpecs = seeded.filterNot { it.providerId == initial.providerId }
                val updatedAt = RandomFixture.randomPastInstant()
                variables.insert(
                    variable = PromptFixture.variable(name = "language", updatedAt = updatedAt),
                    adminId = adminId,
                )
                common = variables.findCommonQuery()
                initialSpecHistory = promptSpecHistory(initial.providerId).size
                initialVariableHistory = promptVariableHistory(initial.providerId).size
                initialFieldHistory = promptOutputFieldHistory(initial.providerId).size
            }

            suspend fun update(request: UpdatePromptSpecRequest) =
                service.updatePromptSpec(loginId = adminId, providerId = initial.providerId, request = request)

            When("유효한 값으로 한 종류를 바꾸면") {
                val request = PromptFixture.updateRequest()
                Then("설정에 새 값과 수정 시각이 저장된다") {
                    val response = update(request)
                    val stored = findSpecQuery(initial.providerId)
                    stored.providerId shouldBe initial.providerId
                    stored.type shouldBe type
                    stored.systemPrompt shouldBe request.systemPrompt
                    stored.userPromptTemplate shouldBe request.userPromptTemplate
                    stored.variables
                        .map { it.name to it.value } shouldBe
                        request.variables
                            .sortedBy { it.name }
                            .map { it.name to it.value }
                    stored.outputDescriptions shouldBe
                        request.outputFields
                            .associate { it.field to it.description }
                    (stored.updatedAt!! > initial.updatedAt!!) shouldBe true
                    response.updatedAt shouldBe stored.updatedAt
                }
            }

            When("한 종류를 교체하면") {
                val request = PromptFixture.updateRequest()
                Then("다른 두 종류와 공통 변수는 그대로다") {
                    update(request)
                    val unchanged = unchangedSpecs()
                    unchanged.size shouldBe otherSpecs.size
                    unchanged.zip(otherSpecs).forEach { (actual, expected) ->
                        actual.shouldBeEqualUsingFields(expected)
                    }
                    variables
                        .findCommonQuery()
                        .shouldBeEqualUsingFields(common)
                }
            }

            When("시스템 프롬프트에서 저장된 공통 변수를 쓰면") {
                val request = PromptFixture.updateRequest(systemPrompt = "{{common.language}}")
                Then("시스템 프롬프트가 저장된다") {
                    update(request)
                    specs
                        .findByProviderIdAndType(
                            providerId = initial.providerId,
                            type = PromptSpecType.SYSTEM,
                        )!!
                        .content shouldBe
                        request.systemPrompt
                }
            }

            When("사용자 틀에서 저장되지 않은 공통 변수를 쓰면") {
                val request =
                    PromptFixture.updateRequest(
                        userPromptTemplate =
                            PromptFixture.userTemplate() + " {{common.brand}}",
                    )
                val action = suspend { update(request) }
                Then("요청을 거절하고 기존 설정이 남는다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE.message,
                    ) { action() }
                    findSpecQuery(initial.providerId).shouldBeEqualUsingFields(initial)
                }
            }

            When("기존 추가 변수 하나를 제외하면") {
                val retained = initialVariables.first()
                val request =
                    PromptFixture.updateRequest(
                        variables = listOf(PromptFixture.variableRequest(name = retained.name, value = retained.value)),
                    )
                Then("제외한 변수가 사라진다") {
                    update(request)
                    variables
                        .findByProviderId(initial.providerId)
                        .map { it.name to it.value } shouldBe
                        listOf(retained.name to retained.value)
                }
            }

            When("기존 추가 변수의 순서를 바꾸면") {
                val reversed = initialVariables.reversed()
                val request =
                    PromptFixture.updateRequest(
                        variables = reversed.map { PromptFixture.variableRequest(name = it.name, value = it.value) },
                        outputFields =
                            PromptFixture
                                .outputFieldRequests()
                                .reversed(),
                    )
                Then("저장한 설정을 조회하면 변수의 이름순과 출력 필드의 고정 순서가 유지된다") {
                    val response = update(request)
                    val queried =
                        koinGet<GetPromptSpecsService>().getPromptSpecs(adminId).promptSpecs.single {
                            it.providerId ==
                                initial.providerId
                        }
                    queried shouldBe response
                    queried.systemPrompt shouldBe request.systemPrompt
                    queried.userPromptTemplate shouldBe request.userPromptTemplate
                    response.variables
                        .map { it.name } shouldBe initialVariables.map { it.name }
                    queried.outputFields
                        .map { it.field to it.description } shouldBe
                        request.outputFields
                            .sortedBy { it.field }
                            .map { it.field to it.description }
                    queried.updatedAt shouldBe
                        specs
                            .findByProviderIdAndType(
                                providerId = initial.providerId,
                                type = PromptSpecType.USER,
                            )!!
                            .updatedAt
                    variables
                        .findByProviderId(initial.providerId)
                        .map { it.name to it.value } shouldBe
                        initialVariables.map { it.name to it.value }
                }
            }

            When("추가 변수 두 개의 이름을 서로 바꾸어 저장하면") {
                val (brand, tone) = initialVariables
                val request =
                    PromptFixture.updateRequest(
                        variables =
                            listOf(
                                PromptFixture.variableRequest(name = tone.name, value = brand.value),
                                PromptFixture.variableRequest(name = brand.name, value = tone.value),
                            ),
                    )
                Then("각 값이 바뀐 이름을 따라간다") {
                    update(request)
                    variables
                        .findByProviderId(initial.providerId)
                        .map { it.name to it.value } shouldBe
                        listOf(brand.name to tone.value, tone.name to brand.value)
                }
            }

            When("추가 변수를 빼고 다른 변수를 빠진 이름으로 바꾸어 저장하면") {
                val (brand, tone) = initialVariables
                val request =
                    PromptFixture.updateRequest(
                        variables = listOf(PromptFixture.variableRequest(name = tone.name, value = brand.value)),
                    )
                Then("기존 이름으로 새 값을 저장한다") {
                    update(request)
                    val variable =
                        variables
                            .findByProviderId(initial.providerId)
                            .single()
                    variable.name shouldBe tone.name
                    variable.value shouldBe brand.value
                }
            }

            When("한 종류의 출력 필드 설명을 다른 순서로 두 번 저장하면") {
                val firstRequest =
                    PromptFixture.updateRequest(
                        outputFields =
                            PromptFixture
                                .outputFieldRequests()
                                .reversed(),
                    )
                val secondRequest = PromptFixture.updateRequest()

                Then("마지막 설명만 현재 설정에 남고 각 이력과 다른 종류의 설명은 보존된다") {
                    val firstResponse = update(firstRequest)
                    update(secondRequest)
                    val firstFields =
                        firstRequest.outputFields
                            .sortedBy { it.field }
                            .map { it.field to it.description }
                    val secondFields =
                        secondRequest.outputFields
                            .map { it.field to it.description }
                    firstResponse.outputFields
                        .map { it.field to it.description } shouldBe firstFields
                    outputFields
                        .findByProviderId(initial.providerId)
                        .map { it.field to it.description } shouldBe
                        secondFields
                    val unchanged = unchangedSpecs()
                    unchanged.map { it.outputDescriptions } shouldBe otherSpecs.map { it.outputDescriptions }
                    val history = promptOutputFieldHistory(initial.providerId).drop(initialFieldHistory)
                    history
                        .map {
                            it[PromptSpecOutputFieldsHistory.field] to it[PromptSpecOutputFieldsHistory.description]
                        }.chunked(firstFields.size) shouldBe listOf(firstFields, secondFields)
                }
            }

            When("동일 제공자와 타입에 중복 행이 이미 있으면") {
                val request = PromptFixture.updateRequest()
                var newestId = 0L
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    newestId =
                        PromptFixture.insertPromptRow(
                            providerId = initial.providerId,
                            type = PromptSpecType.SYSTEM,
                            content = initial.systemPrompt!!,
                            updatedAt = RandomFixture.randomPastInstant(),
                        )
                }

                Then("가장 큰 ID를 가진 프롬프트 행을 갱신한다") {
                    update(request)
                    val snapshot = promptSpecHistory(initial.providerId).drop(initialSpecHistory)
                    snapshot.single {
                        it[PromptSpecsHistory.type] == PromptSpecType.SYSTEM
                    }[PromptSpecsHistory.id] shouldBe
                        newestId
                    specs
                        .findByProviderIdAndType(
                            providerId = initial.providerId,
                            type = PromptSpecType.SYSTEM,
                        )!!
                        .content shouldBe
                        request.systemPrompt
                }
            }

            When("설정 교체에 성공하면") {
                val request = PromptFixture.updateRequest()
                Then("저장한 관리자, 시각과 내용을 여섯 테이블의 해당 행으로 기록한다") {
                    update(request)
                    val stored = findSpecQuery(initial.providerId)
                    val promptHistory = promptSpecHistory(initial.providerId).drop(initialSpecHistory)
                    val variableHistory = promptVariableHistory(initial.providerId).drop(initialVariableHistory)
                    val fieldHistory = promptOutputFieldHistory(initial.providerId).drop(initialFieldHistory)
                    promptHistory.associate { it[PromptSpecsHistory.type] to it[PromptSpecsHistory.content] } shouldBe
                        mapOf(
                            PromptSpecType.SYSTEM to stored.systemPrompt,
                            PromptSpecType.USER to stored.userPromptTemplate,
                        )
                    variableHistory
                        .map { it[PromptVariablesHistory.name] to it[PromptVariablesHistory.value] }
                        .toSet() shouldBe
                        (initial.variables + stored.variables)
                            .map { it.name to it.value }
                            .toSet()
                    fieldHistory.associate {
                        it[PromptSpecOutputFieldsHistory.field] to it[PromptSpecOutputFieldsHistory.description]
                    } shouldBe
                        stored.outputDescriptions
                    promptHistory.map { it[PromptSpecsHistory.id] } shouldBe
                        promptSpecHistory(initial.providerId)
                            .take(initialSpecHistory)
                            .map { it[PromptSpecsHistory.id] }
                    val adminIds =
                        promptHistory.map { it[PromptSpecsHistory.adminId] } +
                            variableHistory.map { it[PromptVariablesHistory.adminId] } +
                            fieldHistory.map { it[PromptSpecOutputFieldsHistory.adminId] }
                    adminIds.toSet() shouldBe setOf(adminId)
                    val updatedAt =
                        promptHistory.map { it[PromptSpecsHistory.updatedAt] } +
                            variableHistory.map { it[PromptVariablesHistory.updatedAt] } +
                            fieldHistory.map { it[PromptSpecOutputFieldsHistory.updatedAt] }
                    updatedAt
                        .map { it.toKotlinInstant() }
                        .toSet() shouldBe setOf(stored.updatedAt)
                }
            }

            When("같은 값으로 두 번 저장하면") {
                val request = PromptFixture.updateRequest()
                Then("현재 행과 이력 및 수정 시각을 그대로 유지한다") {
                    val providerId = initial.providerId
                    val first = update(request)
                    val prompts =
                        PromptSpecType.entries.map {
                            specs.findByProviderIdAndType(
                                providerId = providerId,
                                type = it,
                            )!!
                        }
                    val savedVariables = variables.findByProviderId(providerId)
                    val savedFields = outputFields.findByProviderId(providerId)
                    val specHistory = promptSpecHistory(providerId).size
                    val variableHistory = promptVariableHistory(providerId).size
                    val fieldHistory = promptOutputFieldHistory(providerId).size
                    update(request) shouldBe first
                    findSpecQuery(providerId).updatedAt shouldBe first.updatedAt
                    prompts.forEach { row ->
                        specs
                            .findByProviderIdAndType(
                                providerId = providerId,
                                type = row.type,
                            )!!
                            .shouldBeEqualUsingFields(row)
                    }
                    variables.findByProviderId(providerId).zip(savedVariables).forEach { (after, before) ->
                        after.shouldBeEqualUsingFields(before)
                    }
                    outputFields.findByProviderId(providerId).zip(savedFields).forEach { (after, before) ->
                        after.shouldBeEqualUsingFields(before)
                    }
                    promptSpecHistory(providerId).size shouldBe specHistory
                    promptVariableHistory(providerId).size shouldBe variableHistory
                    promptOutputFieldHistory(providerId).size shouldBe fieldHistory
                }
            }

            When("출력 필드 설명 하나만 바꾸면") {
                val changedField = PromptFixture.outputField()
                Then("같은 행을 갱신하고 이력 한 행만 남긴다") {
                    val providerId = initial.providerId
                    val before =
                        outputFields
                            .findByProviderId(providerId)
                            .single { it.field == changedField.field }
                    val request = PromptFixture.updateRequestFrom(initial)
                    val fields =
                        request.outputFields.map {
                            if (it.field == changedField.field) it.copy(description = changedField.description) else it
                        }
                    val response = update(request.copy(outputFields = fields))
                    val after =
                        outputFields
                            .findByProviderId(providerId)
                            .single { it.field == changedField.field }
                    after.id shouldBe before.id
                    after.createdAt shouldBe before.createdAt
                    after.description shouldBe changedField.description
                    response.updatedAt shouldBe after.updatedAt
                    val history =
                        promptOutputFieldHistory(providerId)
                            .drop(initialFieldHistory)
                            .single()
                    history[PromptSpecOutputFieldsHistory.id] shouldBe before.id
                    history[PromptSpecOutputFieldsHistory.description] shouldBe changedField.description
                    promptSpecHistory(providerId).size shouldBe initialSpecHistory
                    promptVariableHistory(providerId).size shouldBe initialVariableHistory
                }
            }

            When("추가 변수 하나씩을 변경하고 삭제하고 추가하면") {
                val (removed, original) = initialVariables
                val changed = PromptFixture.variableRequest(name = original.name)
                val added = PromptFixture.variableRequest()
                val retained = PromptFixture.variableRequest()
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val row =
                        PromptFixture.variable(
                            providerId = initial.providerId,
                            name = retained.name,
                            value = retained.value,
                        )
                    variables.insert(variable = row, adminId = adminId)
                }

                Then("세 변경만 이력에 남기며 기존 행의 식별자와 생성 시각을 유지한다") {
                    val providerId = initial.providerId
                    val before =
                        variables
                            .findByProviderId(providerId)
                            .associateBy { it.name }
                    val historySize = promptVariableHistory(providerId).size
                    val response =
                        update(
                            PromptFixture
                                .updateRequestFrom(initial)
                                .copy(variables = listOf(changed, retained, added)),
                        )
                    val after =
                        variables
                            .findByProviderId(providerId)
                            .associateBy { it.name }
                    after.mapValues { it.value.value } shouldBe
                        listOf(changed, retained, added).associate { it.name to it.value }
                    after
                        .getValue(changed.name)
                        .id shouldBe
                        before
                            .getValue(changed.name)
                            .id
                    after
                        .getValue(changed.name)
                        .createdAt shouldBe
                        before
                            .getValue(changed.name)
                            .createdAt
                    after
                        .getValue(retained.name)
                        .shouldBeEqualUsingFields(before.getValue(retained.name))
                    val changes = promptVariableHistory(providerId).drop(historySize)
                    changes.size shouldBe 3
                    val history = changes.associateBy { it[PromptVariablesHistory.name] }
                    history.mapValues { it.value[PromptVariablesHistory.value] } shouldBe
                        mapOf(changed.name to changed.value, added.name to added.value, removed.name to removed.value)
                    history.getValue(added.name)[PromptVariablesHistory.id] shouldBe
                        after
                            .getValue(added.name)
                            .id
                    val deleted = history.getValue(removed.name)
                    deleted[PromptVariablesHistory.id] shouldBe
                        before
                            .getValue(removed.name)
                            .id
                    deleted[PromptVariablesHistory.createdAt].toKotlinInstant() shouldBe
                        before
                            .getValue(removed.name)
                            .createdAt
                    deleted[PromptVariablesHistory.updatedAt].toKotlinInstant() shouldBe response.updatedAt
                    deleted[PromptVariablesHistory.adminId] shouldBe adminId
                }
            }

            When("중복 행이 있는 추가 변수만 빼고 저장하면") {
                val removed = initialVariables.first()
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val duplicate =
                        PromptFixture.variable(
                            providerId = initial.providerId,
                            name = removed.name,
                            updatedAt = initial.updatedAt,
                        )
                    variables.insert(variable = duplicate, adminId = adminId)
                }

                Then("이전 행이 다시 나타나지 않고 PUT과 GET의 수정 시각이 유지된다") {
                    val providerId = initial.providerId
                    val request = PromptFixture.updateRequestFrom(initial)
                    val before = findSpecQuery(providerId)
                    val historySize = promptVariableHistory(providerId).size
                    val response =
                        update(
                            request.copy(
                                variables =
                                    request.variables
                                        .filterNot { it.name == removed.name },
                            ),
                        )
                    val stored =
                        koinGet<GetPromptSpecsService>().getPromptSpecs(adminId).promptSpecs.single {
                            it.providerId ==
                                providerId
                        }
                    stored shouldBe response
                    variables
                        .findByProviderId(providerId)
                        .map { it.name } shouldBe
                        listOf(
                            initialVariables
                                .last()
                                .name,
                        )
                    val deleted = promptVariableHistory(providerId).drop(historySize)
                    deleted.map { it[PromptVariablesHistory.name] } shouldBe listOf(removed.name, removed.name)
                    val deletedAt =
                        deleted
                            .map { it[PromptVariablesHistory.updatedAt].toKotlinInstant() }
                            .distinct()
                            .single()
                    response.updatedAt shouldBe before.updatedAt
                    (deletedAt > before.updatedAt!!) shouldBe true
                    promptSpecHistory(providerId).size shouldBe initialSpecHistory
                    promptOutputFieldHistory(providerId).size shouldBe initialFieldHistory
                }
            }

            When("검증 오류로 거절되면") {
                val request = PromptFixture.updateRequest(systemPrompt = "")
                val action = suspend { update(request) }
                Then("설정과 이력을 변경하지 않는다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK.message,
                    ) { action() }
                    findSpecQuery(initial.providerId).shouldBeEqualUsingFields(initial)
                    promptSpecHistory(initial.providerId).size shouldBe initialSpecHistory
                    promptVariableHistory(initial.providerId).size shouldBe initialVariableHistory
                    promptOutputFieldHistory(initial.providerId).size shouldBe initialFieldHistory
                }
            }

            val missingField =
                PromptFixture
                    .outputFieldRequests()
                    .dropLast(1)
            val longDescription =
                PromptFixture.outputFieldRequests().map {
                    it.copy(
                        description = RandomFixture.randomFixedSentence(2_001),
                    )
                }
            val invalidRequests =
                listOf(
                    "시스템 프롬프트가 비고 출력 필드도 빠지면" to (
                        PromptFixture.updateRequest(systemPrompt = "", outputFields = missingField) to
                            ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK
                    ),
                    "틀에 필수 서버 변수가 빠졌고 출력 필드 설명도 2,001자면" to (
                        PromptFixture.updateRequest(
                            userPromptTemplate =
                                PromptFixture
                                    .userTemplate()
                                    .replace("{{url}}", ""),
                            outputFields = longDescription,
                        ) to ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING
                    ),
                    "첫 변수 값이 2,001자이고 둘째 이름이 서버 변수와 같으면" to (
                        PromptFixture.updateRequest(
                            variables =
                                listOf(
                                    PromptFixture.variableRequest(value = RandomFixture.randomFixedSentence(2_001)),
                                    PromptFixture.variableRequest(name = "url"),
                                ),
                        ) to ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX
                    ),
                    "추가 변수가 21개이고 한 이름의 형식도 틀리면" to (
                        PromptFixture.updateRequest(
                            variables =
                                List(20) { PromptFixture.variableRequest() } + PromptFixture.variableRequest(name = ""),
                        ) to ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID
                    ),
                    "출력 필드가 빠졌고 다른 필드 설명도 2,001자면" to (
                        PromptFixture.updateRequest(outputFields = missingField.drop(1) + longDescription.first()) to
                            ErrorCode.AI_PROMPT_SPEC_OUTPUT_FIELD_DESCRIPTION_OVER_MAX
                    ),
                )
            invalidRequests.forEach { (scenario, failure) ->
                val (request, code) = failure
                When(scenario) {
                    val action = suspend { update(request) }
                    Then("먼저 검사하는 항목의 오류를 반환하고 설정을 유지한다") {
                        shouldThrowWithMessage<BusinessException>(code.message) { action() }
                        findSpecQuery(initial.providerId) shouldBe initial
                    }
                }
            }

            When("없는 제공자 ID로 저장하면") {
                val request = PromptFixture.updateRequest()
                val action =
                    suspend {
                        service.updatePromptSpec(
                            loginId = adminId,
                            providerId = RandomFixture.randomId(),
                            request = request,
                        )
                    }
                Then("제공자를 찾을 수 없다는 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND.message,
                    ) { action() }
                    promptSpecHistory(initial.providerId).size shouldBe initialSpecHistory
                    promptVariableHistory(initial.providerId).size shouldBe initialVariableHistory
                    promptOutputFieldHistory(initial.providerId).size shouldBe initialFieldHistory
                }
            }
        }

        Given("관리자와 새로 등록한 제공자") {
            var adminId = 0L
            var providerId = 0L
            val type =
                AiProviderType.entries
                    .random()

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
                providerId =
                    providers
                        .insert(AiFixture.createRandomValidAiProvider(type = type))
                        .id!!
            }

            When("해당 제공자의 첫 설정을 저장하면") {
                val request = PromptFixture.updateRequest()

                Then("두 타입의 프롬프트를 삽입하고 제공자 ID로 조회할 수 있다") {
                    val response =
                        service.updatePromptSpec(
                            loginId = adminId,
                            providerId = providerId,
                            request = request,
                        )
                    response.providerId shouldBe providerId
                    val stored = findSpecQuery(providerId)
                    stored.type shouldBe type
                    stored.systemPrompt shouldBe request.systemPrompt
                    stored.userPromptTemplate shouldBe request.userPromptTemplate
                    response.updatedAt shouldBe stored.updatedAt
                    stored.variables
                        .map { it.name to it.value } shouldBe
                        request.variables
                            .sortedBy { it.name }
                            .map { it.name to it.value }
                    stored.outputDescriptions shouldBe
                        request.outputFields
                            .associate { it.field to it.description }
                    promptSpecHistory(providerId).map { it[PromptSpecsHistory.type] } shouldBe PromptSpecType.entries
                }
            }

            When("시스템 프롬프트가 빈 값으로 첫 저장을 요청하면") {
                val request = PromptFixture.updateRequest(systemPrompt = "")
                val action =
                    suspend { service.updatePromptSpec(loginId = adminId, providerId = providerId, request = request) }
                Then("입력을 거절하고 제공자는 미설정 상태로 남는다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK.message,
                    ) { action() }
                    PromptSpecType.entries.forEach {
                        specs.findByProviderIdAndType(providerId = providerId, type = it) shouldBe null
                    }
                    promptSpecHistory(providerId) shouldBe emptyList()
                    promptVariableHistory(providerId) shouldBe emptyList()
                    promptOutputFieldHistory(providerId) shouldBe emptyList()
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            lateinit var initial: PromptSpecQuery
            var historyBefore = 0
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId =
                    users
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val provider =
                    PromptFixture.storeSpec(
                        adminId = userId,
                        type =
                            AiProviderType.entries
                                .random(),
                    )
                initial = findSpecQuery(provider.id!!)
                historyBefore = promptSpecHistory(initial.providerId).size
            }

            When("설정 변경을 요청하면") {
                val request = PromptFixture.updateRequest()
                val action: suspend (
                    Long,
                ) -> Unit = { id ->
                    service.updatePromptSpec(loginId = id, providerId = initial.providerId, request = request)
                }
                Then("요청을 거절하고 설정과 이력은 그대로다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_REQUIRED.message) { action(userId) }
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_ADMIN_USER_NOT_FOUND.message,
                    ) { action(RandomFixture.randomId()) }
                    findSpecQuery(initial.providerId).shouldBeEqualUsingFields(initial)
                    promptSpecHistory(initial.providerId).size shouldBe historyBefore
                }
            }
        }
    })
