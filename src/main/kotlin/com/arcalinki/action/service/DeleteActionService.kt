package com.arcalinki.action.service

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.user.repository.UserRepository

class DeleteActionService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
) {
    suspend fun deleteAction(
        loginId: Long,
        actionId: Long,
    ) {
        val exists =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

                val action = actionRepository.findById(actionId) ?: return@required false

                action.validateOwner(loginId)
                true
            }

        if (!exists) {
            return
        }

        scheduleActionNotificationService.cancelForAction(actionId)

        tx.required {
            actionRepository.deleteById(actionId)
        }
    }
}
