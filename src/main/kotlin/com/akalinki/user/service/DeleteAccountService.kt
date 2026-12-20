package com.akalinki.user.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requirePresent
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.domain.Folder
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.domain.MemberRole
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.user.repository.UserRepository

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
