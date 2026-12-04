package com.qlink.link.repository

import com.qlink.folder.repository.table.Folders
import com.qlink.foldermember.repository.table.FolderMembers
import com.qlink.link.repository.table.LinkVersions
import com.qlink.link.repository.table.Links
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

class DbLinkVersionRepository : LinkVersionRepository {
    override suspend fun findVersion(userId: Long): Long =
        LinkVersions
            .select(LinkVersions.version)
            .where { LinkVersions.userId eq userId }
            .singleOrNull()
            ?.get(LinkVersions.version) ?: 0L

    override suspend fun findLinkReaderIds(linkIds: Collection<Long>): Set<Long> {
        if (linkIds.isEmpty()) return emptySet()

        return Links
            .join(otherTable = Folders, joinType = JoinType.LEFT, additionalConstraint = { Links.folderId eq Folders.id })
            .join(
                otherTable = FolderMembers,
                joinType = JoinType.LEFT,
                additionalConstraint = { (Folders.id eq FolderMembers.folderId) and Folders.sharedAt.isNotNull() },
            ).select(Links.ownerId, Folders.ownerId, FolderMembers.userId)
            .where { Links.id inList linkIds }
            .withDistinct()
            .flatMapTo(mutableSetOf()) {
                listOfNotNull(it[Links.ownerId], it.getOrNull(Folders.ownerId), it.getOrNull(FolderMembers.userId))
            }
    }

    override suspend fun findFolderReaderIds(folderIds: Collection<Long>): Set<Long> {
        if (folderIds.isEmpty()) return emptySet()

        return foldersWithReaders()
            .select(Folders.ownerId, FolderMembers.userId)
            .where { Folders.id inList folderIds }
            .withDistinct()
            .flatMapTo(mutableSetOf()) { listOfNotNull(it[Folders.ownerId], it.getOrNull(FolderMembers.userId)) }
    }

    override suspend fun findSharedFolderReaderIdsOf(userId: Long): Set<Long> {
        val memberFolderIds = FolderMembers.select(FolderMembers.folderId).where { FolderMembers.userId eq userId }
        val linkFolderIds = Links.select(Links.folderId).where { Links.ownerId eq userId }

        return foldersWithReaders()
            .select(Folders.ownerId, FolderMembers.userId)
            .where {
                Folders.sharedAt.isNotNull() and
                    ((Folders.ownerId eq userId) or (Folders.id inSubQuery memberFolderIds) or (Folders.id inSubQuery linkFolderIds))
            }
            .withDistinct()
            .flatMapTo(mutableSetOf()) { listOfNotNull(it[Folders.ownerId], it.getOrNull(FolderMembers.userId)) }
    }

    override suspend fun increase(userIds: Collection<Long>) {
        if (userIds.isEmpty()) return

        val orderedUserIds = userIds.toSortedSet()
        val values = orderedUserIds.joinToString { "(?, 1)" }
        TransactionManager.current().exec(
            """
            INSERT INTO link_versions (user_id, version) VALUES $values
            ON CONFLICT (user_id) DO UPDATE SET version = link_versions.version + 1
            """.trimIndent(),
            orderedUserIds.map { LinkVersions.userId.columnType to it },
        )
    }

    private fun foldersWithReaders() =
        Folders.join(
            otherTable = FolderMembers,
            joinType = JoinType.LEFT,
            additionalConstraint = { (Folders.id eq FolderMembers.folderId) and Folders.sharedAt.isNotNull() },
        )
}
