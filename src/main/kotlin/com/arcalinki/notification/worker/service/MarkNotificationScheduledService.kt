package com.arcalinki.notification.worker.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.repository.NotificationRepository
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
