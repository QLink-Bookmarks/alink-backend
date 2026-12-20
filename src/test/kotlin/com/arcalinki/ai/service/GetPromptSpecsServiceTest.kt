package com.arcalinki.ai.service

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.OutputFieldType
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.domain.SummaryOutputField
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.table.AiProviders
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.LegacyAiSummarySpec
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
import io.kotest.matchers.shouldBe
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

class GetPromptSpecsServiceTest :
    BaseServiceTest({
        val service = koinGet<GetPromptSpecsService>()
        val providers = koinGet<AiProviderRepository>()
        val specs = koinGet<PromptSpecRepository>()
        val outputFields = koinGet<PromptSpecOutputFieldRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자와 등록된 제공자") {
            var adminId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                adminId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
            }

            When("세 종류가 모두 등록되어 있으면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    restoreSeedForRegisteredProviders(AiProviderType.entries)
                }

                Then("세 설정에 서버 변수와 출력 필드가 고정 순서로 표시된다") {
                    val responses =
                        service
                            .getPromptSpecs(adminId)
                            .promptSpecs
                    responses
                        .map { it.type }
                        .toSet() shouldBe
                        AiProviderType.entries
                            .toSet()
                    responses.forEach { response ->
                        val system =
                            specs.findByProviderIdAndType(
                                providerId = response.providerId,
                                type = PromptSpecType.SYSTEM,
                            )!!
                        val user =
                            specs.findByProviderIdAndType(
                                providerId = response.providerId,
                                type = PromptSpecType.USER,
                            )!!
                        response.systemPrompt shouldBe LegacyAiSummarySpec.systemInstruction
                        response.systemPrompt shouldBe system.content
                        response.userPromptTemplate shouldBe user.content
                        response.updatedAt shouldBe maxOf(system.updatedAt!!, user.updatedAt!!)
                        response.variables shouldBe emptyList()
                        response.serverVariables
                            .associate { it.name to it.description } shouldBe
                            mapOf(
                                "linkId" to "링크 ID",
                                "url" to "요약할 링크 주소",
                                "titleInstruction" to "제목 고정·자동에 따른 지시문",
                                "todoInstruction" to "액션 생성 여부에 따른 지시문",
                                "folderInstruction" to "폴더 고정·자동에 따른 지시문",
                                "titleSection" to "고정 제목 섹션(없으면 빈 글)",
                                "folderSection" to "고정 폴더 또는 폴더 목록 섹션",
                            )
                        response.serverVariables
                            .all { it.isRequired } shouldBe true
                        response.outputFields
                            .map { it.path } shouldBe
                            listOf(
                                "id",
                                "title",
                                "summary",
                                "folderId",
                                "tags",
                                "todos",
                                "todos[].title",
                                "todos[].reminderAt",
                                "sourceAccess",
                            )
                        response.outputFields
                            .map { it.field } shouldBe SummaryOutputField.entries
                        response.outputFields
                            .map { it.field to it.description } shouldBe
                            outputFields
                                .findByProviderId(response.providerId)
                                .map { it.field to it.description }
                    }
                }
            }

            When("세 종류의 초기 출력 필드를 조회하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    restoreSeedForRegisteredProviders(AiProviderType.entries)
                }

                Then("제공자별 타입과 schema를 반환하고 폴더와 알림 시각만 null을 허용한다") {
                    val responses =
                        service
                            .getPromptSpecs(adminId)
                            .promptSpecs
                    responses.size shouldBe 3
                    responses.forEach { response ->
                        val integerType =
                            if (response.type ==
                                AiProviderType.CLAUDE
                            ) {
                                OutputFieldType.INTEGER
                            } else {
                                OutputFieldType.NUMBER
                            }
                        response.outputFields
                            .map { it.type } shouldBe
                            listOf(
                                integerType,
                                OutputFieldType.STRING,
                                OutputFieldType.STRING,
                                integerType,
                                OutputFieldType.STRING_ARRAY,
                                OutputFieldType.OBJECT_ARRAY,
                                OutputFieldType.STRING,
                                OutputFieldType.STRING,
                                OutputFieldType.STRING,
                            )
                        response.outputFields
                            .filter { it.isNullable }
                            .map { it.field } shouldBe
                            listOf(SummaryOutputField.FOLDER_ID, SummaryOutputField.ACTION_REMINDER_AT)
                        val provider = providers.findById(response.providerId)!!
                        val fields = outputFields.findByProviderId(response.providerId)
                        val sourceAccess = fields.single { it.field == SummaryOutputField.SOURCE_ACCESS }
                        sourceAccess.description
                            .startsWith("access state of the URL contents.") shouldBe true
                        promptOutputFieldHistory(response.providerId) shouldBe emptyList()
                        provider.renderOutputSchema(fields - sourceAccess) shouldBe
                            PromptFixture
                                .legacyOutputSchema(response.type)
                                .toString()
                    }
                }
            }

            When("OpenAI와 Gemini만 등록되어 있으면") {
                val registeredTypes = listOf(AiProviderType.OPENAI, AiProviderType.GEMINI)
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    restoreSeedForRegisteredProviders(registeredTypes)
                }

                Then("등록된 두 제공자의 설정만 반환한다") {
                    service
                        .getPromptSpecs(adminId)
                        .promptSpecs
                        .map { it.type } shouldBe registeredTypes
                }
            }

            When("OpenAI와 Gemini를 시드한 뒤 Claude를 등록하면") {
                val registeredTypes = setOf(AiProviderType.OPENAI, AiProviderType.GEMINI)
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    restoreSeedForRegisteredProviders(registeredTypes)
                    providers.insert(AiFixture.createRandomValidAiProvider(type = AiProviderType.CLAUDE))
                }

                Then("마이그레이션 시점에 등록된 두 제공자만 초기 설정을 가진다") {
                    val responses =
                        service
                            .getPromptSpecs(adminId)
                            .promptSpecs
                    responses
                        .map { it.type }
                        .toSet() shouldBe
                        AiProviderType.entries
                            .toSet()
                    responses
                        .filter { it.updatedAt != null }
                        .map { it.type }
                        .toSet() shouldBe registeredTypes
                    val unconfigured = responses.single { it.type == AiProviderType.CLAUDE }
                    unconfigured.systemPrompt shouldBe ""
                    unconfigured.userPromptTemplate shouldBe ""
                    unconfigured.variables shouldBe emptyList()
                    unconfigured.outputFields
                        .map { it.field } shouldBe SummaryOutputField.entries
                    unconfigured.outputFields
                        .all {
                            it.description
                                .isEmpty()
                        } shouldBe true
                    unconfigured.outputFields
                        .first()
                        .type shouldBe OutputFieldType.INTEGER
                    unconfigured.outputFields
                        .filter { it.isNullable }
                        .map { it.field } shouldBe
                        listOf(SummaryOutputField.FOLDER_ID, SummaryOutputField.ACTION_REMINDER_AT)
                    PromptSpecType.entries.forEach {
                        specs.findByProviderIdAndType(providerId = unconfigured.providerId, type = it) shouldBe null
                    }
                }
            }

            When("등록된 제공자가 비활성이면") {
                val type =
                    AiProviderType.entries
                        .random()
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
                    service
                        .getPromptSpecs(adminId)
                        .promptSpecs shouldBe emptyList()
                }
            }

            When("프롬프트 타입마다 같은 제공자의 행이 여러 개면") {
                val updatedAt = RandomFixture.randomPastInstant()
                val saved = PromptFixture.updateRequest()
                var providerId = 0L
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    providerId =
                        PromptFixture
                            .storeSpec(
                                adminId = adminId,
                                type =
                                    AiProviderType.entries
                                        .random(),
                            ).id!!
                    PromptFixture.insertPromptRow(
                        providerId = providerId,
                        type = PromptSpecType.SYSTEM,
                        content = saved.systemPrompt,
                        updatedAt = updatedAt,
                    )
                    PromptFixture.insertPromptRow(
                        providerId = providerId,
                        type = PromptSpecType.USER,
                        content = saved.userPromptTemplate,
                        updatedAt = updatedAt,
                    )
                }

                Then("각 타입에서 ID가 가장 큰 행의 내용을 반환한다") {
                    val response =
                        service
                            .getPromptSpecs(adminId)
                            .promptSpecs
                            .single()
                    response.providerId shouldBe providerId
                    response.systemPrompt shouldBe saved.systemPrompt
                    response.userPromptTemplate shouldBe saved.userPromptTemplate
                    val system = specs.findByProviderIdAndType(providerId = providerId, type = PromptSpecType.SYSTEM)!!
                    val user = specs.findByProviderIdAndType(providerId = providerId, type = PromptSpecType.USER)!!
                    system.content shouldBe saved.systemPrompt
                    user.content shouldBe saved.userPromptTemplate
                    val fieldTimes =
                        outputFields
                            .findByProviderId(providerId)
                            .mapNotNull { it.updatedAt }
                    response.updatedAt shouldBe
                        (listOfNotNull(system.updatedAt, user.updatedAt) + fieldTimes).maxOrNull()
                }
            }

            When("같은 이름의 추가 변수와 같은 출력 필드가 중복되면") {
                val original = PromptFixture.variable()
                val replacement = PromptFixture.variable(name = original.name)
                val field = PromptFixture.outputField()
                var providerId = 0L
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    providerId =
                        PromptFixture
                            .storeSpec(
                                adminId = adminId,
                                type =
                                    AiProviderType.entries
                                        .random(),
                                variables = listOf(original),
                            ).id!!
                    koinGet<PromptVariableRepository>().insert(
                        variable =
                            PromptFixture.variable(
                                providerId = providerId,
                                name = replacement.name,
                                value = replacement.value,
                            ),
                        adminId = adminId,
                    )
                    outputFields.insert(
                        field =
                            PromptFixture.outputField(
                                providerId = providerId,
                                field = field.field,
                                description = field.description,
                            ),
                        adminId = adminId,
                    )
                }

                Then("각 키에서 ID가 가장 큰 행만 반환한다") {
                    val response =
                        service
                            .getPromptSpecs(adminId)
                            .promptSpecs
                            .single()
                    response.variables
                        .single()
                        .value shouldBe replacement.value
                    response.outputFields
                        .single { it.field == field.field }
                        .description shouldBe field.description
                    koinGet<PromptVariableRepository>()
                        .findByProviderId(providerId)
                        .single()
                        .value shouldBe
                        replacement.value
                    outputFields
                        .findByProviderId(providerId)
                        .single { it.field == field.field }
                        .description shouldBe
                        field.description
                }
            }

            When("설정을 저장한 제공자가 삭제되면") {
                var providerId = 0L
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    providerId =
                        PromptFixture
                            .storeSpec(
                                adminId = adminId,
                                type =
                                    AiProviderType.entries
                                        .random(),
                                variables = listOf(PromptFixture.variable()),
                            ).id!!
                }

                Then("설정 행은 함께 삭제되고 이력은 남는다") {
                    AiProviders.deleteWhere { id eq providerId }
                    service
                        .getPromptSpecs(adminId)
                        .promptSpecs shouldBe emptyList()
                    specs.findCurrent() shouldBe emptyList()
                    koinGet<PromptVariableRepository>().findByProviderId(providerId) shouldBe emptyList()
                    outputFields.findByProviderId(providerId) shouldBe emptyList()
                    promptSpecHistory(providerId).size shouldBe PromptSpecType.entries.size
                    promptVariableHistory(providerId).size shouldBe 1
                    promptOutputFieldHistory(providerId).size shouldBe SummaryOutputField.entries.size
                }
            }
        }

        Given("제공자 설정과 공통 변수가 저장된 로컬 데이터베이스") {
            var providerId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val adminId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
                providerId =
                    PromptFixture
                        .storeSpec(
                            adminId = adminId,
                            type = AiProviderType.CLAUDE,
                            variables = listOf(PromptFixture.variable()),
                        ).id!!
                val updatedAt = RandomFixture.randomPastInstant()
                koinGet<PromptVariableRepository>().insert(
                    variable = PromptFixture.variable(updatedAt = updatedAt),
                    adminId = adminId,
                )
            }

            When("로컬 마이그레이션 후 데이터 스크립트를 실행하면") {
                Then("기존 프롬프트와 이력을 비우고 스크립트가 등록한 제공자에 초기값을 넣는다") {
                    executeSqlResource("/db/data/afterMigrate.sql")
                    val responses =
                        service
                            .getPromptSpecs(1L)
                            .promptSpecs
                    responses
                        .map { it.type }
                        .toSet() shouldBe setOf(AiProviderType.GEMINI, AiProviderType.OPENAI)
                    val variables = koinGet<PromptVariableRepository>()
                    (responses.map { it.providerId } + providerId).distinct().forEach { id ->
                        promptSpecHistory(id) shouldBe emptyList()
                        promptVariableHistory(id) shouldBe emptyList()
                        promptOutputFieldHistory(id) shouldBe emptyList()
                    }
                    variables.findCommonVariables() shouldBe emptyList()
                    promptVariableHistory(null) shouldBe emptyList()
                    responses.forEach { response ->
                        response.systemPrompt shouldBe LegacyAiSummarySpec.systemInstruction
                        response.userPromptTemplate
                            .contains("{{url}}") shouldBe true
                        response.variables shouldBe emptyList()
                        val provider = providers.findById(response.providerId)!!
                        provider.renderOutputSchema(outputFields.findByProviderId(response.providerId)) shouldBe
                            PromptFixture
                                .legacyOutputSchema(response.type)
                                .toString()
                    }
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

            When("설정 목록을 요청하면") {
                val get: suspend (Long) -> Unit = { id -> service.getPromptSpecs(id) }

                Then("각 요청을 거절한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_ADMIN_REQUIRED.message) { get(userId) }
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_ADMIN_USER_NOT_FOUND.message,
                    ) { get(RandomFixture.randomId()) }
                }
            }
        }
    })

