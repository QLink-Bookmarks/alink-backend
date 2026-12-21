@file:Suppress("ktlint:standard:filename")
@file:OptIn(ExperimentalSerializationApi::class)

package com.arcalinki.link.dto

import com.arcalinki.action.dto.LinkDetailActionQuery
import io.github.smiley4.schemakenerator.core.annotations.Deprecated
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PatchLinkResponse(
    val folderId: Long?,
    val title: String,
    val memo: String?,
    val tags: List<String>,
    val actions: List<LinkDetailActionQuery>,
    val isPublic: Boolean,
) {
    @Deprecated
    @EncodeDefault
    @SerialName("todos")
    val legacyActions = actions
}
