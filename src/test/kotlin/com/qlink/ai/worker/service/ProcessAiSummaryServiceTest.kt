package com.qlink.ai.worker.service

import com.qlink.ai.domain.AiJob
import com.qlink.ai.domain.AiJobStatus
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.DailyUsage
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.dto.AiSummaryClientRequest
import com.qlink.ai.dto.AiSummaryExecutionResult
import com.qlink.ai.dto.AiSummaryRequest
import com.qlink.ai.dto.UpdateCommonPromptVariablesRequest
import com.qlink.ai.repository.AiJobRepository
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.AvailableModelRepository
import com.qlink.ai.repository.DailyUsageRepository
import com.qlink.ai.repository.PromptSpecOutputFieldRepository
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.ai.repository.UserProviderRepository
import com.qlink.ai.service.UpdateCommonPromptVariablesService
import com.qlink.ai.service.UpdateLinkAiSummaryService
import com.qlink.ai.service.UpdatePromptSpecService
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.folder.domain.Folder
import com.qlink.folder.repository.FolderRepository
import com.qlink.link.repository.LinkRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.FakeAiClient
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.LegacyAiSummarySpec
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.PromptFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.insertAiContext
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import java.time.LocalDate
import java.time.ZoneOffset

class ProcessAiSummaryServiceTest :
    BaseServiceTest({
        val service = koinGet<ProcessAiSummaryService>()
        val requestService = koinGet<UpdateLinkAiSummaryService>()
        val completeService = koinGet<CompleteAiSummaryService>()
        val updatePromptSpec = koinGet<UpdatePromptSpecService>()
        val updateCommonVariables = koinGet<UpdateCommonPromptVariablesService>()
        val commandChannel = koinGet<Channel<Long>>()
        val aiJobRepository = koinGet<AiJobRepository>()
        val promptSpecRepository = koinGet<PromptSpecRepository>()
        val promptSpecOutputFieldRepository = koinGet<PromptSpecOutputFieldRepository>()
        val aiProviderRepository = koinGet<AiProviderRepository>()
        val modelRepository = koinGet<AvailableModelRepository>()
        val userProviderRepository = koinGet<UserProviderRepository>()
        val dailyUsageRepository = koinGet<DailyUsageRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val userRepository = koinGet<UserRepository>()
        val aiClient = koinGet<FakeAiClient>()

        Given("유형별 시스템 프롬프트와 schema가 저장된 요약 작업") {
            var userId = 0L
            var adminId = 0L
            var providerId = 0L
            lateinit var request: AiSummaryRequest
            lateinit var fixedFolder: Folder
            val requests = mutableListOf<AiSummaryClientRequest>()
            val common = PromptFixture.variableRequest()
            val extra = PromptFixture.variableRequest()
            val systemPrefix = RandomFixture.randomSentenceWithMax(50)
            lateinit var outputSchema: String

            suspend fun saveSpec(
                prefix: String,
                folderId: Long,
            ): String {
                val template = "## Fixed Folder ID\n- $folderId\n" + PromptFixture.userTemplate()
                updatePromptSpec.updatePromptSpec(
                    loginId = adminId,
                    providerId = providerId,
                    request =
                        PromptFixture.updateRequest(
                            systemPrompt = "$prefix {{${extra.name}}} {{common.${common.name}}}",
                            userPromptTemplate = template,
                            variables = listOf(extra),
                        ),
                )
                val provider = aiProviderRepository.findById(providerId)!!
                val outputFields = promptSpecOutputFieldRepository.findByProviderId(providerId)
                return provider.renderOutputSchema(outputFields)
            }

            suspend fun requestJob(): Long {
                requestService.updateLinkAiSummary(loginId = userId, request = request)
                return withTimeout(1_000) { commandChannel.receive() }
            }

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                aiClient.reset()
                requests.clear()
                aiClient.beforeSummary = { requests.add(it) }
                userId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                adminId = userRepository.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                fixedFolder = folderRepository.insert(FolderFixture.createFolderWith(ownerId = userId))
                val suggestedFolder = folderRepository.insert(FolderFixture.createFolderWith(ownerId = userId))
                aiClient.folderId = suggestedFolder.id
                val (userProvider, model) =
                    insertAiContext(
                        userId = userId,
                        aiProviderRepository = aiProviderRepository,
                        availableModelRepository = modelRepository,
                        userProviderRepository = userProviderRepository,
                    )
                providerId = userProvider.providerId
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = userId))
                request =
                    AiSummaryRequest(
                        id = link.id!!,
                        userProviderId = userProvider.id!!,
                        modelId = model.id!!,
                        url = link.url,
                        folderId = fixedFolder.id!!,
                    )
                updateCommonVariables.updateCommonPromptVariables(
                    loginId = adminId,
                    request = UpdateCommonPromptVariablesRequest(variables = listOf(common)),
                )
                outputSchema = saveSpec(prefix = systemPrefix, folderId = suggestedFolder.id!!)
            }

            When("선택한 모델로 요약 작업을 처리하면") {
                Then("저장된 시스템 프롬프트에 추가·공통 변수를 채워 schema와 함께 클라이언트에 전달한다") {
                    val jobId = requestJob()

                    service.proceed(jobId).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

                    val sent = requests.single()
                    sent.providerType shouldBe AiProviderType.OPENAI
                    sent.systemPrompt shouldBe "$systemPrefix ${extra.value} ${common.value}"
                    sent.outputSchema shouldBe outputSchema
                    val job = aiJobRepository.findById(jobId)!!
                    sent.prompt shouldBe job.prompt
                    sent.systemPrompt shouldBe job.systemPrompt
                    sent.outputSchema shouldBe job.outputSchema
                    job.startedAt shouldNotBe null
                }
            }

            When("두 번째 작업이 대기 중일 때 시스템 프롬프트·schema·공통 변수 값을 다시 저장하면") {
                Then("대기 중이던 작업과 저장 뒤 생성한 작업은 각각 생성 당시의 설정을 보낸다") {
                    val firstJob = requestJob()
                    service.proceed(firstJob).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val nextJob = requestJob()
                    val queuedPrompt = aiJobRepository.findById(nextJob)!!.prompt
                    val updatedPrefix = RandomFixture.randomSentenceWithMax(50)
                    val updatedCommon = PromptFixture.variableRequest(name = common.name)

                    updateCommonVariables.updateCommonPromptVariables(
                        loginId = adminId,
                        request = UpdateCommonPromptVariablesRequest(variables = listOf(updatedCommon)),
                    )
                    val updatedSchema = saveSpec(prefix = updatedPrefix, folderId = fixedFolder.id!!)
                    service.proceed(nextJob).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val updatedJob = requestJob()
                    service.proceed(updatedJob).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

                    requests.map { it.systemPrompt } shouldBe
                        listOf(
                            "$systemPrefix ${extra.value} ${common.value}",
                            "$systemPrefix ${extra.value} ${common.value}",
                            "$updatedPrefix ${extra.value} ${updatedCommon.value}",
                        )
                    requests.map { it.outputSchema } shouldBe listOf(outputSchema, outputSchema, updatedSchema)
                    requests[1].prompt shouldBe queuedPrompt
                    aiJobRepository.findById(nextJob)!!.prompt shouldBe queuedPrompt
                }
            }

            When("시스템 프롬프트와 출력 스키마가 없는 이전 작업을 처리하면") {
                lateinit var legacyJob: AiJob

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    legacyJob =
                        aiJobRepository.insert(
                            AiJob(
                                linkId = request.id!!,
                                userProviderId = request.userProviderId,
                                requestModelId = request.modelId,
                                requestedUrl = request.url,
                                prompt = RandomFixture.randomSentenceWithMax(100),
                            ),
                        )
                }

                Then("사용자 프롬프트는 보존하고 현재 제공자 설정으로 만든 두 값을 보낸다") {
                    val jobId = legacyJob.id!!

                    service.proceed(jobId).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

                    val job = aiJobRepository.findById(jobId)!!
                    job.systemPrompt shouldBe null
                    job.outputSchema shouldBe null
                    val sent = requests.single()
                    sent.prompt shouldBe job.prompt
                    sent.systemPrompt shouldBe "$systemPrefix ${extra.value} ${common.value}"
                    sent.outputSchema shouldBe outputSchema
                }
            }

            When("시스템 프롬프트와 출력 스키마 중 하나만 저장된 작업을 처리하면") {
                lateinit var incompleteJobs: List<AiJob>

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    incompleteJobs =
                        listOf(systemPrefix to null, null to outputSchema).map { (systemPrompt, schema) ->
                            aiJobRepository.insert(
                                AiJob(
                                    linkId = request.id!!,
                                    userProviderId = request.userProviderId,
                                    requestModelId = request.modelId,
                                    requestedUrl = request.url,
                                    prompt = RandomFixture.randomSentenceWithMax(100),
                                    systemPrompt = systemPrompt,
                                    outputSchema = schema,
                                ),
                            )
                        }
                }

                Then("현재 설정으로 보충하지 않고 클라이언트 호출 전에 실패한다") {
                    incompleteJobs.forEach { job ->
                        val result = service.proceed(job.id!!).shouldBeInstanceOf<AiSummaryExecutionResult.Failed>()
                        result.error.shouldBeInstanceOf<BusinessException>().errorCode shouldBe ErrorCode.COMMON_INTERNAL_SERVER_ERROR
                    }
                    requests.size shouldBe 0
                }
            }

            When("사용자 지정 틀에 있는 폴더 ID와 요청의 고정 폴더 ID가 다르면") {
                Then("요청에 저장된 고정 폴더가 요약 결과에 적용된다") {
                    val jobId = requestJob()

                    val result = service.proceed(jobId).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val completion = result.completion.getOrThrow()
                    completion.candidateFolderId shouldBe fixedFolder.id
                    completeService.complete(completion)

                    val job = aiJobRepository.findById(jobId)!!
                    job.fixedFolderId shouldBe fixedFolder.id
                    job.systemPrompt shouldBe requests.single().systemPrompt
                    job.outputSchema shouldBe requests.single().outputSchema
                    linkRepository.findById(result.linkId)!!.folderId shouldBe fixedFolder.id
                }
            }

            When("대기 작업이 참조하는 고정 폴더를 삭제하면") {
                Then("작업의 고정 폴더 ID가 비워지고 사용 가능한 추천 폴더로 요약을 완료한다") {
                    val jobId = requestJob()
                    folderRepository.deleteById(fixedFolder.id!!)

                    val result = service.proceed(jobId).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    completeService.complete(result.completion.getOrThrow())

                    val job = aiJobRepository.findById(jobId)!!
                    job.fixedFolderId shouldBe null
                    job.status shouldBe AiJobStatus.C
                    linkRepository.findById(result.linkId)!!.folderId shouldBe aiClient.folderId
                }
            }
        }

        Given("시스템 프롬프트와 출력 스키마가 없는 이전 작업") {
            lateinit var legacyJob: AiJob
            var providerId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                aiClient.reset()
                val userId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                val (userProvider, model) =
                    insertAiContext(
                        userId = userId,
                        aiProviderRepository = aiProviderRepository,
                        availableModelRepository = modelRepository,
                        userProviderRepository = userProviderRepository,
                        withPromptSpec = false,
                    )
                providerId = userProvider.providerId
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = userId))
                legacyJob =
                    aiJobRepository.insert(
                        AiJob(
                            linkId = link.id!!,
                            userProviderId = userProvider.id!!,
                            requestModelId = model.id!!,
                            requestedUrl = link.url,
                            prompt = RandomFixture.randomSentenceWithMax(100),
                        ),
                    )
            }

            PromptSpecType.entries.forEach { type ->
                When("현재 제공자에게 $type 프롬프트만 저장된 상태로 작업을 처리하면") {
                    beforeTest {
                        if (it.type != TestType.Test) return@beforeTest
                        val adminId = userRepository.insert(UserFixture.createRandomValidSuperAdmin()).id!!
                        promptSpecRepository.insert(spec = PromptFixture.spec(providerId = providerId, type = type), adminId = adminId)
                    }

                    Then("클라이언트를 호출하기 전에 프롬프트 설정 오류를 반환한다") {
                        val jobId = legacyJob.id!!
                        val result = service.proceed(jobId).shouldBeInstanceOf<AiSummaryExecutionResult.Failed>()

                        result.error.shouldBeInstanceOf<BusinessException>().errorCode shouldBe ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED
                        aiClient.requestedModels shouldBe emptyList()
                        aiJobRepository.findById(jobId)!!.startedAt shouldNotBe null
                    }
                }
            }
        }

        Given("이전 프롬프트가 저장된 대기 작업") {
            lateinit var fixedJob: AiJob
            lateinit var autoJob: AiJob
            lateinit var deletedFolderJob: AiJob
            var fixedFolderId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                aiClient.reset()
                val ownerId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                fixedFolderId = folderRepository.insert(FolderFixture.createFolderWith(ownerId = ownerId)).id!!
                val (userProvider, model) =
                    insertAiContext(
                        userId = ownerId,
                        aiProviderRepository = aiProviderRepository,
                        availableModelRepository = modelRepository,
                        userProviderRepository = userProviderRepository,
                    )

                suspend fun createLegacyJob(folderId: Long?): AiJob {
                    val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId))
                    return aiJobRepository.insert(
                        AiJob(
                            linkId = link.id!!,
                            userProviderId = userProvider.id!!,
                            requestModelId = model.id!!,
                            requestedUrl = link.url,
                            prompt =
                                LegacyAiSummarySpec.userPrompt(
                                    linkId = link.id,
                                    url = link.url,
                                    title = RandomFixture.randomSentenceWithMax(40),
                                    generateTodo = false,
                                    folderId = folderId,
                                    foldersJson = "[]",
                                ),
                        ),
                    )
                }
                fixedJob = createLegacyJob(folderId = fixedFolderId)
                autoJob = createLegacyJob(folderId = null)
                val deletedFolderId = folderRepository.insert(FolderFixture.createFolderWith(ownerId = ownerId)).id!!
                deletedFolderJob = createLegacyJob(folderId = deletedFolderId)
                folderRepository.deleteById(deletedFolderId)
            }

            When("고정 폴더 열을 추가하는 마이그레이션을 적용한 후 처리하면") {
                Then("대기 중이던 작업의 고정 폴더만 옮기고 요약 결과에 유지한다") {
                    val fixedJobId = fixedJob.id!!
                    val autoJobId = autoJob.id!!
                    val deletedFolderJobId = deletedFolderJob.id!!
                    val transaction = TransactionManager.current()
                    transaction.exec("CREATE TEMP TABLE folders ON COMMIT DROP AS SELECT * FROM folders WHERE id = $fixedFolderId")
                    transaction.exec("ALTER TABLE pg_temp.folders ADD PRIMARY KEY (id)")
                    transaction.exec(
                        "CREATE TEMP TABLE ai_jobs ON COMMIT DROP AS SELECT * FROM ai_jobs " +
                            "WHERE id IN ($fixedJobId, $autoJobId, $deletedFolderJobId)",
                    )
                    transaction.exec(
                        "ALTER TABLE pg_temp.ai_jobs DROP COLUMN fixed_folder_id, DROP COLUMN system_prompt, DROP COLUMN output_schema",
                    )
                    val migration = javaClass.getResource("/db/migration/V21__ai_job_fixed_folder.sql")!!.readText()
                    migration
                        .split(';')
                        .map(String::trim)
                        .filter(String::isNotEmpty)
                        .forEach { transaction.exec(it) }

                    val result = service.proceed(fixedJobId).shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val completion = result.completion.getOrThrow()
                    completion.candidateFolderId shouldBe fixedFolderId
                    completeService.complete(completion)

                    val migratedJob = aiJobRepository.findById(fixedJobId)!!
                    migratedJob.fixedFolderId shouldBe fixedFolderId
                    migratedJob.prompt shouldBe fixedJob.prompt
                    migratedJob.systemPrompt shouldBe null
                    migratedJob.outputSchema shouldBe null
                    aiJobRepository.findById(autoJobId)!!.fixedFolderId shouldBe null
                    aiJobRepository.findById(deletedFolderJobId)!!.fixedFolderId shouldBe null
                    linkRepository.findById(result.linkId)!!.folderId shouldBe fixedFolderId
                }
            }
        }

        Given("요약 작업에서 요청한 모델의 당일 사용량") {
            var jobId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                aiClient.reset()
                val userId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = userId))
                val (userProvider, model) =
                    insertAiContext(
                        userId = userId,
                        aiProviderRepository = aiProviderRepository,
                        availableModelRepository = modelRepository,
                        userProviderRepository = userProviderRepository,
                    )
                requestService.updateLinkAiSummary(
                    loginId = userId,
                    request = AiSummaryRequest(id = link.id!!, userProviderId = userProvider.id!!, modelId = model.id!!, url = link.url),
                )
                jobId = withTimeout(1_000) { commandChannel.receive() }
                dailyUsageRepository.insert(
                    DailyUsage(
                        userProviderId = userProvider.id,
                        modelId = model.id,
                        usageDate = LocalDate.now(ZoneOffset.UTC),
                        requests = model.rpdLimit!!,
                    ),
                )
            }

            When("당일 요청 한도에 도달한 모델의 작업을 선점하면") {
                Then("외부 AI 호출 없이 실패 결과를 반환하고 선점 정보가 저장된다") {
                    val outcome = service.proceed(jobId).shouldBeInstanceOf<AiSummaryExecutionResult.Failed>()

                    outcome.jobId shouldBe jobId
                    aiClient.requestedModels shouldBe emptyList()
                    val saved = aiJobRepository.findById(jobId)!!
                    saved.status shouldBe AiJobStatus.P
                    saved.startedAt shouldNotBe null
                }
            }
        }
    })
