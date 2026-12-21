package com.arcalinki.auth.service

import com.arcalinki.auth.repository.RefreshTokenRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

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
