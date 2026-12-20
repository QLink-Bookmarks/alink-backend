@file:Suppress("ktlint:standard:filename")

package com.arcalinki.action.dto

import com.arcalinki.action.domain.ActionOrderKey
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.repository.table.Actions
import com.arcalinki.common.search.SortCursor
import com.arcalinki.link.repository.table.Links
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

const val DEFAULT_ACTION_SCROLL_SIZE = 50

typealias ActionSearchCursor = SortCursor<ActionOrderKey, ActionSearchCursorValue>

@Serializable
data class ActionSearchCursorValue(
    val id: Long? = null,
    val reminderAt: Instant? = null,
    val completedAt: Instant? = null,
)

enum class ActionReminderFilter {
    OVERDUE,
    UPCOMING,
    DUE,
    ;

    companion object {
        fun from(value: String): ActionReminderFilter? =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
    }
}

@Serializable
data class LinkDetailActionQuery(
    val id: Long,
    val title: String,
    val completedAt: Instant?,
    val reminderAt: Instant?,
    val repeatUntil: Instant?,
    val repeatDays: List<RepeatDay>?,
    val repeatTime: String?,
    val repeatTimezone: String?,
)

data class SearchActionsQuery(
    val id: Long,
    val title: String,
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

fun ResultRow.toLinkDetailActionQuery(): LinkDetailActionQuery =
    LinkDetailActionQuery(
        id = this[Actions.id],
        title = this[Actions.title],
        completedAt = this[Actions.completedAt]?.toKotlinInstant(),
        reminderAt = this[Actions.reminderAt]?.toKotlinInstant(),
        repeatUntil = this[Actions.repeatUntil]?.toKotlinInstant(),
        repeatDays = this[Actions.repeatDays]?.map { RepeatDay.valueOf(it) },
        repeatTime = this[Actions.repeatTime]?.toString(),
        repeatTimezone = this[Actions.repeatTimezone],
    )

fun ResultRow.toSearchActionsQuery(linkTitle: Expression<String>): SearchActionsQuery =
    SearchActionsQuery(
        id = this[Actions.id],
        title = this[Actions.title],
        completedAt = this[Actions.completedAt]?.toKotlinInstant(),
        reminderAt = this[Actions.reminderAt]?.toKotlinInstant(),
        repeatUntil = this[Actions.repeatUntil]?.toKotlinInstant(),
        repeatDays = this[Actions.repeatDays]?.map { RepeatDay.valueOf(it) },
        repeatTime = this[Actions.repeatTime]?.toString(),
        createdAt = this[Actions.createdAt].toKotlinInstant(),
        linkId = this[Actions.linkId],
        linkUrl = this[Links.url],
        linkTitle = this[linkTitle],
        linkThumbnailUrl = this[Links.thumbnailUrl],
        linkFaviconUrl = this[Links.faviconUrl],
    )
