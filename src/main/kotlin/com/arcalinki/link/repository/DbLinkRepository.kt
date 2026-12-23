package com.arcalinki.link.repository

import com.arcalinki.action.repository.table.Actions
import com.arcalinki.ai.domain.AiFailureReason
import com.arcalinki.ai.repository.table.AiJobs
import com.arcalinki.ai.repository.table.AvailableModels
import com.arcalinki.ai.repository.table.UserProviders
import com.arcalinki.common.database.SortCollated
import com.arcalinki.common.database.arrayToString
import com.arcalinki.common.database.bigmSimilarity
import com.arcalinki.common.database.boolOf
import com.arcalinki.common.database.boolOr
import com.arcalinki.common.database.boolToInt
import com.arcalinki.common.database.coalesceLong
import com.arcalinki.common.database.coalesceText
import com.arcalinki.common.database.countAll
import com.arcalinki.common.database.doubleLiteral
import com.arcalinki.common.database.epochMicros
import com.arcalinki.common.database.greatestInt
import com.arcalinki.common.database.intLiteral
import com.arcalinki.common.database.likeQuery
import com.arcalinki.common.database.longLiteral
import com.arcalinki.common.database.lowerText
import com.arcalinki.common.database.sumOrZero
import com.arcalinki.common.database.textLiteral
import com.arcalinki.common.database.textPosition
import com.arcalinki.common.search.SortDirection
import com.arcalinki.folder.repository.table.Folders
import com.arcalinki.foldermember.repository.table.FolderMembers
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkOrderKey
import com.arcalinki.link.domain.LinkSort
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.SearchKeyword
import com.arcalinki.link.domain.Snippet
import com.arcalinki.link.dto.LinkChangeAggregateQuery
import com.arcalinki.link.dto.LinkDetailQuery
import com.arcalinki.link.dto.LinkListFiltersQuery
import com.arcalinki.link.dto.LinkSearchCursor
import com.arcalinki.link.dto.LinkSearchCursorValue
import com.arcalinki.link.dto.LinkSnippetQuery
import com.arcalinki.link.dto.LinkViewFiltersQuery
import com.arcalinki.link.dto.PublicLinkDetailQuery
import com.arcalinki.link.dto.PublicLinkQuery
import com.arcalinki.link.dto.ReadableLinkCountsQuery
import com.arcalinki.link.dto.SearchLinksQuery
import com.arcalinki.link.dto.toLinkChangeAggregateQuery
import com.arcalinki.link.dto.toPublicLinkQuery
import com.arcalinki.link.dto.toReadableLinkCountsQuery
import com.arcalinki.link.repository.table.LinkViews
import com.arcalinki.link.repository.table.Links
import com.arcalinki.link.repository.table.fromDomain
import com.arcalinki.link.repository.table.fromDomainForInsert
import com.arcalinki.link.repository.table.refreshUpdatedAt
import com.arcalinki.link.repository.table.searchTextExpression
import com.arcalinki.link.repository.table.toLinkDomain
import com.arcalinki.linkcontent.repository.table.LinkContents
import org.jetbrains.exposed.v1.core.Case
import org.jetbrains.exposed.v1.core.Coalesce
import org.jetbrains.exposed.v1.core.ColumnSet
import org.jetbrains.exposed.v1.core.DoubleColumnType
import org.jetbrains.exposed.v1.core.EqOp
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ExpressionWithColumnType
import org.jetbrains.exposed.v1.core.GreaterOp
import org.jetbrains.exposed.v1.core.IntegerColumnType
import org.jetbrains.exposed.v1.core.Join
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.LessOp
import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.QueryAlias
import org.jetbrains.exposed.v1.core.QueryParameter
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Substring
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.booleanLiteral
import org.jetbrains.exposed.v1.core.castTo
import org.jetbrains.exposed.v1.core.charLength
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.minus
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.not
import org.jetbrains.exposed.v1.core.notExists
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.plus
import org.jetbrains.exposed.v1.core.times
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.core.wrapAsExpression
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.unionAll
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.updateReturning
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant
import java.time.Instant as JavaInstant

class DbLinkRepository : LinkRepository {
    private val ownLinksPart = intLiteral(1)
    private val ownLinkIdSum =
        Links.id
            .sumOrZero()
    private val ownLinkUpdatedAtSum =
        (
            Links.updatedAt
                .epochMicros() +
                Folders.updatedAt
                    .epochMicros()
                    .coalesceLong()
        ).sumOrZero()

    override suspend fun findChangeAggregates(userId: Long): List<LinkChangeAggregateQuery> =
        ownLinksAggregate(userId)
            .unionAll(otherSharedLinksAggregate(userId))
            .unionAll(ownFoldersAggregate(userId))
            .unionAll(otherSharedFoldersAggregate(userId))
            .unionAll(ownMembershipsAggregate(userId))
            .unionAll(ownLinkActionsAggregate(userId))
            .unionAll(otherSharedLinkActionsAggregate(userId))
            .map {
                it.toLinkChangeAggregateQuery(
                    part = ownLinksPart,
                    rowCount = countAll(),
                    idSum = ownLinkIdSum,
                    updatedAtSum = ownLinkUpdatedAtSum,
                )
            }

    private fun ownLinksAggregate(userId: Long): Query =
        Links
            .join(
                otherTable = Folders,
                joinType = JoinType.LEFT,
                additionalConstraint = { Links.folderId eq Folders.id },
            ).select(ownLinksPart, countAll(), ownLinkIdSum, ownLinkUpdatedAtSum)
            .where { Links.ownerId eq userId }

    private fun otherSharedLinksAggregate(userId: Long): Query =
        FolderMembers
            .innerJoin(Folders)
            .join(
                otherTable = Links,
                joinType = JoinType.INNER,
                additionalConstraint = { Folders.id eq Links.folderId },
            ).select(
                intLiteral(2),
                countAll(),
                Links.id
                    .sumOrZero(),
                Links.updatedAt
                    .epochMicros()
                    .sumOrZero(),
            ).where {
                (FolderMembers.userId eq userId) and
                    Folders.sharedAt
                        .isNotNull() and
                    (Links.ownerId neq userId)
            }

    private fun ownFoldersAggregate(userId: Long): Query =
        Folders
            .select(
                intLiteral(3),
                countAll(),
                Folders.id
                    .sumOrZero(),
                Folders.updatedAt
                    .epochMicros()
                    .sumOrZero(),
            ).where { Folders.ownerId eq userId }

    private fun otherSharedFoldersAggregate(userId: Long): Query =
        FolderMembers
            .innerJoin(Folders)
            .select(
                intLiteral(4),
                countAll(),
                Folders.id
                    .sumOrZero(),
                Folders.updatedAt
                    .epochMicros()
                    .sumOrZero(),
            ).where {
                (FolderMembers.userId eq userId) and
                    Folders.sharedAt
                        .isNotNull() and
                    (Folders.ownerId neq userId)
            }

