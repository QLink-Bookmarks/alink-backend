@file:Suppress("ktlint:standard:filename")

package com.arcalinki.link.dto

import com.arcalinki.action.dto.LinkDetailActionQuery
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PatchLinkResponse(
    val folderId: Long?,
    val title: String,
    val memo: String?,
    val tags: List<String>,
    @SerialName("todos")
    val actions: List<LinkDetailActionQuery>,
    val isPublic: Boolean,
)
