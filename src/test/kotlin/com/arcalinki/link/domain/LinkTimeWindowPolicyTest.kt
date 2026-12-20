package com.arcalinki.link.domain

import com.arcalinki.support.fixture.RandomFixture
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class LinkTimeWindowPolicyTest :
    BehaviorSpec({
        Given("링크 시간 기준을 계산할 시각") {
            val now = RandomFixture.randomPastInstant()
            val policy = LinkTimeWindowPolicy(now)

            When("최근 저장 기준 시각을 조회하면") {
                Then("기준 시각은 96시간 전이다") {
                    policy.recentSince() shouldBe now - 96.hours
                }
            }

            When("최근 저장 필터를 켜면") {
                Then("기준 시각은 96시간 전이다") {
                    policy.recentSince(isRecent = true) shouldBe now - 96.hours
                }
            }

            When("최근 저장 필터를 끄거나 생략하면") {
                Then("기준 시각을 적용하지 않는다") {
                    policy.recentSince(isRecent = false) shouldBe null
                    policy.recentSince(isRecent = null) shouldBe null
                }
            }

            When("자주 찾는 링크의 기준을 조회하면") {
                Then("기준 시각은 14일 전이고 최소 열람 수는 3회다") {
                    policy.frequentViewSince() shouldBe now - 14.days
                    MIN_FREQUENT_VIEW_COUNT shouldBe 3L
                }
            }

            When("잊고 있던 링크의 기준을 조회하면") {
                Then("저장 기준 시각은 90일 전이고 열람 기준 시각은 60일 전이다") {
                    policy.forgottenSavedAtOrBefore() shouldBe now - 90.days
                    policy.forgottenViewedAtOrBefore() shouldBe now - 60.days
                }
            }
        }
    })
