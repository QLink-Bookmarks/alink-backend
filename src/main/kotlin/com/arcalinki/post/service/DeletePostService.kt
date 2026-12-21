package com.arcalinki.post.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.post.domain.PostType
import com.arcalinki.post.repository.PostRepository
import com.arcalinki.user.repository.UserRepository

class DeletePostService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val postRepository: PostRepository,
    private val notificationRepository: NotificationRepository,
) {
    suspend fun deletePost(
        loginId: Long,
        id: Long,
    ) = tx.required {
        val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.POST_AUTHOR_NOT_FOUND)
        PostType.ANNOUNCEMENT
            .validateManageable(user.role.isAdmin)
        val post = postRepository.findById(id) ?: throw BusinessException(ErrorCode.POST_ANNOUNCEMENT_NOT_FOUND)
        post.validateEditable()
        notificationRepository.deleteByContext(context = NotificationContext.ANNOUNCE, contextId = id)
        postRepository.delete(id)
    }
}
