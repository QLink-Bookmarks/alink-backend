@file:Suppress("ktlint:standard:filename")

package com.arcalinki.ai.dto

import com.arcalinki.action.domain.RepeatDay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class AiSummaryRequest(
    val id: Long? = null,
    val folderId: Long? = null,
    val userProviderId: Long,
    val modelId: Long,
    val url: String,
    val title: String? = null,
    @SerialName("generateTodo")
    val generateAction: Boolean = false,
    val thumbnailUrl: String? = null,
    val faviconUrl: String? = null,
    val isVideo: Boolean = false,
    val memo: String? = null,
    @SerialName("todos")
    val actions: List<AiSummaryActionRequest>? = null,
)

@Serializable
data class AiSummaryActionRequest(
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)
