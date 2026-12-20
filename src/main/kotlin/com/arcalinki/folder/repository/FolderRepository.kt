package com.arcalinki.folder.repository

import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.domain.FolderSort
import com.arcalinki.folder.dto.FolderSearchCursor
import com.arcalinki.folder.dto.SearchFoldersQuery
import kotlin.time.Instant

interface FolderRepository {
    suspend fun findById(id: Long): Folder?

    suspend fun findByIdForShare(folderId: Long): Folder?

    suspend fun findAllByIds(ids: List<Long>): List<Folder>

    suspend fun findAllByIdsForUpdate(ids: List<Long>): List<Folder>

    suspend fun findAllByIdsForKeyShare(ids: List<Long>): List<Folder>

    suspend fun findAllByOwnerId(ownerId: Long): List<Folder>

    suspend fun findCreatedAtById(id: Long): Instant?

    suspend fun existsByOwnerIdAndName(
        ownerId: Long,
        name: String,
    ): Boolean

    suspend fun existsByOwnerIdAndNameAndIdNot(
        ownerId: Long,
        name: String,
        folderId: Long,
    ): Boolean

    suspend fun insert(folder: Folder): Folder

    suspend fun insertAll(folders: List<Folder>): List<Folder>

    suspend fun search(
        ownerId: Long,
        query: String?,
        sort: FolderSort,
        cursor: FolderSearchCursor?,
        size: Int,
        folderId: Long? = null,
        isOwner: Boolean? = null,
    ): List<SearchFoldersQuery>

    suspend fun update(folder: Folder): Folder

    suspend fun deleteById(folderId: Long)

    suspend fun deleteAllByIds(folderIds: List<Long>)
}
