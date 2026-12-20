package com.arcalinki.link.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.user.repository.UserRepository

class SetLinkFavoriteService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
) {
    suspend fun setFavorite(
        loginId: Long,
        linkId: Long,
        isFavorite: Boolean?,
    ) {
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

            val link = linkRepository.findById(linkId) ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)
            link.validateOwner(loginId)

            link.changeFavorite(isFavorite)?.let {
                linkRepository.updateFavorite(linkId = linkId, favoriteAt = it.favoriteAt)
            }
        }
    }
}
