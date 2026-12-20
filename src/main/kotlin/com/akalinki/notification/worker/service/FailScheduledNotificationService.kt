package com.akalinki.notification.worker.service

import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.notification.repository.NotificationRepository
import kotlin.time.Clock

class FailScheduledNotificationService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
) {
    suspend fun fail(notificationId: Long) {
        tx.required {
            val notification = notificationRepository.findPendingById(notificationId) ?: return@required
            notificationRepository.update(
                notification.markFailed(
                    Clock.System
                        .now(),
                ),
            )
        }
    }
}
