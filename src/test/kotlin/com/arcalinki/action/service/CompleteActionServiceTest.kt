package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.NotificationFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.time.toKotlinInstant

class CompleteActionServiceTest :
    BaseServiceTest({
        val completeActionService = koinGet<CompleteActionService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleActionNotificationService = koinGet<ScheduleActionNotificationService>()

        suspend fun notificationsOf(action: Action): List<Notification> =
            notificationRepository.findByContext(
                context = NotificationContext.ACTION,
                contextId = action.id!!,
            )

        Given("할 일 완료 상태 변경 서비스 테스트") {
            lateinit var user: User
            lateinit var otherUser: User
            lateinit var link: Link
            lateinit var otherLink: Link
            lateinit var incompleteAction: Action
            lateinit var completedAction: Action
            lateinit var otherUserAction: Action

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = otherUser.id!!))
                incompleteAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            completedAt = null,
                        ),
                    )
                completedAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            completedAt =
                                RandomFixture
                                    .randomDateTime()
                                    .toInstant()
                                    .toKotlinInstant(),
                        ),
                    )
                otherUserAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = otherLink.id!!,
                            ownerId = otherUser.id!!,
                        ),
                    )
            }

            When("미완료 할 일을 완료하면") {
                val request = ActionFixture.createCompleteActionRequest(isCompleted = true)
                val complete =
                    suspend {
                        completeActionService.completeAction(user.id!!, incompleteAction.id!!, request)
                    }

                Then("완료 시간이 저장된다") {
                    scheduleActionNotificationService.createForAction(incompleteAction)
                    val response = complete()
                    val actual = actionRepository.findById(incompleteAction.id!!)

                    response.completeAt shouldNotBe null
                    actual shouldNotBe null
                    actual!!.completedAt shouldBe response.completeAt
                    response.completedAt shouldBe actual.completedAt
                    actual.isCompleted shouldBe true
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = incompleteAction.id!!,
                        ).size shouldBe 0
                }
            }

            When("완료된 할 일을 다시 완료하면") {
                val request = ActionFixture.createCompleteActionRequest(isCompleted = true)
                val complete =
                    suspend {
                        completeActionService.completeAction(user.id!!, completedAction.id!!, request)
                    }

                Then("기존 완료 시간이 유지된다") {
                    val response = complete()
                    val actual = actionRepository.findById(completedAction.id!!)

                    response.completeAt shouldBe completedAction.completedAt
                    actual!!.completedAt shouldBe completedAction.completedAt
                    actual.updatedAt shouldBe completedAction.updatedAt
                }
            }

            When("완료된 할 일을 미완료하면") {
                val request = ActionFixture.createCompleteActionRequest(isCompleted = false)
                val complete =
                    suspend {
                        completeActionService.completeAction(user.id!!, completedAction.id!!, request)
                    }

                Then("완료 시간이 제거된다") {
                    val response = complete()
                    val actual = actionRepository.findById(completedAction.id!!)

                    response.completeAt shouldBe null
                    response.completedAt shouldBe null
                    actual!!.completedAt shouldBe null
                    actual.isCompleted shouldBe false
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = completedAction.id!!,
                        ).single()
                        .willFireAt shouldBe actual.reminderAt
                }
            }

            When("미완료 할 일을 다시 미완료하면") {
                val request = ActionFixture.createCompleteActionRequest(isCompleted = false)
                val complete =
                    suspend {
                        completeActionService.completeAction(user.id!!, incompleteAction.id!!, request)
                    }

                Then("미완료 상태가 유지된다") {
                    val response = complete()
                    val actual = actionRepository.findById(incompleteAction.id!!)

                    response.completeAt shouldBe null
                    actual!!.completedAt shouldBe null
                    actual.updatedAt shouldBe incompleteAction.updatedAt
                }
            }

            When("로그인 사용자가 없으면") {
                val invalidUserId = RandomFixture.randomId()
                val request = ActionFixture.createCompleteActionRequest(isCompleted = true)
                val complete =
                    suspend {
                        completeActionService.completeAction(invalidUserId, incompleteAction.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) {
                        complete()
                    }
                }
            }

            When("할 일이 없으면") {
                val invalidActionId = RandomFixture.randomId()
                val request = ActionFixture.createCompleteActionRequest(isCompleted = true)
                val complete =
                    suspend {
                        completeActionService.completeAction(user.id!!, invalidActionId, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_NOT_FOUND.message) {
                        complete()
                    }
                }
            }

            When("본인 소유 할 일이 아니면") {
                val request = ActionFixture.createCompleteActionRequest(isCompleted = true)
                val complete =
                    suspend {
                        completeActionService.completeAction(user.id!!, otherUserAction.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DIFFERENT_OWNER.message) {
                        complete()
                    }
                }
            }
        }

        Given("알림이 이미 발송(fired)된 완료된 할 일") {
            lateinit var user: User
            lateinit var action: Action
            lateinit var fired: Notification

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                action =
                    actionRepository.insert(
                        ActionFixture.createOverdueCompletedActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                        ),
                    )
                fired =
                    notificationRepository.insert(
                        NotificationFixture.createActionNotificationOf(
                            action = action,
                            firedAt = RandomFixture.randomPastInstant(),
                        ),
                    )
            }

            When("완료를 취소하면") {
                val incomplete =
                    suspend {
                        completeActionService.completeAction(
                            user.id!!,
                            action.id!!,
                            ActionFixture.createCompleteActionRequest(isCompleted = false),
                        )
                    }

                Then("할 일의 완료 시간이 지워지고 알림은 발송된 알림 1건만 남는다") {
                    incomplete()

                    actionRepository
                        .findById(action.id!!)!!
                        .completedAt shouldBe null
                    notificationsOf(action).map { it.id } shouldBe listOf(fired.id)
                }
            }

            When("완료 취소 후 다시 완료하고 다시 완료 취소하면") {
                val toggle =
                    suspend {
                        listOf(false, true, false).forEach { isCompleted ->
                            completeActionService.completeAction(
                                user.id!!,
                                action.id!!,
                                ActionFixture.createCompleteActionRequest(isCompleted = isCompleted),
                            )
                        }
                    }

                Then("할 일은 미완료이고 알림은 발송된 알림 1건만 남는다") {
                    toggle()

                    actionRepository
                        .findById(action.id!!)!!
                        .isCompleted shouldBe false
                    notificationsOf(action).map { it.id } shouldBe listOf(fired.id)
                }
            }
        }

        Given("알림이 이미 실패(failed)한 완료된 할 일") {
            lateinit var user: User
            lateinit var action: Action
            lateinit var failed: Notification

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                action =
                    actionRepository.insert(
                        ActionFixture.createOverdueCompletedActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                        ),
                    )
                failed =
                    notificationRepository.insert(
                        NotificationFixture.createActionNotificationOf(
                            action = action,
                            failedAt = RandomFixture.randomPastInstant(),
                        ),
                    )
            }

            When("완료를 취소하면") {
                val incomplete =
                    suspend {
                        completeActionService.completeAction(
                            user.id!!,
                            action.id!!,
                            ActionFixture.createCompleteActionRequest(isCompleted = false),
                        )
                    }

                Then("할 일의 완료 시간이 지워지고 알림은 실패한 알림 1건만 남는다") {
                    incomplete()

                    actionRepository
                        .findById(action.id!!)!!
                        .completedAt shouldBe null
                    notificationsOf(action).map { it.id } shouldBe listOf(failed.id)
                }
            }
        }
    })
