@file:Suppress("ktlint:standard:filename")

package com.akalinki.todo.dto

import com.akalinki.common.search.SortCursor
import com.akalinki.link.repository.table.Links
import com.akalinki.todo.domain.RepeatDay
import com.akalinki.todo.domain.TodoOrderKey
import com.akalinki.todo.repository.table.Todos
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

const val DEFAULT_TODO_SCROLL_SIZE = 50

typealias TodoSearchCursor = SortCursor<TodoOrderKey, TodoSearchCursorValue>

@Serializable
data class TodoSearchCursorValue(
    val id: Long? = null,
    val reminderAt: Instant? = null,
    val completedAt: Instant? = null,
)

enum class TodoReminderFilter {
    OVERDUE,
    UPCOMING,
    DUE,
    ;

    companion object {
        fun from(value: String): TodoReminderFilter? =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
    }
}

@Serializable
data class LinkDetailTodoQuery(
    val id: Long,
    val title: String,
    val completedAt: Instant?,
    val reminderAt: Instant?,
    val repeatUntil: Instant?,
    val repeatDays: List<RepeatDay>?,
    val repeatTime: String?,
    val repeatTimezone: String?,
)

data class SearchTodosQuery(
    val id: Long,
    val title: String,
    val completedAt: Instant?,
    val reminderAt: Instant?,
    val repeatUntil: Instant?,
    val repeatDays: List<RepeatDay>?,
    val repeatTime: String?,
    val createdAt: Instant,
    val linkId: Long,
    val linkUrl: String,
    val linkTitle: String,
    val linkThumbnailUrl: String?,
    val linkFaviconUrl: String?,
)

fun ResultRow.toLinkDetailTodoQuery(): LinkDetailTodoQuery =
    LinkDetailTodoQuery(
        id = this[Todos.id],
        title = this[Todos.title],
        completedAt = this[Todos.completedAt]?.toKotlinInstant(),
        reminderAt = this[Todos.reminderAt]?.toKotlinInstant(),
        repeatUntil = this[Todos.repeatUntil]?.toKotlinInstant(),
        repeatDays = this[Todos.repeatDays]?.map { RepeatDay.valueOf(it) },
        repeatTime = this[Todos.repeatTime]?.toString(),
        repeatTimezone = this[Todos.repeatTimezone],
    )

fun ResultRow.toSearchTodosQuery(linkTitle: Expression<String>): SearchTodosQuery =
    SearchTodosQuery(
        id = this[Todos.id],
        title = this[Todos.title],
        completedAt = this[Todos.completedAt]?.toKotlinInstant(),
        reminderAt = this[Todos.reminderAt]?.toKotlinInstant(),
        repeatUntil = this[Todos.repeatUntil]?.toKotlinInstant(),
        repeatDays = this[Todos.repeatDays]?.map { RepeatDay.valueOf(it) },
        repeatTime = this[Todos.repeatTime]?.toString(),
        createdAt = this[Todos.createdAt].toKotlinInstant(),
        linkId = this[Todos.linkId],
        linkUrl = this[Links.url],
        linkTitle = this[linkTitle],
        linkThumbnailUrl = this[Links.thumbnailUrl],
        linkFaviconUrl = this[Links.faviconUrl],
    )
