package com.arcalinki.user.domain

import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.copyForTestRole
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class UserTest :
    BehaviorSpec({
        Given("사용자 역할") {
            When("ADMIN과 SUPER_ADMIN의 관리자 권한을 확인하면") {
                val admins =
                    listOf(Role.ADMIN, Role.SUPER_ADMIN).map { role ->
                        UserFixture
                            .createRandomValidUser()
                            .copyForTestRole(role)
                    }
                val validate = { admins.forEach { it.validateAdmin() } }

                Then("모두 관리자이고 검증을 통과한다") {
                    shouldNotThrowAny { validate() }
                    admins.forEach { it.isAdmin shouldBe true }
                }
            }

            When("NORMAL과 GUEST의 관리자 권한을 확인하면") {
                val users =
                    listOf(Role.NORMAL, Role.GUEST).map { role ->
                        UserFixture
                            .createRandomValidUser()
                            .copyForTestRole(role)
                    }
                val validate = { user: User -> user.validateAdmin() }

                Then("모두 관리자 권한이 필요하다는 예외가 발생한다") {
                    users.forEach { user ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.AUTH_ADMIN_REQUIRED.message) {
                            validate(user)
                        }
                        user.isAdmin shouldBe false
                    }
                }
            }
        }

        Given("새로 만든 사용자") {
            When("기본 진입 화면을 지정하지 않으면") {
                Then("홈이 기본 진입 화면이다") {
                    val user =
                        User(
                            username = "user-${RandomFixture.randomId()}",
                            nickname = RandomFixture.randomSentenceWithMax(50),
                        )

                    user.entryScreen shouldBe UserEntryScreen.HOME
                }
            }
        }

        Given("기본 진입 화면이 홈인 사용자") {
            val user = UserFixture.createRandomValidUser(entryScreen = UserEntryScreen.HOME)

            When("기본 진입 화면을 링크로 변경하면") {
                Then("바뀐 설정을 반환한다") {
                    val changed =
                        user.changeSettings(
                            theme = null,
                            accent = null,
                            allowsReminder = null,
                            defaultAiProviderId = null,
                            defaultModelId = null,
                            entryScreen = UserEntryScreen.LINKS,
                        )

                    changed.entryScreen shouldBe UserEntryScreen.LINKS
                }
            }

            When("테마만 변경하면") {
                Then("기본 진입 화면을 유지한다") {
                    val changed =
                        user.changeSettings(
                            theme = UserTheme.DARK,
                            accent = null,
                            allowsReminder = null,
                            defaultAiProviderId = null,
                            defaultModelId = null,
                        )

                    changed.entryScreen shouldBe UserEntryScreen.HOME
                }
            }

            When("기본 진입 화면만 다른 설정을 비교하면") {
                Then("설정이 서로 다르다") {
                    val changed =
                        user.changeSettings(
                            theme = null,
                            accent = null,
                            allowsReminder = null,
                            defaultAiProviderId = null,
                            defaultModelId = null,
                            entryScreen = UserEntryScreen.LINKS,
                        )

                    user.hasSameSettings(changed) shouldBe false
                }
            }
        }

        Given("사용자 프로필 수정 테스트") {
            val user = UserFixture.createRandomValidUser()

            When("유효한 값으로 수정하면") {
                val update = {
                    user.changeProfile(
                        username = "user${RandomFixture.randomId()}",
                        nickname = RandomFixture.randomSentenceWithMax(50),
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = RandomFixture.randomEmoji(),
                    )
                }

                Then("성공한다") {
                    shouldNotThrowAny {
                        update()
                    }
                }
            }

            When("사용자 이름이 비어 있으면") {
                val update = {
                    user.changeProfile(
                        username = " ",
                        nickname = RandomFixture.randomSentenceWithMax(50),
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = RandomFixture.randomEmoji(),
                    )
                }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_USERNAME_BLANK.message) {
                        update()
                    }
                }
            }

            When("사용자 이름이 최소 길이보다 짧으면") {
                val update = {
                    user.changeProfile(
                        username = RandomFixture.randomFixedSentence(2),
                        nickname = RandomFixture.randomSentenceWithMax(50),
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = RandomFixture.randomEmoji(),
                    )
                }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_USERNAME_UNDER_MIN.message) {
                        update()
                    }
                }
            }

            When("사용자 이름이 최대 길이를 초과하면") {
                val update = {
                    user.changeProfile(
                        username = RandomFixture.randomFixedSentence(101),
                        nickname = RandomFixture.randomSentenceWithMax(50),
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = RandomFixture.randomEmoji(),
                    )
                }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_USERNAME_OVER_MAX.message) {
                        update()
                    }
                }
            }

            When("닉네임이 비어 있으면") {
                val update = {
                    user.changeProfile(
                        username = "user${RandomFixture.randomId()}",
                        nickname = " ",
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = RandomFixture.randomEmoji(),
                    )
                }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NICKNAME_BLANK.message) {
                        update()
                    }
                }
            }

            When("닉네임이 최대 길이를 초과하면") {
                val update = {
                    user.changeProfile(
                        username = "user${RandomFixture.randomId()}",
                        nickname = RandomFixture.randomFixedSentence(51),
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = RandomFixture.randomEmoji(),
                    )
                }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NICKNAME_OVER_MAX.message) {
                        update()
                    }
                }
            }

            When("프로필 이모지 길이가 최대 길이를 초과하면") {
                val update = {
                    user.changeProfile(
                        username = "user${RandomFixture.randomId()}",
                        nickname = RandomFixture.randomSentenceWithMax(50),
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = RandomFixture.randomFixedSentence(21),
                    )
                }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_AVATAR_EMOJI_OVER_MAX.message) {
                        update()
                    }
                }
            }

            When("프로필 이모지 형식이 잘못되면") {
                val update = {
                    user.changeProfile(
                        username = "user${RandomFixture.randomId()}",
                        nickname = RandomFixture.randomSentenceWithMax(50),
                        avatarUrl = RandomFixture.randomUrl(),
                        avatarEmoji = "avatar",
                    )
                }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_AVATAR_EMOJI_INVALID.message) {
                        update()
                    }
                }
            }
        }
    })
