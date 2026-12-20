package com.arcalinki.notification.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.NotificationFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class ScheduleActionNotificationServiceTest :
    BaseServiceTest({
        val scheduleActionNotificationService = koinGet<ScheduleActionNotificationService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()

        suspend fun notificationsOf(action: Action): List<Notification> =
            notificationRepository.findByContext(
                context = NotificationContext.ACTION,
                contextId = action.id!!,
            )

        Given("알림 시간이 있는 미완료 할 일") {
            lateinit var user: User
            lateinit var link: Link
            lateinit var upcomingAction: Action
            lateinit var overdueAction: Action

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                upcomingAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            reminderAt = RandomFixture.randomFutureInstantAfterTomorrow(),
                        ),
                    )
                overdueAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            reminderAt = RandomFixture.randomPastInstant(),
                        ),
                    )
            }

            When("살아 있는 링크의 snapshot으로 처음 예약을 만들면") {
                val create = suspend { scheduleActionNotificationService.createForAction(upcomingAction) }
                Then("해당 액션, 수신자, 예정 시각의 pending을 저장한다") {
                    shouldNotThrow<BusinessException> { create() }
                    val actual = notificationsOf(upcomingAction).single()
                    actual.contextId shouldBe upcomingAction.id
                    actual.userId shouldBe upcomingAction.ownerId
                    actual.willFireAt shouldBe upcomingAction.reminderAt
                    actual.isPending shouldBe true
                }
            }

            When("예정 시각을 교체하면") {
                lateinit var pending: Notification
                lateinit var fired: Notification
                lateinit var failed: Notification
                lateinit var changedAction: Action
                beforeTest {
                    pending =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(action = upcomingAction),
                        )
                    fired =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(
                                action = upcomingAction,
                                willFireAt = RandomFixture.randomPastInstant(),
                                firedAt = RandomFixture.randomPastInstant(),
                            ),
                        )
                    failed =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(
                                action = upcomingAction,
                                willFireAt = RandomFixture.randomPastInstant(),
                                failedAt = RandomFixture.randomPastInstant(),
                            ),
                        )
                    changedAction =
                        actionRepository.update(
                            ActionFixture.createRescheduledActionOf(
                                action = upcomingAction,
                                reminderAt = RandomFixture.randomFutureInstantAfterTomorrow(),
                            ),
                        )
                }
                val replace = suspend { scheduleActionNotificationService.replaceForAction(changedAction) }
                Then("기존 pending만 지우고 이력과 새로운 시각의 pending을 보존한다") {
                    shouldNotThrow<BusinessException> { replace() }
                    notificationRepository.findById(pending.id!!) shouldBe null
                    notificationsOf(changedAction)
                        .single { it.isPending }
                        .willFireAt shouldBe changedAction.reminderAt
                    notificationRepository
                        .findById(fired.id!!)!!
                        .firedAt shouldBe fired.firedAt
                    notificationRepository
                        .findById(failed.id!!)!!
                        .failedAt shouldBe failed.failedAt
                }
            }

            When("링크와 액션을 먼저 삭제하고 예전 snapshot으로 생성하면") {
                beforeTest { linkRepository.deleteById(link.id!!) }
                val create = suspend { scheduleActionNotificationService.createForAction(upcomingAction) }
                Then("pending을 다시 만들지 않는다") {
                    shouldNotThrow<BusinessException> { create() }
                    notificationsOf(upcomingAction) shouldBe emptyList()
                    linkRepository.findById(link.id!!) shouldBe null
                    actionRepository.findById(upcomingAction.id!!) shouldBe null
                }
            }

            When("링크와 pending을 먼저 지우고 예전 snapshot으로 교체하면") {
                lateinit var unrelated: Notification
                beforeTest {
                    unrelated = notificationRepository.insert(NotificationFixture.createRandomNotificationOf(user.id!!))
                    notificationRepository.insert(
                        NotificationFixture.createActionNotificationOf(action = upcomingAction),
                    )
                    notificationRepository.deletePendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = upcomingAction.id!!,
                    )
                    linkRepository.deleteById(link.id!!)
                }
                val replace = suspend { scheduleActionNotificationService.replaceForAction(upcomingAction) }
                Then("pending을 재생성하지 않고 무관한 알림은 보존한다") {
                    shouldNotThrow<BusinessException> { replace() }
                    notificationsOf(upcomingAction) shouldBe emptyList()
                    notificationRepository
                        .findById(unrelated.id!!)!!
                        .willFireAt shouldBe unrelated.willFireAt
                }
            }

            When("할 일의 알림이 하나도 없으면") {
                val replace =
                    suspend {
                        scheduleActionNotificationService.replaceForAction(upcomingAction)
                    }

                Then("알림 시간에 발송될 대기 알림 1건이 저장된다") {
                    shouldNotThrow<BusinessException> {
                        replace()
                    }

                    val actual = notificationsOf(upcomingAction).single()
                    actual.isPending shouldBe true
                    actual.userId shouldBe user.id
                    actual.willFireAt shouldBe upcomingAction.reminderAt
                }
            }

            When("같은 일정의 대기 알림이 있으면") {
                val replace =
                    suspend {
                        scheduleActionNotificationService.replaceForAction(upcomingAction)
                    }

                Then("기존 대기 알림은 지워지고 같은 일정의 대기 알림 1건만 남는다") {
                    val pending =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(action = upcomingAction),
                        )

                    shouldNotThrow<BusinessException> {
                        replace()
                    }

                    val actual = notificationsOf(upcomingAction).single()
                    actual.id shouldNotBe pending.id
                    actual.isPending shouldBe true
                    actual.willFireAt shouldBe upcomingAction.reminderAt
                }
            }

            When("같은 일정의 알림이 이미 발송(fired)됐으면") {
                val replace =
                    suspend {
                        scheduleActionNotificationService.replaceForAction(overdueAction)
                    }

                Then("새 알림 없이 발송된 알림만 그대로 남는다") {
                    val fired =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(
                                action = overdueAction,
                                firedAt = RandomFixture.randomPastInstant(),
                            ),
                        )

                    shouldNotThrow<BusinessException> {
                        replace()
                    }

                    val actual = notificationsOf(overdueAction).single()
                    actual.id shouldBe fired.id
                    actual.firedAt shouldBe fired.firedAt
                }
            }

            When("같은 일정의 알림이 이미 실패(failed)했으면") {
                val replace =
                    suspend {
                        scheduleActionNotificationService.replaceForAction(overdueAction)
                    }

                Then("새 알림 없이 실패한 알림만 그대로 남는다") {
                    val failed =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(
                                action = overdueAction,
                                failedAt = RandomFixture.randomPastInstant(),
                            ),
                        )

                    shouldNotThrow<BusinessException> {
                        replace()
                    }

                    val actual = notificationsOf(overdueAction).single()
                    actual.id shouldBe failed.id
                    actual.failedAt shouldBe failed.failedAt
                }
            }

            When("다른 일정의 발송된 알림만 있으면") {
                val replace =
                    suspend {
                        scheduleActionNotificationService.replaceForAction(upcomingAction)
                    }

                Then("발송된 알림은 남고 현재 알림 시간의 대기 알림 1건이 추가된다") {
                    val fired =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(
                                action = upcomingAction,
                                willFireAt = RandomFixture.randomPastInstant(),
                                firedAt = RandomFixture.randomPastInstant(),
                            ),
                        )

                    shouldNotThrow<BusinessException> {
                        replace()
                    }

                    val actual = notificationsOf(upcomingAction)
                    actual.map { it.willFireAt } shouldContainExactlyInAnyOrder
                        listOf(fired.willFireAt, upcomingAction.reminderAt)
                    actual
                        .single { it.isPending }
                        .willFireAt shouldBe upcomingAction.reminderAt
                }
            }
        }
    })
