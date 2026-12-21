package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.dto.UpdateActionRequest
import com.arcalinki.action.dto.UpdateActionResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdateActionService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
) {
    suspend fun updateAction(
        loginId: Long,
        actionId: Long,
        request: UpdateActionRequest,
    ): UpdateActionResponse {
        val updatedAction =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

                val action = actionRepository.findById(actionId) ?: throw BusinessException(ErrorCode.ACTION_NOT_FOUND)
                action.validateOwner(loginId)

                if (action.isDifferentLink(request.linkId)) {
                    linkRepository
                        .findById(request.linkId)
                        ?.also { it.validateOwner(loginId) }
                        ?: throw BusinessException(ErrorCode.ACTION_LINK_NOT_FOUND)
                }

                val updatedAction =
                    action.update(
                        linkId = request.linkId,
                        title = request.title,
                        reminderAt = request.reminderAt,
                        repeatUntil = request.repeatUntil,
                        repeatDays = request.repeatDays,
                        repeatTime = request.repeatTime,
                        repeatTimezone = request.repeatTimezone,
                        now =
                            Clock.System
                                .now(),
                    )

                actionRepository.update(updatedAction)
            }

        scheduleActionNotificationService.replaceForAction(updatedAction)

        return updatedAction.toResponse()
    }

    private fun Action.toResponse(): UpdateActionResponse =
        UpdateActionResponse(
            linkId = linkId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime?.toString(),
        )
}
