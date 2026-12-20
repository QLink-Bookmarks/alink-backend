package com.arcalinki.notification.service

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.notification.dto.GetUnreadNotificationCountResponse
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.user.repository.UserRepository

class GetUnreadNotificationCountService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getUnreadCount(loginId: Long): GetUnreadNotificationCountResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.USER_NOT_FOUND)

            GetUnreadNotificationCountResponse(
                unreadCount = notificationRepository.countUnread(loginId),
            )
        }
}