    private fun ownMembershipsAggregate(userId: Long): Query =
        FolderMembers
            .select(
                intLiteral(5),
                countAll(),
                FolderMembers.folderId
                    .sumOrZero(),
                FolderMembers.updatedAt
                    .epochMicros()
                    .sumOrZero(),
            ).where { FolderMembers.userId eq userId }

    private fun ownLinkActionsAggregate(userId: Long): Query =
        Links
            .innerJoin(Actions)
            .select(
                intLiteral(6),
                countAll(),
                Actions.id
                    .sumOrZero(),
                Actions.updatedAt
                    .epochMicros()
                    .sumOrZero(),
            ).where { Links.ownerId eq userId }

    private fun otherSharedLinkActionsAggregate(userId: Long): Query =
        FolderMembers
            .innerJoin(Folders)
            .join(
                otherTable = Links,
                joinType = JoinType.INNER,
                additionalConstraint = { Folders.id eq Links.folderId },
            ).innerJoin(Actions)
            .select(
                intLiteral(7),
                countAll(),
                Actions.id
                    .sumOrZero(),
                Actions.updatedAt
                    .epochMicros()
                    .sumOrZero(),
            ).where {
                (FolderMembers.userId eq userId) and
                    Folders.sharedAt
                        .isNotNull() and
                    (Links.ownerId neq userId)
            }

    override suspend fun findPublicDetailById(linkId: Long): PublicLinkDetailQuery? {
        val folderName =
            Folders.name
                .alias("folder_name")
        val row =
            Links
                .join(otherTable = Folders, joinType = JoinType.INNER, additionalConstraint = {
                    Links.folderId eq
                        Folders.id
                })
                .joinCollectedContent()
                .select(
                    Links.id,
                    Folders.id,
                    Links.title,
                    Links.url,
                    folderName,
                    Folders.emoji,
                    Links.thumbnailUrl,
                    Links.faviconUrl,
                    Links.isVideo,
                    LinkContents.excerpt,
                ).where {
                    (Links.id eq linkId) and
                        Folders.turnsPublicAt
                            .isNotNull() and
                        Links.turnsPublicAt
                            .isNotNull()
                }.singleOrNull() ?: return null
        return PublicLinkDetailQuery(
            id = row[Links.id],
            folderId = row[Folders.id],
            title = row[Links.title],
            url = row[Links.url],
            folderName = row[folderName],
            folderEmoji = row[Folders.emoji],
            thumbnailUrl = row[Links.thumbnailUrl],
            faviconUrl = row[Links.faviconUrl],
            isVideo = row[Links.isVideo],
            contentExcerpt = row[LinkContents.excerpt],
        )
    }

    override suspend fun findPublicByFolderId(
        folderId: Long,
        sort: LinkSort,
        cursor: LinkSearchCursor?,
        limit: Int,
        viewerId: Long?,
        listFilters: LinkListFiltersQuery,
    ): List<PublicLinkQuery> {
        val sortKeys = sortKeys(sort = sort, columns = SearchColumns.withoutKeyword(), hasKeyword = false)
        return Links
            .join(
                otherTable = Folders,
                joinType = JoinType.INNER,
                additionalConstraint = { Links.folderId eq Folders.id },
            ).joinCollectedContent()
            .select(
                Links.id,
                Links.createdAt,
                Links.title,
                Links.url,
                Links.thumbnailUrl,
                Links.faviconUrl,
                Links.isVideo,
                LinkContents.excerpt,
            ).where {
                (Folders.id eq folderId) and
                    Folders.turnsPublicAt
                        .isNotNull() and
                    Links.turnsPublicAt
                        .isNotNull() and
                    (
                        listFilters.status
                            ?.let { Links.status eq it } ?: Op.TRUE
                    ) and
                    (
                        listFilters.isOwner
                            ?.let { ownerMatches(viewerId = viewerId, isOwner = it) } ?: Op.TRUE
                    ) and
                    (
                        cursor
                            ?.value
                            ?.let { keysetAfter(sortKeys, it) } ?: Op.TRUE
                    )
            }.orderBy(
                *sortKeys
                    .map { it.expression to it.sortOrder }
                    .toTypedArray(),
            ).limit(limit)
            .map { it.toPublicLinkQuery() }
    }

    override suspend fun insert(link: Link): Link =
        Links
            .insertReturning { it.fromDomainForInsert(link) }
            .single()
            .toLinkDomain()

    override suspend fun insertAll(links: List<Link>): List<Link> =
        Links
            .batchInsert(links) { fromDomainForInsert(it) }
            .map { it.toLinkDomain() }

    override suspend fun findById(linkId: Long): Link? =
        Links
            .selectAll()
            .where { Links.id eq linkId }
            .singleOrNull()
            ?.toLinkDomain()

    override suspend fun existsReadableByIdAndUserId(
        linkId: Long,
        userId: Long,
    ): Boolean =
        !accessibleLinks(userId)
            .select(Links.id)
            .where { (Links.id eq linkId) and readableBy(userId) }
            .empty()

    override suspend fun clearFolderVisibility(folderId: Long) {
        Links.update(where = { Links.folderId eq folderId }) {
            it[turnsPublicAt] = null
        }
    }

    override suspend fun updateVisibility(
        linkId: Long,
        turnsPublicAt: Instant?,
    ): Instant? =
        Links
            .updateReturning(where = { Links.id eq linkId }) {
                it[Links.turnsPublicAt] = turnsPublicAt?.toJavaInstant()
                it.refreshUpdatedAt()
            }.single()[Links.turnsPublicAt]
            ?.toKotlinInstant()

    override suspend fun findByIdForUpdate(linkId: Long): Link? =
        Links
            .selectAll()
            .where { Links.id eq linkId }
            .forUpdate()
            .singleOrNull()
            ?.toLinkDomain()

    override suspend fun findByIdForShare(linkId: Long): Link? =
        Links
            .selectAll()
            .where { Links.id eq linkId }
            .forUpdate(ForUpdateOption.PostgreSQL.ForShare)
            .singleOrNull()
            ?.toLinkDomain()

    override suspend fun findAllByFolderIdForUpdate(folderId: Long): List<Link> =
        Links
            .selectAll()
            .where { Links.folderId eq folderId }
            .orderBy(Links.id to SortOrder.ASC)
            .forUpdate()
            .map { it.toLinkDomain() }

    override suspend fun findAllByIdsForUpdate(linkIds: List<Long>): List<Link> =
        Links
            .selectAll()
            .where {
                Links.id inList
                    linkIds
                        .distinct()
                        .sorted()
            }.orderBy(Links.id to SortOrder.ASC)
            .forUpdate()
            .map { it.toLinkDomain() }

    override suspend fun assignFolderByIds(
        linkIds: List<Long>,
        folderId: Long?,
        now: Instant,
        preservePublication: Boolean,
    ) {
        if (linkIds.isEmpty()) return
        Links.update(where = { Links.id inList linkIds }) {
            it[Links.folderId] = folderId
            if (!preservePublication) it[Links.turnsPublicAt] = null
            it[Links.updatedAt] = now.toJavaInstant()
        }
    }

