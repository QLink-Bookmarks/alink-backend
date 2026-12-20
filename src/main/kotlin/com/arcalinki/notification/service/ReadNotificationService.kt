package com.arcalinki.notification.service

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class ReadNotificationService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
    private val userRepository: UserRepository,
) {
    suspend fun readNotification(
        loginId: Long,
        notificationId: Long,
    ) {
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.USER_NOT_FOUND)

            val notification = notificationRepository.findById(notificationId) ?: return@required

            val readNotification =
                notification.markRead(
                    loginId = loginId,
                    readAt =
                        Clock.System
                            .now(),
                )
            if (readNotification !== notification) {
                notificationRepository.update(readNotification)
            }
        }
    }
}
