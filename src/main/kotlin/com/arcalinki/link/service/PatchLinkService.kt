package com.arcalinki.link.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.folder.service.FolderAccessValidator
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.dto.PatchLinkActionRequest
import com.arcalinki.link.dto.PatchLinkRequest
import com.arcalinki.link.dto.PatchLinkResponse
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class PatchLinkService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val folderAccessValidator: FolderAccessValidator,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
    private val urlResolver: PreviewImageUrlResolver,
) {
    suspend fun patchLink(
        loginId: Long,
        linkId: Long,
        request: PatchLinkRequest,
    ): PatchLinkResponse {
        val result =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)
                val requestedFolderId =
                    request.folderId
                        ?.takeUnless { it == 0L }
                val lockedTarget =
                    requestedFolderId?.let {
                        folderRepository
                            .findAllByIdsForKeyShare(
                                listOf(it),
                            ).singleOrNull()
                    }

                val link =
                    linkRepository
                        .findByIdForUpdate(linkId)
                        ?.also { it.validateOwner(loginId) }
                        ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)

                val target =
                    when {
                        request.folderId == null -> {
                            link.folderId
                                ?.let { folderRepository.findById(it) }
                        }

                        requestedFolderId == null -> {
                            null
                        }

                        else -> {
                            folderAccessValidator.validateWritable(lockedTarget, loginId)
                        }
                    }
                val targetIsPublic = target?.isPublished == true
                val actionChangeSet = request.resolveActionChangeSet(linkId, loginId)

                val updatedLink =
                    link.patch(
                        folderId = target?.id,
                        title = request.title,
                        memo = request.memo,
                        tags = request.tags,
                        targetIsPublic = targetIsPublic,
                        previewPublicBaseUrl = urlResolver.publicBaseUrl,
                        previewEnvironment = urlResolver.environment,
                    )

                val savedLink =
                    if (updatedLink.hasSamePatchFieldsAs(link)) {
                        link
                    } else {
                        linkRepository.updatePatchFields(
                            linkId = linkId,
                            folderId = updatedLink.folderId,
                            title = updatedLink.title,
                            memo = updatedLink.memo,
                            tags = updatedLink.tags,
                            turnsPublicAt = updatedLink.turnsPublicAt,
                        )
                    }

                val deletedActionIds =
                    actionChangeSet
                        ?.actionIdsToDelete
                        ?.onEach { actionRepository.deleteById(it) }
                        .orEmpty()
                val updatedActions =
                    actionChangeSet
                        ?.actionsToUpdate
                        ?.map { actionRepository.update(it) }
                        .orEmpty()
                val createdActions =
                    actionChangeSet
                        ?.actionsToCreate
                        ?.map { actionRepository.insert(it) }
                        .orEmpty()

                PatchLinkResult(
                    response =
                        PatchLinkResponse(
                            folderId = savedLink.folderId,
                            title = savedLink.title,
                            memo = savedLink.memo,
                            tags = savedLink.tags,
                            actions = actionRepository.findAllByLinkIdForLinkDetail(linkId),
                            isPublic = savedLink.isPublishedIn(targetIsPublic),
                        ),
                    deletedActionIds = deletedActionIds,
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

    private suspend fun PatchLinkRequest.resolveActionChangeSet(
        linkId: Long,
        loginId: Long,
    ): ActionChangeSet? = actions?.let { buildActionChangeSet(linkId, loginId, it) }

    private suspend fun buildActionChangeSet(
        linkId: Long,
        loginId: Long,
        actions: List<PatchLinkActionRequest>,
    ): ActionChangeSet {
        val existingActions = actionRepository.findAllByLinkId(linkId)
        val existingActionsById = existingActions.associateBy { it.id!! }
        val requestedIds = actions.mapNotNull { it.id }

        if (requestedIds.size !=
            requestedIds
                .distinct()
                .size
        ) {
            throw BusinessException(ErrorCode.ACTION_DUPLICATE_ID)
        }

        val requestedActions = actionRepository.findAllByIds(requestedIds)
        val requestedActionsById = requestedActions.associateBy { it.id!! }
        val missingActionIds = requestedIds - requestedActionsById.keys

        if (missingActionIds.isNotEmpty()) {
            throw BusinessException(ErrorCode.ACTION_NOT_FOUND)
        }

        requestedActions.forEach { action ->
            action.validateOwner(loginId)
            if (action.isDifferentLink(linkId)) {
                throw BusinessException(ErrorCode.ACTION_DIFFERENT_LINK)
            }
        }

        val validatedActionsById =
            requestedIds.associateWith { actionId -> requestedActionsById.getValue(actionId) }

        val actionsToUpdate =
            actions
                .mapNotNull { actionRequest ->
                    actionRequest.id?.let { actionId ->
                        validatedActionsById.getValue(actionId).update(
                            linkId = linkId,
                            title = actionRequest.title,
                            reminderAt = actionRequest.reminderAt,
                            repeatUntil = actionRequest.repeatUntil,
                            repeatDays = actionRequest.repeatDays,
                            repeatTime = actionRequest.repeatTime,
                            repeatTimezone = actionRequest.repeatTimezone,
                            now =
                                Clock.System
                                    .now(),
                        )
                    }
                }

        val actionsToCreate =
            actions
                .filter { it.id == null }
                .map { actionRequest ->
                    actionRequest.toAction(
                        linkId = linkId,
                        ownerId = loginId,
                    )
                }

        val actionIdsToDelete =
            existingActions
                .mapNotNull { it.id }
                .filter { it !in requestedIds.toSet() }

        return ActionChangeSet(
            actionsToUpdate = actionsToUpdate,
            actionsToCreate = actionsToCreate,
            actionIdsToDelete = actionIdsToDelete,
        )
    }

    private data class ActionChangeSet(
        val actionsToUpdate: List<Action>,
        val actionsToCreate: List<Action>,
        val actionIdsToDelete: List<Long>,
    )

    private data class PatchLinkResult(
        val response: PatchLinkResponse,
        val deletedActionIds: List<Long>,
        val updatedActions: List<Action>,
        val createdActions: List<Action>,
    )

    private fun PatchLinkActionRequest.toAction(
        linkId: Long,
        ownerId: Long,
    ): Action =
        Action.create(
            linkId = linkId,
            ownerId = ownerId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
            now =
                Clock.System
                    .now(),
        )
}
