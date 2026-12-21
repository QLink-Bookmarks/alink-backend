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
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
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

class SendNotificationServiceRegressionTest :
    BaseServiceTest({
        val notificationRepository = koinGet<NotificationRepository>()
        val userRepository = koinGet<UserRepository>()
        val deviceTokenRepository = koinGet<DeviceTokenRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val fcmSender = FakePushNotificationSender(DevicePlatform.WEB)
        val expoSender = FakePushNotificationSender(DevicePlatform.NATIVE)
        val originalService = koinGet<SendNotificationService>()
        var missingUserId: Long? = null
        val testModule =
            module {
                factory {
                    SendNotificationService(
                        tx = get(),
                        notificationRepository = get(),
                        userRepository =
                            object : UserRepository by userRepository {
                                override suspend fun findById(userId: Long): User? =
                                    if (userId == missingUserId) null else userRepository.findById(userId)
                            },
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
            missingUserId = null
        }

        Given("푸시 알림 발송 테스트") {
            lateinit var user: User

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("사용자가 리마인더를 허용하지 않으면") {
                var notificationId = 0L

                beforeTest {
                    user = userRepository.insert(UserFixture.createRandomValidUser(allowsReminder = false))
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(
                            userId = user.id!!,
                        ),
                    )
                    notificationId =
                        notificationRepository
                            .insert(NotificationFixture.createRandomNotificationOf(user.id!!))
                            .id!!
                }

                Then("외부 발송 없이 실패 완료 상태를 기록한다") {
                    val result = koinGet<SendNotificationService>().send(notificationId)

                    result.successCount shouldBe 0
                    result.failureCount shouldBe 0
                    fcmSender.requests shouldBe emptyList()
                    expoSender.requests shouldBe emptyList()

                    val saved = notificationRepository.findById(notificationId)
                    saved shouldNotBe null
                    saved!!.firedAt shouldBe null
                    saved.failedAt shouldBe null
                    saved.successCount shouldBe 0
                    saved.failureCount shouldBe 0
                }
            }

            When("다음 반복 시각에 대기 알림이 이미 있으면") {
                lateinit var action: Action
                lateinit var next: Notification
                var notificationId = 0L

                beforeTest {
                    val userId = user.id!!
                    val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = userId))
                    val now =
                        Clock.System
                            .now()
                    val repeatTime =
                        now
                            .toJavaInstant()
                            .atZone(ZoneOffset.UTC)
                            .toLocalTime()
                            .minusMinutes(1)
                            .withSecond(0)
                            .withNano(0)
                    action =
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = link.id!!,
                                ownerId = userId,
                                reminderAt = now - 1.seconds,
                                repeatUntil = now + 30.days,
                                repeatDays =
                                    RepeatDay.entries
                                        .toList(),
                                repeatTime = repeatTime,
                            ),
                        )
                    deviceTokenRepository.insert(
                        DeviceTokenFixture.createRandomValidDeviceToken(userId = userId, platform = DevicePlatform.WEB),
                    )
                    notificationId =
                        notificationRepository
                            .insert(NotificationFixture.createActionNotificationOf(action))
                            .id!!
                    next =
                        notificationRepository.insert(
                            NotificationFixture.createActionNotificationOf(
                                action = action,
                                willFireAt =
                                    action
                                        .setNextReminder(now)
                                        .reminderAt!!,
                            ),
                        )
                }

                Then("기존 알림을 중복 생성하지 않고 액션 예약과 발송 집계를 저장한다") {
                    koinGet<SendNotificationService>().send(notificationId)

                    val pending =
                        notificationRepository.findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = action.id!!,
                        )
                    pending.map { it.id } shouldBe listOf(next.id)
                    actionRepository
                        .findById(action.id!!)!!
                        .reminderAt shouldBe next.willFireAt
                    val sent = notificationRepository.findById(notificationId)!!
                    sent.successCount shouldBe 1
                    sent.failureCount shouldBe 0
                }
            }

            When("대기 알림의 수신자가 조회되지 않으면") {
                var notificationId = 0L

                beforeTest {
                    notificationId =
                        notificationRepository
                            .insert(NotificationFixture.createRandomNotificationOf(user.id!!))
                            .id!!
                    missingUserId = user.id
                }

                val send = suspend { koinGet<SendNotificationService>().send(notificationId) }

                Then("USER_NOT_FOUND를 반환하고 외부 발송을 생략한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NOT_FOUND.message) { send() }

                    fcmSender.requests shouldBe emptyList()
                    expoSender.requests shouldBe emptyList()
                    notificationRepository
                        .findPendingById(notificationId)
                        ?.id shouldBe notificationId
                }
            }
        }
    }) {
    private class FakePushNotificationSender(
        override val platform: DevicePlatform,
    ) : PushNotificationSender {
        val requests: MutableList<PushNotificationSendRequest> = mutableListOf()

        override suspend fun send(request: PushNotificationSendRequest): PushNotificationSendResult {
            requests.add(request)
            return PushNotificationSendResult.success(messageId = request.token)
        }

        fun reset() {
            requests.clear()
        }
    }
}
