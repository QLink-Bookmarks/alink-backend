package com.arcalinki.user.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.domain.User
import com.arcalinki.user.dto.GetMyProfileResponse
import com.arcalinki.user.repository.UserRepository

class GetMyProfileService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
) {
    suspend fun getMyProfile(loginId: Long): GetMyProfileResponse =
        tx.readOnly {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)

            user.toResponse()
        }

    private fun User.toResponse(): GetMyProfileResponse =
        GetMyProfileResponse(
            id = id!!,
            username = username,
            nickname = nickname,
            role = role,
            avatarUrl = avatarUrl,
            avatarEmoji = avatarEmoji,
            allowsPrivacy = allowsPrivacy,
            allowsAiUsage = allowsAiUsage,
        )
}
