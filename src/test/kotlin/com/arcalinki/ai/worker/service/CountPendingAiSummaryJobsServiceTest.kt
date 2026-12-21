package com.arcalinki.ai.worker.service

import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.insertAiContext
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class CountPendingAiSummaryJobsServiceTest :
    BaseServiceTest({
        val service = koinGet<CountPendingAiSummaryJobsService>()
        val aiJobRepository = koinGet<AiJobRepository>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()

        Given("시작 여부가 다른 작업들") {
            var originalCount = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                originalCount = aiJobRepository.countNotStarted()
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val (key, model) =
                    insertAiContext(
                        userId = user.id!!,
                        aiProviderRepository = koinGet<AiProviderRepository>(),
                        availableModelRepository = koinGet<AvailableModelRepository>(),
                        userProviderRepository = koinGet<UserProviderRepository>(),
                    )
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id))
                listOf(null, RandomFixture.randomPastInstant()).forEach { startedAt ->
                    aiJobRepository.insert(
                        AiJob(
                            linkId = link.id!!,
                            userProviderId = key.id!!,
                            requestModelId = model.id!!,
                            requestedUrl = link.url,
                            prompt = RandomFixture.randomSentenceWithMax(1000),
                            startedAt = startedAt,
                        ),
                    )
                }
            }

            When("대기량을 조회하면") {
                Then("미시작 작업만 집계한다") {
                    val count = service.count()

                    count shouldBe originalCount + 1
                    count shouldBe aiJobRepository.countNotStarted()
                }
            }
        }
    })
