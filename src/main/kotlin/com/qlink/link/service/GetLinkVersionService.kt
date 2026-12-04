package com.qlink.link.service

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.transaction.TransactionRunner
import com.qlink.link.dto.GetLinkVersionResponse
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.user.repository.UserRepository

class GetLinkVersionService(
    private val tx: TransactionRunner,
    private val linkVersionRepository: LinkVersionRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getLinkVersion(loginId: Long): GetLinkVersionResponse =
        tx.readOnly {
            userRepository.emptyById(loginId).requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

            GetLinkVersionResponse(version = linkVersionRepository.findVersion(loginId))
        }
}
