package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.dto.UpdateActionRequest
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.link.domain.Link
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
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.toKotlinInstant

class UpdateActionServiceTest :
    BaseServiceTest({
        val updateActionService = koinGet<UpdateActionService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleActionNotificationService = koinGet<ScheduleActionNotificationService>()

        Given("할 일 수정 서비스 테스트") {
            lateinit var user: User
            lateinit var otherUser: User
            lateinit var link: Link
            lateinit var otherLink: Link
            lateinit var action: Action
            lateinit var otherUserAction: Action
            lateinit var request: UpdateActionRequest

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = otherUser.id!!))
                action =
                    actionRepository.insert(ActionFixture.createRandomActionOf(linkId = link.id!!, ownerId = user.id!!))
                otherUserAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = otherLink.id!!,
                            ownerId = otherUser.id!!,
                        ),
                    )
                request = ActionFixture.createValidUpdateActionRequest(linkId = link.id!!)
            }

            When("본인 할 일 수정을") {
                val update =
                    suspend {
                        updateActionService.updateAction(user.id!!, action.id!!, request)
                    }

                Then("성공한다") {
                    scheduleActionNotificationService.createForAction(action)
                    val response = update()
                    val actual = actionRepository.findById(action.id!!)

                    response.linkId shouldBe request.linkId
                    response.title shouldBe request.title
                    response.reminderAt shouldBe request.reminderAt

                    actual shouldNotBe null
                    actual!!.linkId shouldBe request.linkId
                    actual.title shouldBe request.title
                    actual.reminderAt shouldBe request.reminderAt
                    actual.completedAt shouldBe action.completedAt
                    actual.updatedAt shouldNotBe action.updatedAt

                    val notifications =
                        notificationRepository.findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = action.id!!,
                        )
                    notifications.size shouldBe 1
                    notifications
                        .single()
                        .willFireAt shouldBe actual.reminderAt
                }
            }

            When("다른 본인 링크로 할 일 수정을") {
                val update =
                    suspend {
                        val newLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                        val updateRequest = ActionFixture.createValidUpdateActionRequest(linkId = newLink.id!!)

                        updateActionService.updateAction(user.id!!, action.id!!, updateRequest)

                        newLink.id
                    }

                Then("성공한다") {
                    val expectedLinkId = update()

                    val actual = actionRepository.findById(action.id!!)
                    actual!!.linkId shouldBe expectedLinkId
                }
            }

            When("반복 설정이 있는 할 일 수정을") {
                val ignoredReminderAt =
                    RandomFixture
                        .pastDateTime(3, TimeUnit.DAYS)
                        .toInstant()
                        .toKotlinInstant()
                val repeatUntil =
                    Clock.System
                        .now()
                        .plus(30.days)
                lateinit var updateRequest: UpdateActionRequest
                val update =
                    suspend {
                        updateRequest =
                            UpdateActionRequest(
                                linkId = action.linkId,
                                title = RandomFixture.randomSentenceWithMax(50),
                                reminderAt = ignoredReminderAt,
                                repeatUntil = repeatUntil,
                                repeatDays = listOf(RepeatDay.MON, RepeatDay.WED),
                                repeatTime = "09:15",
                                repeatTimezone = "Asia/Seoul",
                            )
                        updateActionService.updateAction(user.id!!, action.id!!, updateRequest)
                    }

                Then("응답과 저장 데이터에 반복 설정을 반영한다") {
                    scheduleActionNotificationService.createForAction(action)
                    val response = update()
                    val actual = actionRepository.findById(action.id!!)

                    response.reminderAt shouldNotBe ignoredReminderAt
                    response.repeatUntil
                        .truncatedToSecond() shouldBe repeatUntil.truncatedToSecond()
                    response.repeatDays shouldBe updateRequest.repeatDays
                    response.repeatTime shouldBe "09:15"

                    actual shouldNotBe null
                    actual!!.reminderAt shouldNotBe ignoredReminderAt
                    actual.reminderAt shouldNotBe null
                    actual.repeatUntil
                        .truncatedToSecond() shouldBe repeatUntil.truncatedToSecond()
                    actual.repeatDays shouldBe updateRequest.repeatDays
                    actual.repeatTime
                        .toString() shouldBe "09:15"
                    actual.repeatTimezone
                        ?.id shouldBe "Asia/Seoul"

                    val notifications =
                        notificationRepository.findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = action.id!!,
                        )
                    notifications.size shouldBe 1
                    notifications
                        .single()
                        .willFireAt shouldBe actual.reminderAt
                    notifications
                        .single()
                        .willFireAt shouldNotBe ignoredReminderAt
                }
            }

            When("로그인 사용자가 없으면") {
                val invalidUserId = RandomFixture.randomId()
                val update =
                    suspend {
                        updateActionService.updateAction(invalidUserId, action.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) {
                        update()
                    }
                }
            }

            When("할 일이 없으면") {
                val invalidActionId = RandomFixture.randomId()
                val update =
                    suspend {
                        updateActionService.updateAction(user.id!!, invalidActionId, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_NOT_FOUND.message) {
                        update()
                    }
                }
            }

            When("본인 소유 할 일이 아니면") {
                val update =
                    suspend {
                        updateActionService.updateAction(user.id!!, otherUserAction.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DIFFERENT_OWNER.message) {
                        update()
                    }
                }
            }

            When("요청 링크가 다르고 링크가 없으면") {
                val updateRequest = ActionFixture.createValidUpdateActionRequest(linkId = RandomFixture.randomId())
                val update =
                    suspend {
                        updateActionService.updateAction(user.id!!, action.id!!, updateRequest)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_LINK_NOT_FOUND.message) {
                        update()
                    }
                }
            }

            When("요청 링크가 다르고 본인 소유 링크가 아니면") {
                val updateRequest = ActionFixture.createValidUpdateActionRequest(linkId = otherLink.id!!)
                val update =
                    suspend {
                        updateActionService.updateAction(user.id!!, action.id!!, updateRequest)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_DIFFERENT_OWNER.message) {
                        update()
                    }
                }
            }
        }
    })
