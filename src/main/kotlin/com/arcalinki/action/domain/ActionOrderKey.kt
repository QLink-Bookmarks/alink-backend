package com.arcalinki.action.domain

import com.arcalinki.common.search.SortDirection

enum class ActionOrderKey(
    val defaultDirection: SortDirection,
) {
    REMINDER_AT(defaultDirection = SortDirection.ASC),
    CREATED_AT(defaultDirection = SortDirection.DESC),
    COMPLETED_AT(defaultDirection = SortDirection.DESC),
    ;

    companion object {
        fun from(value: String): ActionOrderKey? =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
    }
}
