package com.qlink.ai.service

import com.qlink.ai.domain.AvailableModel
import com.qlink.ai.domain.UserProvider
import com.qlink.ai.dto.AiSummaryRequest
import com.qlink.ai.repository.AiJobRepository
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.AvailableModelRepository
import com.qlink.ai.repository.UserProviderRepository
import com.qlink.ai.worker.service.CompleteAiSummaryService
import com.qlink.folder.repository.FolderRepository
import com.qlink.link.domain.Link
import com.qlink.link.domain.LinkStatus
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiFixture
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.insertAiContext
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout

class AiLinkVersionServiceTest :
    BaseServiceTest({
        val versions = koinGet<LinkVersionRepository>()
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val links = koinGet<LinkRepository>()
        val jobs = koinGet<AiJobRepository>()
        val providers = koinGet<AiProviderRepository>()
        val models = koinGet<AvailableModelRepository>()
        val userProviders = koinGet<UserProviderRepository>()
        val update = koinGet<UpdateLinkAiSummaryService>()
        val complete = koinGet<CompleteAiSummaryService>()
        val commandChannel = koinGet<Channel<Long>>()

        Given("AI 제공자를 연결한 로그인 사용자와 정리를 기다리는 링크") {
            var ownerId = 0L
            lateinit var provider: UserProvider
            lateinit var model: AvailableModel
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = users.insert(UserFixture.createRandomValidUser()).id!!
                val context =
                    insertAiContext(
                        userId = ownerId,
                        aiProviderRepository = providers,
                        availableModelRepository = models,
                        userProviderRepository = userProviders,
                    )
                provider = context.first
                model = context.second
                link =
                    links.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = ownerId,
                            status = LinkStatus.G,
                            workModelId = model.id,
                            thumbnailUrl = null,
                        ),
                    )
            }

            suspend fun completionFor(candidateFolderId: Long?) =
                AiFixture.createAiSummaryCompletionOf(
                    job =
                        jobs.insert(
                            AiFixture.createPendingAiJobOf(link = link, userProviderId = provider.id!!, modelId = model.id!!),
                        ),
                    link = link,
                    candidateFolderId = candidateFolderId,
                )

            When("새 링크에 AI 정리를 요청하면") {
                Then("사용자의 버전이 오른다") {
                    val request = AiSummaryRequest(userProviderId = provider.id!!, modelId = model.id!!, url = RandomFixture.randomUrl())
                    update.updateLinkAiSummary(ownerId, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("기존 링크의 주소를 바꿔 AI 정리를 요청하면") {
                Then("사용자의 버전이 오른다") {
                    val request =
                        AiSummaryRequest(
                            id = link.id,
                            userProviderId = provider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                    update.updateLinkAiSummary(ownerId, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("기존 링크의 주소와 폴더를 유지한 채 AI 정리를 요청하면") {
                Then("사용자의 버전이 유지된다") {
                    val request = AiSummaryRequest(id = link.id, userProviderId = provider.id!!, modelId = model.id!!, url = link.url)
                    update.updateLinkAiSummary(ownerId, request)
                    withTimeout(1_000) { commandChannel.receive() }
                    versions.findVersion(ownerId) shouldBe 0L
                }
            }

            When("AI 결과가 링크를 다른 폴더로 옮기면") {
                Then("소유자의 버전이 오른다") {
                    val target = folders.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                    val completion = completionFor(target.id)
                    complete.complete(completion.copy(response = completion.response.copy(todos = emptyList())))
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("AI 결과가 액션을 만들면") {
                Then("소유자의 버전이 오른다") {
                    complete.complete(completionFor(candidateFolderId = null))
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("AI 결과가 폴더를 바꾸지 않고 액션도 만들지 않으면") {
                Then("소유자의 버전이 유지된다") {
                    val completion = completionFor(candidateFolderId = null)
                    complete.complete(completion.copy(response = completion.response.copy(todos = emptyList())))
                    versions.findVersion(ownerId) shouldBe 0L
                }
            }
        }
    })
