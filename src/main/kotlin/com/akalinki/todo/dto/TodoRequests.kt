@file:Suppress("ktlint:standard:filename")

package com.akalinki.todo.dto

import com.akalinki.todo.domain.RepeatDay
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class CreateTodoRequest(
    val linkId: Long,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class UpdateTodoRequest(
    val linkId: Long,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class PatchTodoRequest(
    val title: String? = null,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class PatchLinkTodosRequest(
    val todosToCreate: List<LinkTodoToCreateRequest>? = null,
    val todosToUpdate: List<LinkTodoToUpdateRequest>? = null,
    val todoIdsToDelete: List<Long>? = null,
)

@Serializable
data class LinkTodoToCreateRequest(
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class LinkTodoToUpdateRequest(
    val id: Long,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class CompleteTodoRequest(
    val isCompleted: Boolean,
)
