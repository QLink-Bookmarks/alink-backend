package com.arcalinki.auth.service

import com.arcalinki.auth.domain.AuthSessionScope
import com.arcalinki.auth.domain.Role
import com.arcalinki.auth.dto.RefreshTokenClaims
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.config.SecurityConfig
import com.arcalinki.support.fixture.RandomFixture
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.util.Base64

class AuthTokenServiceTest :
    BehaviorSpec({
        Given("auth token service가 있을 때") {
            val securityConfig = SecurityConfig(jwtSecret = "test-jwt-secret")
            val service = AuthTokenService(securityConfig = securityConfig)
            val algorithm = Algorithm.HMAC256(securityConfig.jwtSecret)

            When("access token을 발급하면") {
                val userId = RandomFixture.randomId()
                val accessToken =
                    service.issueAccessToken(
                        userId = userId,
                        role = Role.NORMAL,
                    )
                val decoded =
                    JWT
                        .require(algorithm)
                        .build()
                        .verify(accessToken)

                Then("사용자와 role claim이 포함된다") {
                    decoded.subject shouldBe userId.toString()
                    decoded
                        .getClaim("role")
                        .asString() shouldBe Role.NORMAL.name
                }
            }

            When("refresh token을 발급하고 검증하면") {
                val userId = RandomFixture.randomId()
                val familyId = "family-${RandomFixture.randomId()}"
                val refreshToken =
                    service.issueRefreshToken(
                        userId = userId,
                        familyId = familyId,
                    )
                val claims = service.verifyRefreshToken(refreshToken)

                Then("사용자와 family id를 복원한다") {
                    claims shouldBe
                        RefreshTokenClaims(userId = userId, familyId = familyId, scope = AuthSessionScope.CHANNEL)
                }
            }

            When("관리자 scope로 refresh token을 발급하고 검증하면") {
                val userId = RandomFixture.randomId()
                val token = service.issueRefreshToken(userId = userId, scope = AuthSessionScope.ADMIN)

                Then("관리자 scope와 사용자를 복원한다") {
                    val claims = service.verifyRefreshToken(token)
                    claims.userId shouldBe userId
                    claims.scope shouldBe AuthSessionScope.ADMIN
                }
            }

            When("base64가 아닌 refresh token이면") {
                val verify = {
                    service.verifyRefreshToken("not-base64")
                }

                Then("인증 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AUTH_REFRESH_TOKEN_INVALID.message) {
                        verify()
                    }
                }
            }

            When("refresh token jwt에 user id가 없으면") {
                val token =
                    JWT
                        .create()
                        .withClaim("familyId", "family-id")
                        .sign(algorithm)
                        .toRefreshToken()
                val verify = {
                    service.verifyRefreshToken(token)
                }

                Then("인증 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AUTH_REFRESH_TOKEN_INVALID.message) {
                        verify()
                    }
                }
            }

            When("refresh token jwt에 family id가 없으면") {
                val token =
                    JWT
                        .create()
                        .withSubject(
                            RandomFixture
                                .randomId()
                                .toString(),
                        ).sign(algorithm)
                        .toRefreshToken()
                val verify = {
                    service.verifyRefreshToken(token)
                }

                Then("인증 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AUTH_REFRESH_TOKEN_INVALID.message) {
                        verify()
                    }
                }
            }
        }
    })

private fun String.toRefreshToken(): String =
    Base64
        .getUrlEncoder()
        .withoutPadding()
        .encodeToString(toByteArray(Charsets.UTF_8))
