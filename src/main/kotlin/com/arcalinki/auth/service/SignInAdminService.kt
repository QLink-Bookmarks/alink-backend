package com.arcalinki.auth.service

import com.arcalinki.auth.client.GoogleAuthResourceClient
import com.arcalinki.auth.domain.AuthProviderType
import com.arcalinki.auth.domain.AuthSessionScope
import com.arcalinki.auth.domain.RefreshToken
import com.arcalinki.auth.dto.AdminSignInRequest
import com.arcalinki.auth.dto.IssuedRefreshToken
import com.arcalinki.auth.dto.RotatedAuthTokenResult
import com.arcalinki.auth.repository.AuthProviderRepository
import com.arcalinki.auth.repository.RefreshTokenRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class SignInAdminService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val authProviderRepository: AuthProviderRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val googleClient: GoogleAuthResourceClient,
    private val authTokenService: AuthTokenService,
) {
    suspend fun signIn(request: AdminSignInRequest): RotatedAuthTokenResult {
        val type = AuthProviderType.fromRequestName(request.provider)
        type.validateAdminSupported()
        val subject = googleClient.getAdminSubject(request.token)
        return tx.required {
            val provider =
                authProviderRepository.findByProvider(providerType = type, providerId = subject)
                    ?: throw BusinessException(ErrorCode.AUTH_ADMIN_REQUIRED)
            val user =
                userRepository.findById(provider.userId) ?: throw BusinessException(ErrorCode.AUTH_ADMIN_REQUIRED)
            user.role
                .validateAdmin()
            val now =
                Clock.System
                    .now()
            val token = authTokenService.issueRefreshToken(userId = provider.userId, scope = AuthSessionScope.ADMIN)
            val expires = authTokenService.refreshTokenExpiredAt(now)
            refreshTokenRepository.insert(
                RefreshToken(
                    userId = provider.userId,
                    familyId =
                        authTokenService
                            .verifyRefreshToken(token)
                            .familyId,
                    token = token,
                    issuedAt = now,
                    expiredAt = expires,
                ),
            )
            RotatedAuthTokenResult(
                accessToken = authTokenService.issueAccessToken(userId = provider.userId, role = user.role),
                refreshToken =
                    IssuedRefreshToken(
                        token = token,
                        maxAge =
                            (expires - now)
                                .inWholeSeconds
                                .toInt(),
                    ),
            )
        }
    }
}
