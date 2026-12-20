package com.arcalinki.ai.worker.service

import com.arcalinki.ai.client.AiClientReply
import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.domain.DailyUsage
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.dto.AiSummaryClientFailureKind
import com.arcalinki.ai.dto.AiSummaryClientRequest
import com.arcalinki.ai.dto.AiSummaryExecutionResult
import com.arcalinki.ai.dto.AiSummaryRequest
import com.arcalinki.ai.dto.UpdateCommonPromptVariablesRequest
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.ai.repository.table.AiJobFailures
import com.arcalinki.ai.repository.table.toAiJobFailureDomain
import com.arcalinki.ai.service.UpdateCommonPromptVariablesService
import com.arcalinki.ai.service.UpdateLinkAiSummaryService
import com.arcalinki.ai.service.UpdatePromptSpecService
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.FakeAiClient
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.GeminiSummaryFixture
import com.arcalinki.support.fixture.LegacyAiSummarySpec
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.copyForTestActive
import com.arcalinki.support.insertAiContext
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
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

        fun failures(jobId: Long) =
            AiJobFailures
                .selectAll()
                .where { AiJobFailures.aiJobId eq jobId }
                .orderBy(AiJobFailures.id)
                .map { it.toAiJobFailureDomain() }

        fun assertFailure(
            outcome: AiSummaryExecutionResult,
            detail: AiFailureDetail,
        ) {
            outcome
                .shouldBeInstanceOf<AiSummaryExecutionResult.Failed>()
                .reasonDetail shouldBe detail
        }

        Given("공용 키와 우선순위가 다른 활성 모델 두 개로 실행할 요약 작업") {
            lateinit var job: AiJob
            lateinit var firstModel: AvailableModel
            lateinit var nextModel: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                aiClient.reset()
                val userId =
                    userRepository
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
                val (key, model) =
                    insertAiContext(
                        userId = userId,
                        aiProviderRepository = aiProviderRepository,
                        availableModelRepository = modelRepository,
                        userProviderRepository = userProviderRepository,
                        role = Role.SUPER_ADMIN,
                    )
                firstModel = model
                nextModel =
                    modelRepository.insert(
                        AiFixture.createRandomAvailableModelOf(
                            providerId = key.providerId,
                            priority =
                                model.priority + 1,
                        ),
                    )
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = userId))
                job =
                    aiJobRepository.insert(
                        AiFixture.createPendingAiJobOf(
                            link = link,
                            userProviderId = key.id!!,
                            modelId = model.id!!,
                            startedAt = null,
                        ),
                    )
            }

            When("첫 모델이 요청 빈도 제한으로 실패하고 다음 모델이 성공하면") {
                Then("첫 모델의 실패 시도만 저장하고 다음 모델로 완료한다") {
                    aiClient.failureKindsByModel =
                        mapOf(firstModel.model to AiSummaryClientFailureKind.PROVIDER_RATE_LIMITED)
                    val outcome =
                        service
                            .proceed(job.id!!)
                            .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    completeService.complete(outcome.completion)

                    aiClient.requestedModels shouldBe listOf(firstModel.model, nextModel.model)
                    val failure = failures(job.id!!).single()
                    failure.id shouldNotBe null
                    failure.createdAt shouldNotBe null
                    failure.modelId shouldBe firstModel.id
                    failure.round shouldBe 1
                    failure.reasonDetail shouldBe AiFailureDetail.PROVIDER_RATE_LIMITED
                    val saved = aiJobRepository.findById(job.id!!)!!
                    saved.status shouldBe AiJobStatus.C
                    saved.reasonDetail shouldBe null
                }
            }

            When("두 모델이 제공자 서버 오류로 실패하면") {
                Then("다섯 바퀴의 모델별 실패를 남기고 마지막 오류를 반환한다") {
                    val models = listOf(firstModel, nextModel)
                    aiClient.failureKindsByModel =
                        models.associate { it.model to AiSummaryClientFailureKind.PROVIDER_SERVER_ERROR }

                    assertFailure(service.proceed(job.id!!), AiFailureDetail.PROVIDER_SERVER_ERROR)

                    aiClient.requestedModels shouldBe List(5) { models.map { it.model } }.flatten()
                    val recorded = failures(job.id!!)
                    recorded.map { it.modelId to it.round } shouldBe
                        (1..5).flatMap { round -> models.map { it.id to round } }
                    recorded
                        .map { it.reasonDetail }
                        .toSet() shouldBe setOf(AiFailureDetail.PROVIDER_SERVER_ERROR)
                }
            }

            When("첫 호출은 거절되고 그 뒤의 호출은 모두 제공자 서버 오류로 실패하면") {
                Then("처음과 마지막 시도의 사유를 각각 저장하고 마지막 사유로 실패한다") {
                    aiClient.answerSummary = {
                        val isFirstCall = aiClient.requestedModels.size == 1
                        val kind =
                            if (isFirstCall) {
                                AiSummaryClientFailureKind.REFUSED
                            } else {
                                AiSummaryClientFailureKind.PROVIDER_SERVER_ERROR
                            }
                        AiClientReply.Failure(kind)
                    }

                    assertFailure(service.proceed(job.id!!), AiFailureDetail.PROVIDER_SERVER_ERROR)

                    failures(job.id!!).map { it.reasonDetail } shouldBe
                        listOf(AiFailureDetail.REFUSED) + List(9) { AiFailureDetail.PROVIDER_SERVER_ERROR }
                }
            }

            mapOf(
                AiSummaryClientFailureKind.SOURCE_FETCH_FAILED to AiFailureDetail.SOURCE_FETCH_FAILED,
                AiSummaryClientFailureKind.PROVIDER_AUTH_FAILED to AiFailureDetail.PROVIDER_AUTH_FAILED,
                AiSummaryClientFailureKind.PROVIDER_PERMISSION_DENIED to AiFailureDetail.PROVIDER_PERMISSION_DENIED,
                AiSummaryClientFailureKind.PROVIDER_QUOTA_EXHAUSTED to AiFailureDetail.PROVIDER_QUOTA_EXHAUSTED,
                AiSummaryClientFailureKind.RESPONSE_LINK_MISMATCH to AiFailureDetail.RESPONSE_LINK_MISMATCH,
            ).forEach { (error, detail) ->
                When("첫 모델이 $error 오류를 반환하면") {
                    Then("다음 모델을 부르지 않고 첫 시도만 기록한다") {
                        aiClient.failureKindsByModel = mapOf(firstModel.model to error)

                        assertFailure(service.proceed(job.id!!), detail)

                        aiClient.requestedModels shouldBe listOf(firstModel.model)
                        val failure = failures(job.id!!).single()
                        failure.modelId shouldBe firstModel.id
                        failure.round shouldBe 1
                        failure.reasonDetail shouldBe detail
                    }
                }
            }

            When("두 모델의 요약 응답 모두 JSON 해석에 실패하면") {
                Then("응답 형식 오류로 분류해 기록하고 재시도한다") {
                    aiClient.answerSummary = {
                        AiClientReply.Success(
                            text = "{${RandomFixture.randomId()}",
                            usedTokens = RandomFixture.randomInt(1, 100),
                        )
                    }

                    assertFailure(service.proceed(job.id!!), AiFailureDetail.RESPONSE_MALFORMED)

                    failures(job.id!!).map { it.reasonDetail } shouldBe List(10) { AiFailureDetail.RESPONSE_MALFORMED }
                }
            }

            mapOf(
                "LOGIN_REQUIRED" to AiFailureDetail.SOURCE_LOGIN_REQUIRED,
                "BOT_BLOCKED" to AiFailureDetail.SOURCE_BOT_BLOCKED,
                "PAYWALL" to AiFailureDetail.SOURCE_PAYWALL,
                "UNAVAILABLE" to AiFailureDetail.SOURCE_FETCH_FAILED,
                "NOT_FOUND" to AiFailureDetail.SOURCE_NOT_FOUND,
                "UNSUPPORTED_CONTENT" to AiFailureDetail.SOURCE_UNSUPPORTED_TYPE,
            ).forEach { (sourceAccess, detail) ->
                When("첫 모델이 원문 접근 상태 $sourceAccess 를 반환하면") {
                    Then("접근 실패를 기록하고 다음 모델을 호출하지 않는다") {
                        val fixture = GeminiSummaryFixture(sourceAccess)
                        aiClient.answerSummary =
                            { AiClientReply.Success(text = fixture.summaryJson, usedTokens = fixture.usedTokens) }

                        assertFailure(service.proceed(job.id!!), detail)

                        aiClient.requestedModels shouldBe listOf(firstModel.model)
                        val failure = failures(job.id!!).single()
                        failure.modelId shouldBe firstModel.id
                        failure.round shouldBe 1
                        failure.reasonDetail shouldBe detail
                    }
                }
            }

            listOf("OK", null).forEach { sourceAccess ->
                When("첫 모델이 원문 접근 상태 ${sourceAccess ?: "없음"}을 반환하면") {
                    Then("요약을 반환하고 실패를 기록하지 않는다") {
                        val fixture = GeminiSummaryFixture(sourceAccess)
                        aiClient.answerSummary =
                            { AiClientReply.Success(text = fixture.summaryJson, usedTokens = fixture.usedTokens) }

                        service
                            .proceed(job.id!!)
                            .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

                        aiClient.requestedModels shouldBe listOf(firstModel.model)
                        failures(job.id!!) shouldBe emptyList()
                    }
                }
            }

            When("첫 모델이 모르는 원문 접근 상태를 반환하면") {
                Then("응답 형식 오류를 기록하고 다음 모델의 응답을 사용한다") {
                    val fixture =
                        GeminiSummaryFixture(
                            RandomFixture
                                .randomId()
                                .toString(),
                        )
                    aiClient.answerSummary = { request ->
                        if (request.model == firstModel.model) {
                            AiClientReply.Success(text = fixture.summaryJson, usedTokens = fixture.usedTokens)
                        } else {
                            null
                        }
                    }

                    service
                        .proceed(job.id!!)
                        .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

                    aiClient.requestedModels shouldBe listOf(firstModel.model, nextModel.model)
                    failures(job.id!!)
                        .single()
                        .reasonDetail shouldBe AiFailureDetail.RESPONSE_MALFORMED
                }
            }

            When("첫 호출은 거절되고 그 뒤에 시간 초과가 계속 발생하면") {
                Then("마지막 시도를 제공자 시간 초과로 분류한다") {
                    aiClient.answerSummary = {
                        val kind =
                            if (aiClient.requestedModels.size ==
                                1
                            ) {
                                AiSummaryClientFailureKind.REFUSED
                            } else {
                                AiSummaryClientFailureKind.PROVIDER_TIMEOUT
                            }
                        AiClientReply.Failure(kind)
                    }

                    assertFailure(service.proceed(job.id!!), AiFailureDetail.PROVIDER_TIMEOUT)

                    failures(job.id!!).map { it.reasonDetail } shouldBe
                        listOf(AiFailureDetail.REFUSED) + List(9) { AiFailureDetail.PROVIDER_TIMEOUT }
                }
            }

            When("첫 모델이 다른 링크의 요약을 반환하면") {
                Then("링크 불일치를 첫 시도에 기록하고 다른 모델을 부르지 않는다") {
                    val savedLink = linkRepository.findById(job.linkId)!!
                    val otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = savedLink.ownerId))
                    aiClient.linkId = otherLink.id

                    assertFailure(service.proceed(job.id!!), AiFailureDetail.RESPONSE_LINK_MISMATCH)

                    aiClient.requestedModels shouldBe listOf(firstModel.model)
                    val failure = failures(job.id!!).single()
                    failure.modelId shouldBe firstModel.id
                    failure.round shouldBe 1
                    failure.reasonDetail shouldBe AiFailureDetail.RESPONSE_LINK_MISMATCH
                }
            }

            When("선택된 두 모델 중 첫 모델만 하루 사용 한도에 도달하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    dailyUsageRepository.insert(
                        AiFixture.createDailyUsageOf(
                            userProviderId = job.userProviderId,
                            modelId = firstModel.id!!,
                            usageDate = LocalDate.now(ZoneOffset.UTC),
                            requests = firstModel.rpdLimit!!,
                        ),
                    )
                    dailyUsageRepository.insert(
                        AiFixture.createDailyUsageOf(
                            userProviderId = job.userProviderId,
                            modelId = nextModel.id!!,
                            usageDate = LocalDate.now(ZoneOffset.UTC),
                            requests = 0,
                        ),
                    )
                    aiClient.linkId = job.linkId
                }

                Then("한도가 남은 모델이 대상 링크의 요약을 완료하고 실패 시도를 남기지 않는다") {
                    val result =
                        service
                            .proceed(job.id!!)
                            .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    completeService.complete(result.completion)

                    aiClient.requestedModels shouldBe listOf(nextModel.model)
                    val saved = aiJobRepository.findById(job.id!!)!!
                    saved.responseModelId shouldBe nextModel.id
                    saved.status shouldBe AiJobStatus.C
                    failures(job.id!!) shouldBe emptyList()
                }
            }

            When("활성 모델이 모두 하루 사용 한도에 도달하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    listOf(firstModel, nextModel).forEach { model ->
                        dailyUsageRepository.insert(
                            AiFixture.createDailyUsageOf(
                                userProviderId = job.userProviderId,
                                modelId = model.id!!,
                                usageDate = LocalDate.now(ZoneOffset.UTC),
                                requests = model.rpdLimit!!,
                            ),
                        )
                    }
                }

                Then("호출하기 전에 하루 한도로 실패한다") {
                    assertFailure(service.proceed(job.id!!), AiFailureDetail.APP_DAILY_LIMIT_REACHED)
                    aiClient.requestedModels shouldBe emptyList()
                    failures(job.id!!) shouldBe emptyList()
                }
            }

            When("공용 키 제공자의 모든 모델이 비활성이면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    listOf(firstModel, nextModel).forEach { model ->
                        modelRepository.update(model.copyForTestActive(isActive = false))
                    }
                }

                Then("호출하기 전에 모델 비활성으로 실패한다") {
                    assertFailure(service.proceed(job.id!!), AiFailureDetail.MODEL_INACTIVE)
                    aiClient.requestedModels shouldBe emptyList()
                    failures(job.id!!) shouldBe emptyList()
                }
            }
        }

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
                userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                adminId =
                    userRepository
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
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

                    service
                        .proceed(jobId)
                        .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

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
                    service
                        .proceed(firstJob)
                        .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val nextJob = requestJob()
                    val queuedPrompt =
                        aiJobRepository
                            .findById(nextJob)!!
                            .prompt
                    val updatedPrefix = RandomFixture.randomSentenceWithMax(50)
                    val updatedCommon = PromptFixture.variableRequest(name = common.name)

                    updateCommonVariables.updateCommonPromptVariables(
                        loginId = adminId,
                        request = UpdateCommonPromptVariablesRequest(variables = listOf(updatedCommon)),
                    )
                    val updatedSchema = saveSpec(prefix = updatedPrefix, folderId = fixedFolder.id!!)
                    service
                        .proceed(nextJob)
                        .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val updatedJob = requestJob()
                    service
                        .proceed(updatedJob)
                        .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

                    requests.map { it.systemPrompt } shouldBe
                        listOf(
                            "$systemPrefix ${extra.value} ${common.value}",
                            "$systemPrefix ${extra.value} ${common.value}",
                            "$updatedPrefix ${extra.value} ${updatedCommon.value}",
                        )
                    requests.map { it.outputSchema } shouldBe listOf(outputSchema, outputSchema, updatedSchema)
                    requests[1].prompt shouldBe queuedPrompt
                    aiJobRepository
                        .findById(nextJob)!!
                        .prompt shouldBe queuedPrompt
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

                    service
                        .proceed(jobId)
                        .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()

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
                        val result =
                            service
                                .proceed(job.id!!)
                                .shouldBeInstanceOf<AiSummaryExecutionResult.Failed>()
                        result.reasonDetail shouldBe AiFailureDetail.APP_CONFIG_MISSING
                    }
                    requests.size shouldBe 0
                }
            }

            When("사용자 지정 틀에 있는 폴더 ID와 요청의 고정 폴더 ID가 다르면") {
                Then("요청에 저장된 고정 폴더가 요약 결과에 적용된다") {
                    val jobId = requestJob()

                    val result =
                        service
                            .proceed(jobId)
                            .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val completion = result.completion
                    completion.candidateFolderId shouldBe fixedFolder.id
                    completeService.complete(completion)

                    val job = aiJobRepository.findById(jobId)!!
                    job.fixedFolderId shouldBe fixedFolder.id
                    job.systemPrompt shouldBe
                        requests
                            .single()
                            .systemPrompt
                    job.outputSchema shouldBe
                        requests
                            .single()
                            .outputSchema
                    linkRepository
                        .findById(result.linkId)!!
                        .folderId shouldBe fixedFolder.id
                }
            }

            When("대기 작업이 참조하는 고정 폴더를 삭제하면") {
                Then("작업의 고정 폴더 ID가 비워지고 사용 가능한 추천 폴더로 요약을 완료한다") {
                    val jobId = requestJob()
                    folderRepository.deleteById(fixedFolder.id!!)

                    val result =
                        service
                            .proceed(jobId)
                            .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    completeService.complete(result.completion)

                    val job = aiJobRepository.findById(jobId)!!
                    job.fixedFolderId shouldBe null
                    job.status shouldBe AiJobStatus.C
                    linkRepository
                        .findById(result.linkId)!!
                        .folderId shouldBe aiClient.folderId
                }
            }
        }

        Given("시스템 프롬프트와 출력 스키마가 없는 이전 작업") {
            lateinit var legacyJob: AiJob
            var providerId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                aiClient.reset()
                val userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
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
                        val adminId =
                            userRepository
                                .insert(UserFixture.createRandomValidSuperAdmin())
                                .id!!
                        promptSpecRepository.insert(
                            spec = PromptFixture.spec(providerId = providerId, type = type),
                            adminId = adminId,
                        )
                    }

                    Then("클라이언트를 호출하기 전에 프롬프트 설정 오류를 반환한다") {
                        val jobId = legacyJob.id!!
                        val result =
                            service
                                .proceed(jobId)
                                .shouldBeInstanceOf<AiSummaryExecutionResult.Failed>()

                        result.reasonDetail shouldBe AiFailureDetail.APP_CONFIG_MISSING
                        aiClient.requestedModels shouldBe emptyList()
                        aiJobRepository
                            .findById(jobId)!!
                            .startedAt shouldNotBe null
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
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                fixedFolderId =
                    folderRepository
                        .insert(FolderFixture.createFolderWith(ownerId = ownerId))
                        .id!!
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
                                    generateAction = false,
                                    folderId = folderId,
                                    foldersJson = "[]",
                                ),
                        ),
                    )
                }
                fixedJob = createLegacyJob(folderId = fixedFolderId)
                autoJob = createLegacyJob(folderId = null)
                val deletedFolderId =
                    folderRepository
                        .insert(FolderFixture.createFolderWith(ownerId = ownerId))
                        .id!!
                deletedFolderJob = createLegacyJob(folderId = deletedFolderId)
                folderRepository.deleteById(deletedFolderId)
            }

            When("고정 폴더 열을 추가하는 마이그레이션을 적용한 후 처리하면") {
                Then("대기 중이던 작업의 고정 폴더만 옮기고 요약 결과에 유지한다") {
                    val fixedJobId = fixedJob.id!!
                    val autoJobId = autoJob.id!!
                    val deletedFolderJobId = deletedFolderJob.id!!
                    val transaction = TransactionManager.current()
                    transaction.exec(
                        "CREATE TEMP TABLE folders ON COMMIT DROP AS SELECT * FROM folders WHERE id = $fixedFolderId",
                    )
                    transaction.exec("ALTER TABLE pg_temp.folders ADD PRIMARY KEY (id)")
                    transaction.exec(
                        "CREATE TEMP TABLE ai_jobs ON COMMIT DROP AS SELECT * FROM ai_jobs " +
                            "WHERE id IN ($fixedJobId, $autoJobId, $deletedFolderJobId)",
                    )
                    transaction.exec(
                        "ALTER TABLE pg_temp.ai_jobs DROP COLUMN fixed_folder_id, DROP COLUMN system_prompt, DROP COLUMN output_schema",
                    )
                    val migration =
                        javaClass
                            .getResource("/db/migration/V21__ai_job_fixed_folder.sql")!!
                            .readText()
                    migration
                        .split(';')
                        .map(String::trim)
                        .filter(String::isNotEmpty)
                        .forEach { transaction.exec(it) }

                    val result =
                        service
                            .proceed(fixedJobId)
                            .shouldBeInstanceOf<AiSummaryExecutionResult.Summarized>()
                    val completion = result.completion
                    completion.candidateFolderId shouldBe fixedFolderId
                    completeService.complete(completion)

                    val migratedJob = aiJobRepository.findById(fixedJobId)!!
                    migratedJob.fixedFolderId shouldBe fixedFolderId
                    migratedJob.prompt shouldBe fixedJob.prompt
                    migratedJob.systemPrompt shouldBe null
                    migratedJob.outputSchema shouldBe null
                    aiJobRepository
                        .findById(autoJobId)!!
                        .fixedFolderId shouldBe null
                    aiJobRepository
                        .findById(deletedFolderJobId)!!
                        .fixedFolderId shouldBe null
                    linkRepository
                        .findById(result.linkId)!!
                        .folderId shouldBe fixedFolderId
                }
            }
        }

        Given("요약 작업에서 요청한 모델의 당일 사용량") {
            var jobId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                aiClient.reset()
                val userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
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
                    request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = link.url,
                        ),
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
                    val outcome =
                        service
                            .proceed(jobId)
                            .shouldBeInstanceOf<AiSummaryExecutionResult.Failed>()

                    outcome.jobId shouldBe jobId
                    aiClient.requestedModels shouldBe emptyList()
                    val saved = aiJobRepository.findById(jobId)!!
                    saved.status shouldBe AiJobStatus.P
                    saved.startedAt shouldNotBe null
                }
            }
        }
    })
