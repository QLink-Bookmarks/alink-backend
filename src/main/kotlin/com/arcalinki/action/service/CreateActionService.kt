package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.dto.CreateActionRequest
import com.arcalinki.action.dto.CreateActionResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class CreateActionService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
) {
    suspend fun createAction(
        loginId: Long,
        request: CreateActionRequest,
    ): CreateActionResponse {
        val savedAction =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

                linkRepository
                    .findById(request.linkId)
                    ?.also { it.validateOwner(loginId) }
                    ?: throw BusinessException(ErrorCode.ACTION_LINK_NOT_FOUND)

                val action =
                    Action.create(
                        linkId = request.linkId,
                        ownerId = loginId,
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

                actionRepository.insert(action)
            }

        scheduleActionNotificationService.createForAction(savedAction)

        return CreateActionResponse(savedAction.id!!)
    }
}
