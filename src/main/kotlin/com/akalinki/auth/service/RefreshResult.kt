package com.akalinki.auth.service

import com.akalinki.auth.domain.RefreshToken
import com.akalinki.common.error.ErrorCode
import com.akalinki.user.domain.User

internal sealed interface RefreshResult {
    data class Success(
        val user: User,
        val refreshToken: RefreshToken,
    ) : RefreshResult

    data class Failure(
        val errorCode: ErrorCode,
    ) : RefreshResult
}
