package com.arcalinki.link.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.folder.service.FolderAccessValidator
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.domain.Link
import com.arcalinki.link.dto.UpdateLinkRequest
import com.arcalinki.link.dto.UpdateLinkResponse
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.linkcontent.domain.service.LinkContentPlanDomainService
import com.arcalinki.linkcontent.repository.LinkContentRepository
import com.arcalinki.linkcontent.worker.LinkContentSignal
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdateLinkService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val folderAccessValidator: FolderAccessValidator,
    private val urlResolver: PreviewImageUrlResolver,
    private val linkContentRepository: LinkContentRepository,
    private val linkContentSignal: LinkContentSignal,
) {
    suspend fun updateLink(
        loginId: Long,
        linkId: Long,
        request: UpdateLinkRequest,
    ): UpdateLinkResponse =
        tx
            .required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)
                val lockedTarget =
                    request.folderId?.let {
                        folderRepository
                            .findAllByIdsForKeyShare(
                                listOf(it),
                            ).singleOrNull()
                    }

                val link = linkRepository.findByIdForUpdate(linkId) ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)
                link.validateOwner(loginId)

                val target =
                    request.folderId
                        ?.let { folderAccessValidator.validateWritable(lockedTarget, loginId) }
                val targetIsPublic = target?.isPublished == true

                val updatedLink =
                    link.update(
                        folderId = request.folderId,
                        url = request.url,
                        title = request.title,
                        summary = request.summary,
                        memo = request.memo,
                        tags = request.tags,
                        thumbnailUrl = request.thumbnailUrl,
                        sourceType = request.sourceType,
                        faviconUrl = request.faviconUrl,
                        isVideo = request.isVideo,
                        previewPublicBaseUrl = urlResolver.publicBaseUrl,
                        previewEnvironment = urlResolver.environment,
                        turnsPublicAt = link.publishedAtIn(targetIsPublic),
                    )

                val savedLink = linkRepository.update(updatedLink)
                LinkContentPlanDomainService
                    .forUrlChange(
                        current = linkContentRepository.findByLinkId(linkId),
                        savedLink = savedLink,
                        now =
                            Clock.System
                                .now(),
                    )?.let { linkContentRepository.upsertForLink(it) }

                savedLink.toResponse(isPublic = savedLink.isPublishedIn(targetIsPublic))
            }.also { linkContentSignal.wake() }

    private fun Link.toResponse(isPublic: Boolean): UpdateLinkResponse =
        UpdateLinkResponse(
            folderId = folderId,
            url = url,
            title = title,
            summary = summary,
            memo = memo,
            tags = tags,
            thumbnailUrl = thumbnailUrl,
            sourceType = sourceType,
            isPublic = isPublic,
        )
}
