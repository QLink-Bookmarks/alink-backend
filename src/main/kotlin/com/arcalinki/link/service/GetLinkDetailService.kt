package com.arcalinki.link.service

import com.arcalinki.action.dto.LinkDetailActionQuery
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.AiFailureReason
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.link.domain.LinkAccess
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.dto.AiFailureResponse
import com.arcalinki.link.dto.GetLinkDetailResponse
import com.arcalinki.link.dto.LinkContentResponse
import com.arcalinki.link.dto.LinkDetailQuery
import com.arcalinki.link.dto.PublicLinkContentResponse
import com.arcalinki.link.dto.PublicLinkDetailResponse
import com.arcalinki.link.repository.LinkRepository

class GetLinkDetailService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val actionRepository: ActionRepository,
) {
    suspend fun getMemberLinkDetailOrNull(
        viewerId: Long,
        linkId: Long,
    ): GetLinkDetailResponse? =
        tx.readOnly {
            linkRepository
                .findDetailById(linkId = linkId, loginId = viewerId)
                ?.toMemberResponse(viewerId)
        }

    suspend fun getPublicLinkDetail(linkId: Long): PublicLinkDetailResponse =
        tx.readOnly {
            val detail =
                linkRepository.findPublicDetailById(linkId) ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)
            PublicLinkDetailResponse(
                id = detail.id,
                folderId = detail.folderId,
                title = detail.title,
                url = detail.url,
                folderName = detail.folderName,
                folderEmoji = detail.folderEmoji,
                thumbnailUrl = detail.thumbnailUrl,
                faviconUrl = detail.faviconUrl,
                isVideo = detail.isVideo,
                content = PublicLinkContentResponse(excerpt = detail.contentExcerpt),
                actions = null,
                access = LinkAccess.PUBLIC,
            )
        }

    private suspend fun LinkDetailQuery.toMemberResponse(loginId: Long): GetLinkDetailResponse =
        toResponse(actions = actionRepository.findAllByLinkIdForLinkDetail(id), isOwner = ownerId == loginId)

    private fun LinkDetailQuery.toResponse(
        actions: List<LinkDetailActionQuery>,
        isOwner: Boolean,
    ): GetLinkDetailResponse =
        GetLinkDetailResponse(
            id = id,
            url = url,
            title = title,
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = isVideo,
            summary = summary,
            tags = tags,
            memo = memo,
            sourceType = sourceType,
            status = status,
            createdAt = createdAt,
            folderId = folderId,
            folderName = folderName,
            folderEmoji = folderEmoji,
            actions = actions,
            workModel = workModel,
            aiFailure =
                resolveAiFailure(
                    status = status,
                    reason = aiFailureReason,
                    providerId = aiFailureProviderId,
                ),
            isFavorite = favoriteAt != null,
            isPublic = turnsPublicAt != null,
            isOwner = isOwner,
            content =
                if (hasContent) {
                    LinkContentResponse(excerpt = contentExcerpt, isPending = isContentPending)
                } else {
                    null
                },
            access = LinkAccess.MEMBER,
        )
}

internal fun resolveAiFailure(
    status: LinkStatus,
    reason: AiFailureReason?,
    providerId: Long?,
): AiFailureResponse? =
    if (status == LinkStatus.F) {
        AiFailureResponse(
            reason =
                reason
                    ?: AiFailureReason.LEGACY,
            providerId = providerId,
        )
    } else {
        null
    }
