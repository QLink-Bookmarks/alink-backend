package com.arcalinki.ai.worker.service

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.dto.AiSummaryCompletion
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.notification.worker.TaskScheduler
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.insertAiContext
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import org.slf4j.LoggerFactory

class CompleteAiSummaryServiceRegressionTest :
    BaseServiceTest({
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val memberRepository = koinGet<FolderMemberRepository>()
        val jobRepository = koinGet<AiJobRepository>()
        val usageRepository = koinGet<DailyUsageRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val resolver = koinGet<PreviewImageUrlResolver>()

        Given("메모와 입력한 액션이 있는 생성 중 링크와 진행 중인 AI 작업") {
            lateinit var link: Link
            lateinit var completion: AiSummaryCompletion

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val (provider, model) =
                    insertAiContext(
                        userId = userId,
                        aiProviderRepository = koinGet<AiProviderRepository>(),
                        availableModelRepository = koinGet<AvailableModelRepository>(),
                        userProviderRepository = koinGet<UserProviderRepository>(),
                    )
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = userId,
                            memo = RandomFixture.randomSentenceWithMax(1000),
                            status = LinkStatus.G,
                            thumbnailUrl = LinkFixture.validPreviewUrlOf(resolver),
                        ),
                    )
                val reminderAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = userId,
                            reminderAt = RandomFixture.randomFutureInstantAfterTomorrow(),
                        ),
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
                val candidate = folderRepository.insert(FolderFixture.createValidUnsharedFolder(userId))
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
                Then("작업과 링크 완료 상태를 보존하고 예약 실패를 반환한다") {
                    val result = complete()
                    result.schedulingFailed shouldBe true
                    jobRepository
                        .findById(completion.snapshot.jobId)!!
                        .status shouldBe AiJobStatus.C
                    linkRepository
                        .findById(link.id!!)!!
                        .status shouldBe LinkStatus.A
                }
            }
        }
    })
