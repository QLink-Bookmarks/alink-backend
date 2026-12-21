@file:Suppress("ktlint:standard:filename")
@file:OptIn(ExperimentalSerializationApi::class)

package com.arcalinki.action.dto

import com.arcalinki.action.domain.ActionStatus
import com.arcalinki.action.domain.RepeatDay
import io.github.smiley4.schemakenerator.core.annotations.Deprecated
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class CreateActionResponse(
    val id: Long,
)

@Serializable
data class UpdateActionResponse(
    val linkId: Long,
    val title: String,
    val reminderAt: Instant?,
    val repeatUntil: Instant?,
    val repeatDays: List<RepeatDay>?,
    val repeatTime: String?,
)

@Serializable
data class PatchActionResponse(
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
data class LinkActionsResponse(
    val actions: List<LinkDetailActionQuery>,
) {
    @Deprecated
    @EncodeDefault
    @SerialName("todos")
    val legacyActions = actions
}

@Serializable
data class CompleteActionResponse(
    val completeAt: Instant?,
    val completedAt: Instant?,
)

@Serializable
data class GetActionsContentResponse(
    val id: Long,
    val title: String,
    val status: ActionStatus,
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
data class GetActionCountsResponse(
    val all: Int,
    val active: Int,
    val overdue: Int,
    val completed: Int,
)
