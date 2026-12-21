package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.dto.PatchActionRequest
import com.arcalinki.action.dto.PatchActionResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class PatchActionService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
) {
    suspend fun patchAction(
        loginId: Long,
        actionId: Long,
        request: PatchActionRequest,
    ): PatchActionResponse {
        val updatedAction =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

                val action = actionRepository.findById(actionId) ?: throw BusinessException(ErrorCode.ACTION_NOT_FOUND)
                action.validateOwner(loginId)

                val patchedAction =
                    action.patch(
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

                actionRepository.update(patchedAction)
            }

        scheduleActionNotificationService.replaceForAction(updatedAction)

        return updatedAction.toResponse()
    }

    private fun Action.toResponse(): PatchActionResponse =
        PatchActionResponse(
            id = id!!,
            title = title,
            completedAt = completedAt,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime?.toString(),
            repeatTimezone = repeatTimezone?.id,
        )
}
