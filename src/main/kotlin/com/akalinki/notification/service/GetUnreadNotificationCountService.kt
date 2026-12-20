package com.akalinki.notification.service

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.notification.dto.GetUnreadNotificationCountResponse
import com.akalinki.notification.repository.NotificationRepository
import com.akalinki.user.repository.UserRepository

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
