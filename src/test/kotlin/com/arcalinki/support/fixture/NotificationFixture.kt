package com.arcalinki.support.fixture

import com.arcalinki.action.domain.Action
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

object NotificationFixture {
    fun createRandomNotificationOf(
        userId: Long,
        title: String = RandomFixture.randomSentenceWithMax(50),
        message: String = RandomFixture.randomSentenceWithMax(200),
        context: NotificationContext = NotificationContext.ACTION,
        contextId: Long = RandomFixture.randomId(),
        willFireAt: Instant =
            Clock.System
                .now()
                .plus(1.days),
        firedAt: Instant? = null,
        failedAt: Instant? = null,
        readAt: Instant? = null,
    ): Notification =
        Notification(
            userId = userId,
            title = title,
            message = message,
            context = context,
            contextId = contextId,
            willFireAt = willFireAt,
            firedAt = firedAt,
            failedAt = failedAt,
            readAt = readAt,
        )

    fun createSameScheduleNotificationOf(
        notification: Notification,
        firedAt: Instant? = null,
        failedAt: Instant? = null,
    ): Notification =
        createRandomNotificationOf(
            userId = notification.userId,
            context = notification.context,
            contextId = notification.contextId,
            willFireAt = notification.willFireAt,
            firedAt = firedAt,
            failedAt = failedAt,
        )

    fun createActionNotificationOf(
        action: Action,
        willFireAt: Instant = action.reminderAt!!,
        firedAt: Instant? = null,
        failedAt: Instant? = null,
    ): Notification =
        createRandomNotificationOf(
            userId = action.ownerId,
            context = NotificationContext.ACTION,
            contextId = action.id!!,
            willFireAt = willFireAt,
            firedAt = firedAt,
            failedAt = failedAt,
        )
}
