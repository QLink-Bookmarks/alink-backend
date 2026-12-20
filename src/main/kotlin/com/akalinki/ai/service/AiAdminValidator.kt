package com.akalinki.ai.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireTrue
import com.akalinki.user.repository.UserRepository

class AiAdminValidator(
    private val userRepository: UserRepository,
) {
    suspend fun validate(loginId: Long?) {
        val user =
            loginId?.let { userRepository.findById(it) } ?: throw BusinessException(ErrorCode.AI_ADMIN_USER_NOT_FOUND)
        user.role.isAdmin
            .requireTrue(ErrorCode.AI_ADMIN_REQUIRED)
    }
}
