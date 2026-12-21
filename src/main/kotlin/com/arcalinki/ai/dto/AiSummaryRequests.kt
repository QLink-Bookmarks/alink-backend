@file:Suppress("ktlint:standard:filename")
@file:OptIn(ExperimentalSerializationApi::class)

package com.arcalinki.ai.dto

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.common.serialization.LegacyJsonNamesSerializer
import io.github.smiley4.schemakenerator.core.annotations.Deprecated
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KeepGeneratedSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@KeepGeneratedSerializer
@Serializable(with = AiSummaryRequestSerializer::class)
data class AiSummaryRequest(
    val id: Long? = null,
    val folderId: Long? = null,
    val userProviderId: Long,
    val modelId: Long,
    val url: String,
    val title: String? = null,
    val generateAction: Boolean = false,
    val thumbnailUrl: String? = null,
    val faviconUrl: String? = null,
    val isVideo: Boolean = false,
    val memo: String? = null,
    val actions: List<AiSummaryActionRequest>? = null,
) {
    @Deprecated
    @SerialName("generateTodo")
    val legacyGenerateAction = generateAction

    @Deprecated
    @SerialName("todos")
    val legacyActions = actions
}

object AiSummaryRequestSerializer : LegacyJsonNamesSerializer<AiSummaryRequest>(
    serializer = AiSummaryRequest.generatedSerializer(),
    legacyNames = mapOf("generateAction" to "generateTodo", "actions" to "todos"),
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
