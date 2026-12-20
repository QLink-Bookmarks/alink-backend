package com.arcalinki.ai.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class AiSummaryResult(
    val id: Long? = null,
    val linkId: Long? = null,
    val folderId: Long? = null,
    val title: String,
    val summary: String,
    val tags: List<String> = emptyList(),
    @SerialName("todos")
    val actions: List<AiSummaryActionResult> = emptyList(),
    val sourceAccess: AiSummarySourceAccess? = null,
)

@Serializable
internal data class AiSummaryActionResult(
    val title: String,
    val reminderAt: String? = null,
)
