package com.akalinki.auth.service

import com.akalinki.auth.client.GoogleAuthResourceClient
import com.akalinki.auth.domain.AuthProviderType
import com.akalinki.auth.domain.AuthSessionScope
import com.akalinki.auth.domain.RefreshToken
import com.akalinki.auth.dto.AdminSignInRequest
import com.akalinki.auth.dto.IssuedRefreshToken
import com.akalinki.auth.dto.RotatedAuthTokenResult
import com.akalinki.auth.repository.AuthProviderRepository
import com.akalinki.auth.repository.RefreshTokenRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.repository.UserRepository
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
