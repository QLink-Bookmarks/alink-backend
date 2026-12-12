package com.qlink.ai.service

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.dto.CommonPromptVariablesQuery
import com.qlink.ai.dto.UpdateCommonPromptVariablesRequest
import com.qlink.ai.dto.UpdatePromptSpecRequest
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.PromptSpecOutputFieldRepository
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.ai.repository.table.AiProviders
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecOutputFieldsHistory
import com.qlink.ai.repository.table.PromptSpecs
import com.qlink.ai.repository.table.PromptSpecsHistory
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiFixture
import com.qlink.support.fixture.PromptFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.support.runWhilePromptSpecLocked
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.equality.shouldBeEqualUsingFields
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.deleteWhere

class UpdatePromptSpecServiceTest :
    BaseServiceTest({
        val service = koinGet<UpdatePromptSpecService>()
        val specs = koinGet<PromptSpecRepository>()
        val variables = koinGet<PromptVariableRepository>()
        val outputFields = koinGet<PromptSpecOutputFieldRepository>()
        val providers = koinGet<AiProviderRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자, 세 제공자 종류의 설정과 공통 변수 language") {
            var adminId = 0L
            lateinit var initial: PromptSpec
            lateinit var otherSpecs: List<PromptSpec>
            lateinit var common: CommonPromptVariablesQuery
            val type = AiProviderType.entries.random()
            val initialVariables = listOf("brand", "tone").map { PromptFixture.variable(name = it) }
            var initialSpecHistory = 0
            var initialVariableHistory = 0
            var initialFieldHistory = 0

            suspend fun unchangedSpecs() = otherSpecs.map { specs.findByProviderId(it.providerId)!! }

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                val seeded =
                    AiProviderType.entries.map { entry ->
                        PromptFixture.storeSpec(
                            adminId = adminId,
                            type = entry,
                            variables = if (entry == type) initialVariables else emptyList(),
                        )
                    }
                initial = seeded.single { it.type == type }
                otherSpecs = seeded.filterNot { it.providerId == initial.providerId }
                variables.replace(
                    providerId = null,
                    variables = listOf(PromptFixture.variable(name = "language")),
                    updatedAt = RandomFixture.randomPastInstant(),
                    adminId = adminId,
                )
                common = variables.findCommonQuery()
                initialSpecHistory = specs.findHistory(initial.providerId).size
                initialVariableHistory = variables.findHistory(initial.providerId).size
                initialFieldHistory = outputFields.findHistory(initial.providerId).size
            }

            suspend fun update(request: UpdatePromptSpecRequest) =
                service.updatePromptSpec(loginId = adminId, providerId = initial.providerId, request = request)

            When("유효한 값으로 한 종류를 바꾸면") {
                val request = PromptFixture.updateRequest()
                Then("설정에 새 값과 수정 시각이 저장된다") {
                    val response = update(request)
                    val stored = specs.findByProviderId(initial.providerId)!!
                    stored.providerId shouldBe initial.providerId
                    stored.type shouldBe type
                    stored.systemPrompt shouldBe request.systemPrompt
                    stored.userPromptTemplate shouldBe request.userPromptTemplate
                    stored.variables.map { it.name to it.value } shouldBe request.variables.sortedBy { it.name }.map { it.name to it.value }
                    stored.outputFields.map { it.field to it.description } shouldBe request.outputFields.map { it.field to it.description }
                    (stored.updatedAt > initial.updatedAt) shouldBe true
                    response.updatedAt shouldBe stored.updatedAt
                }
            }

            When("한 종류를 교체하면") {
                val request = PromptFixture.updateRequest()
                Then("다른 두 종류와 공통 변수는 그대로다") {
                    update(request)
                    val unchanged = unchangedSpecs()
                    unchanged.size shouldBe otherSpecs.size
                    unchanged.zip(otherSpecs).forEach { (actual, expected) -> actual.shouldBeEqualUsingFields(expected) }
                    variables.findCommonQuery().shouldBeEqualUsingFields(common)
                }
            }

            When("시스템 프롬프트에서 저장된 공통 변수를 쓰면") {
                val request = PromptFixture.updateRequest(systemPrompt = "{{common.language}}")
                Then("시스템 프롬프트가 저장된다") {
                    update(request)
                    specs.findByProviderId(initial.providerId)!!.systemPrompt shouldBe request.systemPrompt
                }
            }

            When("사용자 틀에서 저장되지 않은 공통 변수를 쓰면") {
                val request = PromptFixture.updateRequest(userPromptTemplate = PromptFixture.userTemplate() + " {{common.brand}}")
                val action = suspend { update(request) }
                Then("요청을 거절하고 기존 설정이 남는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE.message) { action() }
                    specs.findByProviderId(initial.providerId)!!.shouldBeEqualUsingFields(initial)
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
                    specs.findByProviderId(initial.providerId)!!.variables shouldBe listOf(retained)
                }
            }

            When("기존 추가 변수의 순서를 바꾸면") {
                val reversed = initialVariables.reversed()
                val request =
                    PromptFixture.updateRequest(
                        variables = reversed.map { PromptFixture.variableRequest(name = it.name, value = it.value) },
                    )
                Then("변수가 이름순으로 반환된다") {
                    val response = update(request)
                    response.variables.map { it.name } shouldBe initialVariables.map { it.name }
                    specs.findByProviderId(initial.providerId)!!.variables shouldBe initialVariables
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
                    specs.findByProviderId(initial.providerId)!!.variables.map { it.name to it.value } shouldBe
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
                    val variable = specs.findByProviderId(initial.providerId)!!.variables.single()
                    variable.name shouldBe tone.name
                    variable.value shouldBe brand.value
                }
            }

            When("한 종류의 출력 필드 설명을 다른 순서로 두 번 저장하면") {
                val firstRequest = PromptFixture.updateRequest(outputFields = PromptFixture.outputFieldRequests().reversed())
                val secondRequest = PromptFixture.updateRequest()

                Then("마지막 설명만 현재 설정에 남고 각 이력과 다른 종류의 설명은 보존된다") {
                    val firstResponse = update(firstRequest)
                    update(secondRequest)
                    val firstFields = firstRequest.outputFields.sortedBy { it.field }.map { it.field to it.description }
                    val secondFields = secondRequest.outputFields.map { it.field to it.description }
                    firstResponse.outputFields.map { it.field to it.description } shouldBe firstFields
                    specs.findByProviderId(initial.providerId)!!.outputFields.map { it.field to it.description } shouldBe secondFields
                    val unchanged = unchangedSpecs()
                    unchanged.map { it.outputFields } shouldBe otherSpecs.map { it.outputFields }
                    outputFields
                        .findHistory(initial.providerId)
                        .drop(initialFieldHistory)
                        .chunked(8)
                        .map { snapshot -> snapshot.map { it.field to it.description } } shouldBe
                        listOf(firstFields, secondFields)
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
                            content = initial.systemPrompt,
                            updatedAt = RandomFixture.randomPastInstant(),
                        )
                }

                Then("가장 큰 ID를 가진 프롬프트 행을 갱신한다") {
                    update(request)
                    val snapshot = specs.findHistory(initial.providerId).drop(initialSpecHistory)
                    snapshot.single { it.type == PromptSpecType.SYSTEM }.id shouldBe newestId
                    specs.findByProviderId(initial.providerId)!!.systemPrompt shouldBe request.systemPrompt
                }
            }

            When("설정 교체에 성공하면") {
                val request = PromptFixture.updateRequest()
                Then("저장한 관리자, 시각과 내용을 여섯 테이블의 해당 행으로 기록한다") {
                    update(request)
                    val stored = specs.findByProviderId(initial.providerId)!!
                    val promptHistory = specs.findHistory(initial.providerId).drop(initialSpecHistory)
                    val variableHistory = variables.findHistory(initial.providerId).drop(initialVariableHistory)
                    val fieldHistory = outputFields.findHistory(initial.providerId).drop(initialFieldHistory)
                    promptHistory.associate { it.type to it.content } shouldBe
                        mapOf(PromptSpecType.SYSTEM to stored.systemPrompt, PromptSpecType.USER to stored.userPromptTemplate)
                    variableHistory.map { it.name to it.value } shouldBe stored.variables.map { it.name to it.value }
                    fieldHistory.map { it.field to it.description } shouldBe stored.outputFields.map { it.field to it.description }
                    promptHistory.map { it.id } shouldBe specs.findHistory(initial.providerId).take(initialSpecHistory).map { it.id }
                    (promptHistory.map { it.adminId } + variableHistory.map { it.adminId } + fieldHistory.map { it.adminId })
                        .toSet() shouldBe setOf(adminId)
                    (promptHistory.map { it.updatedAt } + variableHistory.map { it.updatedAt } + fieldHistory.map { it.updatedAt })
                        .toSet() shouldBe setOf(stored.updatedAt)
                }
            }

            When("같은 값으로 두 번 저장하면") {
                val request = PromptFixture.updateRequest()
                Then("저장한 값은 같고 프롬프트 타입마다 이력이 두 건씩 추가된다") {
                    update(request)
                    val first = specs.findByProviderId(initial.providerId)!!
                    update(request)
                    val second = specs.findByProviderId(initial.providerId)!!
                    second.shouldBeEqualUsingFields {
                        excludedProperties = listOf(PromptSpec::updatedAt)
                        first
                    }
                    specs.findHistory(initial.providerId).groupBy { it.type }.values.forEach { history ->
                        history.map { it.id }.distinct().size shouldBe 1
                        history.map { it.updatedAt } shouldBe listOf(initial.updatedAt, first.updatedAt, second.updatedAt)
                    }
                    variables.findHistory(initial.providerId).drop(initialVariableHistory).size shouldBe request.variables.size * 2
                    outputFields.findHistory(initial.providerId).drop(initialFieldHistory).size shouldBe request.outputFields.size * 2
                }
            }

            When("검증 오류로 거절되면") {
                val request = PromptFixture.updateRequest(systemPrompt = "")
                val action = suspend { update(request) }
                Then("설정과 이력을 변경하지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK.message) { action() }
                    specs.findByProviderId(initial.providerId)!!.shouldBeEqualUsingFields(initial)
                    specs.findHistory(initial.providerId).size shouldBe initialSpecHistory
                    variables.findHistory(initial.providerId).size shouldBe initialVariableHistory
                    outputFields.findHistory(initial.providerId).size shouldBe initialFieldHistory
                }
            }

            When("없는 제공자 ID로 저장하면") {
                val request = PromptFixture.updateRequest()
                val action =
                    suspend { service.updatePromptSpec(loginId = adminId, providerId = RandomFixture.randomId(), request = request) }
                Then("제공자를 찾을 수 없다는 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND.message) { action() }
                    specs.findHistory(initial.providerId).size shouldBe initialSpecHistory
                    variables.findHistory(initial.providerId).size shouldBe initialVariableHistory
                    outputFields.findHistory(initial.providerId).size shouldBe initialFieldHistory
                }
            }
        }

        Given("관리자와 새로 등록한 제공자") {
            var adminId = 0L
            var providerId = 0L
            val type = AiProviderType.entries.random()

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                providerId = providers.insert(AiFixture.createRandomValidAiProvider(type = type)).id!!
            }

            When("해당 제공자의 첫 설정을 저장하면") {
                val request = PromptFixture.updateRequest()

                Then("두 타입의 프롬프트를 삽입하고 제공자 ID로 조회할 수 있다") {
                    val response = service.updatePromptSpec(loginId = adminId, providerId = providerId, request = request)
                    response.providerId shouldBe providerId
                    val stored = specs.findByProviderId(providerId)!!
                    stored.type shouldBe type
                    stored.systemPrompt shouldBe request.systemPrompt
                    stored.userPromptTemplate shouldBe request.userPromptTemplate
                    response.updatedAt shouldBe stored.updatedAt
                    stored.variables.map { it.name to it.value } shouldBe request.variables.sortedBy { it.name }.map { it.name to it.value }
                    stored.outputFields.map { it.field to it.description } shouldBe request.outputFields.map { it.field to it.description }
                    specs.findHistory(providerId).map { it.type } shouldBe PromptSpecType.entries
                }
            }

            When("시스템 프롬프트가 빈 값으로 첫 저장을 요청하면") {
                val request = PromptFixture.updateRequest(systemPrompt = "")
                val action = suspend { service.updatePromptSpec(loginId = adminId, providerId = providerId, request = request) }
                Then("입력을 거절하고 제공자는 미설정 상태로 남는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK.message) { action() }
                    specs.findByProviderId(providerId) shouldBe null
                    specs.findHistory(providerId) shouldBe emptyList()
                    variables.findHistory(providerId) shouldBe emptyList()
                    outputFields.findHistory(providerId) shouldBe emptyList()
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            lateinit var initial: PromptSpec
            var historyBefore = 0
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = users.insert(UserFixture.createRandomValidUser()).id!!
                initial = PromptFixture.storeSpec(adminId = userId, type = AiProviderType.entries.random())
                historyBefore = specs.findHistory(initial.providerId).size
            }

            When("설정 변경을 요청하면") {
                val request = PromptFixture.updateRequest()
                val action: suspend (
                    Long,
                ) -> Unit = { id -> service.updatePromptSpec(loginId = id, providerId = initial.providerId, request = request) }
                Then("요청을 거절하고 설정과 이력은 그대로다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_REQUIRED.message) { action(userId) }
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_ADMIN_USER_NOT_FOUND.message,
                    ) { action(RandomFixture.randomId()) }
                    specs.findByProviderId(initial.providerId)!!.shouldBeEqualUsingFields(initial)
                    specs.findHistory(initial.providerId).size shouldBe historyBefore
                }
            }
        }

        Given("두 관리자와 미설정 제공자, 프롬프트에서 아직 쓰지 않는 공통 변수") {
            val tx = koinGet<TransactionRunner>()
            val updateCommon = koinGet<UpdateCommonPromptVariablesService>()
            val variable = PromptFixture.variable()
            var commonAdminId = 0L
            var specAdminId = 0L
            var providerId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            commonAdminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                            specAdminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                            providerId = providers.insert(AiFixture.createRandomValidAiProvider()).id!!
                            variables.replace(
                                providerId = null,
                                variables = listOf(variable),
                                updatedAt = RandomFixture.randomPastInstant(),
                                adminId = commonAdminId,
                            )
                        }
                    }.await()
            }

            afterTest { (testCase, _) ->
                if (testCase.type != TestType.Test) return@afterTest
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            PromptVariablesHistory.deleteWhere { adminId eq commonAdminId }
                            PromptVariablesHistory.deleteWhere { adminId eq specAdminId }
                            PromptSpecsHistory.deleteWhere { PromptSpecsHistory.providerId eq providerId }
                            PromptSpecOutputFieldsHistory.deleteWhere { PromptSpecOutputFieldsHistory.providerId eq providerId }
                            PromptVariables.deleteWhere { PromptVariables.providerId.isNull() }
                            PromptVariables.deleteWhere { PromptVariables.providerId eq providerId }
                            PromptSpecOutputFields.deleteWhere { PromptSpecOutputFields.providerId eq providerId }
                            PromptSpecs.deleteWhere { PromptSpecs.providerId eq providerId }
                            AiProviders.deleteWhere { id eq providerId }
                            users.deleteById(commonAdminId)
                            users.deleteById(specAdminId)
                        }
                    }.await()
            }

            When("공통 변수를 지우는 중 다른 관리자가 같은 변수를 참조하는 프롬프트를 저장하면") {
                val request = PromptFixture.updateRequest(systemPrompt = "{{common.${variable.name}}}")

                Then("저장이 직렬화되어 공통 변수 삭제가 끝난 뒤 첫 프롬프트 저장을 거절한다") {
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            runWhilePromptSpecLocked(
                                tx = tx,
                                holdLock = {
                                    updateCommon.updateCommonPromptVariables(
                                        loginId = commonAdminId,
                                        request = UpdateCommonPromptVariablesRequest(emptyList()),
                                    )
                                },
                                action = {
                                    shouldThrowWithMessage<BusinessException>(
                                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE.message,
                                    ) {
                                        service.updatePromptSpec(loginId = specAdminId, providerId = providerId, request = request)
                                    }
                                },
                            )

                            tx.readOnly {
                                val common = variables.findCommonQuery()
                                common.variables shouldBe emptyList()
                                val history = variables.findHistory(null)
                                history.map { it.value } shouldBe listOf(variable.value, variable.value)
                                common.updatedAt shouldBe history.last().updatedAt
                                history.last().adminId shouldBe commonAdminId
                                specs.findByProviderId(providerId) shouldBe null
                                specs.findHistory(providerId) shouldBe emptyList()
                                variables.findHistory(providerId) shouldBe emptyList()
                                outputFields.findHistory(providerId) shouldBe emptyList()
                            }
                        }.await()
                }
            }

            When("한 관리자가 제공자의 첫 저장을 커밋하기 전에 다른 관리자가 같은 제공자를 저장하면") {
                val first = PromptFixture.updateRequest()
                val second = PromptFixture.updateRequest()

                Then("두 요청이 순서대로 성공하고 각 프롬프트 타입은 같은 행을 갱신한다") {
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            runWhilePromptSpecLocked(
                                tx = tx,
                                holdLock = {
                                    service.updatePromptSpec(loginId = commonAdminId, providerId = providerId, request = first)
                                },
                                action = {
                                    service.updatePromptSpec(loginId = specAdminId, providerId = providerId, request = second)
                                },
                            )

                            tx.readOnly {
                                val stored = specs.findByProviderId(providerId)!!
                                stored.systemPrompt shouldBe second.systemPrompt
                                stored.userPromptTemplate shouldBe second.userPromptTemplate
                                stored.outputFields.size shouldBe second.outputFields.size
                                val snapshots = specs.findHistory(providerId).groupBy { it.type }
                                snapshots.keys shouldBe PromptSpecType.entries.toSet()
                                snapshots.values.forEach { rows ->
                                    rows.map { it.adminId } shouldBe listOf(commonAdminId, specAdminId)
                                    rows.map { it.id }.distinct().size shouldBe 1
                                }
                            }
                        }.await()
                }
            }

            When("한 관리자가 공통 변수를 사용하는 첫 프롬프트를 저장하는 중 다른 관리자가 변수를 삭제하면") {
                val request =
                    PromptFixture.updateRequest(
                        userPromptTemplate = "${PromptFixture.userTemplate()} {{common.${variable.name}}}",
                    )

                Then("프롬프트가 저장된 뒤 공통 변수 삭제를 거절한다") {
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            runWhilePromptSpecLocked(
                                tx = tx,
                                holdLock = {
                                    service.updatePromptSpec(loginId = specAdminId, providerId = providerId, request = request)
                                },
                                action = {
                                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE.message) {
                                        updateCommon.updateCommonPromptVariables(
                                            loginId = commonAdminId,
                                            request = UpdateCommonPromptVariablesRequest(emptyList()),
                                        )
                                    }
                                },
                            )

                            tx.readOnly {
                                variables.findCommonVariables() shouldBe listOf(variable)
                                variables.findHistory(null).single().value shouldBe variable.value
                                specs.findByProviderId(providerId)!!.userPromptTemplate shouldBe request.userPromptTemplate
                            }
                        }.await()
                }
            }
        }
    })
