package com.akalinki.link.service

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.text.sha256Hex
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.dto.GetLinkVersionResponse
import com.akalinki.link.dto.LinkChangeAggregateQuery
import com.akalinki.link.repository.LinkRepository
import com.akalinki.user.repository.UserRepository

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