    override suspend fun findAllByIds(linkIds: List<Long>): List<Link> =
        Links
            .selectAll()
            .where { Links.id inList linkIds }
            .orderBy(Links.id to SortOrder.ASC)
            .map { it.toLinkDomain() }

    override suspend fun findAllByFolderIds(folderIds: List<Long>): List<Link> =
        Links
            .selectAll()
            .where { Links.folderId inList folderIds }
            .orderBy(Links.id to SortOrder.ASC)
            .map { it.toLinkDomain() }

    override suspend fun findAllUrlsByOwnerId(ownerId: Long): List<String> =
        Links
            .select(Links.url)
            .where { Links.ownerId eq ownerId }
            .map { it[Links.url] }

    override suspend fun findDetailById(
        linkId: Long,
        loginId: Long,
    ): LinkDetailQuery? {
        val lastAiJobs = lastAiJobs()
        val joined =
            Links
                .join(
                    otherTable = Folders,
                    joinType = JoinType.LEFT,
                    additionalConstraint = { Links.folderId eq Folders.id },
                ).join(
                    otherTable = FolderMembers,
                    joinType = JoinType.LEFT,
                    additionalConstraint = {
                        (Folders.id eq FolderMembers.folderId) and
                            (FolderMembers.userId eq loginId)
                    },
                ).join(
                    otherTable = lastAiJobs,
                    joinType = JoinType.LEFT,
                    additionalConstraint = { Links.lastAiJobId eq lastAiJobs[AiJobs.id] },
                ).join(
                    otherTable = UserProviders,
                    joinType = JoinType.LEFT,
                    additionalConstraint = { lastAiJobs[AiJobs.userProviderId] eq UserProviders.id },
                ).join(
                    otherTable = LinkContents,
                    joinType = JoinType.LEFT,
                    additionalConstraint = { LinkContents.linkId eq Links.id },
                )
        val folderName =
            Folders.name
                .alias("folder_name")
        val folderEmoji =
            Folders.emoji
                .alias("folder_emoji")
        val workModel = lastAiJobs[AvailableModels.model].alias("work_model")
        val failureReason = lastAiJobs[AiJobs.reason]
        val hasContent =
            boolOf(
                LinkContents.id
                    .isNotNull(),
            ).alias("has_content")
        val contentExcerpt =
            Case()
                .When(LinkContents.isCollected(), LinkContents.excerpt)
                .Else(Op.nullOp())
                .alias("content_excerpt")
        val isContentPending = boolOf(LinkContents.isPending()).alias("is_content_pending")

        return joined
            .select(
                Links.id,
                Links.ownerId,
                Links.folderId,
                Folders.turnsPublicAt,
                Links.turnsPublicAt,
                folderName,
                folderEmoji,
                Links.url,
                Links.title,
                Links.thumbnailUrl,
                Links.faviconUrl,
                Links.isVideo,
                Links.summary,
                Links.memo,
                Links.tags,
                Links.sourceType,
                Links.status,
                workModel,
                failureReason,
                UserProviders.providerId,
                Links.createdAt,
                Links.favoriteAt,
                hasContent,
                contentExcerpt,
                isContentPending,
            ).where { (Links.id eq linkId) and readableBy(loginId) }
            .singleOrNull()
            ?.let { row ->
                row.toLinkDetailQuery(
                    folderName = folderName,
                    folderEmoji = folderEmoji,
                    workModel = workModel,
                    failureReason = failureReason,
                    hasContent = hasContent,
                    contentExcerpt = contentExcerpt,
                    isContentPending = isContentPending,
                )
            }
    }

    override suspend fun countReadable(
        userId: Long,
        recentSince: Instant,
        frequentViewSince: Instant,
        minFrequentViewCount: Long,
        forgottenSavedAtOrBefore: Instant,
        forgottenViewedAtOrBefore: Instant,
    ): ReadableLinkCountsQuery {
        val linkCount = countAll()
        val favoriteCount =
            Links.favoriteAt
                .count()
        val isRecent = createdAtSince(recentSince)
        val isFrequent =
            frequentLinks(
                userId = userId,
                frequentViewSince = frequentViewSince,
                minFrequentViewCount = minFrequentViewCount,
            )
        val isForgotten =
            forgottenLinks(
                userId = userId,
                forgottenSavedAtOrBefore = forgottenSavedAtOrBefore,
                forgottenViewedAtOrBefore = forgottenViewedAtOrBefore,
            )
        val recentLinkCount =
            Case()
                .When(isRecent, Links.id)
                .Else(Op.nullOp())
                .count()
        val frequentLinkCount =
            Case()
                .When(isFrequent, Links.id)
                .Else(Op.nullOp())
                .count()
        val forgottenLinkCount =
            wrapAsExpression<Long>(
                Links
                    .select(countAll())
                    .where { isForgotten },
            ).castTo(LongColumnType())
                .alias("forgotten_link_count")
        val failedLinkCount =
            wrapAsExpression<Long>(
                Links
                    .select(countAll())
                    .where { (Links.ownerId eq userId) and (Links.status eq LinkStatus.F) },
            ).castTo(LongColumnType())
                .alias("failed_link_count")

        return accessibleLinks(userId)
            .select(linkCount, favoriteCount, recentLinkCount, frequentLinkCount, forgottenLinkCount, failedLinkCount)
            .where { readableBy(userId) }
            .single()
            .toReadableLinkCountsQuery(
                linkCount = linkCount,
                favoriteCount = favoriteCount,
                recentLinkCount = recentLinkCount,
                frequentLinkCount = frequentLinkCount,
                forgottenLinkCount = forgottenLinkCount,
                failedLinkCount = failedLinkCount,
            )
    }

    override suspend fun search(
        ownerId: Long,
        keyword: SearchKeyword?,
        folderId: Long?,
        isFavorite: Boolean?,
        sort: LinkSort,
        cursor: LinkSearchCursor?,
        size: Int,
        recentSince: Instant?,
        frequentViewSince: Instant,
        minFrequentViewCount: Long,
        forgottenSavedAtOrBefore: Instant,
        forgottenViewedAtOrBefore: Instant,
        viewFilters: LinkViewFiltersQuery,
        isPublic: Boolean?,
        linkId: Long?,
        listFilters: LinkListFiltersQuery,
    ): List<SearchLinksQuery> {
        val viewColumns = viewColumns(userId = ownerId, frequentViewSince = frequentViewSince)
        val accessible =
            accessibleWith(
                ownerId = ownerId,
                folderId = folderId,
                isFavorite = isFavorite,
                isPublic = isPublic,
                linkId = linkId,
                recentSince = recentSince,
                frequentViewSince = frequentViewSince,
                minFrequentViewCount = minFrequentViewCount,
                forgottenSavedAtOrBefore = forgottenSavedAtOrBefore,
                forgottenViewedAtOrBefore = forgottenViewedAtOrBefore,
                viewFilters = viewFilters,
                listFilters = listFilters,
            )
        if (keyword == null) {
            return searchAll(
                ownerId = ownerId,
                accessible = accessible,
                viewColumns = viewColumns,
                sort = sort,
                cursor = cursor,
                size = size,
            )
        }

        val page =
            searchByKeyword(
                ownerId = ownerId,
                keyword = keyword,
                accessible = accessible,
                viewColumns = viewColumns,
                sort = sort,
                cursor = cursor,
                size = size,
            )
        val snippets =
            findSnippets(
                linkIds =
                    page
                        .filter { it.contentMatched }
                        .map { it.id },
                keyword = keyword.value,
            )

        return page.map { row -> row.copy(snippet = snippets[row.id]) }
    }

