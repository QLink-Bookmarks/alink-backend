package com.arcalinki.auth.service

import com.arcalinki.auth.domain.RefreshToken
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.user.domain.User

internal sealed interface RefreshResult {
    data class Success(
        val user: User,
        val refreshToken: RefreshToken,
    ) : RefreshResult

    data class Failure(
        val errorCode: ErrorCode,
    ) : RefreshResult
}
