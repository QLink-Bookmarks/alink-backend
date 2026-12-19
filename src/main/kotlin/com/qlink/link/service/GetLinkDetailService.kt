package com.qlink.link.service

import com.qlink.ai.domain.AiFailureReason
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner
import com.qlink.link.domain.LinkAccess
import com.qlink.link.domain.LinkStatus
import com.qlink.link.dto.AiFailureResponse
import com.qlink.link.dto.GetLinkDetailResponse
import com.qlink.link.dto.LinkContentResponse
import com.qlink.link.dto.LinkDetailQuery
import com.qlink.link.dto.PublicLinkContentResponse
import com.qlink.link.dto.PublicLinkDetailResponse
import com.qlink.link.repository.LinkRepository
import com.qlink.todo.dto.LinkDetailTodoQuery
import com.qlink.todo.repository.TodoRepository

class GetLinkDetailService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val todoRepository: TodoRepository,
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
                todos = null,
                access = LinkAccess.PUBLIC,
            )
        }

    private suspend fun LinkDetailQuery.toMemberResponse(loginId: Long): GetLinkDetailResponse =
        toResponse(todos = todoRepository.findAllByLinkIdForLinkDetail(id), isOwner = ownerId == loginId)

    private fun LinkDetailQuery.toResponse(
        todos: List<LinkDetailTodoQuery>,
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
            todos = todos,
            workModel = workModel,
            aiFailure =
                if (status == LinkStatus.F) {
                    AiFailureResponse(
                        reason = aiFailureReason ?: AiFailureReason.LEGACY,
                        providerId = aiFailureProviderId,
                    )
                } else {
                    null
                },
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
