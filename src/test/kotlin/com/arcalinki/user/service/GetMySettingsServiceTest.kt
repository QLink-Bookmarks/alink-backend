package com.arcalinki.user.service

import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.auth.domain.AuthProvider
import com.arcalinki.auth.domain.AuthProviderType
import com.arcalinki.auth.repository.AuthProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.domain.UserAccent
import com.arcalinki.user.domain.UserEntryScreen
import com.arcalinki.user.domain.UserTheme
import com.arcalinki.user.dto.UserAuthProviderResponse
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe

class GetMySettingsServiceTest :
    BaseServiceTest({
        val getMySettingsService = koinGet<GetMySettingsService>()
        val userRepository = koinGet<UserRepository>()
        val aiProviderRepository = koinGet<AiProviderRepository>()
        val availableModelRepository = koinGet<AvailableModelRepository>()
        val authProviderRepository = koinGet<AuthProviderRepository>()

        Given("확인창 생략을 저장한 적 없는 사용자") {
            lateinit var user: User

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("설정을 조회하면") {
                Then("확인창 생략 값은 false다") {
                    getMySettingsService
                        .getMySettings(user.id!!)
                        .behavior.isForgottenExclusionConfirmSkipped shouldBe
                        false
                }
            }
        }

        Given("확인창 생략을 켠 사용자와 다른 사용자") {
            lateinit var user: User
            lateinit var otherUser: User

            beforeTest {
                user =
                    userRepository.insert(UserFixture.createRandomValidUser(isForgottenExclusionConfirmSkipped = true))
                otherUser = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("각자 설정을 조회하면") {
                Then("설정을 켠 사용자만 true를 반환한다") {
                    getMySettingsService
                        .getMySettings(user.id!!)
                        .behavior.isForgottenExclusionConfirmSkipped shouldBe
                        true
                    getMySettingsService
                        .getMySettings(
                            otherUser.id!!,
                        ).behavior.isForgottenExclusionConfirmSkipped shouldBe
                        false
                }
            }
        }

        Given("기본 진입 화면을 저장한 적 없는 사용자") {
            lateinit var user: User

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("설정을 조회하면") {
                Then("HOME을 반환한다") {
                    getMySettingsService
                        .getMySettings(user.id!!)
                        .behavior.entryScreen shouldBe "HOME"
                }
            }
        }

        Given("기본 진입 화면을 LINKS로 저장한 사용자") {
            lateinit var user: User

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser(entryScreen = UserEntryScreen.LINKS))
            }

            When("설정을 조회하면") {
                Then("LINKS를 반환한다") {
                    getMySettingsService
                        .getMySettings(user.id!!)
                        .behavior.entryScreen shouldBe "LINKS"
                }
            }
        }

        Given("내 설정 조회 서비스 테스트") {
            lateinit var provider: AiProvider
            lateinit var model: AvailableModel
            lateinit var user: User

            beforeTest {
                val randomProvider = AiFixture.createRandomValidAiProvider()
                provider = aiProviderRepository.findByType(randomProvider.type)
                    ?: aiProviderRepository.insert(randomProvider)
                model =
                    availableModelRepository
                        .findAllByProviderId(provider.id!!)
                        .firstOrNull()
                        ?: availableModelRepository.insert(
                            AiFixture.createRandomAvailableModelOf(providerId = provider.id!!),
                        )
                user =
                    userRepository.insert(
                        UserFixture
                            .createRandomValidUser()
                            .copyForSettings(
                                theme = UserTheme.DARK,
                                accent = UserAccent.PINK,
                                allowsReminder = false,
                                defaultAiProviderId = provider.id,
                                defaultModelId = model.id,
                            ),
                    )
            }

            When("현재 로그인 사용자의 설정을 조회하면") {
                val get =
                    suspend {
                        getMySettingsService.getMySettings(loginId = user.id!!)
                    }

                Then("화면, 동작, AI 기본 설정을 반환한다") {
                    val response = get()

                    response.display.theme shouldBe UserTheme.DARK.responseName
                    response.display.accent shouldBe UserAccent.PINK.responseName
                    response.behavior.allowsReminderNotification shouldBe false
                    response.ai.defaultProvider.id shouldBe provider.id
                    response.ai.defaultProvider.type shouldBe provider.type.name
                    response.ai.defaultModel.id shouldBe model.id
                    response.ai.defaultModel.model shouldBe model.model
                }
            }

            When("연동된 인증 제공자가 있으면") {
                lateinit var kakao: AuthProvider
                lateinit var naver: AuthProvider

                beforeTest {
                    kakao =
                        authProviderRepository.insert(
                            AuthProvider(
                                userId = user.id!!,
                                providerType = AuthProviderType.KAKAO,
                                providerId = "kakao-${RandomFixture.randomId()}",
                            ),
                        )
                    naver =
                        authProviderRepository.insert(
                            AuthProvider(
                                userId = user.id!!,
                                providerType = AuthProviderType.NAVER,
                                providerId = "naver-${RandomFixture.randomId()}",
                            ),
                        )
                }

                Then("연동된 인증 제공자 목록을 반환한다") {
                    val response = getMySettingsService.getMySettings(loginId = user.id!!)

                    response.providers shouldContainExactlyInAnyOrder
                        listOf(
                            UserAuthProviderResponse(id = kakao.id!!, type = AuthProviderType.KAKAO.name),
                            UserAuthProviderResponse(id = naver.id!!, type = AuthProviderType.NAVER.name),
                        )
                }
            }

            When("로그인 사용자가 없으면") {
                val get =
                    suspend {
                        getMySettingsService.getMySettings(loginId = RandomFixture.randomId())
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NOT_FOUND.message) {
                        get()
                    }
                }
            }
        }
    })

private fun User.copyForSettings(
    theme: UserTheme,
    accent: UserAccent,
    allowsReminder: Boolean,
    defaultAiProviderId: Long?,
    defaultModelId: Long?,
): User =
    User(
        id = id,
        username = username,
        nickname = nickname,
        role = role,
        avatarUrl = avatarUrl,
        avatarEmoji = avatarEmoji,
        theme = theme,
        accent = accent,
        allowsReminder = allowsReminder,
        defaultAiProviderId = defaultAiProviderId,
        defaultModelId = defaultModelId,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
