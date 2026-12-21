package com.arcalinki.link.service

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.text.sha256Hex
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.link.dto.GetLinkVersionResponse
import com.arcalinki.link.dto.LinkChangeAggregateQuery
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.user.repository.UserRepository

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
