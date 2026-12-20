package com.akalinki.action.service

import com.akalinki.action.domain.Action
import com.akalinki.action.dto.LinkActionsResponse
import com.akalinki.action.dto.PatchLinkActionsRequest
import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.collection.isDistinct
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.service.ScheduleActionNotificationService
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class PatchLinkActionsService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
) {
    suspend fun patchLinkActions(
        loginId: Long,
        linkId: Long,
        request: PatchLinkActionsRequest,
    ): LinkActionsResponse {
        val result =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

                val link =
                    linkRepository.findByIdForUpdate(linkId) ?: throw BusinessException(ErrorCode.ACTION_LINK_NOT_FOUND)
                val existingActions =
                    actionRepository
                        .findAllByLinkId(linkId)
                        .associateBy { it.id!! }

                link.validateOwner(loginId)
                val updateIds =
                    request.actionsToUpdate
                        .orEmpty()
                        .map { it.id }
                val deleteIds =
                    request.actionIdsToDelete
                        .orEmpty()
                (updateIds + deleteIds)
                    .isDistinct()
                    .requireTrue(ErrorCode.ACTION_DUPLICATE_ID)

                deleteIds.forEachIndexed { index, actionId ->
                    rejectedAs("todoIdsToDelete[$index]") {
                        val action = existingActions[actionId] ?: throw BusinessException(ErrorCode.ACTION_NOT_FOUND)
                        action.validateOwner(loginId)
                    }
                }

                val now =
                    Clock.System
                        .now()
                val actionsToUpdate =
                    request.actionsToUpdate.orEmpty().mapIndexed { index, item ->
                        rejectedAs("todosToUpdate[$index]") {
                            val action = existingActions[item.id] ?: throw BusinessException(ErrorCode.ACTION_NOT_FOUND)
                            action.validateOwner(loginId)
                            action.update(
                                linkId = linkId,
                                title = item.title,
                                reminderAt = item.reminderAt,
                                repeatUntil = item.repeatUntil,
                                repeatDays = item.repeatDays,
                                repeatTime = item.repeatTime,
                                repeatTimezone = item.repeatTimezone,
                                now = now,
                            )
                        }
                    }
                val actionsToCreate =
                    request.actionsToCreate.orEmpty().mapIndexed { index, item ->
                        rejectedAs("todosToCreate[$index]") {
                            Action.create(
                                linkId = linkId,
                                ownerId = loginId,
                                title = item.title,
                                reminderAt = item.reminderAt,
                                repeatUntil = item.repeatUntil,
                                repeatDays = item.repeatDays,
                                repeatTime = item.repeatTime,
                                repeatTimezone = item.repeatTimezone,
                                now = now,
                            )
                        }
                    }

                deleteIds.forEach { actionRepository.deleteById(it) }
                val updatedActions = actionsToUpdate.map { actionRepository.update(it) }
                val createdActions = actionsToCreate.map { actionRepository.insert(it) }

                PatchLinkActionsResult(
                    response = LinkActionsResponse(actions = actionRepository.findAllByLinkIdForLinkDetail(linkId)),
                    deletedActionIds = deleteIds,
                    updatedActions = updatedActions,
                    createdActions = createdActions,
                )
            }

        result.deletedActionIds
            .forEach { scheduleActionNotificationService.cancelForAction(it) }
        result.updatedActions
            .forEach { scheduleActionNotificationService.replaceForAction(it) }
        result.createdActions
            .forEach { scheduleActionNotificationService.createForAction(it) }

        return result.response
    }

    private fun <T> rejectedAs(
        target: String,
        block: () -> T,
    ): T =
        try {
            block()
        } catch (exception: BusinessException) {
            throw BusinessException(errorCode = exception.errorCode, cause = exception.cause, target = target)
        }

    private data class PatchLinkActionsResult(
        val response: LinkActionsResponse,
        val deletedActionIds: List<Long>,
        val updatedActions: List<Action>,
        val createdActions: List<Action>,
    )
}
