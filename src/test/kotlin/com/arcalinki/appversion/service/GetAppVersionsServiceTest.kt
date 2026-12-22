package com.arcalinki.appversion.service

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.dto.AppVersionResponse
import com.arcalinki.appversion.dto.AppVersionsResponse
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.appversion.AppVersionFixture
import com.arcalinki.support.fixture.copyForTestRole
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.jetbrains.exposed.v1.jdbc.deleteAll

class GetAppVersionsServiceTest :
    BaseServiceTest({
        val service = koinGet<GetAppVersionsService>()
        val repository = koinGet<AppVersionRepository>()
        val users = koinGet<UserRepository>()

        Given("관리자 권한이 있는 사용자") {
            var loginId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                loginId =
                    users
                        .insert(
                            UserFixture
                                .createRandomValidUser()
                                .copyForTestRole(Role.ADMIN),
                        ).id!!
                AppVersions.deleteAll()
            }

            When("등록된 플랫폼이 없을 때 조회하면") {
                Then("응답과 저장소 목록이 비어 있다") {
                    service
                        .getAppVersions(loginId)
                        .appVersions
                        .shouldBeEmpty()
                    repository
                        .findAll()
                        .shouldBeEmpty()
                }
            }

            When("한 플랫폼만 등록한 뒤 조회하면") {
                val release = AppVersionFixture.appVersion(platform = AppPlatform.ANDROID)

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    repository.insert(appVersion = release, now = RandomFixture.randomPastInstant())
                }

                Then("응답과 저장소에 해당 플랫폼만 같은 값으로 보인다") {
                    val response =
                        service
                            .getAppVersions(loginId)
                            .appVersions
                    val saved = repository.findAll()

                    saved shouldBe listOf(release)
                    response shouldBe saved.map { it.toExpectedResponse() }
                }
            }

            When("세 플랫폼을 모두 등록한 뒤 조회하면") {
                val version = AppVersionFixture.randomVersion()
                val releases =
                    AppPlatform.entries.map {
                        AppVersionFixture.appVersion(platform = it, latestVersion = version, minimumVersion = version)
                    }
                lateinit var saved: List<AppVersion>

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    releases.forEach { repository.insert(appVersion = it, now = RandomFixture.randomPastInstant()) }
                    saved = repository.findAll()
                }

                Then("응답의 최신 버전, 최소 지원 버전과 주소가 세 행과 일치하고 조회 전후 데이터가 같다") {
                    val response =
                        service
                            .getAppVersions(loginId)
                            .appVersions
                    saved shouldContainExactlyInAnyOrder releases
                    response shouldContainExactlyInAnyOrder saved.map { it.toExpectedResponse() }
                    repository.findAll() shouldBe saved
                }
            }
        }

        Given("관리자 권한을 확인해야 하는 요청") {
            lateinit var regularUserIds: List<Long>

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                regularUserIds =
                    listOf(Role.NORMAL, Role.GUEST).map { role ->
                        users
                            .insert(
                                UserFixture
                                    .createRandomValidUser()
                                    .copyForTestRole(role),
                            ).id!!
                    }
            }

            When("NORMAL 또는 GUEST가 목록을 조회하면") {
                val getAppVersions: suspend (
                    Long,
                ) -> AppVersionsResponse = { loginId -> service.getAppVersions(loginId) }

                Then("관리자 권한이 필요하다는 예외가 발생한다") {
                    regularUserIds.forEach { loginId ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.AUTH_ADMIN_REQUIRED.message) {
                            getAppVersions(loginId)
                        }
                    }
                }
            }

            When("계정이 존재하지 않는 사용자가 목록을 조회하면") {
                val getAppVersions = suspend { service.getAppVersions(RandomFixture.randomId()) }

                Then("로그인 사용자를 찾을 수 없다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NOT_FOUND.message) { getAppVersions() }
                }
            }
        }
    })

private fun AppVersion.toExpectedResponse(): AppVersionResponse =
    AppVersionResponse(
        platform = platform,
        latestVersion = versions.latestVersion,
        minimumVersion = versions.minimumVersion,
        storeUrl = storeUrl,
    )