    override suspend fun update(link: Link): Link =
        Links
            .updateReturning(where = { Links.id eq link.id!! }) {
                it.fromDomain(link)
                it.refreshUpdatedAt()
            }.single()
            .toLinkDomain()

    override suspend fun updateFavorite(
        linkId: Long,
        favoriteAt: Instant?,
    ) {
        Links.update(where = { Links.id eq linkId }) {
            it[Links.favoriteAt] = favoriteAt?.toJavaInstant()
            it.refreshUpdatedAt()
        }
    }

    override suspend fun updateForgottenExclusion(
        linkId: Long,
        forgottenExcludedAt: Instant?,
    ) {
        Links.update(where = { Links.id eq linkId }) {
            it[Links.forgottenExcludedAt] = forgottenExcludedAt?.toJavaInstant()
        }
    }

    override suspend fun updatePatchFields(
        linkId: Long,
        folderId: Long?,
        title: String,
        memo: String?,
        tags: List<String>,
        turnsPublicAt: Instant?,
    ): Link =
        Links
            .updateReturning(where = { Links.id eq linkId }) {
                it[Links.folderId] = folderId
                it[Links.turnsPublicAt] = turnsPublicAt?.toJavaInstant()
                it[Links.title] = title
                it[Links.memo] = memo
                it[Links.tags] = tags
                it[Links.searchText] =
                    searchTextExpression(
                        title = textLiteral(title),
                        url = Links.url,
                        tags = textLiteral(tags.joinToString(" ")),
                        summary = coalesceText(Links.summary),
                        memo = textLiteral(memo.orEmpty()),
                    )
                it.refreshUpdatedAt()
            }.single()
            .toLinkDomain()

    override suspend fun updateAiResult(
        linkId: Long,
        folderId: Long?,
        title: String,
        summary: String?,
        tags: List<String>,
        status: LinkStatus,
        lastAiJobId: Long?,
        clearPublication: Boolean,
    ) {
        Links.update(where = { Links.id eq linkId }) {
            it[Links.folderId] = folderId
            if (clearPublication) it[Links.turnsPublicAt] = null
            it[Links.title] = title
            it[Links.summary] = summary
            it[Links.tags] = tags
            it[Links.status] = status
            it[Links.lastAiJobId] = lastAiJobId
            it[Links.searchText] =
                searchTextExpression(
                    title = textLiteral(title),
                    url = Links.url,
                    tags = textLiteral(tags.joinToString(" ")),
                    summary = textLiteral(summary.orEmpty()),
                    memo = coalesceText(Links.memo),
                )
            it.refreshUpdatedAt()
        }
    }

    override suspend fun updateAiStatus(
        linkId: Long,
        status: LinkStatus,
        lastAiJobId: Long,
    ) {
        Links.update(where = { Links.id eq linkId }) {
            it[Links.status] = status
            it[Links.lastAiJobId] = lastAiJobId
            it.refreshUpdatedAt()
        }
    }

    override suspend fun updateAiFailure(
        linkId: Long,
        title: String,
        status: LinkStatus,
        lastAiJobId: Long,
    ) {
        Links.update(where = { Links.id eq linkId }) {
            it[Links.title] = title
            it[Links.status] = status
            it[Links.lastAiJobId] = lastAiJobId
            it[Links.searchText] =
                searchTextExpression(
                    title = textLiteral(title),
                    url = Links.url,
                    tags = arrayToString(Links.tags, " "),
                    summary = coalesceText(Links.summary),
                    memo = coalesceText(Links.memo),
                )
            it.refreshUpdatedAt()
        }
    }

    override suspend fun updatePreview(link: Link): Boolean =
        Links.update(
            where = {
                (Links.id eq link.id!!) and
                    Links.thumbnailUrl
                        .isNull() and
                    Links.faviconUrl
                        .isNull()
            },
        ) {
            it[Links.thumbnailUrl] = link.thumbnailUrl
            it[Links.faviconUrl] = link.faviconUrl
            it[Links.isVideo] = link.isVideo
        } == 1

    override suspend fun detachFolder(folderId: Long) {
        Links.update(where = { Links.folderId eq folderId }) {
            it[Links.folderId] = null
            it[Links.turnsPublicAt] = null
            it.refreshUpdatedAt()
        }
    }

    override suspend fun detachFolders(folderIds: List<Long>) {
        Links.update(where = { Links.folderId inList folderIds }) {
            it[Links.folderId] = null
            it[Links.turnsPublicAt] = null
            it.refreshUpdatedAt()
        }
    }

    override suspend fun deleteAllByFolderId(folderId: Long) {
        Links.deleteWhere { Links.folderId eq folderId }
    }

    override suspend fun deleteById(linkId: Long) {
        Links.deleteWhere { id eq linkId }
    }

    override suspend fun deleteAllByIds(linkIds: List<Long>) {
        Links.deleteWhere { id inList linkIds }
    }

    private fun searchAll(
        ownerId: Long,
        accessible: Op<Boolean>,
        viewColumns: ViewColumns,
        sort: LinkSort,
        cursor: LinkSearchCursor?,
        size: Int,
    ): List<SearchLinksQuery> {
        val columns = SearchColumns.withoutKeyword()

        return selectPage(
            joined =
                accessibleLinks(ownerId)
                    .joinCollectedContent(),
            columns = columns,
            viewColumns = viewColumns,
            condition = accessible,
            sortKeys =
                sortKeys(
                    sort = sort,
                    columns = columns,
                    hasKeyword = false,
                    viewColumns = viewColumns,
                ),
            cursor = cursor,
            size = size,
        )
    }