private suspend fun restoreSeedForRegisteredProviders(types: Collection<AiProviderType>) {
    val providers = koinGet<AiProviderRepository>()
    types.forEach { providers.insert(AiFixture.createRandomValidAiProvider(type = it)) }
    val transaction = TransactionManager.current()
    transaction.exec(
        "DROP TABLE prompt_specs, prompt_variables, prompt_spec_output_fields, " +
            "prompt_specs_history, prompt_variables_history, prompt_spec_output_fields_history",
    )
    executeSqlResource("/db/migration/V20__prompt_specs.sql")
    executeSqlResource(
        path = "/db/migration/V22__home_sections.sql",
        sectionHeading = "-- 출력 필드 SOURCE_ACCESS 설명 (#289)",
    )
}

private fun executeSqlResource(
    path: String,
    sectionHeading: String? = null,
) {
    val sql =
        GetPromptSpecsServiceTest::class.java
            .getResource(path)!!
            .readText()
    val section =
        sectionHeading?.let {
            sql
                .substringAfter("$it\n", "")
                .substringBefore("\n-- ")
        } ?: sql
    val transaction = TransactionManager.current()
    section
        .lineSequence()
        .filterNot { it.startsWith("--") }
        .joinToString("\n")
        .split(';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .forEach { transaction.exec(it) }
}
