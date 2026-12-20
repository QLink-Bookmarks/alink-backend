package com.akalinki.notification.worker.service

import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.domain.Notification
import com.akalinki.notification.domain.NotificationContext
import com.akalinki.notification.repository.NotificationRepository
import kotlin.time.Instant

class PrepareScheduledNotificationsService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
    private val actionRepository: ActionRepository,
    private val linkRepository: LinkRepository,
) {
    suspend fun prepare(
        startInclusive: Instant,
        endExclusive: Instant,
    ): List<Notification> =
        tx.required {
            createMissingActionNotifications(
                startInclusive = startInclusive,
                endExclusive = endExclusive,
            )
            notificationRepository.findPendingBetween(
                startInclusive = startInclusive,
                endExclusive = endExclusive,
            )
        }

    private suspend fun createMissingActionNotifications(
        startInclusive: Instant,
        endExclusive: Instant,
    ) {
        actionRepository
            .findAllWithReminderBetween(
                startInclusive = startInclusive,
                endExclusive = endExclusive,
            ).sortedBy { it.linkId }
            .forEach { action ->
                val actionId = action.id ?: return@forEach
                val alreadyExists =
                    notificationRepository
                        .findByContext(
                            context = NotificationContext.ACTION,
                            contextId = actionId,
                        ).any { it.isFrom(action) }
                if (alreadyExists) return@forEach

                val link = linkRepository.findByIdForShare(action.linkId) ?: return@forEach
                Notification
                    .action(action = action, linkTitle = link.title, linkUrl = link.url)
                    ?.let { notificationRepository.insert(it) }
            }
    }
}
