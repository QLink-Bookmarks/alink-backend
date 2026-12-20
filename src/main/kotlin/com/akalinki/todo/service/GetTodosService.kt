package com.akalinki.todo.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.scroll.Base64CursorCodec
import com.akalinki.common.scroll.ScrollRequest
import com.akalinki.common.scroll.ScrollResponse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.todo.domain.TodoSort
import com.akalinki.todo.domain.TodoStatus
import com.akalinki.todo.dto.DEFAULT_TODO_SCROLL_SIZE
import com.akalinki.todo.dto.GetTodosContentResponse
import com.akalinki.todo.dto.SearchTodosQuery
import com.akalinki.todo.dto.TodoReminderFilter
import com.akalinki.todo.dto.TodoSearchCursor
import com.akalinki.todo.dto.TodoSearchCursorValue
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.repository.UserRepository
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetTodosService(
    private val tx: TransactionRunner,
    private val todoRepository: TodoRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getTodos(
        loginId: Long,
        status: String? = null,
        orderKey: String? = null,
        order: String? = null,
        scrollRequest: ScrollRequest,
        isCompleted: Boolean?,
        reminderAt: String?,
        query: String? = null,
    ): ScrollResponse<GetTodosContentResponse> =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.TODO_OWNER_NOT_FOUND)

            val sort = TodoSort.of(orderKey = orderKey, order = order)
            val cursor =
                scrollRequest.cursor
                    ?.let { decodeCursor(encoded = it, sort = sort) }
            val size =
                scrollRequest.size
                    .takeIf { it > 0 } ?: DEFAULT_TODO_SCROLL_SIZE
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
                    TodoReminderFilter.from(it)
                        ?: throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
                }
            val now =
                Clock.System
                    .now()
                    .toJavaInstant()
                    .truncatedTo(ChronoUnit.MICROS)
                    .toKotlinInstant()
            val queries =
                todoRepository.search(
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
                todoRepository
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
    ): TodoStatus {
        (isCompleted == null && reminderAt == null).requireTrue(ErrorCode.COMMON_INVALID_FILTER)

        return TodoStatus.from(status) ?: throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
    }

    private fun decodeCursor(
        encoded: String,
        sort: TodoSort,
    ): TodoSearchCursor {
        val cursor = Base64CursorCodec.decode<TodoSearchCursor>(encoded)
        sort.validateCursor(orderKey = cursor.orderKey, direction = cursor.direction, order = cursor.order)
        cursor.value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)

        return cursor
    }

    private fun encodeCursor(
        query: SearchTodosQuery,
        sort: TodoSort,
    ): String =
        Base64CursorCodec.encode(
            TodoSearchCursor(
                orderKey = sort.orderKey,
                direction = sort.direction,
                value =
                    TodoSearchCursorValue(
                        id = query.id,
                        reminderAt = query.reminderAt,
                        completedAt = query.completedAt,
                    ),
            ),
        )

    private fun SearchTodosQuery.toResponse(status: TodoStatus): GetTodosContentResponse =
        GetTodosContentResponse(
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
