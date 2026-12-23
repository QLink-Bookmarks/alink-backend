@file:Suppress("ktlint:standard:filename")

package com.arcalinki.link.dto

import com.arcalinki.ai.domain.AiFailureReason
import com.arcalinki.common.search.SortCursor
import com.arcalinki.link.domain.LinkOrderKey
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.SourceType
import com.arcalinki.link.repository.table.Links
import com.arcalinki.linkcontent.repository.table.LinkContents
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ResultRow
import java.math.BigDecimal
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

data class LinkChangeAggregateQuery(
    val part: Int,
    val rowCount: Long,
    val idSum: BigDecimal,
    val updatedAtSum: BigDecimal,
)

data class ReadableLinkCountsQuery(
    val linkCount: Int,
    val favoriteCount: Int,
    val recentLinkCount: Int,
    val frequentLinkCount: Int,
    val forgottenLinkCount: Int,
    val failedLinkCount: Int,
)

fun ResultRow.toReadableLinkCountsQuery(
    linkCount: Expression<Long>,
    favoriteCount: Expression<Long>,
    recentLinkCount: Expression<Long>,
    frequentLinkCount: Expression<Long>,
    forgottenLinkCount: Expression<Long>,
    failedLinkCount: Expression<Long>,
): ReadableLinkCountsQuery =
    ReadableLinkCountsQuery(
        linkCount = this[linkCount].toInt(),
        favoriteCount = this[favoriteCount].toInt(),
        recentLinkCount = this[recentLinkCount].toInt(),
        frequentLinkCount = this[frequentLinkCount].toInt(),
        forgottenLinkCount = this[forgottenLinkCount].toInt(),
        failedLinkCount = this[failedLinkCount].toInt(),
    )

fun ResultRow.toLinkChangeAggregateQuery(
    part: Expression<Int>,
    rowCount: Expression<Long>,
    idSum: Expression<BigDecimal>,
    updatedAtSum: Expression<BigDecimal>,
): LinkChangeAggregateQuery =
    LinkChangeAggregateQuery(
        part = this[part],
        rowCount = this[rowCount],
        idSum = this[idSum],
        updatedAtSum = this[updatedAtSum],
    )

data class PublicLinkDetailQuery(
    val id: Long,
    val folderId: Long,
    val title: String,
    val url: String,
    val folderName: String,
    val folderEmoji: String?,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val contentExcerpt: String?,
)

data class PublicLinkQuery(
    val id: Long,
    val createdAt: Instant,
    val title: String,
    val url: String,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val contentExcerpt: String?,
)

data class LinkViewFiltersQuery(
    val isFrequent: Boolean?,
    val isForgotten: Boolean?,
)

data class LinkListFiltersQuery(
    val status: LinkStatus? = null,
    val isOwner: Boolean? = null,
)

fun ResultRow.toPublicLinkQuery(): PublicLinkQuery =
    PublicLinkQuery(
        id = this[Links.id],
        createdAt = this[Links.createdAt].toKotlinInstant(),
        title = this[Links.title],
        url = this[Links.url],
        thumbnailUrl = this[Links.thumbnailUrl],
        faviconUrl = this[Links.faviconUrl],
        isVideo = this[Links.isVideo],
        contentExcerpt = this[LinkContents.excerpt],
    )

data class SearchLinksQuery(
    val id: Long,
    val folderId: Long?,
    val folderName: String?,
    val folderEmoji: String?,
    val workModel: String?,
    val aiFailureReason: AiFailureReason?,
    val aiFailureProviderId: Long?,
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val status: LinkStatus,
    val tags: List<String>,
    val createdAt: Instant,
    val recentViewCount: Int,
    val lastViewedAt: Instant?,
    val favoriteAt: Instant?,
    val turnsPublicAt: Instant?,
    val score: Double,
    val titleScore: Double,
    val urlScore: Double,
    val tagsScore: Double,
    val summaryScore: Double,
    val memoScore: Double,
    val contentExcerpt: String?,
    val isMetadataMatched: Boolean,
    val titleMatched: Boolean,
    val urlMatched: Boolean,
    val tagsMatched: Boolean,
    val summaryMatched: Boolean,
    val memoMatched: Boolean,
    val contentMatched: Boolean,
    val contentScore: Double,
    val snippet: LinkSnippetQuery?,
)

data class LinkSnippetQuery(
    val linkId: Long,
    val source: String,
    val headCut: Boolean,
    val tailCut: Boolean,
    val bodyLength: Int,
)

data class LinkDetailQuery(
    val id: Long,
    val ownerId: Long,
    val folderId: Long?,
    val folderName: String?,
    val folderEmoji: String?,
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val faviconUrl: String?,
    val isVideo: Boolean,
    val summary: String?,
    val memo: String?,
    val tags: List<String>,
    val sourceType: SourceType,
    val status: LinkStatus,
    val workModel: String?,
    val aiFailureReason: AiFailureReason?,
    val aiFailureProviderId: Long?,
    val createdAt: Instant,
    val favoriteAt: Instant?,
    val hasContent: Boolean,
    val contentExcerpt: String?,
    val isContentPending: Boolean,
    val turnsPublicAt: Instant?,
)

typealias LinkSearchCursor = SortCursor<LinkOrderKey, LinkSearchCursorValue>

@Serializable
data class LinkSearchCursorValue(
    val id: Long? = null,
    val createdAt: Instant? = null,
    val title: String? = null,
    val score: Double? = null,
    val titleScore: Double? = null,
    val urlScore: Double? = null,
    val tagsScore: Double? = null,
    val summaryScore: Double? = null,
    val memoScore: Double? = null,
    val isMetadataMatched: Boolean? = null,
    val contentScore: Double? = null,
    val recentViewCount: Int? = null,
    val lastViewedAt: Instant? = null,
)
