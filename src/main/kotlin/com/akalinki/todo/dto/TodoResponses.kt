@file:Suppress("ktlint:standard:filename")

package com.akalinki.todo.dto

import com.akalinki.todo.domain.RepeatDay
import com.akalinki.todo.domain.TodoStatus
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class CreateTodoResponse(
    val id: Long,
)

@Serializable
data class UpdateTodoResponse(
    val linkId: Long,
    val title: String,
    val reminderAt: Instant?,
    val repeatUntil: Instant?,
    val repeatDays: List<RepeatDay>?,
    val repeatTime: String?,
)

@Serializable
data class PatchTodoResponse(
    val id: Long,
    val title: String,
    val completedAt: Instant?,
    val reminderAt: Instant?,
    val repeatUntil: Instant?,
    val repeatDays: List<RepeatDay>?,
    val repeatTime: String?,
    val repeatTimezone: String?,
)

@Serializable
data class LinkTodosResponse(
    val todos: List<LinkDetailTodoQuery>,
)

@Serializable
data class CompleteTodoResponse(
    val completeAt: Instant?,
    val completedAt: Instant?,
)

@Serializable
data class GetTodosContentResponse(
    val id: Long,
    val title: String,
    val status: TodoStatus,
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

@Serializable
data class GetTodoCountsResponse(
    val all: Int,
    val active: Int,
    val overdue: Int,
    val completed: Int,
)
