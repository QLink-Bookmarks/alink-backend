package com.arcalinki.notification.repository

import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.domain.NotificationSort
import com.arcalinki.notification.dto.NotificationSearchCursor
import com.arcalinki.notification.dto.SearchNotificationsQuery
import kotlin.time.Instant

interface NotificationRepository {
    suspend fun deleteByContext(
        context: NotificationContext,
        contextId: Long,
    )

    suspend fun insert(notification: Notification): Notification

    suspend fun findById(notificationId: Long): Notification?

    suspend fun findPendingById(notificationId: Long): Notification?

    suspend fun findPendingBetween(
        startInclusive: Instant,
        endExclusive: Instant,
    ): List<Notification>

    suspend fun findByContext(
        context: NotificationContext,
        contextId: Long,
    ): List<Notification>

    suspend fun findPendingByContext(
        context: NotificationContext,
        contextId: Long,
    ): List<Notification>

    suspend fun search(
        userId: Long,
        query: String?,
        type: NotificationContext?,
        sort: NotificationSort,
        cursor: NotificationSearchCursor?,
        size: Int,
    ): List<SearchNotificationsQuery>

    suspend fun countUnread(userId: Long): Int

    suspend fun update(notification: Notification): Notification

    suspend fun deletePendingByContextIds(
        context: NotificationContext,
        ids: List<Long>,
    ): List<Long>

    suspend fun deletePendingByContext(
        context: NotificationContext,
        contextId: Long,
    ): List<Long>
}
