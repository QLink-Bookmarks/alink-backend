package com.arcalinki.link.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.scroll.Base64CursorCodec
import com.arcalinki.common.scroll.DEFAULT_SCROLL_SIZE
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.scroll.ScrollResponse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.service.FolderAccessValidator
import com.arcalinki.link.domain.LinkOrderKey
import com.arcalinki.link.domain.LinkSort
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.LinkTimeWindowPolicy
import com.arcalinki.link.domain.MIN_FREQUENT_VIEW_COUNT
import com.arcalinki.link.domain.MatchedField
import com.arcalinki.link.domain.SearchKeyword
import com.arcalinki.link.domain.Snippet
import com.arcalinki.link.dto.ActionCountsResponse
import com.arcalinki.link.dto.AiFailureResponse
import com.arcalinki.link.dto.GetLinksContentResponse
import com.arcalinki.link.dto.HighlightRange
import com.arcalinki.link.dto.LinkListFiltersQuery
import com.arcalinki.link.dto.LinkSearchCursor
import com.arcalinki.link.dto.LinkSearchCursorValue
import com.arcalinki.link.dto.LinkViewFiltersQuery
import com.arcalinki.link.dto.PublicFolderLinkResponse
import com.arcalinki.link.dto.SearchLinksQuery
import com.arcalinki.link.dto.SnippetResponse
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.user.repository.UserRepository
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetLinksService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
    private val folderAccessValidator: FolderAccessValidator,
) {
    suspend fun getMemberLinksOrNull(
        viewerId: Long,
        query: String?,
        folderId: Long?,
        isFavorite: Boolean?,
        orderKey: String?,
        order: String?,
        scrollRequest: ScrollRequest,
        isPublic: Boolean? = null,
        isRecent: Boolean? = null,
        isFrequent: Boolean? = null,
        isForgotten: Boolean? = null,
        status: String? = null,
        isOwner: Boolean? = null,
        includeActions: Boolean = true,
    ): ScrollResponse<GetLinksContentResponse>? =
        tx.required {
            val linkStatus =
                status?.let {
                    LinkStatus.from(it)
                        ?: throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
                }
            val listFilters = LinkListFiltersQuery(status = linkStatus, isOwner = isOwner)
            val folder =
                folderId
                    ?.takeUnless { it == 0L }
                    ?.let { folderAccessValidator.lockForRead(it) }
            if (folder == null || folderAccessValidator.canReadAsMember(folder, viewerId)) {
                readMemberLinks(
                    loginId = viewerId,
                    query = query,
                    folderId = folderId,
                    isFavorite = isFavorite,
                    orderKey = orderKey,
                    order = order,
                    scrollRequest = scrollRequest,
                    isPublic = isPublic,
                    isRecent = isRecent,
                    isFrequent = isFrequent,
                    isForgotten = isForgotten,
                    listFilters = listFilters,
                    includeActions = includeActions,
                )
            } else {
                null
            }
        }

    suspend fun getPublicLinks(
        folderId: Long,
        query: String?,
        isFavorite: Boolean?,
        orderKey: String?,
        order: String?,
        scrollRequest: ScrollRequest,
        isPublic: Boolean? = null,
        isRecent: Boolean? = null,
        isFrequent: Boolean? = null,
        isForgotten: Boolean? = null,
        status: String? = null,
        isOwner: Boolean? = null,
        viewerId: Long? = null,
    ): ScrollResponse<PublicFolderLinkResponse> =
        tx.required {
            val linkStatus =
                status?.let {
                    LinkStatus.from(it)
                        ?: throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
                }
            val listFilters = LinkListFiltersQuery(status = linkStatus, isOwner = isOwner)
            folderAccessValidator
                .lockForRead(folderId)
                .isPublished
                .requireTrue(ErrorCode.FOLDER_NOT_FOUND)
            (query == null && isFavorite == null && isRecent != true && isFrequent == null && isForgotten == null)
                .requireTrue(ErrorCode.COMMON_INVALID_FILTER)
            readPublicLinks(
                folderId = folderId,
                viewerId = viewerId,
                orderKey = orderKey,
                order = order,
                scrollRequest = scrollRequest,
                isPublic = isPublic,
                listFilters = listFilters,
            )
        }

    private suspend fun readPublicLinks(
        folderId: Long,
        viewerId: Long?,
        orderKey: String?,
        order: String?,
        scrollRequest: ScrollRequest,
        isPublic: Boolean?,
        listFilters: LinkListFiltersQuery,
    ): ScrollResponse<PublicFolderLinkResponse> {
        val size = scrollRequest.size
        (size > 0).requireTrue(ErrorCode.COMMON_BAD_REQUEST)
        val sort = LinkSort.forPublicFolder(orderKey = orderKey, order = order)
        val cursor =
            scrollRequest.cursor?.let {
                val decoded = decodeCursor(encoded = it, sort = sort, hasKeyword = false)
                if (sort.orderKey == LinkOrderKey.CREATED_AT) {
                    decoded.value.createdAt ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
                }
                decoded
            }
        val rows =
            if (isPublic == false) {
                emptyList()
            } else {
                linkRepository.findPublicByFolderId(
                    folderId = folderId,
                    viewerId = viewerId,
                    listFilters = listFilters,
                    sort = sort,
                    cursor = cursor,
                    limit =
                        (size.toLong() + 1)
                            .coerceAtMost(
                                Int.MAX_VALUE
                                    .toLong(),
                            ).toInt(),
                )
            }
        val hasNext = rows.size > size
        val page = rows.take(size)
        val nextCursor =
            if (hasNext) {
                val last = page.last()
                Base64CursorCodec.encode(
                    LinkSearchCursor(
                        orderKey = sort.orderKey,
                        direction = sort.direction,
                        value =
                            LinkSearchCursorValue(
                                id = last.id,
                                createdAt =
                                    last.createdAt
                                        .takeIf { sort.orderKey == LinkOrderKey.CREATED_AT },
                                title =
                                    last.title
                                        .takeIf { sort.orderKey == LinkOrderKey.TITLE },
                            ),
                    ),
                )
            } else {
                null
            }

        return ScrollResponse(
            isEmpty = page.isEmpty(),
            contents =
                page.map {
                    PublicFolderLinkResponse(
                        id = it.id,
                        title = it.title,
                        url = it.url,
                        thumbnailUrl = it.thumbnailUrl,
                        faviconUrl = it.faviconUrl,
                        isVideo = it.isVideo,
                        contentExcerpt = it.contentExcerpt,
                    )
                },
            nextCursor = nextCursor,
            hasNext = hasNext,
        )
    }

    private suspend fun readMemberLinks(
        loginId: Long,
        query: String?,
        folderId: Long?,
        isFavorite: Boolean?,
        orderKey: String?,
        order: String?,
        scrollRequest: ScrollRequest,
        isPublic: Boolean?,
        isRecent: Boolean?,
        isFrequent: Boolean?,
        isForgotten: Boolean?,
        listFilters: LinkListFiltersQuery,
        includeActions: Boolean,
    ): ScrollResponse<GetLinksContentResponse> {
        userRepository
            .emptyById(loginId)
            .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

        val sort = LinkSort.of(orderKey = orderKey, order = order)
        val keyword =
            SearchKeyword
                .of(query)
                .takeUnless { it.isBlank }
        val now =
            Clock.System
                .now()
                .toJavaInstant()
                .truncatedTo(ChronoUnit.MICROS)
                .toKotlinInstant()
        val policy = LinkTimeWindowPolicy(now)
        val recentSince = policy.recentSince(isRecent)
        val viewFilters = LinkViewFiltersQuery(isFrequent = isFrequent, isForgotten = isForgotten)
        val cursor =
            scrollRequest.cursor?.let { encoded ->
                val decoded = decodeCursor(encoded = encoded, sort = sort, hasKeyword = keyword != null)
                if (sort.orderKey == LinkOrderKey.CREATED_AT && decoded.value.createdAt == null) {
                    val anchor =
                        linkRepository
                            .search(
                                ownerId = loginId,
                                keyword = keyword,
                                folderId = folderId,
                                isFavorite = isFavorite,
                                sort = sort,
                                cursor = null,
                                size = 1,
                                recentSince = recentSince,
                                frequentViewSince = policy.frequentViewSince(),
                                minFrequentViewCount = MIN_FREQUENT_VIEW_COUNT,
                                forgottenSavedAtOrBefore = policy.forgottenSavedAtOrBefore(),
                                forgottenViewedAtOrBefore = policy.forgottenViewedAtOrBefore(),
                                viewFilters = viewFilters,
                                isPublic = isPublic,
                                linkId = decoded.value.id,
                                listFilters = listFilters,
                            ).singleOrNull() ?: throw BusinessException(ErrorCode.COMMON_CURSOR_MALFORMED)
                    decoded.copy(
                        value =
                            decoded.value
                                .copy(createdAt = anchor.createdAt),
                    )
                } else {
                    decoded
                }
            }
        val size =
            scrollRequest.size
                .takeIf { it > 0 } ?: DEFAULT_SCROLL_SIZE
        val queries =
            linkRepository.search(
                ownerId = loginId,
                keyword = keyword,
                folderId = folderId,
                isFavorite = isFavorite,
                sort = sort,
                cursor = cursor,
                size = size,
                recentSince = recentSince,
                frequentViewSince = policy.frequentViewSince(),
                minFrequentViewCount = MIN_FREQUENT_VIEW_COUNT,
                forgottenSavedAtOrBefore = policy.forgottenSavedAtOrBefore(),
                forgottenViewedAtOrBefore = policy.forgottenViewedAtOrBefore(),
                viewFilters = viewFilters,
                isPublic = isPublic,
                listFilters = listFilters,
            )
        val hasNext = queries.size > size
        val contents = queries.take(size)
        val actionsByLinkId =
            if (includeActions) {
                actionRepository
                    .findAllByLinkIds(contents.map { it.id })
                    .groupBy { it.linkId }
            } else {
                emptyMap()
            }

        return ScrollResponse(
            isEmpty = contents.isEmpty(),
            contents =
                contents.map { queryRow ->
                    GetLinksContentResponse(
                        id = queryRow.id,
                        folderId = queryRow.folderId,
                        folderName = queryRow.folderName,
                        folderEmoji = queryRow.folderEmoji,
                        workModel = queryRow.workModel,
                        aiFailure =
                            AiFailureResponse.of(
                                status = queryRow.status,
                                reason = queryRow.aiFailureReason,
                                providerId = queryRow.aiFailureProviderId,
                            ),
                        url = queryRow.url,
                        title = queryRow.title,
                        thumbnailUrl = queryRow.thumbnailUrl,
                        faviconUrl = queryRow.faviconUrl,
                        isVideo = queryRow.isVideo,
                        status = queryRow.status,
                        tags = queryRow.tags,
                        createdAt = queryRow.createdAt,
                        recentViewCount = queryRow.recentViewCount,
                        lastViewedAt = queryRow.lastViewedAt,
                        actionCounts =
                            actionsByLinkId[queryRow.id]
                                .orEmpty()
                                .toCounts(now),
                        isFavorite = queryRow.favoriteAt != null,
                        contentExcerpt = queryRow.contentExcerpt,
                        matchedFields = queryRow.matchedFields(),
                        contentSnippet = keyword?.let { queryRow.toSnippetResponse(it) },
                        isPublic = queryRow.turnsPublicAt != null,
                    )
                },
            nextCursor =
                contents
                    .lastOrNull()
                    ?.takeIf { hasNext }
                    ?.let { encodeCursor(query = it, sort = sort, hasKeyword = keyword != null) },
            hasNext = hasNext,
        )
    }

    private fun decodeCursor(
        encoded: String,
        sort: LinkSort,
        hasKeyword: Boolean,
    ): LinkSearchCursor {
        val decoded = Base64CursorCodec.decode<LinkSearchCursor>(encoded)
        sort.validateCursor(orderKey = decoded.orderKey, direction = decoded.direction, order = decoded.order)
        validateCursorValue(value = decoded.value, orderKey = sort.orderKey, hasKeyword = hasKeyword)
        return decoded
    }

    private fun validateCursorValue(
        value: LinkSearchCursorValue,
        orderKey: LinkOrderKey,
        hasKeyword: Boolean,
    ) {
        if (hasKeyword) {
            value.isMetadataMatched ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            if (orderKey == LinkOrderKey.SIMILARITY) {
                value.contentScore ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }
        }

        when (orderKey) {
            LinkOrderKey.CREATED_AT -> {
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }

            LinkOrderKey.TITLE -> {
                value.title ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }

            LinkOrderKey.SIMILARITY -> {
                value.score ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }

            LinkOrderKey.RECENT_VIEW_COUNT -> {
                value.recentViewCount ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }

            LinkOrderKey.LAST_VIEWED_AT -> {
                value.lastViewedAt ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }
        }
    }

    private fun encodeCursor(
        query: SearchLinksQuery,
        sort: LinkSort,
        hasKeyword: Boolean,
    ): String {
        val bySimilarity = sort.orderKey == LinkOrderKey.SIMILARITY
        return Base64CursorCodec.encode(
            LinkSearchCursor(
                orderKey = sort.orderKey,
                direction = sort.direction,
                value =
                    LinkSearchCursorValue(
                        id = query.id,
                        createdAt =
                            query.createdAt
                                .takeIf { sort.orderKey == LinkOrderKey.CREATED_AT },
                        title =
                            query.title
                                .takeIf { sort.orderKey == LinkOrderKey.TITLE },
                        score =
                            query.score
                                .takeIf { bySimilarity },
                        titleScore =
                            query.titleScore
                                .takeIf { bySimilarity },
                        urlScore =
                            query.urlScore
                                .takeIf { bySimilarity },
                        tagsScore =
                            query.tagsScore
                                .takeIf { bySimilarity },
                        summaryScore =
                            query.summaryScore
                                .takeIf { bySimilarity },
                        memoScore =
                            query.memoScore
                                .takeIf { bySimilarity },
                        isMetadataMatched =
                            query.isMetadataMatched
                                .takeIf { hasKeyword },
                        contentScore =
                            query.contentScore
                                .takeIf { hasKeyword && bySimilarity },
                        recentViewCount =
                            query.recentViewCount
                                .takeIf { sort.orderKey == LinkOrderKey.RECENT_VIEW_COUNT },
                        lastViewedAt =
                            (query.lastViewedAt ?: query.createdAt).takeIf {
                                sort.orderKey ==
                                    LinkOrderKey.LAST_VIEWED_AT
                            },
                    ),
            ),
        )
    }

    private fun SearchLinksQuery.matchedFields(): List<MatchedField> =
        listOfNotNull(
            MatchedField.TITLE
                .takeIf { titleMatched },
            MatchedField.URL
                .takeIf { urlMatched },
            MatchedField.TAGS
                .takeIf { tagsMatched },
            MatchedField.SUMMARY
                .takeIf { summaryMatched },
            MatchedField.MEMO
                .takeIf { memoMatched },
            MatchedField.CONTENT
                .takeIf { contentMatched },
        )

    private fun SearchLinksQuery.toSnippetResponse(keyword: SearchKeyword): SnippetResponse? =
        snippet?.let { query ->
            val snippet =
                Snippet.of(
                    source = query.source,
                    headCut = query.headCut,
                    tailCut = query.tailCut,
                    keyword = keyword.value,
                    bodyLength = query.bodyLength,
                )
            SnippetResponse(
                text = snippet.text,
                highlights =
                    snippet.highlights
                        .map { HighlightRange(start = it.start, end = it.end) },
            )
        }

    private fun List<Action>.toCounts(now: Instant): ActionCountsResponse =
        ActionCountsResponse(
            open = count { !it.isCompleted },
            dueSoon = count { it.isDueSoon(now) },
            overdue = count { it.isOverdue(now) },
            completed = count { it.isCompleted },
        )
}
