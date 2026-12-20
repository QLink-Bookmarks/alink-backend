package com.arcalinki.post.route

import com.arcalinki.post.dto.DEFAULT_POST_SCROLL_SIZE
import io.ktor.resources.Resource

@Resource("/posts")
class PostResources(
    val query: String? = null,
    val type: String? = null,
    val orderKey: String? = null,
    val order: String? = null,
    val cursor: String? = null,
    val size: Int = DEFAULT_POST_SCROLL_SIZE,
) {
    @Resource("{id}")
    class ById(
        val parent: PostResources = PostResources(),
        val id: Long,
    )
}
