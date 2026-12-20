package com.akalinki.folder.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.user.repository.UserRepository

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
