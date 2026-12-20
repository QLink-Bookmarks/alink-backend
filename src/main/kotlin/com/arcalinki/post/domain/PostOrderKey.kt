package com.arcalinki.post.domain

import com.arcalinki.common.search.SortDirection

enum class PostOrderKey(
    val defaultDirection: SortDirection,
) {
    CREATED_AT(defaultDirection = SortDirection.DESC),
    ;

    companion object {
        fun from(value: String): PostOrderKey? =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
    }
}
