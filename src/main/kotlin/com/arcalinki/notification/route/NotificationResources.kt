package com.arcalinki.notification.route

import com.arcalinki.notification.dto.DEFAULT_NOTIFICATION_SCROLL_SIZE
import io.ktor.resources.Resource

@Resource("/notifications")
class NotificationResources(
    val query: String? = null,
    val type: String? = null,
    val orderKey: String? = null,
    val order: String? = null,
    val cursor: String? = null,
    val size: Int = DEFAULT_NOTIFICATION_SCROLL_SIZE,
) {
    @Resource("unread")
    class Unread(
        val parent: NotificationResources = NotificationResources(),
    )

    @Resource("{id}")
    class ById(
        val parent: NotificationResources = NotificationResources(),
        val id: Long,
    ) {
        @Resource("read")
        class Read(
            val parent: ById,
        )
    }
}
