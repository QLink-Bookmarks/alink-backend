package com.arcalinki.auth.service

import com.arcalinki.auth.domain.AuthSessionScope
import com.arcalinki.auth.domain.RefreshToken
import com.arcalinki.auth.dto.IssuedRefreshToken
import com.arcalinki.auth.dto.RotatedAuthTokenResult
import com.arcalinki.auth.repository.RefreshTokenRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requirePresent
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class RefreshAuthTokenService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val authTokenService: AuthTokenService,
) {
    suspend fun refresh(
        refreshToken: String?,
        scope: AuthSessionScope = AuthSessionScope.CHANNEL,
    ): RotatedAuthTokenResult {
        val token =
            refreshToken?.takeIf { it.isNotBlank() } ?: throw BusinessException(ErrorCode.AUTH_REFRESH_TOKEN_MISSING)
        val claims = authTokenService.verifyRefreshToken(token)
        if (claims.scope != scope) throw BusinessException(ErrorCode.AUTH_REFRESH_TOKEN_INVALID)
        val now =
            Clock.System
                .now()

        val result =
            tx.required {
                val user =
                    userRepository.findById(claims.userId)
                        ?: throw BusinessException(ErrorCode.AUTH_REFRESH_TOKEN_INVALID)
                if (scope == AuthSessionScope.ADMIN && !user.role.isAdmin) {
                    refreshTokenRepository.deleteByUserIdAndFamilyId(userId = claims.userId, familyId = claims.familyId)
                    return@required RefreshResult.Failure(ErrorCode.AUTH_ADMIN_REQUIRED)
                }
                val current =
                    refreshTokenRepository.findByTokenAndFamily(
                        userId = claims.userId,
                        familyId = claims.familyId,
                        token = token,
                    )

                if (current != null) {
                    val newToken =
                        authTokenService.issueRefreshToken(
                            userId = claims.userId,
                            familyId = claims.familyId,
                            scope = scope,
                        )
                    val rotated =
                        current.rotate(
                            token = newToken,
                            issuedAt = now,
                            expiredAt = authTokenService.refreshTokenExpiredAt(now),
                        )

                    if (rotated == null) {
                        refreshTokenRepository.deleteByUserIdAndToken(userId = claims.userId, token = token)
                        return@required RefreshResult.Failure(ErrorCode.AUTH_REFRESH_TOKEN_INVALID)
                    }

                    val saved =
                        refreshTokenRepository.rotateByTokenAndFamily(
                            current = current,
                            rotated = rotated,
                            now = now,
                        )
                    if (saved != null) {
                        return@required RefreshResult.Success(user = user, refreshToken = rotated)
                    }
                }

                val latest =
                    refreshTokenRepository.findLatestByUserIdAndFamilyId(
                        userId = claims.userId,
                        familyId = claims.familyId,
                    ) ?: return@required RefreshResult.Failure(ErrorCode.AUTH_REFRESH_TOKEN_REUSED)

                if (latest.isWithinRefreshGrace(now = now, duration = 1.minutes)) {
                    return@required RefreshResult.Success(user = user, refreshToken = latest)
                }

                refreshTokenRepository.deleteByUserIdAndFamilyId(userId = claims.userId, familyId = claims.familyId)
                RefreshResult.Failure(ErrorCode.AUTH_REFRESH_TOKEN_REUSED)
            }

        return when (result) {
            is RefreshResult.Success -> {
                result.user.toRotatedAuthTokenResult(
                    refreshToken = result.refreshToken,
                    now = now,
                )
            }

            is RefreshResult.Failure -> {
                throw BusinessException(result.errorCode)
            }
        }
    }

    private fun User.toRotatedAuthTokenResult(
        refreshToken: RefreshToken,
        now: Instant,
    ): RotatedAuthTokenResult {
        val userId = id.requirePresent(ErrorCode.AUTH_REFRESH_USER_ID_REQUIRED)

        return RotatedAuthTokenResult(
            accessToken =
                authTokenService.issueAccessToken(
                    userId = userId,
                    role = role,
                ),
            refreshToken =
                IssuedRefreshToken(
                    token = refreshToken.token,
                    maxAge =
                        (refreshToken.expiredAt - now)
                            .inWholeSeconds
                            .toInt(),
                ),
        )
    }
}
