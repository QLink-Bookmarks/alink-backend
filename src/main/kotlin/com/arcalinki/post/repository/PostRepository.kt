package com.arcalinki.post.repository

import com.arcalinki.post.domain.Post
import com.arcalinki.post.domain.PostImage
import com.arcalinki.post.domain.PostSort
import com.arcalinki.post.domain.PostType
import com.arcalinki.post.dto.PostSearchCursor
import com.arcalinki.post.dto.SearchPostsQuery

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