    private fun searchByKeyword(
        ownerId: Long,
        keyword: SearchKeyword,
        accessible: Op<Boolean>,
        viewColumns: ViewColumns,
        sort: LinkSort,
        cursor: LinkSearchCursor?,
        size: Int,
    ): List<SearchLinksQuery> {
        val pattern = likeQuery(keyword.value)
        val candidateLinkId =
            Links.id
                .alias("link_id")
        val candidateMetaHit = booleanLiteral(true).alias("meta_hit")
        val candidateContentHit = booleanLiteral(false).alias("content_hit")
        val metadataCandidates =
            accessibleLinks(ownerId)
                .select(candidateLinkId, candidateMetaHit, candidateContentHit)
                .where {
                    accessible and
                        (lowerText(Links.searchText) like pattern) and
                        METADATA_FIELDS
                            .map { matches(it, pattern) }
                            .reduce { left, right -> left or right }
                }
        val candidates =
            if (keyword.includesBody) {
                metadataCandidates.unionAll(
                    contentCandidates(ownerId = ownerId, accessible = accessible, pattern = pattern),
                )
            } else {
                metadataCandidates
            }.alias("candidates")
        val hitLinkId = candidates[candidateLinkId].alias("link_id")
        val hitIsMetadataMatched = boolOr(candidates[candidateMetaHit]).alias("is_meta")
        val hitContentMatched = boolOr(candidates[candidateContentHit]).alias("content_matched")
        val hits =
            candidates
                .select(hitLinkId, hitIsMetadataMatched, hitContentMatched)
                .groupBy(candidates[candidateLinkId])
                .alias("hits")
        val joined =
            hits
                .join(
                    otherTable = Links,
                    joinType = JoinType.INNER,
                    onColumn = hits[hitLinkId],
                    otherColumn = Links.id,
                ).join(
                    otherTable = Folders,
                    joinType = JoinType.LEFT,
                    additionalConstraint = { Links.folderId eq Folders.id },
                ).joinCollectedContent()
        val contentMatched = hits[hitContentMatched]
        val columns =
            SearchColumns.withKeyword(
                keyword = keyword.value,
                pattern = pattern,
                isMetadataMatched = hits[hitIsMetadataMatched],
                contentMatched = contentMatched,
                contentScore =
                    if (sort.orderKey == LinkOrderKey.SIMILARITY && keyword.includesBody) {
                        Case()
                            .When(contentMatched, similarity(LinkContents.contentText, keyword.value))
                            .Else(doubleLiteral(0.0))
                    } else {
                        doubleLiteral(0.0)
                    },
            )

        return selectPage(
            joined = joined,
            columns = columns,
            viewColumns = viewColumns,
            condition = Op.TRUE,
            sortKeys =
                sortKeys(
                    sort = sort,
                    columns = columns,
                    hasKeyword = true,
                    viewColumns = viewColumns,
                ),
            cursor = cursor,
            size = size,
        )
    }

    private fun contentCandidates(
        ownerId: Long,
        accessible: Op<Boolean>,
        pattern: ExpressionWithColumnType<String>,
    ): Query =
        LinkContents
            .join(
                otherTable = Links,
                joinType = JoinType.INNER,
                onColumn = LinkContents.linkId,
                otherColumn = Links.id,
            ).join(
                otherTable = Folders,
                joinType = JoinType.LEFT,
                additionalConstraint = { Links.folderId eq Folders.id },
            ).join(
                otherTable = FolderMembers,
                joinType = JoinType.LEFT,
                additionalConstraint = {
                    (Folders.id eq FolderMembers.folderId) and
                        (FolderMembers.userId eq ownerId)
                },
            ).select(
                LinkContents.linkId
                    .alias("link_id"),
                booleanLiteral(false).alias("meta_hit"),
                booleanLiteral(true).alias("content_hit"),
            ).where {
                accessible and
                    LinkContents.isCollected() and
                    (lowerText(LinkContents.contentText) like pattern)
            }

    private fun lastAiJobs(): QueryAlias =
        AiJobs
            .join(
                otherTable = AvailableModels,
                joinType = JoinType.INNER,
                additionalConstraint = {
                    AvailableModels.id eq Coalesce(AiJobs.responseModelId, AiJobs.requestModelId)
                },
            ).select(AiJobs.id, AiJobs.userProviderId, AiJobs.reason, AvailableModels.model)
            .alias("last_ai_jobs")

    private fun selectPage(
        joined: ColumnSet,
        columns: SearchColumns,
        viewColumns: ViewColumns,
        condition: Op<Boolean>,
        sortKeys: List<SortKey>,
        cursor: LinkSearchCursor?,
        size: Int,
    ): List<SearchLinksQuery> {
        val folderName =
            Folders.name
                .alias("folder_name")
        val folderEmoji =
            Folders.emoji
                .alias("folder_emoji")
        val lastAiJobs = lastAiJobs()
        val workModel =
            lastAiJobs[AvailableModels.model]
                .alias("work_model")
        val failureReason = lastAiJobs[AiJobs.reason]

        return joined
            .join(
                otherTable = lastAiJobs,
                joinType = JoinType.LEFT,
                additionalConstraint = { Links.lastAiJobId eq lastAiJobs[AiJobs.id] },
            ).join(
                otherTable = UserProviders,
                joinType = JoinType.LEFT,
                additionalConstraint = { lastAiJobs[AiJobs.userProviderId] eq UserProviders.id },
            ).select(
                listOf(
                    Links.id,
                    Links.folderId,
                    folderName,
                    folderEmoji,
                    workModel,
                    failureReason,
                    UserProviders.providerId,
                    Links.url,
                    Links.title,
                    Links.thumbnailUrl,
                    Links.faviconUrl,
                    Links.isVideo,
                    Links.status,
                    Links.tags,
                    Links.createdAt,
                    Links.favoriteAt,
                    LinkContents.excerpt,
                    Folders.turnsPublicAt,
                    Links.turnsPublicAt,
                    viewColumns.recentViewCountAlias,
                    viewColumns.lastViewedAtAlias,
                ) + columns.aliases,
            ).where {
                condition and (
                    cursor
                        ?.value
                        ?.let { keysetAfter(sortKeys, it) } ?: Op.TRUE
                )
            }.orderBy(
                *sortKeys
                    .map { it.expression to it.sortOrder }
                    .toTypedArray(),
            ).limit(
                (size.toLong() + 1)
                    .coerceAtMost(
                        Int.MAX_VALUE
                            .toLong(),
                    ).toInt(),
            ).map { row ->
                row.toSearchLinksQuery(
                    folderName = folderName,
                    folderEmoji = folderEmoji,
                    workModel = workModel,
                    failureReason = failureReason,
                    columns = columns,
                    viewColumns = viewColumns,
                )
            }
    }

    private fun findSnippets(
        linkIds: List<Long>,
        keyword: String,
    ): Map<Long, LinkSnippetQuery> {
        if (linkIds.isEmpty()) {
            return emptyMap()
        }

        val position = textPosition(lowerText(LinkContents.contentText), keyword)
        val start = greatestInt(position.minus(Snippet.CONTEXT_BEFORE), intLiteral(1))
        val source =
            Substring(
                LinkContents.contentText,
                start,
                intLiteral(Snippet.SOURCE_MAX_CODE_POINTS),
            ).alias("snippet_source")
        val headCut = boolOf(GreaterOp(start, intLiteral(1))).alias("snippet_head_cut")
        val tailCut =
            boolOf(
                LessOp(
                    start.plus(Snippet.SOURCE_MAX_CODE_POINTS - 1),
                    LinkContents.contentText
                        .charLength(),
                ),
            ).alias("snippet_tail_cut")

        return LinkContents
            .select(LinkContents.linkId, LinkContents.contentLength, source, headCut, tailCut)
            .where {
                (LinkContents.linkId inList linkIds) and
                    LinkContents.isCollected() and
                    GreaterOp(position, intLiteral(0))
            }.mapNotNull { row ->
                row[LinkContents.contentLength]?.let { bodyLength ->
                    LinkSnippetQuery(
                        linkId = row[LinkContents.linkId],
                        source = row[source],
                        headCut = row[headCut],
                        tailCut = row[tailCut],
                        bodyLength = bodyLength,
                    )
                }
            }.associateBy { it.linkId }
    }

