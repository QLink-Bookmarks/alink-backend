package com.arcalinki.folder.repository

import com.arcalinki.common.database.SortCollated
import com.arcalinki.common.database.bigmSimilarity
import com.arcalinki.common.database.doubleLiteral
import com.arcalinki.common.database.longLiteral
import com.arcalinki.common.database.lowerText
import com.arcalinki.common.search.SortDirection
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.domain.FolderOrderKey
import com.arcalinki.folder.domain.FolderSort
import com.arcalinki.folder.dto.FolderSearchCursor
import com.arcalinki.folder.dto.FolderSearchCursorValue
import com.arcalinki.folder.dto.SearchFoldersQuery
import com.arcalinki.folder.repository.table.Folders
import com.arcalinki.folder.repository.table.fromDomain
import com.arcalinki.folder.repository.table.fromDomainForInsert
import com.arcalinki.folder.repository.table.refreshUpdatedAt
import com.arcalinki.folder.repository.table.toFolderDomain
import com.arcalinki.foldermember.repository.table.FolderMembers
import com.arcalinki.link.repository.table.Links
import com.arcalinki.user.repository.table.Users
import org.jetbrains.exposed.v1.core.DoubleColumnType
import org.jetbrains.exposed.v1.core.ExpressionWithColumnType
import org.jetbrains.exposed.v1.core.Function
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.QueryBuilder
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.castTo
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class DbFolderRepository : FolderRepository {
    override suspend fun findById(id: Long): Folder? =
        Folders
            .selectAll()
            .where { Folders.id eq id }
            .singleOrNull()
            ?.toFolderDomain()

    override suspend fun findByIdForShare(folderId: Long): Folder? =
        Folders
            .selectAll()
            .where { Folders.id eq folderId }
            .forUpdate(ForUpdateOption.PostgreSQL.ForShare)
            .singleOrNull()
            ?.toFolderDomain()

    override suspend fun findAllByIds(ids: List<Long>): List<Folder> =
        Folders
            .selectAll()
            .where { Folders.id inList ids }
            .orderBy(Folders.id to SortOrder.ASC)
            .map { it.toFolderDomain() }

    override suspend fun findAllByIdsForUpdate(ids: List<Long>): List<Folder> =
        Folders
            .selectAll()
            .where {
                Folders.id inList
                    ids
                        .distinct()
                        .sorted()
            }.orderBy(Folders.id to SortOrder.ASC)
            .forUpdate()
            .map { it.toFolderDomain() }

    override suspend fun findAllByIdsForKeyShare(ids: List<Long>): List<Folder> =
        Folders
            .selectAll()
            .where {
                Folders.id inList
                    ids
                        .distinct()
                        .sorted()
            }.orderBy(Folders.id to SortOrder.ASC)
            .forUpdate(ForUpdateOption.PostgreSQL.ForKeyShare)
            .map { it.toFolderDomain() }

    override suspend fun findAllByOwnerId(ownerId: Long): List<Folder> =
        Folders
            .selectAll()
            .where { Folders.ownerId eq ownerId }
            .orderBy(Folders.id to SortOrder.ASC)
            .map { it.toFolderDomain() }

    override suspend fun findCreatedAtById(id: Long): Instant? =
        Folders
            .select(Folders.createdAt)
            .where { Folders.id eq id }
            .singleOrNull()
            ?.let { it[Folders.createdAt].toKotlinInstant() }

    override suspend fun existsByOwnerIdAndName(
        ownerId: Long,
        name: String,
    ): Boolean =
        Folders
            .select(Folders.id)
            .where { (Folders.ownerId eq ownerId) and (Folders.name eq name) }
            .empty()
            .not()

    override suspend fun existsByOwnerIdAndNameAndIdNot(
        ownerId: Long,
        name: String,
        folderId: Long,
    ): Boolean =
        Folders
            .select(Folders.id)
            .where {
                (Folders.ownerId eq ownerId) and
                    (Folders.name eq name) and
                    (Folders.id neq folderId)
            }.empty()
            .not()

    override suspend fun insert(folder: Folder): Folder =
        Folders
            .insertReturning { it.fromDomainForInsert(folder) }
            .single()
            .toFolderDomain()

    override suspend fun insertAll(folders: List<Folder>): List<Folder> =
        Folders
            .batchInsert(folders) { fromDomainForInsert(it) }
            .map { it.toFolderDomain() }

    override suspend fun search(
        ownerId: Long,
        query: String?,
        sort: FolderSort,
        cursor: FolderSearchCursor?,
        size: Int,
        folderId: Long?,
        isOwner: Boolean?,
    ): List<SearchFoldersQuery> {
        val normalizedQuery =
            query
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        val loweredQuery = normalizedQuery?.lowercase()
        // Read the REAL score as DOUBLE PRECISION so its cursor value round-trips exactly.
        val score =
            (
                normalizedQuery?.let { bigmSimilarity(Folders.name, it).castTo<Double>(DoubleColumnType()) }
                    ?: doubleLiteral(0.0)
            ).alias("score")
        val ownerUsers = Users.alias("owner_users")
        val ownerNickname = ownerUsers[Users.nickname].alias("owner_nickname")
        val joined =
            Folders
                .join(
                    otherTable = FolderMembers,
                    joinType = JoinType.LEFT,
                    additionalConstraint = {
                        (Folders.id eq FolderMembers.folderId) and
                            (FolderMembers.userId eq ownerId)
                    },
                ).join(
                    otherTable = ownerUsers,
                    joinType = JoinType.INNER,
                    additionalConstraint = { Folders.ownerId eq ownerUsers[Users.id] },
                )

        val folders =
            joined
                .select(
                    Folders.id,
                    Folders.ownerId,
                    ownerNickname,
                    Folders.name,
                    Folders.emoji,
                    Folders.sharedAt,
                    Folders.turnsPublicAt,
                    Folders.createdAt,
                    score,
                ).where {
                    (Folders.ownerId eq ownerId) or
                        (
                            (FolderMembers.userId eq ownerId) and
                                Folders.sharedAt
                                    .isNotNull()
                        )
                }.apply {
                    folderId?.let { andWhere { Folders.id eq it } }
                    isOwner?.let { andWhere { if (it) Folders.ownerId eq ownerId else Folders.ownerId neq ownerId } }
                    loweredQuery?.let { keyword ->
                        andWhere { lowerText(Folders.name) like "%$keyword%" }
                    }
                    cursor?.value?.let { cursorValue ->
                        andWhere { cursorFilter(sort, cursorValue, score) }
                    }
                }.orderBy(*orderBy(sort, score))
                .limit(size + 1)
                .map { it.toSearchFoldersQuery(score, ownerNickname, ownerId) }

        if (folders.isEmpty()) {
            return emptyList()
        }

        val folderIds = folders.map { it.id }
        val memberIdsByFolder =
            FolderMembers
                .select(FolderMembers.folderId, FolderMembers.userId)
                .where { FolderMembers.folderId inList folderIds }
                .groupBy({ it[FolderMembers.folderId] }, { it[FolderMembers.userId] })
        val linkCount =
            object : Function<Long>(LongColumnType()) {
                override fun toQueryBuilder(queryBuilder: QueryBuilder) {
                    queryBuilder.append("COUNT(*)")
                }
            }
        val myLinkCount =
            object : Function<Long>(LongColumnType()) {
                override fun toQueryBuilder(queryBuilder: QueryBuilder) {
                    queryBuilder
                        .append("COUNT(*) FILTER (WHERE ")
                        .append(Links.ownerId eq ownerId)
                        .append(")")
                }
            }
        val linkCountsByFolder =
            Links
                .select(Links.folderId, linkCount, myLinkCount)
                .where { Links.folderId inList folderIds }
                .groupBy(Links.folderId)
                .associateBy { it[Links.folderId]!! }

        return folders.map { folder ->
            val counts = linkCountsByFolder[folder.id]
            folder.copy(
                shareCounts =
                    if (folder.sharedAt ==
                        null
                    ) {
                        1
                    } else {
                        (memberIdsByFolder[folder.id].orEmpty() + folder.ownerId)
                            .distinct()
                            .size
                    },
                linkCounts =
                    counts
                        ?.get(linkCount)
                        ?.toInt() ?: 0,
                myLinkCounts =
                    counts
                        ?.get(myLinkCount)
                        ?.toInt() ?: 0,
            )
        }
    }

    override suspend fun update(folder: Folder): Folder =
        Folders
            .updateReturning(where = { Folders.id eq folder.id!! }) {
                it.fromDomain(folder)
                it.refreshUpdatedAt()
            }.single()
            .toFolderDomain()

    override suspend fun deleteById(folderId: Long) {
        Folders.deleteWhere { id eq folderId }
    }

    override suspend fun deleteAllByIds(folderIds: List<Long>) {
        Folders.deleteWhere { id inList folderIds }
    }

    private fun cursorFilter(
        sort: FolderSort,
        cursorValue: FolderSearchCursorValue,
        score: org.jetbrains.exposed.v1.core.ExpressionWithColumnTypeAlias<Double>,
    ): Op<Boolean> =
        when (sort.orderKey) {
            FolderOrderKey.CREATED_AT -> {
                val createdAt =
                    cursorValue.createdAt!!
                        .toJavaInstant()

                Folders.createdAt
                    .beyond(createdAt, sort.direction) or
                    (
                        (Folders.createdAt eq createdAt) and
                            Folders.id
                                .beyond(cursorValue.id!!, sort.direction)
                    )
            }

            FolderOrderKey.NAME -> {
                SortCollated(Folders.name).beyond(cursorValue.name ?: "", sort.direction) or
                    (
                        (SortCollated(Folders.name) eq (cursorValue.name ?: "")) and
                            Folders.id
                                .beyond(cursorValue.id!!, sort.direction)
                    )
            }

            FolderOrderKey.SIMILARITY -> {
                (score.delegate less doubleLiteral(cursorValue.score ?: Double.MIN_VALUE)) or
                    (
                        (score.delegate eq doubleLiteral(cursorValue.score ?: Double.MIN_VALUE)) and
                            (Folders.id less longLiteral(cursorValue.id ?: Long.MAX_VALUE))
                    )
            }
        }

    private fun orderBy(
        sort: FolderSort,
        score: org.jetbrains.exposed.v1.core.ExpressionWithColumnTypeAlias<Double>,
    ): Array<Pair<org.jetbrains.exposed.v1.core.Expression<*>, SortOrder>> {
        val sortOrder =
            sort.direction
                .sortOrder()

        return when (sort.orderKey) {
            FolderOrderKey.CREATED_AT -> arrayOf(Folders.createdAt to sortOrder, Folders.id to sortOrder)
            FolderOrderKey.NAME -> arrayOf(SortCollated(Folders.name) to sortOrder, Folders.id to sortOrder)
            FolderOrderKey.SIMILARITY -> arrayOf(score to SortOrder.DESC, Folders.id to SortOrder.DESC)
        }
    }

    private fun <T : Comparable<T>, S : T?> ExpressionWithColumnType<in S>.beyond(
        value: T,
        direction: SortDirection,
    ): Op<Boolean> =
        when (direction) {
            SortDirection.ASC -> this greater value
            SortDirection.DESC -> this less value
        }

    private fun SortDirection.sortOrder(): SortOrder =
        when (this) {
            SortDirection.ASC -> SortOrder.ASC
            SortDirection.DESC -> SortOrder.DESC
        }

    private fun ResultRow.toSearchFoldersQuery(
        score: org.jetbrains.exposed.v1.core.ExpressionWithColumnTypeAlias<Double>,
        ownerNickname: org.jetbrains.exposed.v1.core.ExpressionWithColumnTypeAlias<String>,
        loginId: Long,
    ): SearchFoldersQuery =
        SearchFoldersQuery(
            id = this[Folders.id],
            ownerId = this[Folders.ownerId],
            ownerNickname = this[ownerNickname].takeIf { this[Folders.ownerId] != loginId },
            name = this[Folders.name],
            emoji = this[Folders.emoji],
            sharedAt = this[Folders.sharedAt]?.toKotlinInstant(),
            turnsPublicAt = this[Folders.turnsPublicAt]?.toKotlinInstant(),
            createdAt = this[Folders.createdAt].toKotlinInstant(),
            shareCounts = 0,
            linkCounts = 0,
            score = this[score],
            myLinkCounts = 0,
        )
}
