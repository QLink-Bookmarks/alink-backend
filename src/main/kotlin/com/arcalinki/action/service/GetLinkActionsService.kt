package com.arcalinki.action.service

import com.arcalinki.action.domain.service.LinkActionAccessDomainService
import com.arcalinki.action.dto.LinkActionsResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.user.repository.UserRepository

class GetLinkActionsService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val linkRepository: LinkRepository,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getLinkActions(
        loginId: Long,
        linkId: Long,
    ): LinkActionsResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

            val link = linkRepository.findById(linkId) ?: throw BusinessException(ErrorCode.ACTION_LINK_NOT_FOUND)
            val folderId =
                link.folderId
                    ?.takeUnless { link.isOwnedBy(loginId) }
            val folder = folderId?.let { folderRepository.findById(it) }
            val isFolderMember = folderId?.let { folderMemberRepository.existsByFolderIdAndUserId(it, loginId) } == true

            LinkActionAccessDomainService
                .isReadable(
                    link = link,
                    folder = folder,
                    isFolderMember = isFolderMember,
                    userId = loginId,
                ).requireTrue(ErrorCode.ACTION_LINK_NOT_FOUND)

            LinkActionsResponse(actions = actionRepository.findAllByLinkIdForLinkDetail(linkId))
        }
}
