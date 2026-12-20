@file:Suppress("ktlint:standard:filename")

package com.arcalinki.link.dto

import com.arcalinki.action.domain.RepeatDay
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

@Serializable
data class PatchLinkRequest(
    val folderId: Long? = null,
    val title: String? = null,
    val memo: String? = null,
    val tags: List<String>? = null,
    @SerialName("todos")
    val actions: List<PatchLinkActionRequest>? = null,
)
