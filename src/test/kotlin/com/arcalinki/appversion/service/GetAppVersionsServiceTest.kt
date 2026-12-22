package com.arcalinki.appversion.service

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.dto.AdminAppVersionQuery
import com.arcalinki.appversion.dto.AppVersionsResponse
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.appversion.AppVersionFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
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
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
                AppVersions.deleteAll()
            }

            When("등록된 플랫폼이 없을 때 조회하면") {
                Then("응답과 저장소 목록이 비어 있다") {
                    service
                        .getAppVersions(loginId)
                        .appVersions
                        .shouldBeEmpty()
                    repository
                        .findListQueries()
                        .shouldBeEmpty()
                }
            }

            When("한 플랫폼만 등록한 뒤 조회하면") {
                val release = AppVersionFixture.appVersion(platform = AppPlatform.ANDROID)

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    repository.upsert(appVersion = release, now = RandomFixture.randomPastInstant())
                }

                Then("응답과 저장소에 해당 플랫폼만 같은 값으로 보인다") {
                    val response =
                        service
                            .getAppVersions(loginId)
                            .appVersions
                    val saved = repository.findListQueries()

                    saved shouldBe listOf(release.toAdminQuery())
                    response.map { it.toAdminQuery() } shouldBe saved
                }
            }

            When("세 플랫폼을 모두 등록한 뒤 조회하면") {
                val version = AppVersionFixture.randomVersion()
                val releases =
                    AppPlatform.entries.map {
                        AppVersionFixture.appVersion(platform = it, latestVersion = version, minimumVersion = version)
                    }
                lateinit var saved: List<AdminAppVersionQuery>

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    releases.forEach { repository.upsert(appVersion = it, now = RandomFixture.randomPastInstant()) }
                    saved = repository.findListQueries()
                }

                Then("응답의 최신 버전, 최소 지원 버전과 주소가 세 행과 일치하고 조회 전후 데이터가 같다") {
                    val response =
                        service
                            .getAppVersions(loginId)
                            .appVersions
                    saved shouldContainExactlyInAnyOrder releases.map { it.toAdminQuery() }
                    response.map { it.toAdminQuery() } shouldContainExactlyInAnyOrder saved
                    repository.findListQueries() shouldBe saved
                }
            }
        }
    })

private fun AppVersion.toAdminQuery(): AdminAppVersionQuery =
    AdminAppVersionQuery(
        platform = platform,
        latestVersion = versions.latestVersion,
        minimumVersion = versions.minimumVersion,
        storeUrl = storeUrl,
    )

private fun AppVersionsResponse.Entry.toAdminQuery(): AdminAppVersionQuery =
    AdminAppVersionQuery(
        platform = platform,
        latestVersion = latestVersion,
        minimumVersion = minimumVersion,
        storeUrl = storeUrl,
    )
