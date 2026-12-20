package com.arcalinki.notification.worker.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.device.domain.DevicePlatform
import com.arcalinki.device.repository.DeviceTokenRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.dto.SendNotificationResult
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.push.client.PushNotificationSendRequest
import com.arcalinki.push.client.PushNotificationSendResult
import com.arcalinki.push.client.PushNotificationSender
import com.arcalinki.push.client.PushNotificationSenderRouter
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.DeviceTokenFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.NotificationFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.unloadKoinModules
import org.koin.dsl.module
import org.slf4j.LoggerFactory
import java.time.ZoneOffset
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaInstant

class SendNotificationServiceTest :
    BaseServiceTest({
        val notificationRepository = koinGet<NotificationRepository>()
        val userRepository = koinGet<UserRepository>()
        val deviceTokenRepository = koinGet<DeviceTokenRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val fcmSender = FakePushNotificationSender(DevicePlatform.WEB)
        val expoSender = FakePushNotificationSender(DevicePlatform.NATIVE)
        val originalService = koinGet<SendNotificationService>()
        val testModule =
            module {
                factory {
                    SendNotificationService(
                        tx = get(),
                        notificationRepository = get(),
                        userRepository = get(),
                        deviceTokenRepository = get(),
                        senderRouter = PushNotificationSenderRouter(listOf(fcmSender, expoSender)),
                        actionRepository = get(),
                        linkRepository = get(),
                        log = LoggerFactory.getLogger(SendNotificationService::class.java),
                    )
                }
            }
        beforeSpec { loadKoinModules(testModule) }
        afterSpec {
            unloadKoinModules(testModule)
            GlobalContext
                .get()
                .declare(originalService)
        }

        beforeTest {
            fcmSender.reset()
            expoSender.reset()
        }

        Given("푸시 알림 발송 테스트") {
            lateinit var user: User

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            suspend fun insertOneTimeActionNotification(): Number {
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                val action =
                    actionRepository.insert(
                        Action(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            title = RandomFixture.randomSentenceWithMax(50),
                            reminderAt =
                                Clock.System
                                    .now()
                                    .minus(1.seconds),
                        ),
                    )

                return notificationRepository
                    .insert(
                        Notification.action(action = action, linkTitle = link.title, linkUrl = link.url)!!,
                    ).id!!
            }

            When("사용자의 FCM과 Expo 토큰이 모두 성공하면") {
                lateinit var notificationId: Number

                beforeTest {
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.WEB,
                            token = "fcm-success-token",
                        ),
                    )
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.NATIVE,
                            token = "expo-success-token",
                        ),
                    )
                    notificationId = insertOneTimeActionNotification()
                }

                Then("플랫폼별로 발송하고 성공 건수를 기록한다") {
                    val result = koinGet<SendNotificationService>().send(notificationId.toLong())

                    result.successCount shouldBe 2
                    result.failureCount shouldBe 0

                    fcmSender.requests
                        .map { it.token } shouldBe listOf("fcm-success-token")
                    expoSender.requests
                        .map { it.token } shouldBe listOf("expo-success-token")

                    val saved = notificationRepository.findById(notificationId.toLong())
                    saved shouldNotBe null
                    saved!!.firedAt shouldNotBe null
                    saved.failedAt shouldBe null
                    saved.successCount shouldBe 2
                    saved.failureCount shouldBe 0
                }
            }

            When("일부 토큰 발송에 실패하면") {
                lateinit var notificationId: Number

                beforeTest {
                    fcmSender.failTokens = setOf("fcm-failed-token")
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.WEB,
                            token = "fcm-failed-token",
                        ),
                    )
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.NATIVE,
                            token = "expo-success-token",
                        ),
                    )
                    notificationId = insertOneTimeActionNotification()
                }

                Then("성공과 실패 건수와 실패 시간을 함께 기록한다") {
                    val result = koinGet<SendNotificationService>().send(notificationId.toLong())

                    result.successCount shouldBe 1
                    result.failureCount shouldBe 1

                    val saved = notificationRepository.findById(notificationId.toLong())
                    saved shouldNotBe null
                    saved!!.firedAt shouldNotBe null
                    saved.failedAt shouldNotBe null
                    saved.successCount shouldBe 1
                    saved.failureCount shouldBe 1
                }
            }

            When("사용자가 리마인더를 허용하지 않으면") {
                lateinit var notificationId: Number

                beforeTest {
                    user = userRepository.insert(UserFixture.createRandomValidUser(allowsReminder = false))
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            token = "not-called-token",
                        ),
                    )
                    notificationId =
                        notificationRepository
                            .insert(NotificationFixture.createRandomNotificationOf(user.id!!))
                            .id!!
                }

                Then("외부 발송 없이 실패 완료 상태를 기록한다") {
                    val result = koinGet<SendNotificationService>().send(notificationId.toLong())

                    result.successCount shouldBe 0
                    result.failureCount shouldBe 0
                    fcmSender.requests shouldBe emptyList()
                    expoSender.requests shouldBe emptyList()

                    val saved = notificationRepository.findById(notificationId.toLong())
                    saved shouldNotBe null
                    saved!!.firedAt shouldBe null
                    saved.failedAt shouldBe null
                }
            }

            When("발송할 토큰이 없으면") {
                lateinit var notificationId: Number

                beforeTest {
                    notificationId =
                        notificationRepository
                            .insert(NotificationFixture.createRandomNotificationOf(user.id!!))
                            .id!!
                }

                Then("외부 발송 없이 실패 완료 상태를 기록한다") {
                    val result = koinGet<SendNotificationService>().send(notificationId.toLong())

                    result.successCount shouldBe 0
                    result.failureCount shouldBe 0

                    val saved = notificationRepository.findById(notificationId.toLong())
                    saved shouldNotBe null
                    saved!!.firedAt shouldBe null
                    saved.failedAt shouldBe null
                }
            }

            When("반복 action 알림 발송이 성공하면") {
                lateinit var notificationId: Number
                lateinit var action: Action

                beforeTest {
                    val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                    val repeatTime =
                        Clock.System
                            .now()
                            .toJavaInstant()
                            .atZone(ZoneOffset.UTC)
                            .toLocalTime()
                            .minusMinutes(1)
                            .withSecond(0)
                            .withNano(0)
                    action =
                        actionRepository.insert(
                            Action(
                                linkId = link.id!!,
                                ownerId = user.id!!,
                                title = RandomFixture.randomSentenceWithMax(50),
                                reminderAt =
                                    Clock.System
                                        .now()
                                        .minus(1.seconds),
                                repeatUntil =
                                    Clock.System
                                        .now()
                                        .plus(30.days),
                                repeatDays =
                                    RepeatDay.entries
                                        .toList(),
                                repeatTime = repeatTime,
                            ),
                        )
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.WEB,
                        ),
                    )
                    notificationId =
                        notificationRepository
                            .insert(Notification.action(action = action, linkTitle = link.title, linkUrl = link.url)!!)
                            .id!!
                }

                Then("다음 반복 알림 notification을 만든다") {
                    koinGet<SendNotificationService>().send(notificationId.toLong())

                    val notifications =
                        notificationRepository.findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = action.id!!,
                        )

                    notifications.shouldHaveSize(1)
                    notifications
                        .single()
                        .willFireAt shouldNotBe action.reminderAt
                    val savedAction = actionRepository.findById(action.id!!)!!
                    savedAction.reminderAt shouldBe
                        notifications
                            .single()
                            .willFireAt
                    val savedNotification = notificationRepository.findById(notificationId.toLong())!!
                    savedNotification.firedAt shouldNotBe null
                    savedNotification.successCount shouldBe 1
                }
            }

            When("1회성 action 알림 발송이 성공하면") {
                lateinit var notificationId: Number
                lateinit var action: Action

                beforeTest {
                    val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                    action =
                        actionRepository.insert(
                            Action(
                                linkId = link.id!!,
                                ownerId = user.id!!,
                                title = RandomFixture.randomSentenceWithMax(50),
                                reminderAt =
                                    Clock.System
                                        .now()
                                        .minus(1.seconds),
                            ),
                        )
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.WEB,
                        ),
                    )
                    notificationId =
                        notificationRepository
                            .insert(Notification.action(action = action, linkTitle = link.title, linkUrl = link.url)!!)
                            .id!!
                }

                Then("다음 notification을 만들지 않는다") {
                    koinGet<SendNotificationService>().send(notificationId.toLong())

                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = action.id!!,
                        ).shouldHaveSize(0)
                }
            }

            When("이전에 저장된 pending이 먼저 삭제되면") {
                var notificationId = 0L
                lateinit var notification: Notification
                beforeTest {
                    notificationId = insertOneTimeActionNotification().toLong()
                    notification = notificationRepository.findById(notificationId)!!
                    notificationRepository.deletePendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = notification.contextId,
                    )
                }
                val send = suspend { koinGet<SendNotificationService>().send(notificationId) }
                Then("NOTIFICATION_NOT_FOUND이며 발송과 다음 예약이 없다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.NOTIFICATION_NOT_FOUND.message) { send() }
                    fcmSender.requests shouldBe emptyList()
                    expoSender.requests shouldBe emptyList()
                    notificationRepository.findById(notificationId) shouldBe null
                    notificationRepository.findPendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = notification.contextId,
                    ) shouldHaveSize
                        0
                }
            }

            When("외부 발송 중 원래 액션과 링크가 삭제되면") {
                lateinit var link: com.arcalinki.link.domain.Link
                lateinit var action: Action
                lateinit var pending: Notification
                lateinit var unrelated: Notification
                beforeTest {
                    link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                    action =
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = link.id!!,
                                ownerId = user.id!!,
                                reminderAt =
                                    Clock.System
                                        .now()
                                        .minus(1.seconds),
                                repeatUntil =
                                    Clock.System
                                        .now()
                                        .plus(30.days),
                                repeatDays =
                                    RepeatDay.entries
                                        .toList(),
                                repeatTime =
                                    Clock.System
                                        .now()
                                        .toJavaInstant()
                                        .atZone(ZoneOffset.UTC)
                                        .toLocalTime()
                                        .withNano(0),
                            ),
                        )
                    pending =
                        notificationRepository.insert(NotificationFixture.createActionNotificationOf(action = action))
                    unrelated = notificationRepository.insert(NotificationFixture.createRandomNotificationOf(user.id!!))
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.WEB,
                        ),
                    )
                    fcmSender.beforeSuccess = {
                        linkRepository.deleteById(link.id!!)
                    }
                }
                Then("완료 단계가 사라진 실체와 다음 pending을 재생성하지 않는다") {
                    koinGet<SendNotificationService>().send(pending.id!!)
                    linkRepository.findById(link.id!!) shouldBe null
                    actionRepository.findById(action.id!!) shouldBe null
                    notificationRepository.findPendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = action.id!!,
                    ) shouldHaveSize
                        0
                    notificationRepository
                        .findById(pending.id!!)!!
                        .firedAt shouldNotBe null
                    notificationRepository
                        .findById(unrelated.id!!)!!
                        .willFireAt shouldBe unrelated.willFireAt
                    fcmSender.requests shouldHaveSize 1
                }
            }

            When("외부 발송 중 폴더 cascade처럼 pending도 삭제되면") {
                var notificationId = 0L
                lateinit var action: Action
                beforeTest {
                    notificationId = insertOneTimeActionNotification().toLong()
                    val notification = notificationRepository.findById(notificationId)!!
                    action = actionRepository.findById(notification.contextId)!!
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                            platform = DevicePlatform.WEB,
                        ),
                    )
                    fcmSender.beforeSuccess = {
                        notificationRepository.deletePendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = action.id!!,
                        )
                        linkRepository.deleteById(action.linkId)
                    }
                }
                Then("삭제된 notification과 액션을 다시 저장하지 않는다") {
                    koinGet<SendNotificationService>().send(notificationId)
                    notificationRepository.findById(notificationId) shouldBe null
                    actionRepository.findById(action.id!!) shouldBe null
                    notificationRepository.findPendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = action.id!!,
                    ) shouldHaveSize
                        0
                }
            }

            When("대상 알림이 없으면") {
                val send: suspend () -> SendNotificationResult = {
                    koinGet<SendNotificationService>().send(Long.MAX_VALUE)
                }

                Then("비즈니스 예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.NOTIFICATION_NOT_FOUND.message) {
                        send()
                    }
                }
            }
        }
    }) {
    private class FakePushNotificationSender(
        override val platform: DevicePlatform,
    ) : PushNotificationSender {
        var beforeSuccess: suspend () -> Unit = {}
        var failTokens: Set<String> = emptySet()
        val requests: MutableList<PushNotificationSendRequest> = mutableListOf()

        override suspend fun send(request: PushNotificationSendRequest): PushNotificationSendResult {
            requests.add(request)

            return if (request.token in failTokens) {
                PushNotificationSendResult.failure(errorMessage = "failed")
            } else {
                beforeSuccess()
                PushNotificationSendResult.success(messageId = "sent-${request.token}")
            }
        }

        fun reset() {
            beforeSuccess = {}
            failTokens = emptySet()
            requests.clear()
        }
    }
}
