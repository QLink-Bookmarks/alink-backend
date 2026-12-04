package com.qlink.folder.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.transaction.TransactionRunner
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.user.repository.UserRepository

class DeleteFolderMemberService(
    private val tx: TransactionRunner,
    private val linkVersionRepository: LinkVersionRepository,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val userRepository: UserRepository,
) {
    suspend fun deleteMember(
        loginId: Long,
        folderId: Long,
        memberId: Long,
    ) {
        tx.required {
            userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.FOLDER_OWNER_NOT_FOUND)
            val folder =
                folderRepository.findAllByIdsForUpdate(listOf(folderId)).singleOrNull()
                    ?: throw BusinessException(ErrorCode.FOLDER_NOT_FOUND)

            folder.validateMemberRemoval(loginId = loginId, memberId = memberId)
            folder.validateLeavable(memberId)

            val member =
                folderMemberRepository.findByFolderIdAndUserIdForUpdate(folderId = folderId, userId = memberId)
                    ?: return@required
            folderMemberRepository.deleteByFolderIdAndUserId(
                folderId = folderId,
                userId = memberId,
            )
            linkVersionRepository.increase(listOf(member.userId))
        }
    }
}
