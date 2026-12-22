package com.arcalinki.ai.worker.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiFailureReason
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.dto.AiSummaryRequest
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.ai.repository.table.AiJobs
import com.arcalinki.ai.service.UpdateLinkAiSummaryService
import com.arcalinki.common.error.BusinessException
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.insertAiContext
import com.arcalinki.support.koinGet
import com.arcalinki.support.searchTextOf
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select
import java.net.URI
import kotlin.time.Clock

class FailAiSummaryServiceTest :
    BaseServiceTest({
        val service = koinGet<FailAiSummaryService>()
        val userRepository = koinGet<UserRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val jobRepository = koinGet<AiJobRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val requestService = koinGet<UpdateLinkAiSummaryService>()
        val completeService = koinGet<CompleteAiSummaryService>()
        val commandChannel = koinGet<Channel<Long>>()

        listOf(false, true).forEach { hasPreviousSummary ->
            Given(if (hasPreviousSummary) "이전 정리로 제목이 생긴 링크의 재정리 요청" else "새 링크의 AI 정리 요청") {
                lateinit var provider: UserProvider
                lateinit var model: AvailableModel
                var previousLink: Link? = null
                val url = RandomFixture.randomUrl()
                val now = RandomFixture.randomPastInstant()
                val reason = AiFailureDetail.PROVIDER_RATE_LIMITED

                suspend fun requestSummary(
                    title: String? = null,
                    linkId: Long? = null,
                ): AiJob {
                    requestService.updateLinkAiSummary(
                        loginId = provider.userId,
                        request =
                            AiSummaryRequest(
                                id = linkId,
                                userProviderId = provider.id!!,
                                modelId = model.id!!,
                                url = url,
                                title = title,
                            ),
                    )
                    val jobId = withTimeout(1_000) { commandChannel.receive() }
                    return jobRepository.findById(jobId)!!
                }

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val user = userRepository.insert(UserFixture.createRandomValidUser())
                    val context =
                        insertAiContext(
                            userId = user.id!!,
                            aiProviderRepository = koinGet<AiProviderRepository>(),
                            availableModelRepository = koinGet<AvailableModelRepository>(),
                            userProviderRepository = koinGet<UserProviderRepository>(),
                        )
                    provider = context.first
                    model = context.second
                    if (hasPreviousSummary) {
                        val job = requestSummary()
                        val link = linkRepository.findById(job.linkId)!!
                        val completion =
                            AiFixture.createAiSummaryCompletionOf(job = job, link = link, candidateFolderId = null)
                        completeService.complete(completion)
                        previousLink = linkRepository.findById(job.linkId)!!
                        previousLink?.title shouldBe completion.response.title
                        previousLink?.status shouldBe LinkStatus.A
                    }
                }

                When("제목을 넣은 요청이 실패하면") {
                    val title = RandomFixture.randomSentenceWithMax(100)
                    val fail: suspend (Long) -> Unit = { jobId ->
                        service.fail(jobId = jobId, reasonDetail = reason, now = now)
                    }

                    Then("입력한 제목을 유지하고 실패 상태와 사유, 마지막 작업을 저장한다") {
                        val job = requestSummary(title = title, linkId = previousLink?.id)
                        shouldNotThrow<BusinessException> { fail(job.id!!) }

                        val actualLink = linkRepository.findById(job.linkId)!!
                        val actualJob = jobRepository.findById(job.id!!)!!
                        actualLink.title shouldBe title
                        actualLink.status shouldBe LinkStatus.F
                        actualLink.lastAiJobId shouldBe job.id
                        actualJob.status shouldBe AiJobStatus.F
                        actualJob.reasonDetail shouldBe reason
                    }
                }

                When("제목을 넣지 않은 요청이 실패하면") {
                    val fail: suspend (Long) -> Unit = { jobId ->
                        service.fail(jobId = jobId, reasonDetail = reason, now = now)
                    }

                    Then("호스트를 포함한 실패 제목을 저장한다") {
                        val job = requestSummary(linkId = previousLink?.id)
                        shouldNotThrow<BusinessException> { fail(job.id!!) }

                        val actualLink = linkRepository.findById(job.linkId)!!
                        actualLink.title shouldBe "AI 생성 실패 - ${URI(url).host}"
                        actualLink.status shouldBe LinkStatus.F
                        actualLink.lastAiJobId shouldBe job.id
                    }
                }
            }
        }

        Given("진행 중인 요약 작업과 링크") {
            lateinit var link: Link
            lateinit var job: AiJob

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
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
                            folderId = folder.id,
                            status = LinkStatus.G,
                        ),
                    )
                job =
                    jobRepository.insert(
                        AiFixture.createPendingAiJobOf(
                            link = link,
                            userProviderId = provider.id!!,
                            modelId = model.id!!,
                        ),
                    )
            }

            When("실패를 저장하면") {
                val reason = AiFailureDetail.PROVIDER_RATE_LIMITED
                val now =
                    Clock.System
                        .now()
                val fail = suspend { service.fail(jobId = job.id!!, reasonDetail = reason, now = now) }

                Then("작업에 실패 사유를 저장하고 링크의 요약과 주소, 폴더를 유지한다") {
                    shouldNotThrow<BusinessException> { fail() }
                    val actualJob = jobRepository.findById(job.id!!)!!
                    val actual = linkRepository.findById(link.id!!)!!

                    actualJob.status shouldBe AiJobStatus.F
                    actualJob.completedAt
                        .truncatedToSecond() shouldBe now.truncatedToSecond()
                    actualJob.reasonDetail shouldBe reason
                    AiJobs
                        .select(AiJobs.reason)
                        .where { AiJobs.id eq job.id!! }
                        .single()[AiJobs.reason] shouldBe
                        AiFailureReason.REQUEST_REJECTED
                    actual.title shouldBe "AI 생성 실패 - ${URI(link.url).host}"
                    actual.summary shouldBe link.summary
                    actual.status shouldBe LinkStatus.F
                    actual.url shouldBe link.url
                    actual.folderId shouldBe link.folderId
                    actual.memo shouldBe link.memo
                    actual.tags shouldBe link.tags
                    actual.lastAiJobId shouldBe job.id
                    searchTextOf(link.id!!) shouldBe
                        listOf(
                            actual.title,
                            link.url,
                            link.tags
                                .joinToString(" "),
                            link.summary
                                .orEmpty(),
                            link.memo
                                .orEmpty(),
                        ).joinToString(" ")
                }
            }

            When("작업이 없으면") {
                val fail =
                    suspend {
                        service.fail(
                            jobId = RandomFixture.randomId(),
                            reasonDetail = AiFailureDetail.UNCLASSIFIED,
                            now =
                                Clock.System
                                    .now(),
                        )
                    }

                Then("아무것도 바꾸지 않고 끝난다") {
                    shouldNotThrow<BusinessException> { fail() }
                    val actualJob = jobRepository.findById(job.id!!)!!
                    val actual = linkRepository.findById(link.id!!)!!

                    actualJob.status shouldBe AiJobStatus.P
                    actual.title shouldBe link.title
                    actual.summary shouldBe link.summary
                    actual.status shouldBe LinkStatus.G
                }
            }

            When("링크가 삭제돼 작업도 cascade로 없으면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    linkRepository.deleteById(link.id!!)
                }

                val fail =
                    suspend {
                        service.fail(
                            jobId = job.id!!,
                            reasonDetail = AiFailureDetail.UNCLASSIFIED,
                            now =
                                Clock.System
                                    .now(),
                        )
                    }

                Then("아무것도 바꾸지 않고 끝난다") {
                    shouldNotThrow<BusinessException> { fail() }

                    linkRepository.findById(link.id!!) shouldBe null
                    jobRepository.findById(job.id!!) shouldBe null
                }
            }
        }

        Given("메모와 입력한 액션이 있는 생성 중 링크와 진행 중인 요약 작업") {
            lateinit var link: Link
            lateinit var job: AiJob
            lateinit var action: Action
            lateinit var notification: Notification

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
                            summary = null,
                            status = LinkStatus.G,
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
                job =
                    jobRepository.insert(
                        AiFixture.createPendingAiJobOf(
                            link = link,
                            userProviderId = provider.id!!,
                            modelId = model.id!!,
                        ),
                    )
            }

            When("실패를 저장하면") {
                val fail =
                    suspend {
                        service.fail(
                            jobId = job.id!!,
                            reasonDetail = AiFailureDetail.UNCLASSIFIED,
                            now =
                                Clock.System
                                    .now(),
                        )
                    }

                Then("링크는 실패 상태가 되고 메모와 입력한 액션, 대기 알림 문구·시각이 그대로다") {
                    fail()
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

                    actual.status shouldBe LinkStatus.F
                    actual.title shouldBe "AI 생성 실패 - ${URI(link.url).host}"
                    actual.summary shouldBe null
                    actual.memo shouldBe link.memo
                    actualAction.id shouldBe action.id
                    actualAction.title shouldBe action.title
                    actualAction.reminderAt shouldBe action.reminderAt
                    pending.map { it.id } shouldBe listOf(notification.id)
                    pending
                        .single()
                        .message shouldBe notification.message
                    pending
                        .single()
                        .willFireAt shouldBe notification.willFireAt
                }
            }
        }
    })
