package com.akalinki.folder.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireTrue
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.domain.FolderSort
import com.akalinki.folder.dto.GetFoldersContentResponse
import com.akalinki.folder.dto.PublicFolderResponse
import com.akalinki.folder.dto.toFoldersContentResponse
import com.akalinki.folder.repository.FolderRepository

class GetFolderService(
    private val tx: TransactionRunner,
    private val folderRepository: FolderRepository,
    private val folderAccessValidator: FolderAccessValidator,
) {
    suspend fun getMemberFolderOrNull(
        folderId: Long,
        viewerId: Long,
    ): GetFoldersContentResponse? =
        tx.required {
            val folder = folderAccessValidator.lockForRead(folderId)
            if (!folderAccessValidator.canReadAsMember(folder, viewerId)) return@required null
            folderRepository
                .search(
                    ownerId = viewerId,
                    query = null,
                    sort = FolderSort.of(orderKey = null, order = null),
                    cursor = null,
                    size = 1,
                    folderId = folderId,
                ).singleOrNull()
                ?.toFoldersContentResponse() ?: throw BusinessException(ErrorCode.FOLDER_NOT_FOUND)
        }

    suspend fun getPublicFolder(folderId: Long): PublicFolderResponse =
        tx.required {
            val folder = folderAccessValidator.lockForRead(folderId)
            folder.isPublished
                .requireTrue(ErrorCode.FOLDER_NOT_FOUND)
            PublicFolderResponse(id = folderId, name = folder.name, emoji = folder.emoji, myLinkCounts = 0)
        }
}
