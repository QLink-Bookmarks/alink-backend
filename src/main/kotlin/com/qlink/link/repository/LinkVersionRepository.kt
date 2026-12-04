package com.qlink.link.repository

interface LinkVersionRepository {
    suspend fun findVersion(userId: Long): Long

    suspend fun findLinkReaderIds(linkIds: Collection<Long>): Set<Long>

    suspend fun findFolderReaderIds(folderIds: Collection<Long>): Set<Long>

    suspend fun findSharedFolderReaderIdsOf(userId: Long): Set<Long>

    suspend fun increase(userIds: Collection<Long>)
}
