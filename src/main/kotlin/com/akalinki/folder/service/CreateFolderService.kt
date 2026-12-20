package com.akalinki.folder.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.domain.Folder
import com.akalinki.folder.dto.CreateFolderRequest
import com.akalinki.folder.dto.CreateFolderResponse
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.domain.FolderMember
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class CreateFolderService(
    private val tx: TransactionRunner,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val userRepository: UserRepository,
) {
    suspend fun createFolder(
        loginId: Long,
        request: CreateFolderRequest,
    ): CreateFolderResponse =
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.FOLDER_OWNER_NOT_FOUND)
            folderRepository
                .existsByOwnerIdAndName(loginId, request.name)
                .requireFalse(ErrorCode.FOLDER_DUPLICATE_NAME)

            val folder =
                Folder
                    .create(
                        ownerId = loginId,
                        name = request.name,
                        emoji = request.emoji,
                        sharedAt = request.sharedAtOrNull(),
                    ).setPublic(
                        isPublic = request.isPublic,
                        now =
                            Clock.System
                                .now(),
                    )
            val created = folderRepository.insert(folder)

            if (created.sharedAt != null) {
                folderMemberRepository.insertIfAbsent(
                    FolderMember.owner(
                        folderId = created.id!!,
                        userId = loginId,
                        userName = user.nickname,
                        joinedAt =
                            Clock.System
                                .now(),
                    ),
                )
            }

            CreateFolderResponse(id = created.id!!)
        }

    private fun CreateFolderRequest.sharedAtOrNull(): kotlin.time.Instant? =
        if (isShared == true) {
            Clock.System
                .now()
        } else {
            null
        }
}
