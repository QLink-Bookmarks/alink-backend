package com.qlink.link.service

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.error.requireTrue
import com.qlink.common.transaction.TransactionRunner
import com.qlink.link.domain.LinkView
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkViewRepository
import com.qlink.user.repository.UserRepository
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
