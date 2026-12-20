@file:Suppress("ktlint:standard:filename")

package com.arcalinki.action.dto

import com.arcalinki.action.domain.RepeatDay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class CreateActionRequest(
    val linkId: Long,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class UpdateActionRequest(
    val linkId: Long,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class PatchActionRequest(
    val title: String? = null,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class PatchLinkActionsRequest(
    @SerialName("todosToCreate")
    val actionsToCreate: List<LinkActionToCreateRequest>? = null,
    @SerialName("todosToUpdate")
    val actionsToUpdate: List<LinkActionToUpdateRequest>? = null,
    @SerialName("todoIdsToDelete")
    val actionIdsToDelete: List<Long>? = null,
)

@Serializable
data class LinkActionToCreateRequest(
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class LinkActionToUpdateRequest(
    val id: Long,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class CompleteActionRequest(
    val isCompleted: Boolean,
)
