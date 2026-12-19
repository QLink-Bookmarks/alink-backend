package com.qlink.link.service

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.text.sha256Hex
import com.qlink.common.transaction.TransactionRunner
import com.qlink.link.dto.GetLinkVersionResponse
import com.qlink.link.dto.LinkChangeAggregateQuery
import com.qlink.link.repository.LinkRepository
import com.qlink.user.repository.UserRepository

class GetLinkVersionService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getLinkVersion(loginId: Long): GetLinkVersionResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

            val aggregates = linkRepository.findChangeAggregates(loginId)
            val version =
                aggregates
                    .sortedBy { it.part }
                    .joinToString("|") { it.toVersionPart() }
                    .sha256Hex()
            GetLinkVersionResponse(version = version)
        }
}

private fun LinkChangeAggregateQuery.toVersionPart(): String =
    "$part:$rowCount:${idSum.toPlainString()}:${updatedAtSum.toPlainString()}"
