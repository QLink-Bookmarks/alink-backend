package com.akalinki.link.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.repository.LinkRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class SetLinkForgottenExclusionService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
) {
    suspend fun setForgottenExclusion(
        loginId: Long,
        linkId: Long,
        isExcluded: Boolean,
    ) {
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

            val link = linkRepository.findByIdForUpdate(linkId) ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)
            link.validateOwner(loginId)

            link
                .changeForgottenExclusion(
                    isExcluded = isExcluded,
                    now =
                        Clock.System
                            .now(),
                )?.let {
                    linkRepository
                        .updateForgottenExclusion(
                            linkId = linkId,
                            forgottenExcludedAt = it.forgottenExcludedAt,
                        )
                }
        }
    }
}
