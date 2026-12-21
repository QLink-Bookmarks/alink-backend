package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.dto.PatchActionRequest
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class PatchActionServiceTest :
    BaseServiceTest({
        val service = koinGet<PatchActionService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleActionNotificationService = koinGet<ScheduleActionNotificationService>()

        Given("로그인 사용자의 반복 액션") {
            lateinit var action: Action

            beforeTest {
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                action =
                    actionRepository.insert(
                        ActionFixture.createRepeatingActionOf(linkId = link.id!!, ownerId = user.id!!),
                    )
            }

            When("제목만 보내면") {
                val request = PatchActionRequest(title = RandomFixture.randomSentenceWithMax(50))

                Then("제목이 저장되고 기존 반복 설정과 시간대가 유지된다") {
                    service.patchAction(action.ownerId, action.id!!, request)
                    val stored =
                        actionRepository
                            .findById(action.id!!)
                            .shouldNotBeNull()

                    stored.title shouldBe request.title
                    stored.linkId shouldBe action.linkId
                    stored.ownerId shouldBe action.ownerId
                    stored.completedAt shouldBe action.completedAt
                    stored.repeatUntil shouldBe action.repeatUntil
                    stored.repeatDays shouldBe action.repeatDays
                    stored.repeatTime shouldBe action.repeatTime
                    stored.repeatTimezone shouldBe action.repeatTimezone
                }
            }

            When("제목만 보내고 응답을 받으면") {
                val request = PatchActionRequest(title = RandomFixture.randomSentenceWithMax(50))

                Then("알림 시각과 반복 시간대를 포함해 응답이 저장값과 같다") {
                    val response = service.patchAction(action.ownerId, action.id!!, request)
                    val stored =
                        actionRepository
                            .findById(action.id!!)
                            .shouldNotBeNull()

                    response.id shouldBe stored.id
                    response.title shouldBe stored.title
                    response.completedAt shouldBe stored.completedAt
                    response.reminderAt shouldBe
                        stored.reminderAt
                            .shouldNotBeNull()
                    response.repeatUntil shouldBe stored.repeatUntil
                    response.repeatDays shouldBe stored.repeatDays
                    response.repeatTime shouldBe
                        stored.repeatTime
                            ?.toString()
                    response.repeatTimezone shouldBe
                        stored.repeatTimezone
                            ?.id
                }
            }
        }

        Given("로그인 사용자의 지난 알림 액션") {
            lateinit var action: Action

            beforeTest {
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                action =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            reminderAt = RandomFixture.randomPastInstant(),
                        ),
                    )
                scheduleActionNotificationService.createForAction(action)
            }

            When("제목만 보내면") {
                val request = PatchActionRequest(title = RandomFixture.randomSentenceWithMax(50))

                Then("제목이 저장되고 지난 알림 시각이 유지된다") {
                    service.patchAction(action.ownerId, action.id!!, request)
                    val stored =
                        actionRepository
                            .findById(action.id!!)
                            .shouldNotBeNull()

                    stored.title shouldBe request.title
                    stored.reminderAt shouldBe action.reminderAt
                }
            }

            When("알림을 미래 시각으로 바꾸면") {
                val reminderAt =
                    RandomFixture
                        .randomFutureInstantAfterTomorrow()
                        .truncatedToSecond()
                val request = PatchActionRequest(reminderAt = reminderAt)

                Then("액션과 예약된 알림에 새 시각이 저장된다") {
                    service.patchAction(action.ownerId, action.id!!, request)
                    val stored =
                        actionRepository
                            .findById(action.id!!)
                            .shouldNotBeNull()
                    val pending = notificationRepository.findPendingByContext(NotificationContext.ACTION, action.id!!)

                    stored.reminderAt shouldBe reminderAt
                    pending
                        .single()
                        .willFireAt shouldBe reminderAt
                }
            }

            When("같은 알림 수정 요청을 두 번 보내면") {
                val reminderAt =
                    RandomFixture
                        .randomFutureInstantAfterTomorrow()
                        .truncatedToSecond()
                val request = PatchActionRequest(reminderAt = reminderAt)

                Then("저장값은 한 번 보냈을 때와 같고 알림은 하나만 예약된다") {
                    service.patchAction(action.ownerId, action.id!!, request)
                    val once =
                        actionRepository
                            .findAllByLinkIdForLinkDetail(action.linkId)
                            .single()
                    service.patchAction(action.ownerId, action.id!!, request)
                    val twice =
                        actionRepository
                            .findAllByLinkIdForLinkDetail(action.linkId)
                            .single()
                    val pending = notificationRepository.findPendingByContext(NotificationContext.ACTION, action.id!!)

                    twice shouldBe once
                    once.reminderAt shouldBe reminderAt
                    pending
                        .single()
                        .willFireAt shouldBe reminderAt
                }
            }
        }

        Given("존재하지 않는 로그인 사용자") {
            val loginId = RandomFixture.randomId()
            val actionId = RandomFixture.randomId()

            When("부분 수정하면") {
                val patch = suspend { service.patchAction(loginId, actionId, PatchActionRequest()) }

                Then("사용자 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) {
                        patch()
                    }
                }
            }
        }

        Given("로그인 사용자와 존재하지 않는 액션") {
            lateinit var user: User
            val actionId = RandomFixture.randomId()

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("부분 수정하면") {
                val patch = suspend { service.patchAction(user.id!!, actionId, PatchActionRequest()) }

                Then("액션 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_NOT_FOUND.message) {
                        patch()
                    }
                }
            }
        }
    })
