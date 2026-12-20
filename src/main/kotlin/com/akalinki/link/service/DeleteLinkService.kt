package com.akalinki.link.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.repository.LinkRepository
import com.akalinki.user.repository.UserRepository

class DeleteLinkService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
) {
    suspend fun deleteLink(
        loginId: Long,
        linkId: Long,
    ) {
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

            val link = linkRepository.findById(linkId) ?: return@required

            link.validateOwner(loginId)
            linkRepository.deleteById(linkId)
        }
    }
}
