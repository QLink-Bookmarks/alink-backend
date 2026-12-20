package com.akalinki.notification.worker.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.notification.domain.Notification
import com.akalinki.notification.repository.NotificationRepository
import kotlin.time.Clock

class MarkNotificationScheduledService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
) {
    suspend fun markScheduled(notificationId: Long): Notification =
        tx.required {
            val pending =
                notificationRepository.findPendingById(notificationId)
                    ?: throw BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND)
            notificationRepository.update(
                pending.markScheduled(
                    Clock.System
                        .now(),
                ),
            )
        }
}
