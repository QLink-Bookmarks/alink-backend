package com.qlink.link.repository

import com.qlink.ai.domain.AiFailureDetail
import com.qlink.ai.domain.AiJobFailure
import com.qlink.ai.repository.AiJobFailureRepository
import com.qlink.ai.repository.AiJobRepository
import com.qlink.ai.repository.table.AiJobFailures
import com.qlink.common.error.BusinessException
import com.qlink.folder.repository.FolderRepository
import com.qlink.link.domain.Link
import com.qlink.link.domain.LinkStatus
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiFixture
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.insertAiContext
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.time.Clock

class DbLinkRepositoryTest :
    BaseServiceTest({
        val links = koinGet<LinkRepository>()
        val jobs = koinGet<AiJobRepository>()
        val failures = koinGet<AiJobFailureRepository>()
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()

        Given("실패한 시도와 작업 두 개가 있고 마지막 작업을 가리키는 링크") {
            lateinit var link: Link
            lateinit var jobIds: List<Long>

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val ownerId =
                    users
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val folderId =
                    folders
                        .insert(FolderFixture.createValidUnsharedFolder(ownerId))
                        .id!!
                val (provider, model) =
                    insertAiContext(
                        userId = ownerId,
                        aiProviderRepository = koinGet(),
                        availableModelRepository = koinGet(),
                        userProviderRepository = koinGet(),
                    )
                link =
                    links.insert(
                        LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = folderId, status = LinkStatus.F),
                    )
                val reason = AiFailureDetail.PROVIDER_RATE_LIMITED
                jobIds =
                    List(2) {
                        val pending =
                            AiFixture.createPendingAiJobOf(
                                link = link,
                                userProviderId = provider.id!!,
                                modelId = model.id!!,
                            )
                        val job =
                            jobs.insert(
                                pending.fail(
                                    completedAt =
                                        Clock.System
                                            .now(),
                                    reasonDetail = reason,
                                ),
                            )
                        val jobId = job.id!!
                        failures.insert(
                            AiJobFailure(aiJobId = jobId, modelId = model.id!!, round = 1, reasonDetail = reason),
                        )
                        jobId
                    }
                links.updateAiStatus(linkId = link.id!!, status = LinkStatus.F, lastAiJobId = jobIds.last())
            }

            suspend fun assertDeleted() {
                links.findById(link.id!!) shouldBe null
                jobs.findAllByLinkId(link.id!!) shouldBe emptyList()
                AiJobFailures
                    .selectAll()
                    .where { AiJobFailures.aiJobId inList jobIds }
                    .count() shouldBe 0L
            }

            When("링크를 지우면") {
                val delete = suspend { links.deleteById(link.id!!) }
                Then("링크와 작업, 실패 시도 기록이 삭제된다") {
                    shouldNotThrow<BusinessException> { delete() }
                    assertDeleted()
                }
            }

            When("폴더의 링크를 일괄 삭제하면") {
                val delete = suspend { links.deleteAllByFolderId(link.folderId!!) }
                Then("링크와 작업, 실패 시도 기록이 삭제된다") {
                    shouldNotThrow<BusinessException> { delete() }
                    assertDeleted()
                }
            }

            When("링크 소유자를 삭제하면") {
                val delete = suspend { users.deleteById(link.ownerId) }
                Then("링크와 작업, 실패 시도 기록이 삭제된다") {
                    shouldNotThrow<BusinessException> { delete() }
                    assertDeleted()
                }
            }
        }
    })
