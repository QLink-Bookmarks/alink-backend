package com.akalinki.post.repository

import com.akalinki.post.domain.Post
import com.akalinki.post.domain.PostImage
import com.akalinki.post.domain.PostSort
import com.akalinki.post.domain.PostType
import com.akalinki.post.dto.PostSearchCursor
import com.akalinki.post.dto.SearchPostsQuery

interface PostRepository {
    suspend fun update(post: Post): Post

    suspend fun delete(id: Long)

    suspend fun insert(post: Post): Post

    suspend fun insertImages(images: List<PostImage>): List<PostImage>

    suspend fun findById(postId: Long): Post?

    suspend fun findImagesByPostId(postId: Long): List<PostImage>

    suspend fun search(
        type: PostType,
        query: String?,
        sort: PostSort,
        cursor: PostSearchCursor?,
        size: Int,
    ): List<SearchPostsQuery>
}
