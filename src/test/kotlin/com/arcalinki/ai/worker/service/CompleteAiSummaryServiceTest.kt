package com.arcalinki.ai.worker.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.domain.DailyUsage
import com.arcalinki.ai.dto.AiSummaryAction
import com.arcalinki.ai.dto.AiSummaryCompletion
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.ai.repository.table.AiJobs
import com.arcalinki.ai.repository.table.AiProviders
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.service.GetLinkDetailService
import com.arcalinki.link.service.GetLinksService
import com.arcalinki.link.service.SetLinkPrivacyService
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.notification.worker.TaskScheduler
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.NotificationFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.withPublication
import com.arcalinki.support.getMemberLinkDetail
import com.arcalinki.support.getPublicLinks
import com.arcalinki.support.insertAiContext
import com.arcalinki.support.koinGet
import com.arcalinki.support.runWhileLinkLocked
import com.arcalinki.support.searchTextOf
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.Clock

class CompleteAiSummaryServiceTest :
    BaseServiceTest({
        val service = koinGet<CompleteAiSummaryService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val memberRepository = koinGet<FolderMemberRepository>()
        val jobRepository = koinGet<AiJobRepository>()
        val usageRepository = koinGet<DailyUsageRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val resolver = koinGet<PreviewImageUrlResolver>()
        val publicLinks = koinGet<GetLinksService>()
        val setLinkPrivacy = koinGet<SetLinkPrivacyService>()

        Given("실패한 뒤 다시 정리 중인 링크") {
            lateinit var link: Link
            lateinit var completion: AiSummaryCompletion
            lateinit var responseModel: String

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val models = koinGet<AvailableModelRepository>()
                val (provider, requestModel) =
                    insertAiContext(
                        userId = ownerId,
                        aiProviderRepository = koinGet(),
                        availableModelRepository = models,
                        userProviderRepository = koinGet(),
                    )
                val fallback =
                    models.insert(
                        AiFixture.createRandomAvailableModelOf(providerId = provider.providerId, priority = 2),
                    )
                responseModel = fallback.model
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, status = LinkStatus.F))
                val failed =
                    AiFixture
                        .createPendingAiJobOf(link = link, userProviderId = provider.id!!, modelId = requestModel.id!!)
                        .fail(
                            completedAt =
                                Clock.System
                                    .now(),
                            reasonDetail = AiFailureDetail.PROVIDER_RATE_LIMITED,
                        )
                val failedJob = jobRepository.insert(failed)
                linkRepository.updateAiStatus(linkId = link.id!!, status = LinkStatus.F, lastAiJobId = failedJob.id!!)
                val retry =
                    jobRepository.insert(
                        AiFixture.createPendingAiJobOf(
                            link = link,
                            userProviderId = provider.id!!,
                            modelId = requestModel.id!!,
                        ),
                    )
                linkRepository.updateAiStatus(linkId = link.id!!, status = LinkStatus.G, lastAiJobId = retry.id!!)
                completion =
                    AiFixture
                        .createAiSummaryCompletionOf(job = retry, link = link, candidateFolderId = null)
                        .copy(responseModelId = fallback.id!!)
            }

            When("요청 모델과 다른 모델의 정리 결과를 저장하면") {
                Then("성공한 작업을 기록하고 상세에 응답 모델을 반환한다") {
                    service.complete(completion)
                    val saved = linkRepository.findById(link.id!!)!!
                    val detail = koinGet<GetLinkDetailService>().getMemberLinkDetail(link.ownerId, link.id!!)

                    saved.status shouldBe LinkStatus.A
                    saved.lastAiJobId shouldBe completion.snapshot.jobId
                    jobRepository
                        .findById(completion.snapshot.jobId)!!
                        .reason shouldBe null
                    detail.workModel shouldBe responseModel
                    detail.aiFailure shouldBe null
                }
            }
        }

        Given("커밋된 공개 링크와 공개 AI 추천 폴더") {
            val tx = koinGet<TransactionRunner>()
            lateinit var link: Link
            lateinit var target: Folder
            lateinit var completion: AiSummaryCompletion
            var providerId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            val ownerId =
                                userRepository
                                    .insert(UserFixture.createRandomValidUser())
                                    .id!!
                            val source =
                                folderRepository.insert(
                                    FolderFixture
                                        .createValidUnsharedFolder(ownerId)
                                        .withPublication(),
                                )
                            target =
                                folderRepository.insert(
                                    FolderFixture
                                        .createValidUnsharedFolder(ownerId)
                                        .withPublication(),
                                )
                            val (provider, model) =
                                insertAiContext(
                                    userId = ownerId,
                                    aiProviderRepository = koinGet<AiProviderRepository>(),
                                    availableModelRepository = koinGet<AvailableModelRepository>(),
                                    userProviderRepository = koinGet<UserProviderRepository>(),
                                )
                            providerId = provider.providerId
                            link =
                                linkRepository.insert(
                                    LinkFixture.createRandomLinkOf(
                                        ownerId = ownerId,
                                        folderId = source.id,
                                        status = LinkStatus.G,
                                        isPublic = true,
                                    ),
                                )
                            val job =
                                jobRepository.insert(
                                    AiFixture.createPendingAiJobOf(
                                        link = link,
                                        userProviderId = provider.id!!,
                                        modelId = model.id!!,
                                    ),
                                )
                            completion =
                                AiFixture.createAiSummaryCompletionOf(
                                    job = job,
                                    link = link,
                                    candidateFolderId = target.id,
                                )
                        }
                    }.await()
            }

            afterTest { (testCase, _) ->
                if (testCase.type != TestType.Test) return@afterTest
                CoroutineScope(Dispatchers.IO)
                    .async {
                        tx.required {
                            userRepository.deleteById(link.ownerId)
                            AiProviders.deleteWhere { AiProviders.id eq providerId }
                        }
                    }.await()
            }

            When("공개 폴더 사이에서 AI가 링크를 이동하면") {
                Then("기존 공개 시각을 보존한다") {
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            service.complete(completion)
                            val stored = tx.readOnly { linkRepository.findById(link.id!!)!! }
                            stored.folderId shouldBe target.id
                            stored.turnsPublicAt shouldBe link.turnsPublicAt
                            stored.status shouldBe LinkStatus.A
                        }.await()
                }
            }

            When("공개 링크 철회와 AI의 공개 폴더 이동이 경합하면") {
                Then("AI가 이동과 결과 저장을 마쳐도 비공개로 남는다") {
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            val linkId = link.id!!
                            runWhileLinkLocked(
                                tx = tx,
                                holdLock = { linkRepository.findByIdForUpdate(linkId) },
                                afterWaiting = {
                                    val response =
                                        setLinkPrivacy.setPrivacy(
                                            loginId = link.ownerId,
                                            linkId = linkId,
                                            isPublic = false,
                                        )
                                    response.isPublic shouldBe false
                                },
                                action = { service.complete(completion) },
                            )
                            val stored = tx.readOnly { linkRepository.findById(linkId)!! }
                            stored.folderId shouldBe target.id
                            stored.turnsPublicAt shouldBe null
                            stored.status shouldBe LinkStatus.A
                        }.await()
                }
            }
        }

        Given("진행 중인 AI 작업과 작업 시작 snapshot") {
            lateinit var source: Folder
            lateinit var candidate: Folder
            lateinit var link: Link
            lateinit var unrelatedLink: Link
            lateinit var unrelatedNotification: Notification
            lateinit var completion: AiSummaryCompletion
            lateinit var initialUsage: DailyUsage

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                source = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
                candidate = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
                val (provider, model) =
                    insertAiContext(
                        userId = user.id!!,
                        aiProviderRepository = koinGet<AiProviderRepository>(),
                        availableModelRepository = koinGet<AvailableModelRepository>(),
                        userProviderRepository = koinGet<UserProviderRepository>(),
                    )
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                            folderId = source.id,
                            status = LinkStatus.G,
                            thumbnailUrl = LinkFixture.validPreviewUrlOf(resolver),
                        ),
                    )
                val job =
                    jobRepository.insert(
                        AiFixture.createPendingAiJobOf(
                            link = link,
                            userProviderId = provider.id!!,
                            modelId = model.id!!,
                        ),
                    )
                completion =
                    AiFixture.createAiSummaryCompletionOf(job = job, link = link, candidateFolderId = candidate.id)
                initialUsage =
                    usageRepository.insert(
                        DailyUsage(
                            userProviderId = provider.id!!,
                            modelId = model.id!!,
                            usageDate = LocalDate.now(ZoneOffset.UTC),
                            requests = RandomFixture.randomInt(1, 10),
                            tokens = RandomFixture.randomInt(1, 1000),
                        ),
                    )
                unrelatedLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                unrelatedNotification =
                    notificationRepository.insert(NotificationFixture.createRandomNotificationOf(user.id!!))
            }

            When("비공개 링크를 AI가 공개 폴더로 분류하면") {
                var targetIsPublic = false

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    targetIsPublic = true
                    folderRepository.update(candidate.withPublication(targetIsPublic))
                    folderRepository.update(source.withPublication())
                    setLinkPrivacy.setPrivacy(loginId = link.ownerId, linkId = link.id!!, isPublic = true)
                    setLinkPrivacy.setPrivacy(loginId = link.ownerId, linkId = link.id!!, isPublic = false)
                }

                Then("링크는 이동하고 공개 상태는 비공개로 유지된다") {
                    service.complete(completion)
                    val stored = linkRepository.findById(link.id!!)!!

                    stored.folderId shouldBe candidate.id
                    stored.isPublishedIn(targetIsPublic) shouldBe false
                    actionRepository
                        .findAllByLinkId(link.id!!)
                        .size shouldBe completion.response.actions.size
                    publicLinks
                        .getPublicLinks(candidate.id!!, null, null, ScrollRequest())
                        .contents shouldBe
                        emptyList()
                }
            }

            When("추천 목적지를 철회한 뒤 AI 결과를 저장하면") {
                var wasPublic = false

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    wasPublic = true
                    folderRepository.update(candidate.withPublication(wasPublic))
                    folderRepository.update(source.withPublication())
                    setLinkPrivacy.setPrivacy(loginId = link.ownerId, linkId = link.id!!, isPublic = true)
                    folderRepository.update(candidate)
                }

                Then("이동한 링크는 비공개이고 이전 목적지 주소를 조회할 수 없다") {
                    service.complete(completion)
                    val stored = linkRepository.findById(link.id!!)!!
                    stored.folderId shouldBe candidate.id
                    stored.turnsPublicAt shouldBe null
                    shouldThrowWithMessage<BusinessException>(ErrorCode.FOLDER_NOT_FOUND.message) {
                        publicLinks.getPublicLinks(candidate.id!!, null, null, ScrollRequest())
                    }
                }
            }

            suspend fun currentUsage(): DailyUsage =
                usageRepository.findByUserIdAndProviderIdAndUsageDate(
                    userProviderId = initialUsage.userProviderId,
                    modelId = initialUsage.modelId,
                    usageDate = initialUsage.usageDate,
                )!!

            suspend fun assertCompletedIn(folderId: Long?) {
                val actual = linkRepository.findById(link.id!!)!!
                actual.id shouldBe link.id
                actual.ownerId shouldBe link.ownerId
                actual.url shouldBe link.url
                actual.folderId shouldBe folderId
                actual.title shouldBe completion.response.title
                actual.summary shouldBe completion.response.summary
                actual.tags shouldBe completion.response.tags
                actual.memo shouldBe link.memo
                actual.thumbnailUrl shouldBe link.thumbnailUrl
                actual.status shouldBe LinkStatus.A
                actual.lastAiJobId shouldBe completion.snapshot.jobId
                searchTextOf(link.id!!) shouldBe
                    listOf(
                        completion.response.title,
                        link.url,
                        completion.response.tags
                            .distinct()
                            .joinToString(" "),
                        completion.response.summary,
                        link.memo
                            .orEmpty(),
                    ).joinToString(" ")
                val job = jobRepository.findById(completion.snapshot.jobId)!!
                job.status shouldBe AiJobStatus.C
                job.response shouldBe completion.response.rawResponse
                val actions = actionRepository.findAllByLinkId(link.id!!)
                actions.map { it.title } shouldBe
                    completion.response.actions
                        .map { it.title }
                val action = actions.single()
                val pending =
                    notificationRepository.findPendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = action.id!!,
                    )
                pending.shouldHaveSize(1)
                pending
                    .single()
                    .userId shouldBe link.ownerId
                pending
                    .single()
                    .willFireAt shouldBe action.reminderAt
                val usage = currentUsage()
                usage.requests shouldBe initialUsage.requests + 1
                usage.tokens shouldBe initialUsage.tokens + completion.response.usedTokens
                linkRepository
                    .findById(unrelatedLink.id!!)!!
                    .title shouldBe unrelatedLink.title
                notificationRepository
                    .findById(unrelatedNotification.id!!)!!
                    .willFireAt shouldBe
                    unrelatedNotification.willFireAt
            }

            When("시작 folderId와 현재 folderId가 같고 후보가 유효하면") {
                val complete = suspend { service.complete(completion) }
                Then("작업과 링크 AI 결과, 후보 배정, 액션, 예약과 사용량을 저장한다") {
                    val result = complete()
                    result.folderKeptAfterMove shouldBe false
                    assertCompletedIn(candidate.id)
                }
            }

            When("링크와 작업이 먼저 cascade 삭제되면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    linkRepository.deleteById(link.id!!)
                }
                val complete = suspend { service.complete(completion) }
                Then("삭제 데이터를 재생성하지 않고 기존 사용량과 무관한 데이터도 보존한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    linkRepository.findById(link.id!!) shouldBe null
                    jobRepository.findById(completion.snapshot.jobId) shouldBe null
                    actionRepository.findAllByLinkId(link.id!!) shouldHaveSize 0
                    currentUsage().requests shouldBe initialUsage.requests
                    currentUsage().tokens shouldBe initialUsage.tokens
                    linkRepository
                        .findById(unrelatedLink.id!!)!!
                        .title shouldBe unrelatedLink.title
                    notificationRepository.findById(unrelatedNotification.id!!) shouldNotBe null
                }
            }

            When("링크는 있지만 작업만 먼저 삭제되면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    // There is no standalone job-delete repository operation; arrange the callback's missing job directly.
                    AiJobs.deleteWhere { AiJobs.id eq completion.snapshot.jobId }
                }
                val complete = suspend { service.complete(completion) }
                Then("링크 내용과 배정, 액션, 사용량이 변하지 않는다") {
                    shouldNotThrow<BusinessException> { complete() }
                    val actual = linkRepository.findById(link.id!!)!!
                    actual.folderId shouldBe link.folderId
                    actual.title shouldBe link.title
                    actual.summary shouldBe link.summary
                    actual.status shouldBe link.status
                    actionRepository.findAllByLinkId(link.id!!) shouldHaveSize 0
                    currentUsage().requests shouldBe initialUsage.requests
                    currentUsage().tokens shouldBe initialUsage.tokens
                }
            }

            When("source 삭제로 다른 target으로 이동한 뒤 완료하면") {
                lateinit var target: Folder
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    target = folderRepository.insert(FolderFixture.createValidUnsharedFolder(link.ownerId))
                    linkRepository.assignFolderByIds(
                        linkIds = listOf(link.id!!),
                        folderId = target.id,
                        now =
                            Clock.System
                                .now(),
                    )
                    folderRepository.deleteById(source.id!!)
                }
                val complete = suspend { service.complete(completion) }
                Then("최신 target과 id, owner를 보존하고 AI 결과를 저장한다") {
                    val result = complete()
                    result.folderKeptAfterMove shouldBe true
                    assertCompletedIn(target.id)
                }
            }

            When("source가 detach 삭제된 뒤 완료하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    folderRepository.deleteById(source.id!!)
                }
                val complete = suspend { service.complete(completion) }
                Then("미분류 배정을 보존한다") {
                    val result = complete()
                    result.folderKeptAfterMove shouldBe true
                    assertCompletedIn(null)
                }
            }

            When("시작 A에서 B로 이동한 후 B 삭제로 다시 A로 이동하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val intermediate = folderRepository.insert(FolderFixture.createValidUnsharedFolder(link.ownerId))
                    linkRepository.assignFolderByIds(
                        linkIds = listOf(link.id!!),
                        folderId = intermediate.id,
                        now =
                            Clock.System
                                .now(),
                    )
                    linkRepository.assignFolderByIds(
                        linkIds = listOf(link.id!!),
                        folderId = source.id,
                        now =
                            Clock.System
                                .now(),
                    )
                    folderRepository.deleteById(intermediate.id!!)
                }
                val complete = suspend { service.complete(completion) }
                // 알려진 한계: 시작 snapshot 비교라 A→B→A 이동은 감지하지 않는다. 데이터 손실은 없다.
                Then("이동을 감지하지 않고 유효한 AI 후보를 적용한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(candidate.id)
                }
            }

            When("배정은 그대로지만 AI 후보 폴더를 먼저 삭제하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    folderRepository.deleteById(candidate.id!!)
                }
                val complete = suspend { service.complete(completion) }
                Then("현재 유효 배정을 유지하고 삭제된 후보를 저장하지 않는다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(source.id)
                }
            }

            When("시작 시 고정 폴더였던 source가 먼저 삭제되면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    completion = completion.copy(candidateFolderId = source.id)
                    folderRepository.deleteById(source.id!!)
                }
                val complete = suspend { service.complete(completion) }
                Then("삭제된 고정 폴더를 되살리지 않고 null을 유지한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(null)
                }
            }

            When("공유 후보의 현재 쓰기 가능한 멤버이면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                    candidate = folderRepository.insert(FolderFixture.createSharedFolderOf(otherUser.id!!))
                    memberRepository.insertIfAbsent(
                        FolderMemberFixture.createMember(folderId = candidate.id!!, userId = link.ownerId),
                    )
                    completion = completion.copy(candidateFolderId = candidate.id)
                }
                val complete = suspend { service.complete(completion) }
                Then("공유 후보 폴더를 적용하고 AI 결과를 저장한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(candidate.id)
                }
            }

            When("시작 folderId 그대로 AI가 미분류를 선택하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    completion = completion.copy(candidateFolderId = null)
                }
                val complete = suspend { service.complete(completion) }
                Then("기존 재요약처럼 미분류로 옮기고 AI 결과를 저장한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(null)
                }
            }

            When("시작 이후 이동한 상태에서 AI가 미분류를 선택하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    linkRepository.assignFolderByIds(
                        linkIds = listOf(link.id!!),
                        folderId = candidate.id,
                        now =
                            Clock.System
                                .now(),
                    )
                    completion = completion.copy(candidateFolderId = null)
                }
                val complete = suspend { service.complete(completion) }
                Then("최신 이동 배정을 보존하고 AI 결과를 저장한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(candidate.id)
                }
            }

            When("공유 후보의 현재 member가 먼저 제거되면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                    candidate = folderRepository.insert(FolderFixture.createSharedFolderOf(otherUser.id!!))
                    memberRepository.insertIfAbsent(
                        FolderMemberFixture.createMember(folderId = candidate.id!!, userId = link.ownerId),
                    )
                    completion = completion.copy(candidateFolderId = candidate.id)
                    memberRepository.deleteByFolderIdAndUserId(folderId = candidate.id!!, userId = link.ownerId)
                }
                val complete = suspend { service.complete(completion) }
                Then("후보를 새 배정으로 쓰지 않고 최신 배정을 보존한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(source.id)
                }
            }

            When("배정과 무관한 내용만 먼저 변경하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    linkRepository.update(
                        link.update(
                            folderId = link.folderId,
                            url = link.url,
                            title = RandomFixture.randomSentenceWithMax(100),
                            summary = link.summary,
                            memo = link.memo,
                            tags = link.tags,
                            thumbnailUrl = link.thumbnailUrl,
                            sourceType = link.sourceType,
                            previewPublicBaseUrl = resolver.publicBaseUrl,
                            previewEnvironment = resolver.environment,
                        ),
                    )
                }
                val complete = suspend { service.complete(completion) }
                Then("내용 변경을 이동으로 오인하지 않고 유효 후보를 적용한다") {
                    shouldNotThrow<BusinessException> { complete() }
                    assertCompletedIn(candidate.id)
                }
            }
        }

        Given("메모와 입력한 액션이 있는 생성 중 링크와 진행 중인 AI 작업") {
            lateinit var link: Link
            lateinit var reminderAction: Action
            lateinit var plainAction: Action
            lateinit var candidate: Folder
            lateinit var completion: AiSummaryCompletion

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val (provider, model) =
                    insertAiContext(
                        userId = user.id!!,
                        aiProviderRepository = koinGet<AiProviderRepository>(),
                        availableModelRepository = koinGet<AvailableModelRepository>(),
                        userProviderRepository = koinGet<UserProviderRepository>(),
                    )
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                            memo = RandomFixture.randomSentenceWithMax(1000),
                            status = LinkStatus.G,
                            thumbnailUrl = LinkFixture.validPreviewUrlOf(resolver),
                        ),
                    )
                reminderAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            reminderAt = RandomFixture.randomFutureInstantAfterTomorrow(),
                        ),
                    )
                plainAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(linkId = link.id!!, ownerId = user.id!!, reminderAt = null),
                    )
                notificationRepository.insert(
                    Notification.action(action = reminderAction, linkTitle = link.title, linkUrl = link.url)!!,
                )
                val job =
                    jobRepository.insert(
                        AiFixture.createPendingAiJobOf(
                            link = link,
                            userProviderId = provider.id!!,
                            modelId = model.id!!,
                        ),
                    )
                candidate = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
                completion =
                    AiFixture.createAiSummaryCompletionOf(job = job, link = link, candidateFolderId = candidate.id)
            }

            fun serviceWith(notificationRepository: NotificationRepository): CompleteAiSummaryService =
                CompleteAiSummaryService(
                    tx = koinGet(),
                    aiJobRepository = jobRepository,
                    dailyUsageRepository = usageRepository,
                    folderRepository = folderRepository,
                    folderMemberRepository = memberRepository,
                    linkRepository = linkRepository,
                    actionRepository = actionRepository,
                    scheduleActionNotificationService =
                        ScheduleActionNotificationService(
                            tx = koinGet(),
                            notificationRepository = notificationRepository,
                            linkRepository = linkRepository,
                            taskScheduler = koinGet<TaskScheduler>(),
                        ),
                    urlResolver = resolver,
                    log = LoggerFactory.getLogger(CompleteAiSummaryService::class.java),
                )

            fun completionWithActions(actions: List<AiSummaryAction>): AiSummaryCompletion =
                completion.copy(
                    response =
                        completion.response
                            .copy(actions = actions),
                )

            suspend fun inputActions(): List<Action> =
                actionRepository
                    .findAllByLinkId(link.id!!)
                    .filter { it.id == reminderAction.id || it.id == plainAction.id }

            suspend fun aiActions(): List<Action> =
                actionRepository
                    .findAllByLinkId(
                        link.id!!,
                    ).filterNot { it.id == reminderAction.id || it.id == plainAction.id }

            suspend fun pendingOf(action: Action): List<Notification> =
                notificationRepository.findPendingByContext(
                    context = NotificationContext.ACTION,
                    contextId = action.id!!,
                )

            When("AI 결과가 액션을 만들면") {
                val complete = suspend { service.complete(completion) }
                Then("링크는 AI 결과로 바뀌고 메모와 입력한 액션은 그대로이며 AI 액션이 더해진다") {
                    complete()
                    val actual = linkRepository.findById(link.id!!)!!
                    actual.title shouldBe completion.response.title
                    actual.summary shouldBe completion.response.summary
                    actual.tags shouldBe
                        completion.response.tags
                            .distinct()
                    actual.folderId shouldBe candidate.id
                    actual.status shouldBe LinkStatus.A
                    actual.memo shouldBe link.memo
                    inputActions().map {
                        listOf(
                            it.id,
                            it.title,
                            it.reminderAt,
                            it.repeatUntil,
                            it.repeatDays,
                            it.repeatTime,
                        )
                    } shouldContainExactlyInAnyOrder
                        listOf(
                            reminderAction,
                            plainAction,
                        ).map { listOf(it.id, it.title, it.reminderAt, it.repeatUntil, it.repeatDays, it.repeatTime) }
                    aiActions().map { it.title } shouldBe
                        completion.response.actions
                            .map { it.title }
                }
            }

            When("AI 액션 제목이 입력한 액션과 같으면") {
                val sameTitleCompletion =
                    suspend {
                        completionWithActions(listOf(AiSummaryAction(title = reminderAction.title, reminderAt = null)))
                    }
                Then("두 액션이 모두 남는다") {
                    service.complete(sameTitleCompletion())
                    actionRepository
                        .findAllByLinkId(link.id!!)
                        .count { it.title == reminderAction.title } shouldBe 2
                }
            }

            When("완료하면") {
                val complete = suspend { service.complete(completion) }
                Then("알림 시각이 있는 입력 액션의 대기 알림이 AI 결과 제목으로 하나 있고 알림 시각 없는 액션엔 알림이 없다") {
                    val result = complete()
                    val pending = pendingOf(reminderAction)
                    pending shouldHaveSize 1
                    pending
                        .single()
                        .willFireAt shouldBe reminderAction.reminderAt
                    pending
                        .single()
                        .message shouldBe
                        Notification
                            .action(
                                action = reminderAction,
                                linkTitle = completion.response.title,
                                linkUrl = link.url,
                            )!!
                            .message
                    pendingOf(plainAction) shouldHaveSize 0
                    result.schedulingFailed shouldBe false
                }
            }

            When("완료 뒤 알림을 다시 만들면") {
                val replacedActionIds = mutableListOf<Long>()
                val spyService =
                    serviceWith(
                        object : NotificationRepository by notificationRepository {
                            override suspend fun deletePendingByContext(
                                context: NotificationContext,
                                contextId: Long,
                            ): List<Long> {
                                replacedActionIds.add(contextId)
                                return notificationRepository.deletePendingByContext(
                                    context = context,
                                    contextId = contextId,
                                )
                            }
                        },
                    )
                val complete = suspend { spyService.complete(completion) }
                Then("이번 AI 액션의 대기 알림은 하나뿐이고 다시 만드는 대상에서 빠진다") {
                    replacedActionIds.clear()
                    complete()
                    val aiAction = aiActions().single()
                    pendingOf(aiAction) shouldHaveSize 1
                    replacedActionIds shouldContainExactlyInAnyOrder listOf(reminderAction.id!!, plainAction.id!!)
                }
            }

            When("AI 결과에 액션이 없으면") {
                val complete = suspend { service.complete(completionWithActions(emptyList())) }
                Then("입력한 액션의 대기 알림이 AI 결과 제목으로 다시 만들어진다") {
                    complete()
                    aiActions() shouldHaveSize 0
                    pendingOf(reminderAction)
                        .single()
                        .message shouldBe
                        Notification
                            .action(
                                action = reminderAction,
                                linkTitle = completion.response.title,
                                linkUrl = link.url,
                            )!!
                            .message
                }
            }

            When("입력한 액션의 알림 재예약이 실패하면") {
                val failingService =
                    serviceWith(
                        object : NotificationRepository by notificationRepository {
                            override suspend fun deletePendingByContext(
                                context: NotificationContext,
                                contextId: Long,
                            ): List<Long> = throw IllegalStateException("replace failed")
                        },
                    )
                val complete = suspend { failingService.complete(completion) }
                Then("링크 AI 결과와 AI 액션은 저장되고 schedulingFailed가 true다") {
                    val result = complete()
                    result.schedulingFailed shouldBe true
                    linkRepository
                        .findById(link.id!!)!!
                        .status shouldBe LinkStatus.A
                    aiActions().map { it.title } shouldBe
                        completion.response.actions
                            .map { it.title }
                    pendingOf(aiActions().single()) shouldHaveSize 1
                }
            }

            When("링크는 있지만 작업만 먼저 삭제되면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    AiJobs.deleteWhere { AiJobs.id eq completion.snapshot.jobId }
                }
                val complete = suspend { service.complete(completion) }
                Then("메모와 입력한 액션, 그 대기 알림 문구가 그대로다") {
                    complete()
                    linkRepository
                        .findById(link.id!!)!!
                        .memo shouldBe link.memo
                    inputActions() shouldHaveSize 2
                    pendingOf(reminderAction)
                        .single()
                        .message shouldBe
                        Notification
                            .action(action = reminderAction, linkTitle = link.title, linkUrl = link.url)!!
                            .message
                }
            }
        }
    })
