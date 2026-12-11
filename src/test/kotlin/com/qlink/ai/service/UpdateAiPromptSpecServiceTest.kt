package com.qlink.ai.service

import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiPromptVariableInput
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.UpdateAiCommonPromptVariablesRequest
import com.qlink.ai.dto.UpdateAiPromptSpecRequest
import com.qlink.ai.repository.AiCommonPromptVariableChangeRepository
import com.qlink.ai.repository.AiCommonPromptVariablesRepository
import com.qlink.ai.repository.AiPromptSpecChangeRepository
import com.qlink.ai.repository.AiPromptSpecRepository
import com.qlink.ai.repository.table.AiCommonPromptVariableChanges
import com.qlink.ai.repository.table.AiPromptSpecChanges
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiPromptFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.support.runWhilePromptSpecLocked
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.equality.shouldBeEqualUsingFields
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere

class UpdateAiPromptSpecServiceTest :
    BaseServiceTest({
        val service = koinGet<UpdateAiPromptSpecService>()
        val specs = koinGet<AiPromptSpecRepository>()
        val commonVariables = koinGet<AiCommonPromptVariablesRepository>()
        val history = koinGet<AiPromptSpecChangeRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자, 세 제공자 종류의 설정과 공통 변수 language") {
            var adminId = 0L
            lateinit var initial: AiPromptSpec
            lateinit var otherSpecs: List<AiPromptSpec>
            lateinit var common: AiCommonPromptVariables
            val type = AiProviderType.entries.random()
            val initialVariables = List(2) { AiPromptFixture.variable() }

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                val seed = specs.findByType(type)!!
                initial =
                    specs.update(
                        seed.update(
                            systemPrompt = seed.systemPrompt,
                            userPromptTemplate = seed.userPromptTemplate,
                            variables = initialVariables.map { AiPromptVariableInput(name = it.name, value = it.value) },
                            outputFields = AiPromptFixture.outputFieldInputsFrom(seed.outputFields),
                            commonVariableNames = emptySet(),
                            now = RandomFixture.randomPastInstant(),
                        ),
                    )
                otherSpecs = specs.findAll().filterNot { it.id == initial.id }
                commonVariables.update(AiPromptFixture.commonVariables(variables = listOf(AiPromptFixture.variable(name = "language"))))
                common = commonVariables.find()!!
            }

            suspend fun update(request: UpdateAiPromptSpecRequest) =
                service.updatePromptSpec(loginId = adminId, id = initial.id, request = request)

            When("유효한 값으로 한 종류를 바꾸면") {
                val request = AiPromptFixture.updateRequest()
                Then("설정에 새 값과 수정 시각이 저장된다") {
                    val response = update(request)
                    val stored = specs.findById(initial.id)!!
                    stored.id shouldBe initial.id
                    stored.type shouldBe type
                    stored.systemPrompt shouldBe request.systemPrompt
                    stored.userPromptTemplate shouldBe request.userPromptTemplate
                    stored.variables.map { it.name to it.value } shouldBe request.variables.map { it.name to it.value }
                    stored.outputFields.map { it.field to it.description } shouldBe request.outputFields.map { it.field to it.description }
                    (stored.updatedAt > initial.updatedAt) shouldBe true
                    response.updatedAt shouldBe stored.updatedAt
                }
            }

            When("한 종류를 교체하면") {
                val request = AiPromptFixture.updateRequest()
                Then("다른 두 종류와 공통 변수는 그대로다") {
                    update(request)
                    val unchanged = specs.findAll().filterNot { it.id == initial.id }
                    unchanged.size shouldBe otherSpecs.size
                    unchanged.zip(otherSpecs).forEach { (actual, expected) -> actual.shouldBeEqualUsingFields(expected) }
                    commonVariables.find()!!.shouldBeEqualUsingFields(common)
                }
            }

            When("시스템 프롬프트에서 저장된 공통 변수를 쓰면") {
                val request = AiPromptFixture.updateRequest(systemPrompt = "{{common.language}}")
                Then("시스템 프롬프트가 저장된다") {
                    update(request)
                    specs.findById(initial.id)!!.systemPrompt shouldBe request.systemPrompt
                }
            }

            When("사용자 틀에서 저장되지 않은 공통 변수를 쓰면") {
                val request = AiPromptFixture.updateRequest(userPromptTemplate = AiPromptFixture.userTemplate() + " {{common.brand}}")
                val action = suspend { update(request) }
                Then("요청을 거절하고 기존 설정이 남는다") {
                    shouldThrow<BusinessException> { action() }.errorCode shouldBe ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE
                    specs.findById(initial.id)!!.shouldBeEqualUsingFields(initial)
                }
            }

            When("기존 추가 변수 하나를 제외하면") {
                val retained = initialVariables.first()
                val request =
                    AiPromptFixture.updateRequest(
                        variables = listOf(AiPromptFixture.variableRequest(name = retained.name, value = retained.value)),
                    )
                Then("제외한 변수가 사라진다") {
                    update(request)
                    specs.findById(initial.id)!!.variables shouldBe listOf(retained)
                }
            }

            When("기존 추가 변수의 순서를 바꾸면") {
                val reversed = initialVariables.reversed()
                val request =
                    AiPromptFixture.updateRequest(
                        variables = reversed.map { AiPromptFixture.variableRequest(name = it.name, value = it.value) },
                    )
                Then("변수가 요청 순서대로 저장된다") {
                    update(request)
                    specs.findById(initial.id)!!.variables shouldBe reversed
                }
            }

            When("등록되지 않은 종류의 설정 id로 저장하면") {
                val request = AiPromptFixture.updateRequest()
                Then("그 종류의 설정이 저장된다") {
                    update(request)
                    specs.findByType(type)!!.systemPrompt shouldBe request.systemPrompt
                }
            }

            When("한 종류의 출력 필드 설명을 다른 순서로 두 번 저장하면") {
                val firstRequest = AiPromptFixture.updateRequest(outputFields = AiPromptFixture.outputFieldRequests().reversed())
                val secondRequest = AiPromptFixture.updateRequest()

                Then("마지막 설명만 현재 설정에 남고 각 이력과 다른 종류의 설명은 보존된다") {
                    val firstResponse = update(firstRequest)
                    update(secondRequest)
                    val firstFields = firstRequest.outputFields.sortedBy { it.field }.map { it.field to it.description }
                    val secondFields = secondRequest.outputFields.map { it.field to it.description }
                    firstResponse.outputFields.map { it.field to it.description } shouldBe firstFields
                    specs.findById(initial.id)!!.outputFields.map { it.field to it.description } shouldBe secondFields
                    val unchanged = specs.findAll().filterNot { it.id == initial.id }
                    unchanged.map { it.outputFields } shouldBe otherSpecs.map { it.outputFields }
                    history.findAll().map { change -> change.outputFields.map { it.field to it.description } } shouldBe
                        listOf(firstFields, secondFields)
                }
            }

            When("설정 교체에 성공하면") {
                val request = AiPromptFixture.updateRequest()
                Then("관리자, 저장 시각, 종류와 전체 값을 이력으로 한 건 기록한다") {
                    update(request)
                    val stored = specs.findById(initial.id)!!
                    val snapshot = history.findAll().single()
                    snapshot.adminId shouldBe adminId
                    snapshot.changedAt shouldBe stored.updatedAt
                    snapshot.promptSpecId shouldBe stored.id
                    specs.findById(snapshot.promptSpecId)!!.type shouldBe stored.type
                    snapshot.systemPrompt shouldBe stored.systemPrompt
                    snapshot.userPromptTemplate shouldBe stored.userPromptTemplate
                    snapshot.variables shouldBe stored.variables
                    snapshot.outputFields shouldBe stored.outputFields
                }
            }

            When("같은 값으로 두 번 저장하면") {
                val request = AiPromptFixture.updateRequest()
                Then("저장한 값은 같고 이력은 두 건이다") {
                    update(request)
                    val first = specs.findById(initial.id)!!
                    update(request)
                    val second = specs.findById(initial.id)!!
                    second.shouldBeEqualUsingFields {
                        excludedProperties = listOf(AiPromptSpec::updatedAt)
                        first
                    }
                    history.findAll().map { it.changedAt } shouldBe listOf(first.updatedAt, second.updatedAt)
                }
            }

            When("검증 오류로 거절되면") {
                val request = AiPromptFixture.updateRequest(systemPrompt = "")
                val action = suspend { update(request) }
                Then("설정과 이력을 변경하지 않는다") {
                    shouldThrow<BusinessException> { action() }
                    specs.findById(initial.id)!!.shouldBeEqualUsingFields(initial)
                    history.findAll() shouldBe emptyList()
                }
            }

            When("없는 설정 id로 저장하면") {
                val request = AiPromptFixture.updateRequest()
                val action = suspend { service.updatePromptSpec(loginId = adminId, id = RandomFixture.randomId(), request = request) }
                Then("설정을 찾을 수 없다는 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND.message) { action() }
                    history.findAll() shouldBe emptyList()
                }
            }
        }

        Given("관리자가 아닌 사용자와 존재하지 않는 사용자") {
            var userId = 0L
            lateinit var initial: AiPromptSpec
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = users.insert(UserFixture.createRandomValidUser()).id!!
                initial = specs.findByType(AiProviderType.entries.random())!!
            }

            When("설정 변경을 요청하면") {
                val request = AiPromptFixture.updateRequest()
                val action: suspend (Long) -> Unit = { id -> service.updatePromptSpec(loginId = id, id = initial.id, request = request) }
                Then("요청을 거절하고 설정과 이력은 그대로다") {
                    listOf(userId, RandomFixture.randomId()).forEach { id -> shouldThrow<BusinessException> { action(id) } }
                    specs.findById(initial.id)!!.shouldBeEqualUsingFields(initial)
                    history.findAll() shouldBe emptyList()
                }
            }
        }

        Given("두 관리자와 프롬프트에서 아직 쓰지 않는 공통 변수") {
            val tx = koinGet<TransactionRunner>()
            val updateCommon = koinGet<UpdateAiCommonPromptVariablesService>()
            val commonHistory = koinGet<AiCommonPromptVariableChangeRepository>()
            val variable = AiPromptFixture.variable()
            var commonAdminId = 0L
            var specAdminId = 0L
            lateinit var originalCommon: AiCommonPromptVariables
            lateinit var originalSpec: AiPromptSpec

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            commonAdminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                            specAdminId = users.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                            originalCommon = commonVariables.find()!!
                            originalSpec = specs.findByType(AiProviderType.entries.random())!!
                            commonVariables.update(AiPromptFixture.commonVariables(variables = listOf(variable)))
                        }
                    }.await()
            }

            afterTest { (testCase, _) ->
                if (testCase.type != TestType.Test) return@afterTest
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            AiCommonPromptVariableChanges.deleteWhere { adminId eq commonAdminId }
                            AiPromptSpecChanges.deleteWhere { adminId eq specAdminId }
                            commonVariables.update(originalCommon)
                            specs.update(originalSpec)
                            users.deleteById(commonAdminId)
                            users.deleteById(specAdminId)
                        }
                    }.await()
            }

            When("공통 변수를 지우는 중 다른 관리자가 같은 변수를 참조하는 프롬프트를 저장하면") {
                val request = AiPromptFixture.updateRequest(systemPrompt = "{{common.${variable.name}}}")

                Then("프롬프트 저장은 삭제가 끝난 뒤 거절되고 공통 변수 이력만 남는다") {
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            runWhilePromptSpecLocked(
                                tx = tx,
                                holdLock = {
                                    updateCommon.updateCommonPromptVariables(
                                        loginId = commonAdminId,
                                        request = UpdateAiCommonPromptVariablesRequest(emptyList()),
                                    )
                                },
                                action = {
                                    shouldThrowWithMessage<BusinessException>(
                                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE.message,
                                    ) {
                                        service.updatePromptSpec(loginId = specAdminId, id = originalSpec.id, request = request)
                                    }
                                },
                            )

                            tx.readOnly {
                                val common = commonVariables.find()!!
                                common.variables shouldBe emptyList()
                                val removal = commonHistory.findAll().single()
                                removal.adminId shouldBe commonAdminId
                                removal.variables shouldBe emptyList()
                                removal.changedAt shouldBe common.updatedAt
                                specs.findById(originalSpec.id)!!.shouldBeEqualUsingFields(originalSpec)
                                history.findAll() shouldBe emptyList()
                            }
                        }.await()
                }
            }
        }
    })
