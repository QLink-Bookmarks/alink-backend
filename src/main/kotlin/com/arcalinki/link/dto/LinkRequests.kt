@file:Suppress("ktlint:standard:filename")
@file:OptIn(ExperimentalSerializationApi::class)

package com.arcalinki.link.dto

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.common.serialization.LegacyJsonNamesSerializer
import com.arcalinki.link.domain.SourceType
import io.github.smiley4.schemakenerator.core.annotations.Deprecated
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KeepGeneratedSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@KeepGeneratedSerializer
@Serializable(with = CreateLinkRequestSerializer::class)
data class CreateLinkRequest(
    val folderId: Long? = null,
    val url: String,
    val title: String,
    val summary: String? = null,
    val memo: String? = null,
    val tags: List<String>,
    val actions: List<CreateLinkActionRequest> = emptyList(),
    val thumbnailUrl: String? = null,
    val faviconUrl: String? = null,
    val isVideo: Boolean = false,
    val sourceType: SourceType,
    val isPublic: Boolean? = null,
) {
    @Deprecated
    @SerialName("todos")
    val legacyActions = actions
}

object CreateLinkRequestSerializer : LegacyJsonNamesSerializer<CreateLinkRequest>(
    serializer = CreateLinkRequest.generatedSerializer(),
    legacyNames = mapOf("actions" to "todos"),
)

@Serializable
data class CreateLinkActionRequest(
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: String? = null,
    val repeatTimezone: String? = null,
)

@Serializable
data class UpdateLinkRequest(
    val folderId: Long? = null,
    val url: String,
    val title: String,
    val summary: String? = null,
    val memo: String? = null,
    val tags: List<String>,
    val thumbnailUrl: String? = null,
    val faviconUrl: String? = null,
    val isVideo: Boolean = false,
    val sourceType: SourceType,
)

@Serializable
data class SetLinkFavoriteRequest(
    val isFavorite: Boolean? = null,
)

@Serializable
data class SetLinkForgottenExclusionRequest(
    val isExcluded: Boolean,
)

@Serializable
data class CopyLinkRequest(
    val fromFolderId: Long,
    val toFolderId: Long? = null,
)

@Serializable
data class SetLinkPrivacyRequest(
    val isPublic: Boolean,
)
