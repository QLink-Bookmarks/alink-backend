package com.akalinki.post.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.post.domain.PostType
import com.akalinki.post.dto.UpdatePostRequest
import com.akalinki.post.dto.UpdatePostResponse
import com.akalinki.post.repository.PostRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdatePostService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val postRepository: PostRepository,
) {
    suspend fun updatePost(
        loginId: Long,
        id: Long,
        request: UpdatePostRequest,
    ): UpdatePostResponse =
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.POST_AUTHOR_NOT_FOUND)
            PostType.ANNOUNCEMENT
                .validateManageable(user.role.isAdmin)
            val post = postRepository.findById(id) ?: throw BusinessException(ErrorCode.POST_ANNOUNCEMENT_NOT_FOUND)
            post.validateEditable()
            val saved =
                postRepository.update(
                    post.change(
                        title = request.title,
                        contents = request.contents,
                        now =
                            Clock.System
                                .now(),
                    ),
                )
            UpdatePostResponse(id = saved.id!!, updatedAt = saved.updatedAt!!)
        }
}
