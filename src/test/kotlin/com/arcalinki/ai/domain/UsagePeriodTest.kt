package com.arcalinki.ai.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Instant

class UsagePeriodTest :
    BehaviorSpec({
        Given("조회 기간을 만들 때") {
            val startDate =
                RandomFixture
                    .randomDateTime()
                    .toLocalDate()
            val firstDayStart = Instant.parse("${startDate}T00:00:00Z")

            When("시작일과 종료일이 같으면") {
                Then("그날 하루를 양 끝으로 하는 기간이 만들어진다") {
                    val period = UsagePeriod.create(startDate = startDate.toString(), endDate = startDate.toString())
                    period.firstDayStart shouldBe firstDayStart
                    period.lastDayStart shouldBe firstDayStart
                }
            }

            When("종료일이 시작일보다 뒤이면") {
                val endDate = startDate.plusDays(RandomFixture.randomLong(1, 364))

                Then("두 날짜를 양 끝으로 포함하는 기간이 만들어진다") {
                    val period = UsagePeriod.create(startDate = startDate.toString(), endDate = endDate.toString())
                    period.firstDayStart shouldBe firstDayStart
                    period.lastDayStart shouldBe Instant.parse("${endDate}T00:00:00Z")
                }
            }

            When("종료일이 시작일보다 앞서면") {
                val create = {
                    UsagePeriod.create(
                        startDate = startDate.toString(),
                        endDate =
                            startDate
                                .minusDays(RandomFixture.randomLong(1, 365))
                                .toString(),
                    )
                }

                Then("기간 순서 오류를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_USAGE_PERIOD_INVERTED.message) { create() }
                }
            }

            When("양 끝을 포함한 날짜 수가 366이면") {
                val endDate = startDate.plusDays(365)

                Then("기간이 만들어진다") {
                    val period = UsagePeriod.create(startDate = startDate.toString(), endDate = endDate.toString())
                    period.firstDayStart shouldBe firstDayStart
                    period.lastDayStart shouldBe Instant.parse("${endDate}T00:00:00Z")
                }
            }

            When("양 끝을 포함한 날짜 수가 367이면") {
                val create = {
                    UsagePeriod.create(
                        startDate = startDate.toString(),
                        endDate =
                            startDate
                                .plusDays(366)
                                .toString(),
                    )
                }

                Then("기간 최대 일수 오류를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_USAGE_PERIOD_OVER_MAX.message) { create() }
                }
            }

            When("2월 29일을 지나는 366일 구간이면") {
                Then("기간이 만들어진다") {
                    val period = UsagePeriod.create(startDate = "2023-03-01", endDate = "2024-02-29")
                    period.firstDayStart shouldBe Instant.parse("2023-03-01T00:00:00Z")
                    period.lastDayStart shouldBe Instant.parse("2024-02-29T00:00:00Z")
                }
            }
        }
    })
