package com.arcalinki.appversion.service

import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.copyForTestRole
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class AppVersionAdminValidatorTest :
    BaseServiceTest({
        val validator = koinGet<AppVersionAdminValidator>()
        val users = koinGet<UserRepository>()

        Given("관리자 기능에 접근한 계정") {
            lateinit var userIds: Map<Role, Long>

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userIds =
                    Role.entries.associateWith { role ->
                        val user =
                            UserFixture
                                .createRandomValidUser()
                                .copyForTestRole(role)
                        users
                            .insert(user)
                            .id!!
                    }
            }

            When("ADMIN과 SUPER_ADMIN을 검증하면") {
                val validate =
                    suspend {
                        validator.validate(userIds.getValue(Role.ADMIN))
                        validator.validate(userIds.getValue(Role.SUPER_ADMIN))
                    }

                Then("검증을 통과하고 저장소의 역할이 유지된다") {
                    shouldNotThrowAny { validate() }
                    users
                        .findById(userIds.getValue(Role.ADMIN))
                        ?.role shouldBe Role.ADMIN
                    users
                        .findById(userIds.getValue(Role.SUPER_ADMIN))
                        ?.role shouldBe Role.SUPER_ADMIN
                }
            }

            When("NORMAL을 검증하면") {
                val validate = suspend { validator.validate(userIds.getValue(Role.NORMAL)) }

                Then("관리자 권한이 필요하다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.APP_VERSION_ADMIN_REQUIRED.message,
                    ) { validate() }
                }
            }

            When("GUEST를 검증하면") {
                val validate = suspend { validator.validate(userIds.getValue(Role.GUEST)) }

                Then("관리자 권한이 필요하다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.APP_VERSION_ADMIN_REQUIRED.message,
                    ) { validate() }
                }
            }

            When("존재하지 않는 계정을 검증하면") {
                val validate = suspend { validator.validate(RandomFixture.randomId()) }

                Then("로그인 사용자를 찾을 수 없다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_ADMIN_USER_NOT_FOUND.message) {
                        validate()
                    }
                }
            }
        }
    })
