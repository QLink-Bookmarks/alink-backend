package com.arcalinki.folder.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.user.repository.UserRepository

class DeleteFolderMemberService(
    private val tx: TransactionRunner,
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
                folderRepository
                    .findAllByIdsForUpdate(listOf(folderId))
                    .singleOrNull()
                    ?: throw BusinessException(ErrorCode.FOLDER_NOT_FOUND)

            folder.validateMemberRemoval(loginId = loginId, memberId = memberId)
            folder.validateLeavable(memberId)

            folderMemberRepository.deleteByFolderIdAndUserId(
                folderId = folderId,
                userId = memberId,
            )
        }
    }
}
