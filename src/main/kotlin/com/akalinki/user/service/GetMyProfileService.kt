package com.akalinki.user.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.domain.User
import com.akalinki.user.dto.GetMyProfileResponse
import com.akalinki.user.repository.UserRepository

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
