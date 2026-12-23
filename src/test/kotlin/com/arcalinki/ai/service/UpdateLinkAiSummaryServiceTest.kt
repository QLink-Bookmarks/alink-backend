package com.arcalinki.ai.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.domain.SummaryOutputField
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.dto.AiSummaryActionRequest
import com.arcalinki.ai.dto.AiSummaryRequest
import com.arcalinki.ai.dto.UpdateCommonPromptVariablesRequest
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.ai.repository.table.AiProviders
import com.arcalinki.ai.repository.table.PromptSpecOutputFields
import com.arcalinki.ai.repository.table.PromptSpecs
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.dto.CreateLinkActionRequest
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.service.CreateLinkService
import com.arcalinki.link.service.GetLinkDetailService
import com.arcalinki.link.worker.LinkPreviewFillSignal
import com.arcalinki.linkcontent.domain.ContentPriority
import com.arcalinki.linkcontent.domain.ContentStatus
import com.arcalinki.linkcontent.domain.LinkContent
import com.arcalinki.linkcontent.repository.LinkContentRepository
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.drainLinkIds
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LegacyAiSummarySpec
import com.arcalinki.support.fixture.LinkContentFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.withPublication
import com.arcalinki.support.getMemberLinkDetail
import com.arcalinki.support.insertAiContext
import com.arcalinki.support.koinGet
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import java.net.URI
import kotlin.time.Clock

