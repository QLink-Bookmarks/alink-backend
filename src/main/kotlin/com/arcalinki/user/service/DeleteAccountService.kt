package com.arcalinki.user.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requirePresent
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.domain.MemberRole
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.user.repository.UserRepository

class DeleteAccountService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
) {
    suspend fun deleteAccount(loginId: Long) {
        tx.required {
            userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)

            val ownedFolderIds =
                folderRepository
                    .findAllByOwnerId(loginId)
                    .map { it.id!! }
            folderRepository
                .findAllByIdsForUpdate(ownedFolderIds)
                .filter { it.isOwnedBy(loginId) && it.isShared }
                .forEach { folder -> handOverSharedFolder(folder = folder, loginId = loginId) }

            userRepository.deleteById(loginId)
        }
    }

    private suspend fun handOverSharedFolder(
        folder: Folder,
        loginId: Long,
    ) {
        val folderId =
            folder.id
                .requirePresent(ErrorCode.USER_DELETE_FOLDER_ID_REQUIRED)
        val nextOwner =
            folderMemberRepository
                .findAllByFolderIdOrderByJoinedAtAsc(folderId)
                .firstOrNull { it.userId != loginId }

        if (nextOwner == null) {
            folderRepository.deleteById(folderId)
            return
        }

        folderRepository.update(folder.delegateTo(nextOwner.userId))
        folderMemberRepository.updateRole(folderId, nextOwner.userId, MemberRole.OWNER)
    }
}
