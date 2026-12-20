package com.akalinki.todo.repository

import com.akalinki.todo.domain.Todo
import com.akalinki.todo.domain.TodoSort
import com.akalinki.todo.domain.TodoStatus
import com.akalinki.todo.dto.LinkDetailTodoQuery
import com.akalinki.todo.dto.SearchTodosQuery
import com.akalinki.todo.dto.TodoReminderFilter
import com.akalinki.todo.dto.TodoSearchCursor
import kotlin.time.Instant

interface TodoRepository {
    suspend fun insert(todo: Todo): Todo

    suspend fun findById(todoId: Long): Todo?

    suspend fun findByIdForShare(todoId: Long): Todo?

    suspend fun findAllByLinkIdsForUpdate(linkIds: List<Long>): List<Todo>

    suspend fun findAllByIds(todoIds: List<Long>): List<Todo>

    suspend fun findAllByLinkId(linkId: Long): List<Todo>

    suspend fun findAllWithReminderBetween(
        startInclusive: Instant,
        endExclusive: Instant,
    ): List<Todo>

    suspend fun findAllByLinkIdForLinkDetail(linkId: Long): List<LinkDetailTodoQuery>

    suspend fun findAllByLinkIds(linkIds: List<Long>): List<Todo>

    suspend fun findAllByOwnerId(ownerId: Long): List<Todo>

    suspend fun countDue(
        ownerId: Long,
        now: Instant,
    ): Int

    suspend fun search(
        ownerId: Long,
        query: String?,
        sort: TodoSort,
        cursor: TodoSearchCursor?,
        size: Int,
        status: TodoStatus?,
        isCompleted: Boolean?,
        reminderAt: TodoReminderFilter?,
        now: Instant,
    ): List<SearchTodosQuery>

    suspend fun update(todo: Todo): Todo

    suspend fun deleteById(todoId: Long)
}