class UpdateLinkAiSummaryServiceTest :
    BaseServiceTest({
        val service = koinGet<UpdateLinkAiSummaryService>()
        val createLinkService = koinGet<CreateLinkService>()
        val urlResolver = koinGet<PreviewImageUrlResolver>()
        val userRepository = koinGet<UserRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val aiProviderRepository = koinGet<AiProviderRepository>()
        val availableModelRepository = koinGet<AvailableModelRepository>()
        val userProviderRepository = koinGet<UserProviderRepository>()
        val aiJobRepository = koinGet<AiJobRepository>()
        val promptSpecRepository = koinGet<PromptSpecRepository>()
        val promptSpecOutputFieldRepository = koinGet<PromptSpecOutputFieldRepository>()
        val updatePromptSpec = koinGet<UpdatePromptSpecService>()
        val updateCommonVariables = koinGet<UpdateCommonPromptVariablesService>()
        val commandChannel = koinGet<Channel<Long>>()
        val previewFillSignal = koinGet<LinkPreviewFillSignal>()
        val linkContentRepository = koinGet<LinkContentRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val tx = koinGet<TransactionRunner>()

        suspend fun insertAiContext(
            userId: Long,
            role: Role = Role.NORMAL,
            type: AiProviderType = AiProviderType.OPENAI,
            withPromptSpec: Boolean = true,
        ) = insertAiContext(
            userId = userId,
            aiProviderRepository = aiProviderRepository,
            availableModelRepository = availableModelRepository,
            userProviderRepository = userProviderRepository,
            role = role,
            type = type,
            withPromptSpec = withPromptSpec,
        )

        suspend fun <T> withCommittedAiUser(block: suspend (User, UserProvider, AvailableModel) -> T): T =
            CoroutineScope(Dispatchers.IO)
                .async {
                    val owner = tx.required { userRepository.insert(UserFixture.createRandomValidUser()) }
                    val (userProvider, model) = tx.required { insertAiContext(userId = owner.id!!) }
                    try {
                        block(owner, userProvider, model)
                    } finally {
                        tx.required {
                            userRepository.deleteById(owner.id!!)
                            PromptSpecOutputFields.deleteWhere { providerId eq userProvider.providerId }
                            PromptSpecs.deleteWhere { providerId eq userProvider.providerId }
                            AiProviders.deleteWhere { AiProviders.id eq userProvider.providerId }
                        }
                    }
                }.await()

        suspend fun committedLinkUrlsOf(ownerId: Long): List<String> =
            CoroutineScope(Dispatchers.IO)
                .async { tx.readOnly { linkRepository.findAllUrlsByOwnerId(ownerId) } }
                .await()

        AiProviderType.entries.forEach { type ->
            Given("$type 유형의 마이그레이션 기본 프롬프트") {
                lateinit var user: User
                lateinit var folder: Folder
                lateinit var userProvider: UserProvider
                lateinit var model: AvailableModel

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    user = userRepository.insert(UserFixture.createRandomValidUser())
                    folder = folderRepository.insert(FolderFixture.createFolderWith(ownerId = user.id!!))
                    val context = insertAiContext(userId = user.id!!, type = type, withPromptSpec = false)
                    userProvider = context.first
                    model = context.second
                    PromptFixture.migrateRegisteredProviders()
                }

                When("고정·자동 제목, 액션 생성·생략, 고정 폴더·폴더 목록을 조합해 작업을 만들면") {
                    Then("마이그레이션 설정을 읽어 조합별 작업에 세 입력을 저장한다") {
                        val userPrompt =
                            promptSpecRepository.findByProviderIdAndType(
                                providerId = userProvider.providerId,
                                type = PromptSpecType.USER,
                            )!!
                        userPrompt.content shouldBe LegacyAiSummarySpec.userPromptTemplate
                        val foldersJson =
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("id", JsonNull)
                                        put("title", "미분류")
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("id", folder.id)
                                        put("title", folder.name)
                                    },
                                )
                            }.toString()
                        val title = RandomFixture.randomSentenceWithMax(40)
                        for (fixedTitle in listOf(null, title)) {
                            for (generateAction in listOf(false, true)) {
                                for (folderId in listOf(null, folder.id!!)) {
                                    val request =
                                        AiSummaryRequest(
                                            userProviderId = userProvider.id!!,
                                            modelId = model.id!!,
                                            url = RandomFixture.randomUrl(),
                                            title = fixedTitle,
                                            generateAction = generateAction,
                                            folderId = folderId,
                                        )
                                    val response = service.updateLinkAiSummary(loginId = user.id!!, request = request)
                                    val jobId = withTimeout(1_000) { commandChannel.receive() }
                                    val job = aiJobRepository.findById(jobId)!!
                                    val pendingTitle = "AI 생성 대기 중 - ${URI(request.url).host}"
                                    linkRepository
                                        .findById(response.id)!!
                                        .title shouldBe (fixedTitle ?: pendingTitle)
                                    job.prompt shouldBe
                                        userPrompt.renderSummary(
                                            variables = emptyList(),
                                            commonVariables = emptyList(),
                                            linkId = response.id,
                                            url = request.url,
                                            fixedTitle = fixedTitle,
                                            generateAction = generateAction,
                                            fixedFolderId = folderId,
                                            foldersJson = foldersJson,
                                        )
                                    job.fixedFolderId shouldBe folderId
                                    job.systemPrompt shouldBe LegacyAiSummarySpec.systemInstruction
                                    job.outputSchema shouldBe
                                        PromptFixture
                                            .legacyOutputSchema(type)
                                            .toString()
                                }
                            }
                        }
                    }
                }
            }
        }

        Given("마이그레이션 이후 등록되어 프롬프트 설정이 없는 제공자") {
            lateinit var owner: User
            lateinit var link: Link
            lateinit var request: AiSummaryRequest
            var providerId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                owner = userRepository.insert(UserFixture.createRandomValidUser())
                val (userProvider, model) = insertAiContext(userId = owner.id!!, withPromptSpec = false)
                providerId = userProvider.providerId
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
                request =
                    AiSummaryRequest(
                        userProviderId = userProvider.id!!,
                        modelId = model.id!!,
                        url = RandomFixture.randomUrl(),
                    )
            }

            When("새 링크와 액션을 보내 요약을 요청하면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            loginId = owner.id!!,
                            request = request.copy(actions = listOf(AiFixture.createAiSummaryActionRequest())),
                        )
                    }

                Then("프롬프트 설정 오류가 반환되고 링크와 액션 및 작업이 생성되지 않는다") {
                    val urls = linkRepository.findAllUrlsByOwnerId(owner.id!!)
                    val pendingCount =
                        aiJobRepository
                            .findAllByStatus(AiJobStatus.P)
                            .size

                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED.message,
                    ) { update() }

                    linkRepository.findAllUrlsByOwnerId(owner.id!!) shouldBe urls
                    actionRepository
                        .findAllByOwnerId(owner.id!!)
                        .shouldBeEmpty()
                    aiJobRepository
                        .findAllByStatus(AiJobStatus.P)
                        .size shouldBe pendingCount
                }
            }

            When("기존 링크에 새 주소와 제목을 보내 요약을 요청하면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            loginId = owner.id!!,
                            request = request.copy(id = link.id!!, title = RandomFixture.randomSentenceWithMax(40)),
                        )
                    }

                Then("프롬프트 설정 오류가 반환되고 기존 링크가 그대로 남는다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED.message,
                    ) { update() }

                    val linkId = link.id!!
                    val stored = linkRepository.findById(linkId)!!
                    stored.url shouldBe link.url
                    stored.title shouldBe link.title
                    stored.status shouldBe link.status
                    aiJobRepository
                        .findAllByLinkId(linkId)
                        .shouldBeEmpty()
                }
            }

            PromptSpecType.entries.forEach { type ->
                When("$type 프롬프트만 저장된 제공자에게 요약을 요청하면") {
                    val update = suspend { service.updateLinkAiSummary(loginId = owner.id!!, request = request) }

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

                    Then("프롬프트 설정 오류가 반환되고 링크와 작업이 생성되지 않는다") {
                        val urls = linkRepository.findAllUrlsByOwnerId(owner.id!!)
                        val pendingCount =
                            aiJobRepository
                                .findAllByStatus(AiJobStatus.P)
                                .size

                        shouldThrowWithMessage<BusinessException>(
                            ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED.message,
                        ) { update() }

                        linkRepository.findAllUrlsByOwnerId(owner.id!!) shouldBe urls
                        aiJobRepository
                            .findAllByStatus(AiJobStatus.P)
                            .size shouldBe pendingCount
                    }
                }
            }

            When("관리자가 제공자 설정을 처음 저장한 뒤 요약을 요청하면") {
                val extra = PromptFixture.variableRequest()
                val spec =
                    PromptFixture.updateRequest(
                        userPromptTemplate = "{{${extra.name}}} ${PromptFixture.userTemplate()}",
                        variables = listOf(extra),
                    )

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val admin = userRepository.insert(UserFixture.createRandomValidSuperAdmin())
                    updatePromptSpec.updatePromptSpec(loginId = admin.id!!, providerId = providerId, request = spec)
                }

                Then("작업에 첫 설정의 프롬프트를 채워 저장한다") {
                    val response = service.updateLinkAiSummary(loginId = owner.id!!, request = request)
                    val jobId = withTimeout(1_000) { commandChannel.receive() }

                    val job =
                        aiJobRepository
                            .findAllByLinkId(response.id)
                            .single()
                    job.id shouldBe jobId
                    job.prompt
                        .startsWith("${extra.value} ") shouldBe true
                    job.systemPrompt shouldBe spec.systemPrompt
                    val provider = aiProviderRepository.findById(providerId)!!
                    val outputFields = promptSpecOutputFieldRepository.findByProviderId(providerId)
                    job.outputSchema shouldBe provider.renderOutputSchema(outputFields)
                }
            }
        }

        Given("관리자가 사용자 프롬프트 틀과 추가·공통 변수를 저장한 상태") {
            lateinit var request: AiSummaryRequest
            lateinit var owner: User
            lateinit var admin: User
            lateinit var folder: Folder
            var providerId = 0L
            val type = AiProviderType.GEMINI
            val extra = PromptFixture.variableRequest()
            val common = PromptFixture.variableRequest()
            val prefix = RandomFixture.randomSentenceWithMax(60)
            val systemPrefix = RandomFixture.randomSentenceWithMax(60)
            val systemPrompt = "$systemPrefix {{${extra.name}}} {{common.${common.name}}}"
            val outputFields = PromptFixture.outputFieldRequests()
            val template =
                "$prefix {{${extra.name}}} {{common.${common.name}}}\n" +
                    "{{url}}\n{{linkId}}\n{{folderInstruction}}\n{{todoInstruction}}\n{{titleInstruction}}\n{{folderSection}}\n{{titleSection}}"

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                owner = userRepository.insert(UserFixture.createRandomValidUser())
                admin = userRepository.insert(UserFixture.createRandomValidSuperAdmin())
                folder = folderRepository.insert(FolderFixture.createFolderWith(ownerId = owner.id!!, name = "{{url}}"))
                val (userProvider, model) = insertAiContext(userId = owner.id!!, type = type)
                providerId = userProvider.providerId
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
                request =
                    AiSummaryRequest(
                        id = link.id!!,
                        userProviderId = userProvider.id!!,
                        modelId = model.id!!,
                        url = link.url,
                        title = RandomFixture.randomSentenceWithMax(40),
                        generateAction = true,
                    )
                updateCommonVariables.updateCommonPromptVariables(
                    loginId = admin.id!!,
                    request = UpdateCommonPromptVariablesRequest(variables = listOf(common)),
                )
                updatePromptSpec.updatePromptSpec(
                    loginId = admin.id!!,
                    providerId = providerId,
                    request =
                        PromptFixture.updateRequest(
                            systemPrompt = systemPrompt,
                            userPromptTemplate = template,
                            variables = listOf(extra),
                            outputFields = outputFields,
                        ),
                )
            }

            When("사용자가 폴더 목록으로 요약 작업을 만들면") {
                Then("링크와 폴더 정보 및 추가·공통 변수를 사용한 프롬프트를 저장한다") {
                    service.updateLinkAiSummary(loginId = owner.id!!, request = request)
                    val jobId = withTimeout(1_000) { commandChannel.receive() }

                    val prompt =
                        aiJobRepository
                            .findById(jobId)!!
                            .prompt
                    prompt.startsWith(
                        "$prefix ${extra.value} ${common.value}\n${request.url}\n${request.id}\n",
                    ) shouldBe
                        true
                    prompt.contains("""[{"id":null,"title":"미분류"},{"id":${folder.id},"title":"{{url}}"}]""") shouldBe
                        true
                }
            }

            When("작업을 만든 뒤 관리자가 사용자 틀과 공통 변수 값을 다시 저장하면") {
                Then("이미 저장된 작업에는 기존 프롬프트가 남고 다음 작업에는 새 프롬프트가 저장된다") {
                    service.updateLinkAiSummary(loginId = owner.id!!, request = request)
                    val originalJobId = withTimeout(1_000) { commandChannel.receive() }
                    val originalPrompt =
                        aiJobRepository
                            .findById(originalJobId)!!
                            .prompt
                    val updatedPrefix = RandomFixture.randomSentenceWithMax(60)
                    val updatedCommon = PromptFixture.variableRequest(name = common.name)

                    updateCommonVariables.updateCommonPromptVariables(
                        loginId = admin.id!!,
                        request = UpdateCommonPromptVariablesRequest(variables = listOf(updatedCommon)),
                    )
                    updatePromptSpec.updatePromptSpec(
                        loginId = admin.id!!,
                        providerId = providerId,
                        request =
                            PromptFixture.updateRequest(
                                userPromptTemplate = updatedPrefix + template.removePrefix(prefix),
                                variables = listOf(extra),
                            ),
                    )
                    service.updateLinkAiSummary(loginId = owner.id!!, request = request)
                    val updatedJobId = withTimeout(1_000) { commandChannel.receive() }

                    aiJobRepository
                        .findById(originalJobId)!!
                        .prompt shouldBe originalPrompt
                    aiJobRepository
                        .findById(updatedJobId)!!
                        .prompt shouldBe
                        "$updatedPrefix ${extra.value} ${updatedCommon.value}\n" + originalPrompt.substringAfter('\n')
                }
            }

            When("시스템 프롬프트와 출력 필드를 저장한 설정으로 요약 작업을 만들면") {
                Then("시스템 프롬프트에 추가·공통 변수를 채우고 제공자 형식의 출력 스키마와 함께 저장한다") {
                    service.updateLinkAiSummary(loginId = owner.id!!, request = request)
                    val jobId = withTimeout(1_000) { commandChannel.receive() }

                    val job = aiJobRepository.findById(jobId)!!
                    job.systemPrompt shouldBe "$systemPrefix ${extra.value} ${common.value}"
                    val provider = aiProviderRepository.findById(providerId)!!
                    val outputFields = promptSpecOutputFieldRepository.findByProviderId(providerId)
                    job.outputSchema shouldBe provider.renderOutputSchema(outputFields)
                }
            }

            When("관리자가 제목 필드 설명을 바꾼 뒤 요약 작업을 만들면") {
                val description = RandomFixture.randomSentenceWithMax(60)

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    updatePromptSpec.updatePromptSpec(
                        loginId = admin.id!!,
                        providerId = providerId,
                        request =
                            PromptFixture.updateRequest(
                                systemPrompt = systemPrompt,
                                userPromptTemplate = template,
                                variables = listOf(extra),
                                outputFields =
                                    outputFields.map {
                                        if (it.field ==
                                            SummaryOutputField.TITLE
                                        ) {
                                            it.copy(description = description)
                                        } else {
                                            it
                                        }
                                    },
                            ),
                    )
                }

                Then("작업의 출력 스키마에 새 제목 설명이 들어간다") {
                    service.updateLinkAiSummary(loginId = owner.id!!, request = request)
                    val jobId = withTimeout(1_000) { commandChannel.receive() }

                    val job = aiJobRepository.findById(jobId)!!
                    val schema =
                        Json
                            .parseToJsonElement(job.outputSchema!!)
                            .jsonObject
                    val title =
                        schema
                            .getValue("properties")
                            .jsonObject
                            .getValue("title")
                            .jsonObject
                    title
                        .getValue("description")
                        .jsonPrimitive.content shouldBe description
                }
            }
        }

        Given("사유가 저장된 작업을 가리키는 실패 링크") {
            lateinit var link: Link
            lateinit var failedJob: AiJob
            lateinit var request: AiSummaryRequest
            lateinit var nextModel: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val (firstKey, firstModel) = insertAiContext(userId = ownerId)
                val (nextKey, model) = insertAiContext(userId = ownerId, type = AiProviderType.CLAUDE)
                nextModel = model
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, status = LinkStatus.F))
                failedJob =
                    aiJobRepository.insert(
                        AiFixture
                            .createPendingAiJobOf(
                                link = link,
                                userProviderId = firstKey.id!!,
                                modelId = firstModel.id!!,
                            ).fail(
                                completedAt =
                                    Clock.System
                                        .now(),
                                reasonDetail = AiFailureDetail.PROVIDER_RATE_LIMITED,
                            ),
                    )
                linkRepository.updateAiStatus(linkId = link.id!!, status = LinkStatus.F, lastAiJobId = failedJob.id!!)
                request =
                    AiSummaryRequest(id = link.id, userProviderId = nextKey.id!!, modelId = model.id!!, url = link.url)
            }

            When("다른 제공자의 모델로 다시 요청하면") {
                Then("새 작업이 링크에 반영되고 상세에 요청 모델이 보인다") {
                    service.updateLinkAiSummary(loginId = link.ownerId, request = request)
                    val jobId = withTimeout(1_000) { commandChannel.receive() }
                    val stored = linkRepository.findById(link.id!!)!!
                    val detail = koinGet<GetLinkDetailService>().getMemberLinkDetail(link.ownerId, link.id!!)

                    stored.status shouldBe LinkStatus.G
                    stored.lastAiJobId shouldBe jobId
                    aiJobRepository
                        .findById(jobId)!!
                        .reason shouldBe null
                    aiJobRepository
                        .findById(failedJob.id!!)!!
                        .reasonDetail shouldBe failedJob.reasonDetail
                    detail.workModel shouldBe nextModel.model
                    detail.aiFailure shouldBe null
                }
            }
        }

        Given("링크 AI 요약 요청 서비스 테스트") {
            lateinit var user: User
            lateinit var link: Link

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
            }

            When("기존 링크로 AI 요약 요청을") {
                Then("링크를 생성 중 상태로 바꾸고 작업을 만든다") {
                    val folder =
                        folderRepository.insert(
                            FolderFixture.createFolderWith(ownerId = user.id!!, name = "요청 사용자 폴더"),
                        )
                    val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                    val otherFolder =
                        folderRepository.insert(
                            FolderFixture.createFolderWith(ownerId = otherUser.id!!, name = "다른 사용자 폴더"),
                        )
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = link.url,
                            title = "요청 제목",
                            thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                            faviconUrl = LinkFixture.validPreviewUrlOf(urlResolver, kind = "favicon"),
                            isVideo = true,
                        )
                    val response = service.updateLinkAiSummary(user.id!!, request)
                    val jobId = withTimeout(1_000) { commandChannel.receive() }
                    val actualLink = linkRepository.findById(response.id)!!
                    val actualJob = aiJobRepository.findById(jobId)!!

                    response.id shouldBe link.id!!
                    actualLink.status shouldBe LinkStatus.G
                    actualLink.thumbnailUrl shouldBe request.thumbnailUrl
                    actualLink.faviconUrl shouldBe request.faviconUrl
                    actualLink.isVideo shouldBe request.isVideo
                    actualLink.lastAiJobId shouldBe actualJob.id
                    actualJob.linkId shouldBe link.id!!
                    actualJob.userProviderId shouldBe userProvider.id
                    actualJob.requestModelId shouldBe model.id
                    actualJob.requestedUrl shouldBe request.url
                    actualLink.title shouldBe request.title
                    actualJob.prompt
                        .contains("\"id\":null,\"title\":\"미분류\"") shouldBe true
                    actualJob.prompt
                        .contains("\"id\":${folder.id},\"title\":\"${folder.name}\"") shouldBe true
                    actualJob.prompt
                        .contains("\"id\":null,\"title\":\"${folder.name}\"") shouldBe false
                    actualJob.prompt
                        .contains("\"id\":${otherFolder.id},\"title\":\"${otherFolder.name}\"") shouldBe
                        false
                    actualJob.status shouldBe AiJobStatus.P
                }
            }

            When("이미 정리한 링크의 제목을 생략해 다시 요청하면") {
                lateinit var summarizedLink: Link
                lateinit var request: AiSummaryRequest

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    summarizedLink =
                        linkRepository.insert(
                            LinkFixture.createRandomLinkOf(ownerId = user.id!!, status = LinkStatus.A),
                        )
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    request =
                        AiSummaryRequest(
                            id = summarizedLink.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                }

                Then("요청 주소의 호스트로 대기 제목을 저장한다") {
                    val response = service.updateLinkAiSummary(user.id!!, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    val actual = linkRepository.findById(response.id)!!

                    actual.id shouldBe summarizedLink.id
                    actual.status shouldBe LinkStatus.G
                    actual.title shouldBe "AI 생성 대기 중 - ${URI(request.url).host}"
                    actual.summary shouldBe summarizedLink.summary
                }
            }

            When("기존 링크의 이미지 값을 생략해 AI 요약을 요청하면") {
                val imageLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                            thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                            faviconUrl = LinkFixture.validPreviewUrlOf(urlResolver, kind = "favicon"),
                            isVideo = true,
                        ),
                    )
                val (userProvider, model) = insertAiContext(userId = user.id!!)
                val request =
                    AiSummaryRequest(
                        id = imageLink.id!!,
                        userProviderId = userProvider.id!!,
                        modelId = model.id!!,
                        url = imageLink.url,
                    )
                service.updateLinkAiSummary(user.id!!, request)
                withTimeout(1_000) { commandChannel.receive() }

                Then("저장된 이미지 값은 null, 영상 여부는 false다") {
                    val actual = linkRepository.findById(imageLink.id!!)!!
                    actual.thumbnailUrl shouldBe null
                    actual.faviconUrl shouldBe null
                    actual.isVideo shouldBe false
                }
            }

            When("신규 링크로 AI 요약 요청을") {
                Then("대기 제목을 가진 링크와 작업을 만든다") {
                    val folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            folderId = folder.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                            thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                            faviconUrl = LinkFixture.validPreviewUrlOf(urlResolver, kind = "favicon"),
                            isVideo = true,
                        )
                    val response = service.updateLinkAiSummary(user.id!!, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    val actualLink = linkRepository.findById(response.id)!!
                    val actualJobs = aiJobRepository.findAllByLinkId(response.id)

                    actualLink.status shouldBe LinkStatus.G
                    actualLink.thumbnailUrl shouldBe request.thumbnailUrl
                    actualLink.faviconUrl shouldBe request.faviconUrl
                    actualLink.isVideo shouldBe request.isVideo
                    actualLink.title
                        .startsWith("AI 생성 대기 중 -") shouldBe true
                    actualLink.folderId shouldBe folder.id
                    actualJobs shouldHaveSize 1
                    actualLink.lastAiJobId shouldBe
                        actualJobs
                            .single()
                            .id
                    actualJobs
                        .single()
                        .fixedFolderId shouldBe folder.id
                    actualLink.memo shouldBe null
                    actionRepository
                        .findAllByLinkId(response.id)
                        .shouldBeEmpty()
                }
            }

            When("기본(SUPER_ADMIN) 제공자로 AI 요약 요청을") {
                Then("본인 제공자가 아니어도 작업을 만든다") {
                    val admin = userRepository.insert(UserFixture.createRandomValidUser())
                    val (defaultProvider, model) = insertAiContext(userId = admin.id!!, role = Role.SUPER_ADMIN)
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = defaultProvider.id!!,
                            modelId = model.id!!,
                            url = link.url,
                        )

                    val response = service.updateLinkAiSummary(user.id!!, request)
                    val jobId = withTimeout(1_000) { commandChannel.receive() }
                    val actualJob = aiJobRepository.findById(jobId)!!

                    response.id shouldBe link.id!!
                    actualJob.userProviderId shouldBe defaultProvider.id
                }
            }

            When("본인 것도 기본도 아닌 제공자로 AI 요약 요청을") {
                Then("권한 예외를 반환한다") {
                    val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                    val (otherProvider, model) = insertAiContext(userId = otherUser.id!!)
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = otherProvider.id!!,
                            modelId = model.id!!,
                            url = link.url,
                        )
                    val update = suspend { service.updateLinkAiSummary(user.id!!, request) }

                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_USER_PROVIDER_ACCESS_DENIED.message) {
                        update()
                    }
                }
            }

            When("로그인 사용자가 없으면") {
                Then("예외를 반환한다") {
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = link.url,
                        )
                    val update = suspend { service.updateLinkAiSummary(RandomFixture.randomId(), request) }

                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) {
                        update()
                    }
                }
            }

            When("링크가 없으면") {
                Then("예외를 반환한다") {
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            id = RandomFixture.randomId(),
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                    val update = suspend { service.updateLinkAiSummary(user.id!!, request) }

                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) {
                        update()
                    }
                }
            }

            When("사용자 제공자 설정이 없으면") {
                Then("예외를 반환한다") {
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = RandomFixture.randomId(),
                            modelId = RandomFixture.randomId(),
                            url = link.url,
                        )
                    val update = suspend { service.updateLinkAiSummary(user.id!!, request) }

                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_USER_PROVIDER_NOT_FOUND.message) {
                        update()
                    }
                }
            }

            When("새 링크로 요청하면") {
                Then("새 링크의 PENDING·INTERACTIVE 행이 있다") {
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                    val response = service.updateLinkAiSummary(user.id!!, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    val actual = linkContentRepository.findByLinkId(response.id)

                    actual shouldNotBe null
                    actual!!.status shouldBe ContentStatus.PENDING
                    actual.priority shouldBe ContentPriority.INTERACTIVE
                    actual.sourceUrl shouldBe request.url
                }
            }
        }

        Given("본문 행이 있는 기존 링크와 AI 제공자") {
            lateinit var user: User
            lateinit var link: Link
            lateinit var content: LinkContent

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                content =
                    LinkContentFixture.insertCollected(linkContentRepository, linkId = link.id!!, sourceUrl = link.url)
            }

            When("기존 링크를 다른 URL로 요청하면") {
                Then("행이 같은 id로 새 URL의 PENDING이 되고 본문·발췌가 비어 있다") {
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                    service.updateLinkAiSummary(user.id!!, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    val actual = linkContentRepository.findByLinkId(link.id!!)

                    actual shouldNotBe null
                    actual!!.id shouldBe content.id
                    actual.status shouldBe ContentStatus.PENDING
                    actual.sourceUrl shouldBe request.url
                    actual.page shouldBe null
                    actual.excerpt shouldBe null
                    actual.contentHash shouldBe null
                    actual.collectedAt shouldBe null
                }
            }

            When("기존 링크를 같은 URL로 요청하면") {
                Then("행이 그대로다") {
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = link.url,
                        )
                    service.updateLinkAiSummary(user.id!!, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    val actual = linkContentRepository.findByLinkId(link.id!!)

                    actual shouldNotBe null
                    actual!!.id shouldBe content.id
                    actual.status shouldBe ContentStatus.COLLECTED
                    actual.sourceUrl shouldBe link.url
                    actual.excerpt shouldBe content.excerpt
                    actual.nextAttemptAt shouldBe content.nextAttemptAt
                    actual.updatedAt shouldBe content.updatedAt
                }
            }
        }

        Given("가져오기 대기(BULK) 본문 행이 있는 기존 링크와 AI 제공자") {
            lateinit var user: User
            lateinit var link: Link

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                linkContentRepository.insertAll(
                    listOf(
                        LinkContentFixture.createPendingContentOf(
                            linkId = link.id!!,
                            sourceUrl = link.url,
                            priority = ContentPriority.BULK,
                        ),
                    ),
                )
            }

            When("기존 링크를 다른 URL로 요청하면") {
                Then("행이 새 URL의 INTERACTIVE가 된다") {
                    val (userProvider, model) = insertAiContext(userId = user.id!!)
                    val request =
                        AiSummaryRequest(
                            id = link.id!!,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                    service.updateLinkAiSummary(user.id!!, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    val actual = linkContentRepository.findByLinkId(link.id!!)

                    actual shouldNotBe null
                    actual!!.sourceUrl shouldBe request.url
                    actual.priority shouldBe ContentPriority.INTERACTIVE
                }
            }
        }

        Given("다른 사람이 소유한 링크") {
            lateinit var requester: User
            lateinit var otherLink: Link

            beforeTest {
                requester = userRepository.insert(UserFixture.createRandomValidUser())
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
            }

            When("AI 요약을 요청하면") {
                val requesterId = requester.id!!
                val linkId = otherLink.id!!
                val (userProvider, model) = insertAiContext(userId = requesterId)
                val request =
                    AiSummaryRequest(
                        id = linkId,
                        userProviderId = userProvider.id!!,
                        modelId = model.id!!,
                        url = otherLink.url,
                    )
                val update = suspend { service.updateLinkAiSummary(requesterId, request) }

                Then("링크 소유권 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_DIFFERENT_OWNER.message) { update() }
                }
            }
        }

        Given("메모·액션과 함께 새 링크를 요청하는 로그인 사용자") {
            lateinit var user: User
            lateinit var userProvider: UserProvider
            lateinit var model: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                user = userRepository.insert(UserFixture.createRandomValidUser())
                val context = insertAiContext(userId = user.id!!)
                userProvider = context.first
                model = context.second
            }

            fun newLinkRequest(
                memo: String? = null,
                actions: List<AiSummaryActionRequest>? = null,
                url: String = RandomFixture.randomUrl(),
                folderId: Long? = null,
                userProviderId: Long = userProvider.id!!,
                modelId: Long = model.id!!,
            ): AiSummaryRequest =
                AiSummaryRequest(
                    folderId = folderId,
                    userProviderId = userProviderId,
                    modelId = modelId,
                    url = url,
                    memo = memo,
                    actions = actions,
                )

            suspend fun requestAndDrain(request: AiSummaryRequest): Long {
                val response = service.updateLinkAiSummary(user.id!!, request)
                withTimeout(1_000) { commandChannel.receive() }
                return response.id
            }

            When("actions를 null로 보내면") {
                Then("액션 없이 링크와 AI 작업이 저장된다") {
                    val linkId = requestAndDrain(newLinkRequest(actions = null))

                    linkRepository
                        .findById(linkId)!!
                        .status shouldBe LinkStatus.G
                    aiJobRepository.findAllByLinkId(linkId) shouldHaveSize 1
                    actionRepository
                        .findAllByLinkId(linkId)
                        .shouldBeEmpty()
                }
            }

            When("actions를 빈 배열로 보내면") {
                Then("액션 없이 링크와 AI 작업이 저장된다") {
                    val linkId = requestAndDrain(newLinkRequest(actions = emptyList()))

                    linkRepository
                        .findById(linkId)!!
                        .status shouldBe LinkStatus.G
                    aiJobRepository.findAllByLinkId(linkId) shouldHaveSize 1
                    actionRepository
                        .findAllByLinkId(linkId)
                        .shouldBeEmpty()
                }
            }

            When("메모와 액션 여러 개를 함께 보내면") {
                Then("링크에 메모가 저장되고 입력한 액션이 모두 그 링크·호출자 소유로 저장되며 본문 행과 AI 작업이 저장된다") {
                    val memo = RandomFixture.randomSentenceWithMax(1000)
                    val actions = List(RandomFixture.randomInt(2, 5)) { AiFixture.createAiSummaryActionRequest() }
                    val linkId = requestAndDrain(newLinkRequest(memo = memo, actions = actions))
                    val actualActions = actionRepository.findAllByLinkId(linkId)

                    linkRepository
                        .findById(linkId)!!
                        .memo shouldBe memo
                    actualActions.map { it.title } shouldContainExactlyInAnyOrder actions.map { it.title }
                    actualActions.map {
                        it.reminderAt
                            .truncatedToSecond()
                    } shouldContainExactlyInAnyOrder
                        actions.map {
                            it.reminderAt
                                .truncatedToSecond()
                        }
                    actualActions.all { it.ownerId == user.id && it.linkId == linkId } shouldBe true
                    linkContentRepository.findByLinkId(linkId) shouldNotBe null
                    aiJobRepository.findAllByLinkId(linkId) shouldHaveSize 1
                }
            }

            When("반복 설정이 있는 액션을 보내면") {
                Then("다음 알림 시각이 계산된 액션이 저장된다") {
                    val action =
                        AiFixture.createAiSummaryActionRequest(
                            reminderAt = null,
                            repeatUntil = RandomFixture.randomFutureInstantAfterTomorrow(),
                            repeatDays = RepeatDay.entries,
                            repeatTime = "10:30",
                            repeatTimezone = "Asia/Seoul",
                        )
                    val linkId = requestAndDrain(newLinkRequest(actions = listOf(action)))
                    val actual =
                        actionRepository
                            .findAllByLinkId(linkId)
                            .single()

                    actual.hasRepeat shouldBe true
                    actual.repeatDays shouldContainExactlyInAnyOrder RepeatDay.entries
                    actual.reminderAt shouldNotBe null
                    (
                        actual.reminderAt!! >
                            Clock.System
                                .now()
                    ) shouldBe true
                }
            }

            When("링크 URL이 잘못되고 액션도 잘못되면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            user.id!!,
                            newLinkRequest(
                                url = "ftp://${RandomFixture.randomId()}.example.com",
                                actions = listOf(AiFixture.createAiSummaryActionRequest(title = " ")),
                            ),
                        )
                    }

                Then("링크 입력의 거절이 반환되고 아무것도 저장되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_URL_NOT_HTTP.message) { update() }
                    linkRepository
                        .findAllUrlsByOwnerId(user.id!!)
                        .shouldBeEmpty()
                }
            }

            When("알림 시각이 있는 액션과 없는 액션을 함께 보내면") {
                Then("커밋 뒤 알림 시각이 있는 액션에만 대기 알림이 하나 저장되고 그 문구에 대기 제목이 담긴다") {
                    val withReminder = AiFixture.createAiSummaryActionRequest()
                    val withoutReminder = AiFixture.createAiSummaryActionRequest(reminderAt = null)
                    val linkId = requestAndDrain(newLinkRequest(actions = listOf(withReminder, withoutReminder)))
                    val actualLink = linkRepository.findById(linkId)!!
                    val actions = actionRepository.findAllByLinkId(linkId)
                    val reminderAction = actions.single { it.reminderAt != null }
                    val plainAction = actions.single { it.reminderAt == null }
                    val pending =
                        notificationRepository.findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = reminderAction.id!!,
                        )

                    pending shouldHaveSize 1
                    pending
                        .single()
                        .willFireAt shouldBe reminderAction.reminderAt
                    reminderAction.reminderAt
                        .truncatedToSecond() shouldBe
                        withReminder.reminderAt
                            .truncatedToSecond()
                    pending
                        .single()
                        .message shouldBe
                        Notification
                            .action(
                                action = reminderAction,
                                linkTitle = actualLink.title,
                                linkUrl = actualLink.url,
                            )!!
                            .message
                    actualLink.title
                        .startsWith("AI 생성 대기 중 -") shouldBe true
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = plainAction.id!!,
                        ).shouldBeEmpty()
                }
            }

            When("메모와 액션을 함께 보내면") {
                Then("AI 작업 프롬프트에 메모와 액션 제목이 들어가지 않는다") {
                    val memo = RandomFixture.randomSentenceWithMax(1000)
                    val action = AiFixture.createAiSummaryActionRequest()
                    val linkId = requestAndDrain(newLinkRequest(memo = memo, actions = listOf(action)))
                    val prompt =
                        aiJobRepository
                            .findAllByLinkId(linkId)
                            .single()
                            .prompt

                    prompt.contains(memo) shouldBe false
                    prompt.contains(action.title) shouldBe false
                }
            }

            When("같은 요청을 두 번 보내면") {
                Then("링크·액션·AI 작업이 두 벌 저장된다") {
                    val request =
                        newLinkRequest(
                            memo = RandomFixture.randomSentenceWithMax(1000),
                            actions = listOf(AiFixture.createAiSummaryActionRequest()),
                        )
                    val firstId = requestAndDrain(request)
                    val secondId = requestAndDrain(request)

                    firstId shouldNotBe secondId
                    linkRepository.findAllUrlsByOwnerId(user.id!!) shouldHaveSize 2
                    listOf(firstId, secondId).forEach { linkId ->
                        actionRepository.findAllByLinkId(linkId) shouldHaveSize 1
                        aiJobRepository.findAllByLinkId(linkId) shouldHaveSize 1
                    }
                }
            }

            When("쓰기 권한이 있는 공유 폴더 멤버가 그 폴더로 메모·액션과 함께 요청하면") {
                Then("그 폴더에 링크가 저장되고 액션은 호출자 소유로 저장된다") {
                    val owner = userRepository.insert(UserFixture.createRandomValidUser())
                    val sharedFolder =
                        folderRepository.insert(
                            FolderFixture.createFolderWith(
                                ownerId = owner.id!!,
                                sharedAt =
                                    Clock.System
                                        .now(),
                            ),
                        )
                    folderMemberRepository.insertIfAbsent(
                        FolderMemberFixture.createMember(folderId = sharedFolder.id!!, userId = user.id!!),
                    )
                    val linkId =
                        requestAndDrain(
                            newLinkRequest(
                                folderId = sharedFolder.id,
                                memo = RandomFixture.randomSentenceWithMax(1000),
                                actions = listOf(AiFixture.createAiSummaryActionRequest()),
                            ),
                        )

                    linkRepository
                        .findById(linkId)!!
                        .folderId shouldBe sharedFolder.id
                    actionRepository
                        .findAllByLinkId(linkId)
                        .single()
                        .ownerId shouldBe user.id
                }
            }

            When("본인 것도 기본도 아닌 제공자로 메모·액션과 함께 요청하면") {
                val update =
                    suspend {
                        val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                        val (otherProvider, otherModel) =
                            insertAiContext(
                                userId = otherUser.id!!,
                                type = AiProviderType.GEMINI,
                            )
                        service.updateLinkAiSummary(
                            user.id!!,
                            newLinkRequest(
                                memo = RandomFixture.randomSentenceWithMax(1000),
                                actions = listOf(AiFixture.createAiSummaryActionRequest()),
                                userProviderId = otherProvider.id!!,
                                modelId = otherModel.id!!,
                            ),
                        )
                    }

                Then("제공자 거절이 반환되고 링크·액션·AI 작업이 저장되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.AI_USER_PROVIDER_ACCESS_DENIED.message,
                    ) { update() }
                    linkRepository
                        .findAllUrlsByOwnerId(user.id!!)
                        .shouldBeEmpty()
                }
            }

            When("쓸 수 없는 폴더와 잘못된 액션으로 요청하면") {
                val update =
                    suspend {
                        val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                        val otherFolder =
                            folderRepository.insert(
                                FolderFixture.createValidUnsharedFolder(otherUser.id!!),
                            )
                        service.updateLinkAiSummary(
                            user.id!!,
                            newLinkRequest(
                                folderId = otherFolder.id,
                                actions = listOf(AiFixture.createAiSummaryActionRequest(title = " ")),
                            ),
                        )
                    }

                Then("폴더 거절이 반환된다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_FOLDER_ACCESS_DENIED.message) { update() }
                }
            }

            When("다른 provider의 모델로 요청하면") {
                val update =
                    suspend {
                        val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                        val (_, otherModel) = insertAiContext(userId = otherUser.id!!, type = AiProviderType.GEMINI)
                        service.updateLinkAiSummary(
                            user.id!!,
                            newLinkRequest(
                                actions = listOf(AiFixture.createAiSummaryActionRequest()),
                                modelId = otherModel.id!!,
                            ),
                        )
                    }

                Then("모델 없음 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_MODEL_NOT_FOUND.message) { update() }
                }
            }

            When("존재하지 않는 모델과 존재하지 않는 링크 id로 요청하면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            user.id!!,
                            AiSummaryRequest(
                                id = RandomFixture.randomId(),
                                userProviderId = userProvider.id!!,
                                modelId = RandomFixture.randomId(),
                                url = RandomFixture.randomUrl(),
                            ),
                        )
                    }

                Then("모델 없음 오류가 먼저 난다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_MODEL_NOT_FOUND.message) { update() }
                }
            }
        }

        Given("커밋된 사용자와 AI 제공자로 새 링크를 요청할 때") {
            When("알림 시각이 지난 액션을 보내면") {
                val update =
                    suspend {
                        withCommittedAiUser { owner, committedProvider, committedModel ->
                            val request =
                                AiSummaryRequest(
                                    userProviderId = committedProvider.id!!,
                                    modelId = committedModel.id!!,
                                    url = RandomFixture.randomUrl(),
                                    memo = RandomFixture.randomSentenceWithMax(1000),
                                    actions =
                                        listOf(
                                            AiFixture.createAiSummaryActionRequest(
                                                reminderAt = RandomFixture.randomPastInstant(),
                                            ),
                                        ),
                                )
                            val result = runCatching { service.updateLinkAiSummary(owner.id!!, request) }
                            result to committedLinkUrlsOf(owner.id!!)
                        }
                    }

                Then("액션 검증 거절이 반환되고 링크·본문 행·액션·AI 작업이 하나도 저장되지 않는다") {
                    val (result, committedUrls) = update()

                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.ACTION_REMINDER_AT_INVALID.message,
                    ) { result.getOrThrow() }
                    committedUrls.shouldBeEmpty()
                }
            }

            When("첫 액션은 제목이 공백이고 둘째 액션은 반복 시간이 잘못되면") {
                val update =
                    suspend {
                        withCommittedAiUser { owner, committedProvider, committedModel ->
                            val request =
                                AiSummaryRequest(
                                    userProviderId = committedProvider.id!!,
                                    modelId = committedModel.id!!,
                                    url = RandomFixture.randomUrl(),
                                    actions =
                                        listOf(
                                            AiFixture.createAiSummaryActionRequest(title = " "),
                                            AiFixture.createAiSummaryActionRequest(
                                                reminderAt = null,
                                                repeatUntil = RandomFixture.randomFutureInstantAfterTomorrow(),
                                                repeatDays = listOf(RepeatDay.MON),
                                                repeatTime = "9:30",
                                            ),
                                        ),
                                )
                            val result = runCatching { service.updateLinkAiSummary(owner.id!!, request) }
                            result to committedLinkUrlsOf(owner.id!!)
                        }
                    }

                Then("첫 액션의 거절이 반환되고 아무것도 저장되지 않는다") {
                    val (result, committedUrls) = update()

                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.ACTION_TITLE_BLANK.message,
                    ) { result.getOrThrow() }
                    committedUrls.shouldBeEmpty()
                }
            }
        }

        Given("존재하지 않는 사용자") {
            lateinit var userProvider: UserProvider
            lateinit var model: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val providerOwner = userRepository.insert(UserFixture.createRandomValidUser())
                val context = insertAiContext(userId = providerOwner.id!!)
                userProvider = context.first
                model = context.second
            }

            When("id와 메모를 함께 보내면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            RandomFixture.randomId(),
                            AiSummaryRequest(
                                id = RandomFixture.randomId(),
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = RandomFixture.randomUrl(),
                                memo = RandomFixture.randomSentenceWithMax(1000),
                            ),
                        )
                    }

                Then("사용자 확인보다 먼저 기존 링크 내용 거절 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED.message,
                    ) { update() }
                }
            }

            When("메모·액션과 함께 새 링크를 요청하면") {
                val loginId = RandomFixture.randomId()
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            loginId,
                            AiSummaryRequest(
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = RandomFixture.randomUrl(),
                                memo = RandomFixture.randomSentenceWithMax(1000),
                                actions = listOf(AiFixture.createAiSummaryActionRequest()),
                            ),
                        )
                    }

                Then("로그인 사용자 없음 오류가 나고 아무것도 저장되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) { update() }
                    linkRepository
                        .findAllUrlsByOwnerId(loginId)
                        .shouldBeEmpty()
                }
            }
        }

        Given("메모와 알림 시각이 있는 액션, 그 대기 알림이 있는 사용자의 기존 링크") {
            lateinit var user: User
            lateinit var link: Link
            lateinit var action: Action
            lateinit var notification: Notification
            lateinit var userProvider: UserProvider
            lateinit var model: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                user = userRepository.insert(UserFixture.createRandomValidUser())
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                            memo = RandomFixture.randomSentenceWithMax(1000),
                        ),
                    )
                action =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            reminderAt = RandomFixture.randomFutureInstantAfterTomorrow(),
                        ),
                    )
                notification =
                    notificationRepository.insert(
                        Notification.action(action = action, linkTitle = link.title, linkUrl = link.url)!!,
                    )
                val context = insertAiContext(userId = user.id!!)
                userProvider = context.first
                model = context.second
            }

            fun existingLinkRequest(
                memo: String? = null,
                actions: List<AiSummaryActionRequest>? = null,
                modelId: Long = model.id!!,
            ): AiSummaryRequest =
                AiSummaryRequest(
                    id = link.id!!,
                    userProviderId = userProvider.id!!,
                    modelId = modelId,
                    url = link.url,
                    memo = memo,
                    actions = actions,
                )

            suspend fun assertLinkContentUnchanged() {
                val actual = linkRepository.findById(link.id!!)!!
                val actualAction =
                    actionRepository
                        .findAllByLinkId(link.id!!)
                        .single()
                val pending =
                    notificationRepository.findPendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = action.id!!,
                    )

                actual.memo shouldBe link.memo
                actualAction.id shouldBe action.id
                actualAction.title shouldBe action.title
                actualAction.reminderAt shouldBe action.reminderAt
                pending.map { it.id } shouldBe listOf(notification.id)
                pending
                    .single()
                    .message shouldBe notification.message
            }

            When("id와 메모를 함께 보내면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            user.id!!,
                            existingLinkRequest(memo = RandomFixture.randomSentenceWithMax(1000)),
                        )
                    }

                Then("기존 링크 내용 거절 오류가 나고 링크·액션·대기 알림·AI 작업이 그대로다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED.message,
                    ) { update() }
                    val actual = linkRepository.findById(link.id!!)!!
                    actual.status shouldBe link.status
                    actual.url shouldBe link.url
                    assertLinkContentUnchanged()
                    aiJobRepository
                        .findAllByLinkId(link.id!!)
                        .shouldBeEmpty()
                }
            }

            When("id와 액션을 함께 보내면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            user.id!!,
                            existingLinkRequest(actions = listOf(AiFixture.createAiSummaryActionRequest())),
                        )
                    }

                Then("기존 링크 내용 거절 오류가 나고 링크·액션·대기 알림·AI 작업이 그대로다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED.message,
                    ) { update() }
                    linkRepository
                        .findById(link.id!!)!!
                        .status shouldBe link.status
                    assertLinkContentUnchanged()
                    aiJobRepository
                        .findAllByLinkId(link.id!!)
                        .shouldBeEmpty()
                }
            }

            When("id와 빈 문자열 메모를 보내면") {
                val update = suspend { service.updateLinkAiSummary(user.id!!, existingLinkRequest(memo = "")) }

                Then("기존 링크 내용 거절 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED.message,
                    ) { update() }
                }
            }

            When("id와 빈 배열 actions를 보내면") {
                Then("링크가 생성 중이 되고 AI 작업이 만들어지며 기존 메모·액션이 그대로다") {
                    service.updateLinkAiSummary(user.id!!, existingLinkRequest(actions = emptyList()))
                    withTimeout(1_000) { commandChannel.receive() }

                    linkRepository
                        .findById(link.id!!)!!
                        .status shouldBe LinkStatus.G
                    aiJobRepository.findAllByLinkId(link.id!!) shouldHaveSize 1
                    assertLinkContentUnchanged()
                }
            }

            When("id만 보내면") {
                Then("링크가 생성 중이 되고 AI 작업이 만들어지며 기존 메모·액션·대기 알림이 그대로다") {
                    service.updateLinkAiSummary(user.id!!, existingLinkRequest())
                    withTimeout(1_000) { commandChannel.receive() }

                    linkRepository
                        .findById(link.id!!)!!
                        .status shouldBe LinkStatus.G
                    aiJobRepository.findAllByLinkId(link.id!!) shouldHaveSize 1
                    assertLinkContentUnchanged()
                }
            }

            When("id와 함께 다른 provider의 모델로 메모를 보내면") {
                val update =
                    suspend {
                        val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                        val (_, otherModel) = insertAiContext(userId = otherUser.id!!, type = AiProviderType.GEMINI)
                        service.updateLinkAiSummary(
                            user.id!!,
                            existingLinkRequest(
                                memo = RandomFixture.randomSentenceWithMax(1000),
                                modelId = otherModel.id!!,
                            ),
                        )
                    }

                Then("모델 확인보다 먼저 기존 링크 내용 거절 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED.message,
                    ) { update() }
                }
            }
        }

        Given("다른 사람이 소유한 메모 없는 링크") {
            lateinit var requester: User
            lateinit var otherLink: Link
            lateinit var userProvider: UserProvider
            lateinit var model: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                requester = userRepository.insert(UserFixture.createRandomValidUser())
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
                val context = insertAiContext(userId = requester.id!!)
                userProvider = context.first
                model = context.second
            }

            When("id와 메모를 함께 보내면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            requester.id!!,
                            AiSummaryRequest(
                                id = otherLink.id!!,
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = otherLink.url,
                                memo = RandomFixture.randomSentenceWithMax(1000),
                            ),
                        )
                    }

                Then("소유권 확인보다 먼저 기존 링크 내용 거절 오류가 나고 그 링크가 그대로다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED.message,
                    ) { update() }
                    val actual = linkRepository.findById(otherLink.id!!)!!
                    actual.memo shouldBe null
                    actual.status shouldBe otherLink.status
                }
            }
        }

        Given("존재하지 않는 링크 id") {
            lateinit var user: User
            lateinit var userProvider: UserProvider
            lateinit var model: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                user = userRepository.insert(UserFixture.createRandomValidUser())
                val context = insertAiContext(userId = user.id!!)
                userProvider = context.first
                model = context.second
            }

            When("id와 액션을 함께 보내면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            user.id!!,
                            AiSummaryRequest(
                                id = RandomFixture.randomId(),
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = RandomFixture.randomUrl(),
                                actions = listOf(AiFixture.createAiSummaryActionRequest()),
                            ),
                        )
                    }

                Then("링크 확인보다 먼저 기존 링크 내용 거절 오류가 난다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED.message,
                    ) { update() }
                }
            }
        }

        Given("AI 제공자가 있는 로그인 사용자") {
            lateinit var user: User
            lateinit var userProvider: UserProvider
            lateinit var model: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                previewFillSignal.drainLinkIds()
                user = userRepository.insert(UserFixture.createRandomValidUser())
                val context = insertAiContext(userId = user.id!!)
                userProvider = context.first
                model = context.second
            }

            When("공개 폴더에서 AI 신규 저장과 비공개 링크 재정리를 요청하면") {
                lateinit var publicFolder: Folder
                lateinit var privateLink: Link

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    publicFolder =
                        folderRepository.insert(
                            FolderFixture
                                .createValidUnsharedFolder(user.id!!)
                                .withPublication(),
                        )
                    privateLink =
                        linkRepository.insert(
                            LinkFixture.createRandomLinkOf(ownerId = user.id!!, folderId = publicFolder.id),
                        )
                }

                Then("AI 신규는 공개 상태를 상속하고 일반 생성한 비공개 원본은 같은 ID로 재정리한다") {
                    val request =
                        AiSummaryRequest(
                            folderId = publicFolder.id,
                            userProviderId = userProvider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                    val created = service.updateLinkAiSummary(user.id!!, request)
                    val publicJobId = withTimeout(1_000) { commandChannel.receive() }
                    val memo = RandomFixture.randomSentenceWithMax(50)
                    val actionTitle = RandomFixture.randomSentenceWithMax(50)
                    val privateRequest =
                        LinkFixture
                            .createValidLinkRequest(
                                folderId = publicFolder.id,
                                isPublic = false,
                                actions = listOf(CreateLinkActionRequest(title = actionTitle)),
                            ).copy(memo = memo)
                    val createdPrivate = createLinkService.createLink(user.id!!, privateRequest)
                    linkRepository
                        .findById(createdPrivate.id)!!
                        .turnsPublicAt shouldBe null
                    val summarizePrivate = request.copy(id = createdPrivate.id, url = privateRequest.url)
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_USER_PROVIDER_NOT_FOUND.message) {
                        service.updateLinkAiSummary(
                            user.id!!,
                            summarizePrivate.copy(userProviderId = RandomFixture.randomId()),
                        )
                    }
                    linkRepository
                        .findById(createdPrivate.id)!!
                        .turnsPublicAt shouldBe null
                    service
                        .updateLinkAiSummary(user.id!!, summarizePrivate)
                        .id shouldBe createdPrivate.id
                    val privateJobId = withTimeout(1_000) { commandChannel.receive() }
                    val retried =
                        service.updateLinkAiSummary(
                            user.id!!,
                            request.copy(id = privateLink.id, url = privateLink.url),
                        )
                    val retriedJobId = withTimeout(1_000) { commandChannel.receive() }

                    aiJobRepository
                        .findById(publicJobId)
                        ?.linkId shouldBe created.id
                    aiJobRepository
                        .findById(privateJobId)
                        ?.linkId shouldBe createdPrivate.id
                    aiJobRepository
                        .findById(retriedJobId)
                        ?.linkId shouldBe retried.id
                    (
                        linkRepository
                            .findById(created.id)!!
                            .turnsPublicAt != null
                    ) shouldBe publicFolder.isPublished
                    linkRepository
                        .findById(createdPrivate.id)!!
                        .turnsPublicAt shouldBe null
                    linkRepository
                        .findById(createdPrivate.id)!!
                        .memo shouldBe memo
                    actionRepository
                        .findAllByLinkId(createdPrivate.id)
                        .map { it.title } shouldBe listOf(actionTitle)
                    linkRepository
                        .findById(retried.id)!!
                        .turnsPublicAt shouldBe null
                }
            }

            When("id 없이 썸네일·파비콘 없이 요청하면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            user.id!!,
                            AiSummaryRequest(
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = RandomFixture.randomUrl(),
                            ),
                        )
                    }

                Then("새 링크가 둘 다 비어 저장되고 채우기 시그널에 그 링크 id가 하나 들어온다") {
                    val response = update()
                    withTimeout(1_000) { commandChannel.receive() }
                    val actualLink = linkRepository.findById(response.id)!!

                    actualLink.thumbnailUrl shouldBe null
                    actualLink.faviconUrl shouldBe null
                    previewFillSignal.drainLinkIds() shouldBe listOf(response.id)
                }
            }

            When("id 없이 썸네일이나 파비콘을 보내 요청하면") {
                val update =
                    suspend {
                        listOf(
                            AiSummaryRequest(
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = RandomFixture.randomUrl(),
                                thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                            ),
                            AiSummaryRequest(
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = RandomFixture.randomUrl(),
                                faviconUrl = LinkFixture.validPreviewUrlOf(urlResolver, kind = "favicon"),
                            ),
                        ).forEach { request ->
                            service.updateLinkAiSummary(user.id!!, request)
                            withTimeout(1_000) { commandChannel.receive() }
                        }
                    }

                Then("채우기 시그널에 id가 들어오지 않는다") {
                    update()

                    previewFillSignal
                        .drainLinkIds()
                        .shouldBeEmpty()
                }
            }
        }

        Given("커밋된, AI 제공자가 있는 로그인 사용자") {
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                previewFillSignal.drainLinkIds()
            }

            When("id 없이 썸네일·파비콘 없이 보냈지만 트랜잭션 안에서 실패하면") {
                val update =
                    suspend {
                        withCommittedAiUser { owner, committedProvider, committedModel ->
                            val request =
                                AiSummaryRequest(
                                    userProviderId = committedProvider.id!!,
                                    modelId = committedModel.id!!,
                                    url = RandomFixture.randomUrl(),
                                    actions = listOf(AiFixture.createAiSummaryActionRequest(title = " ")),
                                )
                            val result = runCatching { service.updateLinkAiSummary(owner.id!!, request) }
                            result to committedLinkUrlsOf(owner.id!!)
                        }
                    }

                Then("링크가 저장되지 않고 채우기 시그널에 id가 들어오지 않는다") {
                    val (result, committedUrls) = update()

                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.ACTION_TITLE_BLANK.message,
                    ) { result.getOrThrow() }
                    committedUrls.shouldBeEmpty()
                    previewFillSignal
                        .drainLinkIds()
                        .shouldBeEmpty()
                }
            }
        }

        Given("썸네일·파비콘이 빈 기존 링크와 AI 제공자") {
            lateinit var user: User
            lateinit var link: Link
            lateinit var userProvider: UserProvider
            lateinit var model: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                previewFillSignal.drainLinkIds()
                user = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!, thumbnailUrl = null))
                val context = insertAiContext(userId = user.id!!)
                userProvider = context.first
                model = context.second
            }

            When("그 id로 썸네일·파비콘 없이 재실행하면") {
                val update =
                    suspend {
                        service.updateLinkAiSummary(
                            user.id!!,
                            AiSummaryRequest(
                                id = link.id!!,
                                userProviderId = userProvider.id!!,
                                modelId = model.id!!,
                                url = link.url,
                            ),
                        )
                    }

                Then("채우기 시그널에 id가 들어오지 않는다") {
                    update()
                    withTimeout(1_000) { commandChannel.receive() }

                    linkRepository
                        .findById(link.id!!)!!
                        .thumbnailUrl shouldBe null
                    previewFillSignal
                        .drainLinkIds()
                        .shouldBeEmpty()
                }
            }
        }
    })
