package com.arcalinki.auth.service

import com.arcalinki.auth.domain.RefreshToken
import com.arcalinki.auth.repository.RefreshTokenRepository
import com.arcalinki.config.SecurityConfig
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.StoredRefreshTokenFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank

class RefreshNativeAuthTokenServiceTest :
    BaseServiceTest({
        val service = koinGet<RefreshNativeAuthTokenService>()
        val userRepository = koinGet<UserRepository>()
        val refreshTokenRepository = koinGet<RefreshTokenRepository>()
        val authTokenService = koinGet<AuthTokenService>()
        val securityConfig = koinGet<SecurityConfig>()

        Given("저장된 refresh token으로 갱신할 때") {
            lateinit var user: User
            lateinit var familyId: String
            lateinit var currentToken: RefreshToken

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                familyId = StoredRefreshTokenFixture.randomFamilyId()
                currentToken =
                    StoredRefreshTokenFixture.insertRotatable(
                        refreshTokenRepository = refreshTokenRepository,
                        securityConfig = securityConfig,
                        userId = requireNotNull(user.id),
                        familyId = familyId,
                    )
            }

            When("네이티브에서 갱신하면") {
                val refresh = suspend { service.refresh(currentToken.token) }

                Then("응답 본문의 새 token으로 회전되어 저장된다") {
                    val result = refresh()
                    val claims = authTokenService.verifyRefreshToken(result.refreshToken)
                    val persistedRefreshToken = refreshTokenRepository.findByToken(result.refreshToken)

                    result.accessToken
                        .shouldNotBeBlank()
                    claims.userId shouldBe user.id
                    claims.familyId shouldBe familyId
                    persistedRefreshToken.shouldNotBeNull()
                    persistedRefreshToken.id shouldBe currentToken.id
                    refreshTokenRepository
                        .findByToken(currentToken.token)
                        .shouldBeNull()
                }
            }
        }

        Given("동시 갱신으로 기존 token이 이미 회전됐고 최신 token이 1분 이내일 때") {
            lateinit var requestedToken: String
            lateinit var latestToken: RefreshToken

            beforeTest {
                val userId =
                    requireNotNull(
                        userRepository
                            .insert(UserFixture.createRandomValidUser())
                            .id,
                    )
                val familyId = StoredRefreshTokenFixture.randomFamilyId()
                requestedToken =
                    StoredRefreshTokenFixture.issueAlreadyRotated(
                        securityConfig = securityConfig,
                        userId = userId,
                        familyId = familyId,
                    )
                latestToken =
                    StoredRefreshTokenFixture.insertLatest(
                        refreshTokenRepository = refreshTokenRepository,
                        securityConfig = securityConfig,
                        userId = userId,
                        familyId = familyId,
                    )
            }

            When("네이티브에서 갱신하면") {
                val refresh = suspend { service.refresh(requestedToken) }

                Then("응답 본문의 token이 저장된 최신 token과 같다") {
                    val result = refresh()

                    result.accessToken
                        .shouldNotBeBlank()
                    result.refreshToken shouldBe latestToken.token
                    refreshTokenRepository.findByToken(latestToken.token) shouldBe latestToken
                }
            }
        }
    })
