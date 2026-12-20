package com.arcalinki.ai.domain

import com.arcalinki.support.fixture.RandomFixture
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AiJobFailureTest :
    BehaviorSpec({
        Given("AI 작업의 실패한 모델 시도") {
            val aiJobId = RandomFixture.randomId()
            val modelId = RandomFixture.randomId()
            val round = RandomFixture.randomInt(1, 5)

            mapOf(
                AiFailureDetail.SOURCE_NOT_FOUND to true,
                AiFailureDetail.PROVIDER_TIMEOUT to false,
            ).forEach { (detail, stopsRetry) ->
                When("${detail.name} 사유를 시도에 기록하면") {
                    val failure =
                        AiJobFailure.forAttempt(
                            aiJobId = aiJobId,
                            modelId = modelId,
                            round = round,
                            reasonDetail = detail,
                        )

                    Then("실패한 시도 정보와 재시도 여부를 보관한다") {
                        failure.reasonDetail shouldBe detail
                        failure.aiJobId shouldBe aiJobId
                        failure.modelId shouldBe modelId
                        failure.round shouldBe round
                        failure.stopsRetry() shouldBe stopsRetry
                    }
                }
            }
        }
    })
