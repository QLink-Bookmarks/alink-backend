package com.arcalinki.link.repository

import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkSort
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.SearchKeyword
import com.arcalinki.link.dto.LinkChangeAggregateQuery
import com.arcalinki.link.dto.LinkDetailQuery
import com.arcalinki.link.dto.LinkListFiltersQuery
import com.arcalinki.link.dto.LinkSearchCursor
import com.arcalinki.link.dto.LinkViewFiltersQuery
import com.arcalinki.link.dto.PublicLinkDetailQuery
import com.arcalinki.link.dto.PublicLinkQuery
import com.arcalinki.link.dto.ReadableLinkCountsQuery
import com.arcalinki.link.dto.SearchLinksQuery
import kotlin.time.Instant

interface LinkRepository {
    suspend fun clearFolderVisibility(folderId: Long)

    suspend fun updateVisibility(
        linkId: Long,
        turnsPublicAt: Instant?,
    ): Instant?

    suspend fun insert(link: Link): Link

    suspend fun insertAll(links: List<Link>): List<Link>

    suspend fun findById(linkId: Long): Link?

    suspend fun existsReadableByIdAndUserId(
        linkId: Long,
        userId: Long,
    ): Boolean

    suspend fun findByIdForUpdate(linkId: Long): Link?

    suspend fun findByIdForShare(linkId: Long): Link?

    suspend fun findAllByFolderIdForUpdate(folderId: Long): List<Link>

    suspend fun findPublicDetailById(linkId: Long): PublicLinkDetailQuery?

    suspend fun findPublicByFolderId(
        folderId: Long,
        sort: LinkSort,
        cursor: LinkSearchCursor?,
        limit: Int,
        viewerId: Long?,
        listFilters: LinkListFiltersQuery,
    ): List<PublicLinkQuery>

    suspend fun findAllByIdsForUpdate(linkIds: List<Long>): List<Link>

    suspend fun assignFolderByIds(
        linkIds: List<Long>,
        folderId: Long?,
        now: Instant,
        preservePublication: Boolean = false,
    )

    suspend fun findAllByIds(linkIds: List<Long>): List<Link>

    suspend fun findAllByFolderIds(folderIds: List<Long>): List<Link>

    suspend fun findAllUrlsByOwnerId(ownerId: Long): List<String>

    suspend fun findDetailById(
        linkId: Long,
        loginId: Long,
    ): LinkDetailQuery?

    suspend fun findChangeAggregates(userId: Long): List<LinkChangeAggregateQuery>

    suspend fun countReadable(
        userId: Long,
        recentSince: Instant,
        frequentViewSince: Instant,
        minFrequentViewCount: Long,
        forgottenSavedAtOrBefore: Instant,
        forgottenViewedAtOrBefore: Instant,
    ): ReadableLinkCountsQuery

    suspend fun search(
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
        isPublic: Boolean? = null,
        linkId: Long? = null,
        listFilters: LinkListFiltersQuery = LinkListFiltersQuery(),
    ): List<SearchLinksQuery>

    suspend fun update(link: Link): Link

    suspend fun updateFavorite(
        linkId: Long,
        favoriteAt: Instant?,
    )

    suspend fun updateForgottenExclusion(
        linkId: Long,
        forgottenExcludedAt: Instant?,
    )

    suspend fun updatePatchFields(
        linkId: Long,
        folderId: Long?,
        title: String,
        memo: String?,
        tags: List<String>,
        turnsPublicAt: Instant?,
    ): Link

    suspend fun updateAiResult(
        linkId: Long,
        folderId: Long?,
        title: String,
        summary: String?,
        tags: List<String>,
        status: LinkStatus,
        lastAiJobId: Long?,
        clearPublication: Boolean = false,
    )

    suspend fun updateAiStatus(
        linkId: Long,
        status: LinkStatus,
        lastAiJobId: Long,
    )

    suspend fun updateAiFailure(
        linkId: Long,
        title: String,
        status: LinkStatus,
        lastAiJobId: Long,
    )

    suspend fun updatePreview(link: Link): Boolean

    suspend fun detachFolder(folderId: Long)

    suspend fun detachFolders(folderIds: List<Long>)

    suspend fun deleteAllByFolderId(folderId: Long)

    suspend fun deleteById(linkId: Long)

    suspend fun deleteAllByIds(linkIds: List<Long>)
}
