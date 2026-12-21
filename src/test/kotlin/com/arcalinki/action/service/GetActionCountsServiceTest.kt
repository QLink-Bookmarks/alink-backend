package com.arcalinki.action.service

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.dto.GetActionCountsResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.getMemberActions
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe
import java.time.LocalTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class GetActionCountsServiceTest :
    BaseServiceTest({
        val getActionCountsService = koinGet<GetActionCountsService>()
        val getActionsService = koinGet<GetActionsService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()

        suspend fun insertOwner(): Long =
            userRepository
                .insert(UserFixture.createRandomValidUser())
                .id!!

        suspend fun insertActionsOf(ownerId: Long): Long {
            val linkId =
                linkRepository
                    .insert(LinkFixture.createRandomLinkOf(ownerId = ownerId))
                    .id!!
            val now =
                Clock.System
                    .now()

            suspend fun insert(
                reminderAt: Instant? = null,
                completedAt: Instant? = null,
                repeatUntil: Instant? = null,
            ): Long =
                actionRepository
                    .insert(
                        ActionFixture.createRandomActionOf(
                            linkId = linkId,
                            ownerId = ownerId,
                            reminderAt = reminderAt,
                            completedAt = completedAt,
                            repeatUntil = repeatUntil,
                            repeatDays = repeatUntil?.let { listOf(RepeatDay.MON) },
                            repeatTime = repeatUntil?.let { LocalTime.of(9, 0) },
                        ),
                    ).id!!

            insert()
            insert(reminderAt = now + 2.hours)
            insert(reminderAt = now - 2.hours)
            insert(reminderAt = now - 3.hours, completedAt = now - 1.hours)
            insert(completedAt = now - 5.hours)
            insert(reminderAt = now - 1.hours, repeatUntil = now + 30.days)
            insert(repeatUntil = now - 1.days)

            return insert(reminderAt = now + 4.hours)
        }

        suspend fun countByListing(
            ownerId: Long,
            status: String,
        ): Int {
            var count = 0
            var cursor: String? = null
            do {
                val page =
                    getActionsService.getMemberActions(
                        loginId = ownerId,
                        status = status,
                        order = null,
                        scrollRequest = ScrollRequest(cursor = cursor, size = 2),
                        isCompleted = null,
                        reminderAt = null,
                    )
                count += page.contents.size
                cursor = page.nextCursor
            } while (cursor != null)
            return count
        }

        Given("로그인 사용자의 알림 없음·지난 알림·앞으로의 알림·완료·반복 액션") {
            When("개수를 조회하면") {
                val ownerId = insertOwner()
                insertActionsOf(ownerId)
                val actual = getActionCountsService.getActionCounts(ownerId)

                Then("상태 규칙대로 센 active·overdue·completed이고 all은 셋의 합이다") {
                    actual shouldBe GetActionCountsResponse(all = 8, active = 4, overdue = 2, completed = 2)
                    actual.all shouldBe actual.active + actual.overdue + actual.completed
                }
            }

            When("같은 데이터로 각 status 목록을 끝까지 조회해 세면") {
                val ownerId = insertOwner()
                insertActionsOf(ownerId)
                val actual = getActionCountsService.getActionCounts(ownerId)
                val listed =
                    listOf(
                        "active",
                        "overdue",
                        "completed",
                    ).map { countByListing(ownerId = ownerId, status = it) }

                Then("개수와 같다") {
                    listed shouldBe listOf(actual.active, actual.overdue, actual.completed)
                }
            }

            When("같은 요청을 두 번 보내면") {
                val ownerId = insertOwner()
                insertActionsOf(ownerId)
                val before =
                    actionRepository
                        .findAllByOwnerId(ownerId)
                        .map { it.id to it.completedAt }
                        .toSet()
                val first = getActionCountsService.getActionCounts(ownerId)
                val second = getActionCountsService.getActionCounts(ownerId)

                Then("같은 값이고 저장된 액션은 그대로다") {
                    second shouldBe first
                    actionRepository
                        .findAllByOwnerId(ownerId)
                        .map { it.id to it.completedAt }
                        .toSet() shouldBe before
                }
            }

            When("미완료 액션 하나를 완료로 바꾼 뒤 다시 조회하면") {
                val ownerId = insertOwner()
                val activeActionId = insertActionsOf(ownerId)
                val before = getActionCountsService.getActionCounts(ownerId)
                val action = actionRepository.findById(activeActionId)!!
                actionRepository.update(
                    action.complete(
                        Clock.System
                            .now(),
                    ),
                )
                val after = getActionCountsService.getActionCounts(ownerId)

                Then("그 액션의 이전 상태 개수가 하나 줄고 completed가 하나 늘며 all은 같다") {
                    after.active shouldBe before.active - 1
                    after.completed shouldBe before.completed + 1
                    after.overdue shouldBe before.overdue
                    after.all shouldBe before.all
                }
            }
        }

        Given("액션이 없는 로그인 사용자") {
            When("개수를 조회하면") {
                val ownerId = insertOwner()
                val actual = getActionCountsService.getActionCounts(ownerId)

                Then("네 값이 모두 0이다") {
                    actual shouldBe GetActionCountsResponse(all = 0, active = 0, overdue = 0, completed = 0)
                }
            }
        }

        Given("다른 사용자의 액션이 함께 있을 때") {
            When("개수를 조회하면") {
                val ownerId = insertOwner()
                insertActionsOf(ownerId)
                insertActionsOf(insertOwner())
                val actual = getActionCountsService.getActionCounts(ownerId)

                Then("다른 사용자의 액션은 세지 않는다") {
                    actual.all shouldBe
                        actionRepository
                            .findAllByOwnerId(ownerId)
                            .size
                    actual shouldBe GetActionCountsResponse(all = 8, active = 4, overdue = 2, completed = 2)
                }
            }
        }

        Given("존재하지 않는 사용자") {
            When("조회하면") {
                val get = suspend { getActionCountsService.getActionCounts(RandomFixture.randomId()) }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) {
                        get()
                    }
                }
            }
        }
    })
