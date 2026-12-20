package com.arcalinki.link.domain

import com.arcalinki.common.search.SortDirection

enum class LinkOrderKey(
    val defaultDirection: SortDirection,
    val directions: Set<SortDirection>,
) {
    CREATED_AT(defaultDirection = SortDirection.DESC, directions = setOf(SortDirection.ASC, SortDirection.DESC)),
    TITLE(defaultDirection = SortDirection.ASC, directions = setOf(SortDirection.ASC, SortDirection.DESC)),
    SIMILARITY(defaultDirection = SortDirection.DESC, directions = setOf(SortDirection.DESC)),
    RECENT_VIEW_COUNT(defaultDirection = SortDirection.DESC, directions = setOf(SortDirection.DESC)),
    LAST_VIEWED_AT(defaultDirection = SortDirection.ASC, directions = setOf(SortDirection.ASC, SortDirection.DESC)),
    ;

    companion object {
        fun from(value: String): LinkOrderKey? =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
    }
}
