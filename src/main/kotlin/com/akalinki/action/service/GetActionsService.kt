package com.akalinki.action.service

import com.akalinki.action.domain.ActionSort
import com.akalinki.action.domain.ActionStatus
import com.akalinki.action.dto.ActionReminderFilter
import com.akalinki.action.dto.ActionSearchCursor
import com.akalinki.action.dto.ActionSearchCursorValue
import com.akalinki.action.dto.DEFAULT_ACTION_SCROLL_SIZE
import com.akalinki.action.dto.GetActionsContentResponse
import com.akalinki.action.dto.SearchActionsQuery
import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.scroll.Base64CursorCodec
import com.akalinki.common.scroll.ScrollRequest
import com.akalinki.common.scroll.ScrollResponse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.repository.UserRepository
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetActionsService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getActions(
        loginId: Long,
        status: String? = null,
        orderKey: String? = null,
        order: String? = null,
        scrollRequest: ScrollRequest,
        isCompleted: Boolean?,
        reminderAt: String?,
        query: String? = null,
    ): ScrollResponse<GetActionsContentResponse> =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

            val sort = ActionSort.of(orderKey = orderKey, order = order)
            val cursor =
                scrollRequest.cursor
                    ?.let { decodeCursor(encoded = it, sort = sort) }
            val size =
                scrollRequest.size
                    .takeIf { it > 0 } ?: DEFAULT_ACTION_SCROLL_SIZE
            val statusFilter =
                status?.let {
                    parseStatus(
                        status = it,
                        isCompleted = isCompleted,
                        reminderAt = reminderAt,
                    )
                }
            val reminderFilter =
                reminderAt?.let {
                    ActionReminderFilter.from(it)
                        ?: throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
                }
            val now =
                Clock.System
                    .now()
                    .toJavaInstant()
                    .truncatedTo(ChronoUnit.MICROS)
                    .toKotlinInstant()
            val queries =
                actionRepository.search(
                    ownerId = loginId,
                    query =
                        query
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() },
                    sort = sort,
                    cursor = cursor,
                    size = size,
                    status = statusFilter,
                    isCompleted = isCompleted,
                    reminderAt = reminderFilter,
                    now = now,
                )
            val hasNext = queries.size > size
            val contents = queries.take(size)
            val statusById =
                actionRepository
                    .findAllByIds(contents.map { it.id })
                    .associate { it.id!! to it.status(now) }
            val responses = contents.mapNotNull { query -> statusById[query.id]?.let { query.toResponse(it) } }

            ScrollResponse(
                isEmpty = responses.isEmpty(),
                contents = responses,
                nextCursor =
                    contents
                        .lastOrNull()
                        ?.takeIf { hasNext }
                        ?.let { encodeCursor(query = it, sort = sort) },
                hasNext = hasNext,
            )
        }

    private fun parseStatus(
        status: String,
        isCompleted: Boolean?,
        reminderAt: String?,
    ): ActionStatus {
        (isCompleted == null && reminderAt == null).requireTrue(ErrorCode.COMMON_INVALID_FILTER)

        return ActionStatus.from(status) ?: throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
    }

    private fun decodeCursor(
        encoded: String,
        sort: ActionSort,
    ): ActionSearchCursor {
        val cursor = Base64CursorCodec.decode<ActionSearchCursor>(encoded)
        sort.validateCursor(orderKey = cursor.orderKey, direction = cursor.direction, order = cursor.order)
        cursor.value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)

        return cursor
    }

    private fun encodeCursor(
        query: SearchActionsQuery,
        sort: ActionSort,
    ): String =
        Base64CursorCodec.encode(
            ActionSearchCursor(
                orderKey = sort.orderKey,
                direction = sort.direction,
                value =
                    ActionSearchCursorValue(
                        id = query.id,
                        reminderAt = query.reminderAt,
                        completedAt = query.completedAt,
                    ),
            ),
        )

    private fun SearchActionsQuery.toResponse(status: ActionStatus): GetActionsContentResponse =
        GetActionsContentResponse(
            id = id,
            title = title,
            status = status,
            completedAt = completedAt,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            createdAt = createdAt,
            linkId = linkId,
            linkUrl = linkUrl,
            linkTitle = linkTitle,
            linkThumbnailUrl = linkThumbnailUrl,
            linkFaviconUrl = linkFaviconUrl,
        )
}
