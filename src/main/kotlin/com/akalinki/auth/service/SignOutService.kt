package com.akalinki.auth.service

import com.akalinki.auth.repository.RefreshTokenRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.repository.UserRepository

class SignOutService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
) {
    suspend fun signOut(
        loginId: Long,
        refreshToken: String?,
    ) = tx.required {
        userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)

        refreshToken
            ?.takeIf { it.isNotBlank() }
            ?.let { refreshTokenRepository.deleteByUserIdAndToken(userId = loginId, token = it) }
    }
}
