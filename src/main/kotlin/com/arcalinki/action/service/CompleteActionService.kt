package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.dto.CompleteActionRequest
import com.arcalinki.action.dto.CompleteActionResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class CompleteActionService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
) {
    suspend fun completeAction(
        loginId: Long,
        actionId: Long,
        request: CompleteActionRequest,
    ): CompleteActionResponse {
        val result =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

                val action = actionRepository.findById(actionId) ?: throw BusinessException(ErrorCode.ACTION_NOT_FOUND)
                action.validateOwner(loginId)

                if (action.isCompleted == request.isCompleted) {
                    return@required CompleteActionResult(action = action, changed = false)
                }

                val completedAction = action.completeBy(request.isCompleted)

                CompleteActionResult(
                    action = actionRepository.update(completedAction),
                    changed = true,
                )
            }

        if (result.changed) {
            if (result.action.isCompleted) {
                scheduleActionNotificationService.cancelForAction(result.action.id!!)
            } else {
                scheduleActionNotificationService.replaceForAction(result.action)
            }
        }

        return result.action
            .toResponse()
    }

    private data class CompleteActionResult(
        val action: Action,
        val changed: Boolean,
    )

    private fun Action.completeBy(isCompleted: Boolean): Action =
        if (isCompleted) {
            complete(
                Clock.System
                    .now(),
            )
        } else {
            incomplete()
        }

    private fun Action.toResponse(): CompleteActionResponse =
        CompleteActionResponse(
            completeAt = completedAt,
            completedAt = completedAt,
        )
}
