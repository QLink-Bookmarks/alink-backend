package com.akalinki.action.service

import com.akalinki.action.domain.service.LinkActionAccessDomainService
import com.akalinki.action.dto.LinkActionsResponse
import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.link.repository.LinkRepository
import com.akalinki.user.repository.UserRepository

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
