package com.arcalinki.user.service

import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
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
import com.arcalinki.user.dto.UpdateMySettingsRequest
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe

class UpdateMySettingsServiceTest :
    BaseServiceTest({
        val updateMySettingsService = koinGet<UpdateMySettingsService>()
        val userRepository = koinGet<UserRepository>()
        val aiProviderRepository = koinGet<AiProviderRepository>()
        val availableModelRepository = koinGet<AvailableModelRepository>()

        Given("확인창 생략이 꺼져 있고 다른 설정을 저장한 사용자") {
            lateinit var user: User

            beforeTest {
                val provider =
                    providerFixture(type = AiProviderType.GEMINI, aiProviderRepository = aiProviderRepository)
                val model =
                    modelFixture(providerId = provider.id!!, availableModelRepository = availableModelRepository)
                user =
                    userRepository.insert(
                        UserFixture
                            .createRandomValidUser(entryScreen = UserEntryScreen.LINKS)
                            .changeSettings(
                                theme = UserTheme.DARK,
                                accent = UserAccent.PINK,
                                allowsReminder = false,
                                defaultAiProviderId = provider.id,
                                defaultModelId = model.id,
                            ),
                    )
            }

            When("확인창 생략만 켜면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request = UpdateMySettingsRequest(isForgottenExclusionConfirmSkipped = true),
                        )
                    }

                Then("확인창 생략 값만 true로 저장된다") {
                    shouldNotThrow<BusinessException> { update() }
                    val saved = userRepository.findById(user.id!!)!!

                    saved.isForgottenExclusionConfirmSkipped shouldBe true
                    saved.theme shouldBe user.theme
                    saved.accent shouldBe user.accent
                    saved.allowsReminder shouldBe user.allowsReminder
                    saved.defaultAiProviderId shouldBe user.defaultAiProviderId
                    saved.defaultModelId shouldBe user.defaultModelId
                    saved.entryScreen shouldBe user.entryScreen
                }
            }

            When("확인창 생략 값 없이 리마인더만 바꾸면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request = UpdateMySettingsRequest(allowsReminder = !user.allowsReminder),
                        )
                    }

                Then("확인창 생략 값은 false로 유지된다") {
                    shouldNotThrow<BusinessException> { update() }
                    val saved = userRepository.findById(user.id!!)!!

                    saved.allowsReminder shouldBe !user.allowsReminder
                    saved.isForgottenExclusionConfirmSkipped shouldBe false
                }
            }
        }

        Given("확인창 생략을 켠 사용자") {
            lateinit var user: User

            beforeTest {
                user =
                    userRepository.insert(UserFixture.createRandomValidUser(isForgottenExclusionConfirmSkipped = true))
            }

            When("확인창 생략을 끄면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request = UpdateMySettingsRequest(isForgottenExclusionConfirmSkipped = false),
                        )
                    }

                Then("false로 저장된다") {
                    shouldNotThrow<BusinessException> { update() }
                    userRepository
                        .findById(user.id!!)!!
                        .isForgottenExclusionConfirmSkipped shouldBe false
                }
            }

            When("확인창 생략 값으로 다시 true를 보내면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request = UpdateMySettingsRequest(isForgottenExclusionConfirmSkipped = true),
                        )
                    }

                Then("true로 유지되고 다시 저장하지 않는다") {
                    shouldNotThrow<BusinessException> { update() }
                    val saved = userRepository.findById(user.id!!)!!

                    saved.isForgottenExclusionConfirmSkipped shouldBe true
                    saved.updatedAt shouldBe user.updatedAt
                }
            }

            When("확인창 생략 값으로 null을 보내면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request = UpdateMySettingsRequest(isForgottenExclusionConfirmSkipped = null),
                        )
                    }

                Then("true로 유지된다") {
                    shouldNotThrow<BusinessException> { update() }
                    userRepository
                        .findById(user.id!!)!!
                        .isForgottenExclusionConfirmSkipped shouldBe true
                }
            }
        }

        Given("기본 진입 화면이 HOME인 사용자") {
            lateinit var user: User

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser(entryScreen = UserEntryScreen.HOME))
            }

            When("기본 진입 화면을 LINKS로 변경하면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            user.id!!,
                            UpdateMySettingsRequest(entryScreen = "LINKS"),
                        )
                    }

                Then("LINKS가 저장된다") {
                    shouldNotThrow<BusinessException> { update() }
                    userRepository
                        .findById(user.id!!)!!
                        .entryScreen shouldBe UserEntryScreen.LINKS
                }
            }

            When("진입 화면을 지정하지 않고 테마만 변경하면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            user.id!!,
                            UpdateMySettingsRequest(theme = UserTheme.DARK.responseName),
                        )
                    }

                Then("HOME을 유지한다") {
                    shouldNotThrow<BusinessException> { update() }
                    userRepository
                        .findById(user.id!!)!!
                        .entryScreen shouldBe UserEntryScreen.HOME
                }
            }

            When("LINKS로 바꾸는 같은 요청을 두 번 보내면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            user.id!!,
                            UpdateMySettingsRequest(entryScreen = "LINKS"),
                        )
                    }

                Then("두 번째 요청에도 첫 번째 요청의 설정이 유지된다") {
                    shouldNotThrow<BusinessException> { update() }
                    val first = userRepository.findById(user.id!!)!!
                    shouldNotThrow<BusinessException> { update() }
                    val second = userRepository.findById(user.id!!)!!

                    first.entryScreen shouldBe UserEntryScreen.LINKS
                    second.entryScreen shouldBe UserEntryScreen.LINKS
                    second.updatedAt shouldBe first.updatedAt
                }
            }
        }

        Given("내 설정 변경 서비스 테스트") {
            lateinit var provider: AiProvider
            lateinit var anotherProvider: AiProvider
            lateinit var model: AvailableModel
            lateinit var anotherModel: AvailableModel
            lateinit var user: User

            beforeTest {
                provider = providerFixture(type = AiProviderType.GEMINI, aiProviderRepository = aiProviderRepository)
                anotherProvider =
                    providerFixture(type = AiProviderType.OPENAI, aiProviderRepository = aiProviderRepository)
                model = modelFixture(providerId = provider.id!!, availableModelRepository = availableModelRepository)
                anotherModel =
                    modelFixture(providerId = anotherProvider.id!!, availableModelRepository = availableModelRepository)
                user =
                    userRepository.insert(
                        UserFixture
                            .createRandomValidUser()
                            .copyForSettings(
                                theme = UserTheme.LIGHT,
                                accent = UserAccent.GRAY,
                                allowsReminder = true,
                                defaultAiProviderId = provider.id,
                                defaultModelId = model.id,
                            ),
                    )
            }

            When("일부 설정만 변경하면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request =
                                UpdateMySettingsRequest(
                                    theme = UserTheme.DARK.responseName,
                                    allowsReminder = false,
                                    defaultModelId = anotherModel.id,
                                    defaultProviderId = anotherProvider.id,
                                ),
                        )
                    }

                Then("요청한 설정만 변경하고 나머지는 유지한다") {
                    shouldNotThrow<BusinessException> {
                        update()
                    }

                    val updated = userRepository.findById(user.id!!)!!

                    updated.theme shouldBe UserTheme.DARK
                    updated.accent shouldBe UserAccent.GRAY
                    updated.allowsReminder shouldBe false
                    updated.defaultAiProviderId shouldBe anotherProvider.id
                    updated.defaultModelId shouldBe anotherModel.id
                }
            }

            When("기존 설정과 같은 값으로 요청하면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request =
                                UpdateMySettingsRequest(
                                    theme = user.theme.responseName,
                                    accent = user.accent.responseName,
                                    allowsReminder = user.allowsReminder,
                                    defaultProviderId = user.defaultAiProviderId,
                                    defaultModelId = user.defaultModelId,
                                ),
                        )
                    }

                Then("저장소 update 없이 성공한다") {
                    shouldNotThrow<BusinessException> {
                        update()
                    }

                    val updated = userRepository.findById(user.id!!)!!

                    updated.updatedAt shouldBe user.updatedAt
                }
            }

            When("전체 설정이 null이면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request = UpdateMySettingsRequest(),
                        )
                    }

                Then("변경 없이 성공한다") {
                    shouldNotThrow<BusinessException> {
                        update()
                    }

                    val updated = userRepository.findById(user.id!!)!!

                    updated.theme shouldBe user.theme
                    updated.accent shouldBe user.accent
                    updated.allowsReminder shouldBe user.allowsReminder
                    updated.defaultAiProviderId shouldBe user.defaultAiProviderId
                    updated.defaultModelId shouldBe user.defaultModelId
                    updated.updatedAt shouldBe user.updatedAt
                }
            }

            When("provider만 변경했지만 기존 model이 provider에 속하지 않으면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = user.id!!,
                            request =
                                UpdateMySettingsRequest(
                                    defaultProviderId = anotherProvider.id,
                                ),
                        )
                    }

                Then("모델 소속 불일치 예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.AI_MODEL_DIFFERENT_PROVIDER.message) {
                        update()
                    }
                }
            }

            When("로그인 사용자가 없으면") {
                val update =
                    suspend {
                        updateMySettingsService.updateMySettings(
                            loginId = RandomFixture.randomId(),
                            request =
                                UpdateMySettingsRequest(
                                    theme = UserTheme.DARK.responseName,
                                ),
                        )
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NOT_FOUND.message) {
                        update()
                    }
                }
            }
        }
    })

private suspend fun providerFixture(
    type: AiProviderType,
    aiProviderRepository: AiProviderRepository,
): AiProvider {
    val provider = AiFixture.createRandomValidAiProvider(type = type)
    return aiProviderRepository.findByType(type) ?: aiProviderRepository.insert(provider)
}

private suspend fun modelFixture(
    providerId: Long,
    availableModelRepository: AvailableModelRepository,
): AvailableModel =
    availableModelRepository
        .findAllByProviderId(providerId)
        .firstOrNull()
        ?: availableModelRepository.insert(AiFixture.createRandomAvailableModelOf(providerId = providerId))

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
