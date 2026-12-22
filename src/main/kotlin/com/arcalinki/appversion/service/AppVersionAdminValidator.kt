package com.arcalinki.appversion.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.user.repository.UserRepository

class AppVersionAdminValidator(
    private val userRepository: UserRepository,
) {
    suspend fun validate(loginId: Long) {
        val user =
            userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.APP_VERSION_ADMIN_USER_NOT_FOUND)
        user.role.isAdmin
            .requireTrue(ErrorCode.APP_VERSION_ADMIN_REQUIRED)
    }
}
