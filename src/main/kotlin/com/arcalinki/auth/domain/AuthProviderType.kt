package com.arcalinki.auth.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode

enum class AuthProviderType {
    KAKAO,
    GOOGLE,
    NAVER,
    APPLE,
    ;

    fun validateAdminSupported() {
        if (this != GOOGLE) throw BusinessException(ErrorCode.AUTH_ADMIN_PROVIDER_NOT_SUPPORTED)
    }

    companion object {
        fun fromRequestName(requestName: String): AuthProviderType =
            entries.firstOrNull {
                it.name
                    .equals(requestName, ignoreCase = true)
            }
                ?: throw BusinessException(ErrorCode.AUTH_PROVIDER_NOT_SUPPORTED)
    }
}
