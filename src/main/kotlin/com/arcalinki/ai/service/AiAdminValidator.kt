package com.arcalinki.ai.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.user.repository.UserRepository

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
