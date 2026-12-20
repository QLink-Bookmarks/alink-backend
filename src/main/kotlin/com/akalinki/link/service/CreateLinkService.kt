package com.akalinki.link.service

import com.akalinki.action.domain.Action
import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.folder.service.FolderAccessValidator
import com.akalinki.image.service.PreviewImageUrlResolver
import com.akalinki.link.domain.Link
import com.akalinki.link.domain.LinkStatus
import com.akalinki.link.dto.CreateLinkActionRequest
import com.akalinki.link.dto.CreateLinkRequest
import com.akalinki.link.dto.CreateLinkResponse
import com.akalinki.link.repository.LinkRepository
import com.akalinki.link.worker.LinkPreviewFillSignal
import com.akalinki.linkcontent.domain.ContentPriority
import com.akalinki.linkcontent.domain.LinkContent
import com.akalinki.linkcontent.repository.LinkContentRepository
import com.akalinki.linkcontent.worker.LinkContentSignal
import com.akalinki.notification.service.ScheduleActionNotificationService
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class CreateLinkService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val folderAccessValidator: FolderAccessValidator,
    private val scheduleActionNotificationService: ScheduleActionNotificationService,
    private val urlResolver: PreviewImageUrlResolver,
    private val linkContentRepository: LinkContentRepository,
    private val linkContentSignal: LinkContentSignal,
    private val linkPreviewFillSignal: LinkPreviewFillSignal,
) {
    suspend fun createLink(
        loginId: Long,
        request: CreateLinkRequest,
    ): CreateLinkResponse {
        val result =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)
                val folder =
                    request.folderId?.let {
                        val locked =
                            folderRepository
                                .findAllByIdsForKeyShare(listOf(it))
                                .singleOrNull()
                        folderAccessValidator.validateWritable(locked, loginId)
                    }
                val turnsPublicAt =
                    Link.resolveNewVisibility(
                        folderIsPublic = folder?.isPublished == true,
                        isPublic = request.isPublic,
                        now =
                            Clock.System
                                .now(),
                    )

                val link =
                    Link.createFromRequest(
                        ownerId = loginId,
                        folderId = request.folderId,
                        url = request.url,
                        title = request.title,
                        summary = request.summary,
                        memo = request.memo,
                        tags = request.tags,
                        thumbnailUrl = request.thumbnailUrl,
                        faviconUrl = request.faviconUrl,
                        isVideo = request.isVideo,
                        sourceType = request.sourceType,
                        status = LinkStatus.C,
                        previewPublicBaseUrl = urlResolver.publicBaseUrl,
                        previewEnvironment = urlResolver.environment,
                        turnsPublicAt = turnsPublicAt,
                    )

                val createdLink = linkRepository.insert(link)
                linkContentRepository.insertAll(
                    listOf(
                        LinkContent.create(
                            linkId = createdLink.id!!,
                            sourceUrl = createdLink.url,
                            priority = ContentPriority.INTERACTIVE,
                            now =
                                Clock.System
                                    .now(),
                        ),
                    ),
                )

                val createdActions =
                    request.actions.map { actionRequest ->
                        actionRepository.insert(
                            actionRequest.toAction(
                                linkId = createdLink.id!!,
                                ownerId = loginId,
                            ),
                        )
                    }

                CreateLinkResult(
                    response = CreateLinkResponse(createdLink.id!!),
                    createdActions = createdActions,
                    previewFillLinkId =
                        createdLink.id
                            .takeUnless { createdLink.hasPreview },
                )
            }

        linkContentSignal.wake()
        result.previewFillLinkId
            ?.let(linkPreviewFillSignal::wake)
        result.createdActions
            .forEach { scheduleActionNotificationService.createForAction(it) }

        return result.response
    }

    private data class CreateLinkResult(
        val response: CreateLinkResponse,
        val createdActions: List<Action>,
        val previewFillLinkId: Long?,
    )

    private fun CreateLinkActionRequest.toAction(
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
