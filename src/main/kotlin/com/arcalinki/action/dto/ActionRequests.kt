@file:Suppress("ktlint:standard:filename")
@file:OptIn(ExperimentalSerializationApi::class)

package com.arcalinki.action.dto

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.common.serialization.LegacyJsonNamesSerializer
import io.github.smiley4.schemakenerator.core.annotations.Deprecated
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KeepGeneratedSerializer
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

@KeepGeneratedSerializer
@Serializable(with = PatchLinkActionsRequestSerializer::class)
data class PatchLinkActionsRequest(
    val actionsToCreate: List<LinkActionToCreateRequest>? = null,
    val actionsToUpdate: List<LinkActionToUpdateRequest>? = null,
    val actionIdsToDelete: List<Long>? = null,
) {
    @Deprecated
    @SerialName("todosToCreate")
    val legacyActionsToCreate = actionsToCreate

    @Deprecated
    @SerialName("todosToUpdate")
    val legacyActionsToUpdate = actionsToUpdate

    @Deprecated
    @SerialName("todoIdsToDelete")
    val legacyActionIdsToDelete = actionIdsToDelete
}

object PatchLinkActionsRequestSerializer : LegacyJsonNamesSerializer<PatchLinkActionsRequest>(
    serializer = PatchLinkActionsRequest.generatedSerializer(),
    legacyNames =
        mapOf(
            "actionsToCreate" to "todosToCreate",
            "actionsToUpdate" to "todosToUpdate",
            "actionIdsToDelete" to "todoIdsToDelete",
        ),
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
