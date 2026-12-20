package com.arcalinki.link.service

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.link.domain.LinkView
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.repository.LinkViewRepository
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class RecordLinkViewService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val linkViewRepository: LinkViewRepository,
    private val userRepository: UserRepository,
) {
    suspend fun recordView(
        loginId: Long,
        linkId: Long,
    ) {
        val viewedAt =
            Clock.System
                .now()
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)
            linkRepository
                .existsReadableByIdAndUserId(linkId = linkId, userId = loginId)
                .requireTrue(ErrorCode.LINK_NOT_FOUND)

            linkViewRepository.insert(
                LinkView(linkId = linkId, userId = loginId, viewedAt = viewedAt),
            )
        }
    }
}
