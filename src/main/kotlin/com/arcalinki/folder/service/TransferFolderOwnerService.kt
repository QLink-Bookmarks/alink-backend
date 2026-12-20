package com.arcalinki.folder.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.domain.MemberRole
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.user.repository.UserRepository

class TransferFolderOwnerService(
    private val tx: TransactionRunner,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val userRepository: UserRepository,
) {
    suspend fun transferOwner(
        loginId: Long,
        folderId: Long,
        ownerId: Long,
    ) {
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.FOLDER_TRANSFER_CALLER_NOT_FOUND)
            val folder =
                folderRepository
                    .findAllByIdsForUpdate(listOf(folderId))
                    .singleOrNull()
                    ?: throw BusinessException(ErrorCode.FOLDER_TRANSFER_FOLDER_NOT_FOUND)
            folder.validateOwner(loginId)
            folder.validateTransferTo(ownerId)

            folderMemberRepository.findByFolderIdAndUserIdForUpdate(
                folderId = folderId,
                userId = ownerId,
            ) ?: throw BusinessException(ErrorCode.FOLDER_TRANSFER_MEMBER_NOT_FOUND)
            folderRepository
                .existsByOwnerIdAndNameAndIdNot(
                    ownerId = ownerId,
                    name = folder.name,
                    folderId = folderId,
                ).requireFalse(ErrorCode.FOLDER_TRANSFER_DUPLICATE_NAME)

            folderRepository.update(folder.delegateTo(ownerId))
            // The locked member must still exist; retain the affected-row check as a persistence assertion.
            (
                folderMemberRepository.updateRole(
                    folderId = folderId,
                    userId = ownerId,
                    role = MemberRole.OWNER,
                ) == 1
            ).requireTrue(ErrorCode.FOLDER_TRANSFER_MEMBER_NOT_FOUND)
            folderMemberRepository.deleteByFolderIdAndUserId(
                folderId = folderId,
                userId = loginId,
            )
        }
    }
}
