@file:Suppress("ktlint:standard:filename")
@file:OptIn(ExperimentalSerializationApi::class)

package com.arcalinki.link.dto

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.common.serialization.LegacyJsonNamesSerializer
import io.github.smiley4.schemakenerator.core.annotations.Deprecated
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KeepGeneratedSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class PatchLinkActionRequest(
    val id: Long? = null,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@KeepGeneratedSerializer
@Serializable(with = PatchLinkRequestSerializer::class)
data class PatchLinkRequest(
    val folderId: Long? = null,
    val title: String? = null,
    val memo: String? = null,
    val tags: List<String>? = null,
    val actions: List<PatchLinkActionRequest>? = null,
) {
    @Deprecated
    @SerialName("todos")
    val legacyActions = actions
}

object PatchLinkRequestSerializer : LegacyJsonNamesSerializer<PatchLinkRequest>(
    serializer = PatchLinkRequest.generatedSerializer(),
    legacyNames = mapOf("actions" to "todos"),
)
