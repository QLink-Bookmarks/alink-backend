package com.akalinki.notification.service

import com.akalinki.action.domain.Action
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.domain.Notification
import com.akalinki.notification.domain.NotificationContext
import com.akalinki.notification.repository.NotificationRepository
import com.akalinki.notification.worker.TaskScheduler

class ScheduleActionNotificationService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
    private val linkRepository: LinkRepository,
    private val taskScheduler: TaskScheduler,
) {
    suspend fun createForAction(action: Action) {
        val notification =
            tx.required {
                buildActionNotification(action)?.let { notificationRepository.insert(it) }
            }

        notification?.let { taskScheduler.scheduleIfToday(it) }
    }

    suspend fun replaceForAction(action: Action) {
        val result =
            tx.required {
                val actionId = action.id ?: return@required ScheduleActionNotificationResult()
                val actionNotification = buildActionNotification(action)
                val deletedIds =
                    notificationRepository.deletePendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = actionId,
                    )
                val notification =
                    actionNotification
                        ?.takeUnless { hasSameSchedule(it) }
                        ?.let { notificationRepository.insert(it) }

                ScheduleActionNotificationResult(
                    deletedIds = deletedIds,
                    notification = notification,
                )
            }

        result.deletedIds
            .forEach(taskScheduler::cancel)
        result.notification
            ?.let { taskScheduler.scheduleIfToday(it) }
    }

    private suspend fun buildActionNotification(action: Action): Notification? {
        val link = linkRepository.findByIdForShare(action.linkId) ?: return null

        return Notification.action(action = action, linkTitle = link.title, linkUrl = link.url)
    }

    private suspend fun hasSameSchedule(notification: Notification): Boolean =
        notificationRepository
            .findByContext(
                context = notification.context,
                contextId = notification.contextId,
            ).any { it.isSameSchedule(notification) }

    suspend fun cancelForAction(actionId: Long) {
        val deletedIds =
            tx.required {
                notificationRepository.deletePendingByContext(
                    context = NotificationContext.ACTION,
                    contextId = actionId,
                )
            }

        deletedIds.forEach(taskScheduler::cancel)
    }

    private data class ScheduleActionNotificationResult(
        val deletedIds: List<Long> = emptyList(),
        val notification: Notification? = null,
    )
}
