package com.akalinki.user.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.dto.UpdateMyProfileRequest
import com.akalinki.user.repository.UserRepository

class UpdateMyProfileService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
) {
    suspend fun updateMyProfile(
        loginId: Long,
        request: UpdateMyProfileRequest,
    ) {
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)

            if (user.username != request.username) {
                userRepository
                    .existsByUsernameAndIdNot(
                        username = request.username,
                        userId = loginId,
                    ).requireFalse(ErrorCode.USER_USERNAME_DUPLICATED)
            }

            userRepository.update(
                user.changeProfile(
                    username = request.username,
                    nickname = request.nickname,
                    avatarUrl = request.avatarUrl,
                    avatarEmoji = request.avatarEmoji,
                ),
            )
        }
    }
}
