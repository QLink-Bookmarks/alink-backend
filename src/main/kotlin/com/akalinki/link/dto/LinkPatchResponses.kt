@file:Suppress("ktlint:standard:filename")

package com.akalinki.link.dto

import com.akalinki.todo.dto.LinkDetailTodoQuery
import kotlinx.serialization.Serializable

@Serializable
data class PatchLinkResponse(
    val folderId: Long?,
    val title: String,
    val memo: String?,
    val tags: List<String>,
    val todos: List<LinkDetailTodoQuery>,
    val isPublic: Boolean,
)
