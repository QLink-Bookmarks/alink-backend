package com.akalinki.action.service

import com.akalinki.action.domain.Action
import com.akalinki.action.dto.PatchActionRequest
import com.akalinki.action.dto.PatchActionResponse
import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.notification.service.ScheduleActionNotificationService
import com.akalinki.user.repository.UserRepository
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
