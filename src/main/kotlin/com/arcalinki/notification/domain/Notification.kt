package com.arcalinki.notification.domain

import com.arcalinki.action.domain.Action
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireNotOver
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.text.truncate
import kotlin.time.Instant

private const val MAX_TITLE_LENGTH = 50
private const val MAX_MESSAGE_LENGTH = 200
private const val MAX_LINK_TITLE_LENGTH = 20
private const val MAX_LINK_URL_LENGTH = 30
private const val MAX_ANNOUNCE_TITLE_LENGTH = 100
private const val ANNOUNCE_TITLE = "아카링키 공지사항"

class Notification(
    val id: Long? = null,
    val userId: Long,
    val title: String,
    val message: String,
    val context: NotificationContext,
    val contextId: Long,
    val willFireAt: Instant,
    val scheduledAt: Instant? = null,
    val firedAt: Instant? = null,
    val failedAt: Instant? = null,
    val readAt: Instant? = null,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    init {
        title
            .isNotBlank()
            .requireTrue(ErrorCode.NOTIFICATION_TITLE_BLANK)
        title.requireNotOver(MAX_TITLE_LENGTH, ErrorCode.NOTIFICATION_TITLE_OVER_MAX)
        message.requireNotOver(MAX_MESSAGE_LENGTH, ErrorCode.NOTIFICATION_MESSAGE_OVER_MAX)
        (successCount >= 0).requireTrue(ErrorCode.NOTIFICATION_COUNT_INVALID)
        (failureCount >= 0).requireTrue(ErrorCode.NOTIFICATION_COUNT_INVALID)
    }

    val isPending: Boolean
        get() = firedAt == null && failedAt == null

    val isAction: Boolean
        get() = context == NotificationContext.ACTION

    fun isFrom(action: Action): Boolean = isAction && contextId == action.id && willFireAt == action.reminderAt

    fun isSameSchedule(other: Notification): Boolean =
        userId == other.userId &&
            context == other.context &&
            contextId == other.contextId &&
            willFireAt == other.willFireAt

    fun markScheduled(scheduledAt: Instant): Notification =
        copy(
            scheduledAt = scheduledAt,
        )

    fun markFired(firedAt: Instant): Notification =
        copy(
            firedAt = firedAt,
            successCount = 1,
            failureCount = 0,
        )

    fun markFailed(failedAt: Instant): Notification =
        copy(
            failedAt = failedAt,
            successCount = 0,
            failureCount = 1,
        )

    fun markRead(
        loginId: Long,
        readAt: Instant,
    ): Notification =
        when {
            userId != loginId -> {
                this
            }

            this.readAt != null -> {
                this
            }

            firedAt == null -> {
                throw BusinessException(ErrorCode.NOTIFICATION_NOT_FIRED)
            }

            else -> {
                copy(
                    readAt = readAt,
                )
            }
        }

    fun recordSendResult(
        handledAt: Instant,
        successCount: Int,
        failureCount: Int,
    ): Notification =
        copy(
            firedAt = handledAt.takeIf { successCount > 0 },
            failedAt = handledAt.takeIf { failureCount > 0 },
            successCount = successCount,
            failureCount = failureCount,
        )

    private fun copy(
        scheduledAt: Instant? = this.scheduledAt,
        firedAt: Instant? = this.firedAt,
        failedAt: Instant? = this.failedAt,
        readAt: Instant? = this.readAt,
        successCount: Int = this.successCount,
        failureCount: Int = this.failureCount,
    ): Notification =
        Notification(
            id = id,
            userId = userId,
            title = title,
            message = message,
            context = context,
            contextId = contextId,
            willFireAt = willFireAt,
            scheduledAt = scheduledAt,
            firedAt = firedAt,
            failedAt = failedAt,
            readAt = readAt,
            successCount = successCount,
            failureCount = failureCount,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    companion object {
        fun action(
            action: Action,
            linkTitle: String,
            linkUrl: String,
        ): Notification? {
            val actionId = action.id ?: return null
            val reminderAt = action.reminderAt ?: return null
            if (action.isCompleted) return null

            return Notification(
                userId = action.ownerId,
                title = action.title,
                message = actionMessage(linkTitle, linkUrl),
                context = NotificationContext.ACTION,
                contextId = actionId,
                willFireAt = reminderAt,
            )
        }

        private fun actionMessage(
            linkTitle: String,
            linkUrl: String,
        ): String = "북마크 링크: ${linkTitle.truncate(MAX_LINK_TITLE_LENGTH)} (${linkUrl.truncate(MAX_LINK_URL_LENGTH)})"

        fun announce(
            userId: Long,
            postId: Long,
            postTitle: String,
            at: Instant,
        ): Notification =
            Notification(
                userId = userId,
                title = ANNOUNCE_TITLE,
                message = "새로운 공지사항이 있어요. ${postTitle.truncate(MAX_ANNOUNCE_TITLE_LENGTH)}",
                context = NotificationContext.ANNOUNCE,
                contextId = postId,
                willFireAt = at,
            )
    }
}