    private fun accessibleLinks(ownerId: Long): Join =
        Links
            .join(
                otherTable = Folders,
                joinType = JoinType.LEFT,
                additionalConstraint = { Links.folderId eq Folders.id },
            ).join(
                otherTable = FolderMembers,
                joinType = JoinType.LEFT,
                additionalConstraint = {
                    (Folders.id eq FolderMembers.folderId) and
                        (FolderMembers.userId eq ownerId)
                },
            )

    private fun readableBy(userId: Long): Op<Boolean> =
        (Links.ownerId eq userId) or (
            (FolderMembers.userId eq userId) and
                Folders.sharedAt
                    .isNotNull()
        )

    private fun accessibleWith(
        ownerId: Long,
        folderId: Long?,
        isFavorite: Boolean?,
        isPublic: Boolean?,
        linkId: Long?,
        recentSince: Instant?,
        frequentViewSince: Instant,
        minFrequentViewCount: Long,
        forgottenSavedAtOrBefore: Instant,
        forgottenViewedAtOrBefore: Instant,
        viewFilters: LinkViewFiltersQuery,
        listFilters: LinkListFiltersQuery,
    ): Op<Boolean> =
        listOfNotNull(
            readableBy(ownerId),
            folderId?.let { requestedFolderId ->
                when (requestedFolderId) {
                    0L -> {
                        Links.folderId
                            .isNull()
                    }

                    else -> {
                        Links.folderId eq requestedFolderId
                    }
                }
            },
            linkId?.let { Links.id eq it },
            recentSince?.let { createdAtSince(it) },
            listFilters.status
                ?.let { Links.status eq it },
            listFilters.isOwner
                ?.let { ownerMatches(viewerId = ownerId, isOwner = it) },
            viewFilters.isFrequent?.let { matches ->
                val frequent =
                    frequentLinks(
                        userId = ownerId,
                        frequentViewSince = frequentViewSince,
                        minFrequentViewCount = minFrequentViewCount,
                    )
                if (matches) frequent else not(frequent)
            },
            viewFilters.isForgotten?.let { matches ->
                val forgotten =
                    forgottenLinks(
                        userId = ownerId,
                        forgottenSavedAtOrBefore = forgottenSavedAtOrBefore,
                        forgottenViewedAtOrBefore = forgottenViewedAtOrBefore,
                    )
                if (matches) forgotten else not(forgotten)
            },
            isPublic?.let { published ->
                if (published) {
                    Folders.turnsPublicAt
                        .isNotNull() and
                        Links.turnsPublicAt
                            .isNotNull()
                } else {
                    Folders.turnsPublicAt
                        .isNull() or
                        Links.turnsPublicAt
                            .isNull()
                }
            },
            isFavorite?.let { favorite ->
                when (favorite) {
                    true -> {
                        Links.favoriteAt
                            .isNotNull()
                    }

                    false -> {
                        Links.favoriteAt
                            .isNull()
                    }
                }
            },
        ).reduce { left, right -> left and right }

    private fun ownerMatches(
        viewerId: Long?,
        isOwner: Boolean,
    ): Op<Boolean> {
        val ownedByViewer = viewerId?.let { Links.ownerId eq it } ?: Op.FALSE
        return if (isOwner) ownedByViewer else not(ownedByViewer)
    }

    private fun createdAtSince(since: Instant): Op<Boolean> = Links.createdAt greaterEq since.toJavaInstant()

    private fun frequentLinks(
        userId: Long,
        frequentViewSince: Instant,
        minFrequentViewCount: Long,
    ): Op<Boolean> =
        Links.id inSubQuery
            LinkViews
                .select(LinkViews.linkId)
                .where { recentViews(userId = userId, since = frequentViewSince) }
                .groupBy(LinkViews.linkId)
                .having {
                    LinkViews.linkId
                        .count() greaterEq minFrequentViewCount
                }

    private fun forgottenLinks(
        userId: Long,
        forgottenSavedAtOrBefore: Instant,
        forgottenViewedAtOrBefore: Instant,
    ): Op<Boolean> =
        (Links.ownerId eq userId) and
            (Links.createdAt lessEq forgottenSavedAtOrBefore.toJavaInstant()) and
            Links.forgottenExcludedAt
                .isNull() and
            notExists(
                LinkViews
                    .select(LinkViews.linkId)
                    .where {
                        (LinkViews.userId eq userId) and
                            (LinkViews.viewedAt greater forgottenViewedAtOrBefore.toJavaInstant()) and
                            (LinkViews.linkId eq Links.id)
                    },
            )

    private fun recentViews(
        userId: Long,
        since: Instant,
    ): Op<Boolean> = (LinkViews.userId eq userId) and (LinkViews.viewedAt greaterEq since.toJavaInstant())

    private fun viewColumns(
        userId: Long,
        frequentViewSince: Instant,
    ): ViewColumns {
        val recentViewCount =
            LinkViews
                .select(countAll())
                .where { recentViews(userId = userId, since = frequentViewSince) and (LinkViews.linkId eq Links.id) }
        val lastViewedAt =
            LinkViews
                .select(LinkViews.viewedAt)
                .where { (LinkViews.linkId eq Links.id) and (LinkViews.userId eq userId) }
                .orderBy(LinkViews.viewedAt, SortOrder.DESC)
                .limit(1)

        return ViewColumns(
            recentViewCount = wrapAsExpression<Int>(recentViewCount).castTo(IntegerColumnType()),
            lastViewedAt = wrapAsExpression<JavaInstant>(lastViewedAt).castTo(LinkViews.viewedAt.columnType),
        )
    }

    private fun Join.joinCollectedContent(): Join =
        join(
            otherTable = LinkContents,
            joinType = JoinType.LEFT,
            additionalConstraint = {
                (LinkContents.linkId eq Links.id) and
                    LinkContents.isCollected()
            },
        )

