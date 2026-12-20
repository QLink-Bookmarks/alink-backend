@file:Suppress("ktlint:standard:filename")

package com.akalinki.notification.dto

import com.akalinki.common.search.SortCursor
import com.akalinki.notification.domain.NotificationContext
import com.akalinki.notification.domain.NotificationOrderKey
import kotlinx.serialization.Serializable
import kotlin.time.Instant

const val DEFAULT_NOTIFICATION_SCROLL_SIZE = 30

typealias NotificationSearchCursor = SortCursor<NotificationOrderKey, NotificationSearchCursorValue>

@Serializable
data class NotificationSearchCursorValue(
    val id: Long? = null,
    val type: NotificationContext? = null,
    val firedAt: Instant? = null,
)

data class SearchNotificationsQuery(
    val id: Long,
    val title: String,
    val message: String,
    val firedAt: Instant,
    val readAt: Instant?,
    val context: NotificationContext,
    val contextId: Long,
)
