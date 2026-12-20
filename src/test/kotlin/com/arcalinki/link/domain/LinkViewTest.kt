package com.arcalinki.link.domain

import com.arcalinki.support.fixture.RandomFixture
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class LinkViewTest :
    BehaviorSpec({
        Given("링크를 열람한 사용자와 시각") {
            val linkId = RandomFixture.randomId()
            val userId = RandomFixture.randomId()
            val viewedAt = RandomFixture.randomPastInstant()

            When("열람 기록을 생성하면") {
                val view = LinkView(linkId = linkId, userId = userId, viewedAt = viewedAt)

                Then("링크와 사용자 및 열람 시각을 보관하고 아직 저장 ID를 갖지 않는다") {
                    view.linkId shouldBe linkId
                    view.userId shouldBe userId
                    view.viewedAt shouldBe viewedAt
                    view.id shouldBe null
                }
            }
        }
    })