    private fun sortKeys(
        sort: LinkSort,
        columns: SearchColumns,
        hasKeyword: Boolean,
        viewColumns: ViewColumns? = null,
    ): List<SortKey> {
        val metadataKey =
            SortKey(boolToInt(columns.isMetadataMatched), SortOrder.DESC) {
                intLiteral(
                    if (it.isMetadataMatched ==
                        true
                    ) {
                        1
                    } else {
                        0
                    },
                )
            }
        val sortOrder =
            sort.direction
                .sortOrder()
        val orderKeys =
            when (sort.orderKey) {
                LinkOrderKey.CREATED_AT -> {
                    createdAtSortKeys(sortOrder)
                }

                LinkOrderKey.TITLE -> {
                    listOf(
                        SortKey(
                            SortCollated(Links.title),
                            sortOrder,
                        ) { QueryParameter(it.title ?: "", Links.title.columnType) },
                        SortKey(Links.id, sortOrder) { longLiteral(it.id!!) },
                    )
                }

                LinkOrderKey.SIMILARITY -> {
                    listOfNotNull(
                        SortKey(columns.score, SortOrder.DESC) { doubleLiteral(it.score ?: Double.MIN_VALUE) },
                        SortKey(
                            columns.titleScore,
                            SortOrder.DESC,
                        ) { doubleLiteral(it.titleScore ?: Double.MAX_VALUE) },
                        SortKey(columns.urlScore, SortOrder.DESC) { doubleLiteral(it.urlScore ?: Double.MAX_VALUE) },
                        SortKey(columns.tagsScore, SortOrder.DESC) { doubleLiteral(it.tagsScore ?: Double.MAX_VALUE) },
                        SortKey(columns.summaryScore, SortOrder.DESC) {
                            doubleLiteral(it.summaryScore ?: Double.MAX_VALUE)
                        },
                        SortKey(columns.memoScore, SortOrder.DESC) { doubleLiteral(it.memoScore ?: Double.MAX_VALUE) },
                        if (hasKeyword) {
                            SortKey(columns.contentScore, SortOrder.DESC) {
                                doubleLiteral(it.contentScore ?: Double.MAX_VALUE)
                            }
                        } else {
                            null
                        },
                        SortKey(Links.id, SortOrder.DESC) { longLiteral(it.id ?: Long.MAX_VALUE) },
                    )
                }

                LinkOrderKey.RECENT_VIEW_COUNT -> {
                    return listOf(
                        SortKey(viewColumns!!.recentViewCount, sortOrder) { intLiteral(it.recentViewCount!!) },
                        SortKey(Links.id, sortOrder) { longLiteral(it.id!!) },
                    )
                }

                LinkOrderKey.LAST_VIEWED_AT -> {
                    return listOf(
                        SortKey(viewColumns!!.lastActivityAt, sortOrder) {
                            QueryParameter(
                                it.lastViewedAt!!
                                    .toJavaInstant(),
                                Links.createdAt.columnType,
                            )
                        },
                        SortKey(Links.id, sortOrder) { longLiteral(it.id!!) },
                    )
                }
            }

        return if (hasKeyword) listOf(metadataKey) + orderKeys else orderKeys
    }

    private fun createdAtSortKeys(sortOrder: SortOrder): List<SortKey> =
        listOf(
            SortKey(
                Links.createdAt,
                sortOrder,
            ) {
                QueryParameter(
                    it.createdAt!!
                        .toJavaInstant(),
                    Links.createdAt.columnType,
                )
            },
            SortKey(Links.id, sortOrder) { longLiteral(it.id!!) },
        )

    private fun SortDirection.sortOrder(): SortOrder =
        when (this) {
            SortDirection.ASC -> SortOrder.ASC
            SortDirection.DESC -> SortOrder.DESC
        }

    private fun keysetAfter(
        keys: List<SortKey>,
        cursorValue: LinkSearchCursorValue,
    ): Op<Boolean> =
        keys.dropLast(1).foldRight(
            keys
                .last()
                .beyond(cursorValue),
        ) { key, rest ->
            key.beyond(cursorValue) or (EqOp(key.expression, key.cursorValueOf(cursorValue)) and rest)
        }

    private class SortKey(
        val expression: Expression<*>,
        val sortOrder: SortOrder,
        val cursorValueOf: (LinkSearchCursorValue) -> Expression<*>,
    ) {
        fun beyond(cursorValue: LinkSearchCursorValue): Op<Boolean> =
            when (sortOrder) {
                SortOrder.DESC -> LessOp(expression, cursorValueOf(cursorValue))
                else -> GreaterOp(expression, cursorValueOf(cursorValue))
            }
    }

    private class ViewColumns(
        val recentViewCount: ExpressionWithColumnType<Int>,
        lastViewedAt: ExpressionWithColumnType<JavaInstant?>,
    ) {
        val recentViewCountAlias = recentViewCount.alias("recent_view_count")
        val lastViewedAtAlias = lastViewedAt.alias("last_viewed_at")
        val lastActivityAt = Coalesce(lastViewedAt, Links.createdAt)
    }

