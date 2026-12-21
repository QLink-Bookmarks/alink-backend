package com.arcalinki.notification.worker.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.NotificationFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinInstant

class PrepareScheduledNotificationsServiceTest :
    BaseServiceTest({
        val service = koinGet<PrepareScheduledNotificationsService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()

        Given("UTC 날짜 경계 양쪽에 예약된 액션") {
            val date = LocalDate.now(ZoneOffset.UTC)
            val start =
                date
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toKotlinInstant()
            val end =
                date
                    .plusDays(1)
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toKotlinInstant()
            lateinit var actions: List<Action>

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                actions =
                    listOf(start - 1.seconds, start, end - 1.seconds, end).map { reminderAt ->
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = link.id!!,
                                ownerId = user.id,
                                reminderAt = reminderAt,
                            ),
                        )
                    }
            }

            suspend fun notificationsOf(action: Action) =
                notificationRepository.findByContext(context = NotificationContext.ACTION, contextId = action.id!!)

            When("하루를 준비하면") {
                var existingId: Long? = null

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    existingId =
                        notificationRepository
                            .insert(NotificationFixture.createActionNotificationOf(actions[2]))
                            .id
                }

                Then("UTC 시작을 포함하고 다음 날 시작을 제외한 대기 알림을 조회한다") {
                    val prepared =
                        service.prepare(startInclusive = start, endExclusive = end).filter {
                            it.userId ==
                                actions
                                    .first()
                                    .ownerId
                        }
                    val saved = actions.map { notificationsOf(it) }

                    saved.map { it.size } shouldBe listOf(0, 1, 1, 0)
                    saved[2]
                        .single()
                        .id shouldBe existingId
                    prepared
                        .map { it.id }
                        .toSet() shouldBe
                        saved
                            .flatten()
                            .map { it.id }
                            .toSet()
                    saved
                        .flatten()
                        .map { it.willFireAt } shouldBe listOf(start, end - 1.seconds)
                }
            }

            When("같은 날짜를 다시 준비하면") {
                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    service.prepare(startInclusive = start, endExclusive = end)
                }

                Then("액션과 예약 시각마다 한 건만 저장된다") {
                    val prepared =
                        service.prepare(startInclusive = start, endExclusive = end).filter {
                            it.userId ==
                                actions
                                    .first()
                                    .ownerId
                        }
                    val inRange = actions.subList(1, 3)
                    val saved = inRange.map { notificationsOf(it).single() }

                    saved.map { it.willFireAt } shouldBe inRange.map { it.reminderAt }
                    prepared
                        .map { it.id }
                        .toSet() shouldBe
                        saved
                            .map { it.id }
                            .toSet()
                }
            }
        }
    })
