@file:Suppress("ktlint:standard:filename")

package com.akalinki.post.dto

import com.akalinki.common.search.SortCursor
import com.akalinki.post.domain.PostOrderKey
import com.akalinki.post.domain.PostType
import kotlinx.serialization.Serializable
import kotlin.time.Instant

const val DEFAULT_POST_SCROLL_SIZE = 15
const val DEFAULT_POST_TYPE = "ANNOUNCEMENT"

typealias PostSearchCursor = SortCursor<PostOrderKey, PostSearchCursorValue>

@Serializable
data class PostSearchCursorValue(
    val id: Long? = null,
    val type: PostType? = null,
    val title: String? = null,
)

data class SearchPostsQuery(
    val id: Long,
    val title: String,
    val author: String,
    val createdAt: Instant,
)