    private class SearchColumns(
        isMetadataMatched: ExpressionWithColumnType<Boolean>,
        contentMatched: ExpressionWithColumnType<Boolean>,
        titleMatched: ExpressionWithColumnType<Boolean>,
        urlMatched: ExpressionWithColumnType<Boolean>,
        tagsMatched: ExpressionWithColumnType<Boolean>,
        summaryMatched: ExpressionWithColumnType<Boolean>,
        memoMatched: ExpressionWithColumnType<Boolean>,
        val titleScore: ExpressionWithColumnType<Double>,
        val urlScore: ExpressionWithColumnType<Double>,
        val tagsScore: ExpressionWithColumnType<Double>,
        val summaryScore: ExpressionWithColumnType<Double>,
        val memoScore: ExpressionWithColumnType<Double>,
        val contentScore: ExpressionWithColumnType<Double>,
    ) {
        val isMetadataMatched: Expression<Boolean> = isMetadataMatched
        val score: ExpressionWithColumnType<Double> =
            titleScore.times(doubleLiteral(5.0)) +
                urlScore.times(doubleLiteral(3.0)) +
                tagsScore.times(doubleLiteral(2.0)) +
                summaryScore.times(doubleLiteral(1.0)) +
                memoScore.times(doubleLiteral(0.5)) +
                contentScore.times(doubleLiteral(0.3))

        val isMetadataMatchedAlias = isMetadataMatched.alias("is_metadata_matched")
        val contentMatchedAlias = contentMatched.alias("is_content_matched")
        val titleMatchedAlias = titleMatched.alias("title_matched")
        val urlMatchedAlias = urlMatched.alias("url_matched")
        val tagsMatchedAlias = tagsMatched.alias("tags_matched")
        val summaryMatchedAlias = summaryMatched.alias("summary_matched")
        val memoMatchedAlias = memoMatched.alias("memo_matched")
        val scoreAlias = score.alias("score")
        val titleScoreAlias = titleScore.alias("title_score")
        val urlScoreAlias = urlScore.alias("url_score")
        val tagsScoreAlias = tagsScore.alias("tags_score")
        val summaryScoreAlias = summaryScore.alias("summary_score")
        val memoScoreAlias = memoScore.alias("memo_score")
        val contentScoreAlias = contentScore.alias("content_score")

        val aliases: List<Expression<*>> =
            listOf(
                isMetadataMatchedAlias,
                contentMatchedAlias,
                titleMatchedAlias,
                urlMatchedAlias,
                tagsMatchedAlias,
                summaryMatchedAlias,
                memoMatchedAlias,
                scoreAlias,
                titleScoreAlias,
                urlScoreAlias,
                tagsScoreAlias,
                summaryScoreAlias,
                memoScoreAlias,
                contentScoreAlias,
            )

        companion object {
            fun withoutKeyword(): SearchColumns =
                SearchColumns(
                    isMetadataMatched = booleanLiteral(false),
                    contentMatched = booleanLiteral(false),
                    titleMatched = booleanLiteral(false),
                    urlMatched = booleanLiteral(false),
                    tagsMatched = booleanLiteral(false),
                    summaryMatched = booleanLiteral(false),
                    memoMatched = booleanLiteral(false),
                    titleScore = doubleLiteral(0.0),
                    urlScore = doubleLiteral(0.0),
                    tagsScore = doubleLiteral(0.0),
                    summaryScore = doubleLiteral(0.0),
                    memoScore = doubleLiteral(0.0),
                    contentScore = doubleLiteral(0.0),
                )

            fun withKeyword(
                keyword: String,
                pattern: ExpressionWithColumnType<String>,
                isMetadataMatched: ExpressionWithColumnType<Boolean>,
                contentMatched: ExpressionWithColumnType<Boolean>,
                contentScore: ExpressionWithColumnType<Double>,
            ): SearchColumns =
                SearchColumns(
                    isMetadataMatched = isMetadataMatched,
                    contentMatched = contentMatched,
                    titleMatched = boolOf(matches(Links.title, pattern)),
                    urlMatched = boolOf(matches(Links.url, pattern)),
                    tagsMatched = boolOf(matches(TAGS_TEXT, pattern)),
                    summaryMatched = boolOf(matches(SUMMARY_TEXT, pattern)),
                    memoMatched = boolOf(matches(MEMO_TEXT, pattern)),
                    titleScore = similarity(Links.title, keyword),
                    urlScore = similarity(Links.url, keyword),
                    tagsScore = similarity(TAGS_TEXT, keyword),
                    summaryScore = similarity(SUMMARY_TEXT, keyword),
                    memoScore = similarity(MEMO_TEXT, keyword),
                    contentScore = contentScore,
                )
        }
    }

    private fun ResultRow.toSearchLinksQuery(
        folderName: Expression<String>,
        folderEmoji: Expression<String?>,
        workModel: Expression<String>,
        failureReason: Expression<AiFailureReason?>,
        columns: SearchColumns,
        viewColumns: ViewColumns,
    ): SearchLinksQuery =
        SearchLinksQuery(
            id = this[Links.id],
            folderId = this[Links.folderId],
            folderName = this[folderName],
            folderEmoji = this[folderEmoji],
            workModel = this[workModel],
            aiFailureReason = this[failureReason],
            aiFailureProviderId = this.getOrNull(UserProviders.providerId),
            url = this[Links.url],
            title = this[Links.title],
            thumbnailUrl = this[Links.thumbnailUrl],
            faviconUrl = this[Links.faviconUrl],
            isVideo = this[Links.isVideo],
            status = this[Links.status],
            tags = this[Links.tags],
            createdAt = this[Links.createdAt].toKotlinInstant(),
            recentViewCount = this[viewColumns.recentViewCountAlias],
            lastViewedAt = this[viewColumns.lastViewedAtAlias]?.toKotlinInstant(),
            favoriteAt = this[Links.favoriteAt]?.toKotlinInstant(),
            turnsPublicAt = effectivePublicationAt(),
            score = this[columns.scoreAlias],
            titleScore = this[columns.titleScoreAlias],
            urlScore = this[columns.urlScoreAlias],
            tagsScore = this[columns.tagsScoreAlias],
            summaryScore = this[columns.summaryScoreAlias],
            memoScore = this[columns.memoScoreAlias],
            contentExcerpt = this[LinkContents.excerpt],
            isMetadataMatched = this[columns.isMetadataMatchedAlias],
            titleMatched = this[columns.titleMatchedAlias],
            urlMatched = this[columns.urlMatchedAlias],
            tagsMatched = this[columns.tagsMatchedAlias],
            summaryMatched = this[columns.summaryMatchedAlias],
            memoMatched = this[columns.memoMatchedAlias],
            contentMatched = this[columns.contentMatchedAlias],
            contentScore = this[columns.contentScoreAlias],
            snippet = null,
        )

    private fun ResultRow.toLinkDetailQuery(
        folderName: Expression<String>,
        folderEmoji: Expression<String?>,
        workModel: Expression<String>,
        failureReason: Expression<AiFailureReason?>,
        hasContent: Expression<Boolean>,
        contentExcerpt: Expression<String?>,
        isContentPending: Expression<Boolean>,
    ): LinkDetailQuery =
        LinkDetailQuery(
            id = this[Links.id],
            ownerId = this[Links.ownerId],
            folderId = this[Links.folderId],
            folderName = this[folderName],
            folderEmoji = this[folderEmoji],
            url = this[Links.url],
            title = this[Links.title],
            thumbnailUrl = this[Links.thumbnailUrl],
            faviconUrl = this[Links.faviconUrl],
            isVideo = this[Links.isVideo],
            summary = this[Links.summary],
            memo = this[Links.memo],
            tags = this[Links.tags],
            sourceType = this[Links.sourceType],
            status = this[Links.status],
            workModel = this[workModel],
            aiFailureReason = this[failureReason],
            aiFailureProviderId = this.getOrNull(UserProviders.providerId),
            createdAt = this[Links.createdAt].toKotlinInstant(),
            favoriteAt = this[Links.favoriteAt]?.toKotlinInstant(),
            hasContent = this[hasContent],
            contentExcerpt = this[contentExcerpt],
            isContentPending = this[isContentPending],
            turnsPublicAt = effectivePublicationAt(),
        )

    private fun ResultRow.effectivePublicationAt(): Instant? =
        this[Links.turnsPublicAt]
            ?.takeIf { this.getOrNull(Folders.turnsPublicAt) != null }
            ?.toKotlinInstant()
}

private val TAGS_TEXT = arrayToString(Links.tags, " ")
private val SUMMARY_TEXT = coalesceText(Links.summary)
private val MEMO_TEXT = coalesceText(Links.memo)

private val METADATA_FIELDS: List<Expression<*>> = listOf(Links.title, Links.url, TAGS_TEXT, SUMMARY_TEXT, MEMO_TEXT)

private fun similarity(
    field: Expression<*>,
    keyword: String,
): ExpressionWithColumnType<Double> = bigmSimilarity(lowerText(field), keyword).castTo(DoubleColumnType())

private fun matches(
    field: Expression<*>,
    pattern: ExpressionWithColumnType<String>,
): Op<Boolean> = lowerText(field) like pattern
