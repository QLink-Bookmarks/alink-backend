package com.akalinki.post.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.notification.service.SendAnnouncementService
import com.akalinki.post.domain.Post
import com.akalinki.post.domain.PostImage
import com.akalinki.post.domain.PostType
import com.akalinki.post.dto.CreatePostRequest
import com.akalinki.post.dto.CreatePostResponse
import com.akalinki.post.repository.PostRepository
import com.akalinki.user.repository.UserRepository
import org.slf4j.Logger

class CreatePostService(
    private val tx: TransactionRunner,
    private val postRepository: PostRepository,
    private val userRepository: UserRepository,
    private val sendAnnouncementService: SendAnnouncementService,
    private val log: Logger,
) {
    suspend fun createPost(
        loginId: Long,
        request: CreatePostRequest,
    ): CreatePostResponse {
        val type = PostType.from(request.type)

        val post =
            tx.required {
                val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.POST_AUTHOR_NOT_FOUND)
                type.validateManageable(user.role.isAdmin)

                val saved =
                    postRepository.insert(
                        Post(
                            title = request.title,
                            contents = request.contents,
                            type = type,
                            authorId = loginId,
                        ),
                    )

                if (type.hasImage &&
                    request.imageUrls
                        .isNotEmpty()
                ) {
                    postRepository.insertImages(
                        request.imageUrls
                            .map { PostImage(postId = saved.id!!, url = it) },
                    )
                }

                saved
            }

        if (post.isAnnouncement) {
            // Online fan-out (in-app + device multicast). Best-effort: a delivery failure must
            // not undo the already-created post.
            runCatching { sendAnnouncementService.sendForPost(post.id!!, post.title) }
                .onFailure { log.warn("Announcement broadcast failed for post={}", post.id, it) }
        }

        return CreatePostResponse(id = post.id!!)
    }
}
