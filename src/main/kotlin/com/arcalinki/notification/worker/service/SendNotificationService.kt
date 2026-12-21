package com.arcalinki.notification.worker.service

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.device.domain.DeviceToken
import com.arcalinki.device.repository.DeviceTokenRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.Notification
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.dto.SendNotificationResult
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.push.client.PushNotificationSendRequest
import com.arcalinki.push.client.PushNotificationSenderRouter
import com.arcalinki.user.repository.UserRepository
import org.slf4j.Logger
import kotlin.time.Clock

class SendNotificationService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
    private val userRepository: UserRepository,
    private val deviceTokenRepository: DeviceTokenRepository,
    private val senderRouter: PushNotificationSenderRouter,
    private val actionRepository: ActionRepository,
    private val linkRepository: LinkRepository,
    private val log: Logger,
) {
    suspend fun send(notificationId: Long): SendNotificationResult {
        val target = findSendTarget(notificationId)
        val sentResults = sendOutsideTransaction(target)

        val successCount = sentResults.count { it.success }
        val failureCount = sentResults.count { !it.success }
        log.info(
            "[NOTIFICATION] Push done for notification={} — tokens={}, success={}, failure={}",
            notificationId,
            sentResults.size,
            successCount,
            failureCount,
        )

        val updatedNotification =
            tx.required {
                val pending = notificationRepository.findPendingById(notificationId) ?: return@required null
                val savedNotification =
                    notificationRepository.update(
                        pending.recordSendResult(
                            handledAt =
                                Clock.System
                                    .now(),
                            successCount = successCount,
                            failureCount = failureCount,
                        ),
                    )

                if (savedNotification.firedAt != null) {
                    createNextActionNotificationIfNeeded(savedNotification)
                }

                savedNotification
            }

        return SendNotificationResult(
            notificationId = notificationId,
            successCount = updatedNotification?.successCount ?: successCount,
            failureCount = updatedNotification?.failureCount ?: failureCount,
        )
    }

    private suspend fun findSendTarget(notificationId: Long): SendNotificationTarget =
        tx.readOnly {
            val notification =
                notificationRepository.findPendingById(notificationId)
                    ?: throw BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND)
            val user = userRepository.findById(notification.userId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val deviceTokens =
                if (user.allowsReminder) {
                    deviceTokenRepository.findAllByUserId(user.id!!)
                } else {
                    emptyList()
                }

            SendNotificationTarget(
                notification = notification,
                allowsReminder = user.allowsReminder,
                deviceTokens = deviceTokens,
            )
        }

    private suspend fun sendOutsideTransaction(target: SendNotificationTarget) =
        if (target.allowsReminder) {
            target.deviceTokens.map { deviceToken ->
                senderRouter
                    .findByPlatform(deviceToken.platform)
                    .send(
                        target.notification
                            .toSendRequest(deviceToken),
                    ).also { result ->
                        if (!result.success) {
                            log.warn(
                                "[NOTIFICATION] Push failed for notification={} — platform={}, error={}",
                                target.notification.id,
                                deviceToken.platform,
                                result.errorMessage,
                            )
                        }
                    }
            }
        } else {
            emptyList()
        }

    private fun Notification.toSendRequest(deviceToken: DeviceToken): PushNotificationSendRequest =
        PushNotificationSendRequest(
            token = deviceToken.token,
            title = title,
            message = message,
            data =
                mapOf(
                    "notificationId" to id.toString(),
                    "context" to context.value,
                    "contextId" to contextId.toString(),
                ),
        )

    private suspend fun createNextActionNotificationIfNeeded(notification: Notification) {
        if (!notification.isAction) {
            return
        }

        val action =
            actionRepository.findByIdForShare(notification.contextId) ?: return
        if (!action.hasRepeat) {
            return
        }

        val savedAction =
            actionRepository.update(
                action.setNextReminder(
                    Clock.System
                        .now(),
                ),
            )
        val link = linkRepository.findById(savedAction.linkId) ?: return
        Notification
            .action(action = savedAction, linkTitle = link.title, linkUrl = link.url)
            ?.takeUnless { nextNotification ->
                notificationRepository
                    .findPendingByContext(
                        context = NotificationContext.ACTION,
                        contextId = savedAction.id!!,
                    ).any { it.willFireAt == nextNotification.willFireAt }
            }?.let { notificationRepository.insert(it) }
    }

    private data class SendNotificationTarget(
        val notification: Notification,
        val allowsReminder: Boolean,
        val deviceTokens: List<DeviceToken>,
    )
}
