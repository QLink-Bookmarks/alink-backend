package com.arcalinki.folder.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.FolderSort
import com.arcalinki.folder.dto.GetFoldersContentResponse
import com.arcalinki.folder.dto.PublicFolderResponse
import com.arcalinki.folder.dto.toFoldersContentResponse
import com.arcalinki.folder.repository.FolderRepository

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
