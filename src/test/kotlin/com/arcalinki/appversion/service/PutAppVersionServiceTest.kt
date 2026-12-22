package com.arcalinki.appversion.service

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.dto.AdminAppVersionQuery
import com.arcalinki.appversion.dto.AppVersionQuery
import com.arcalinki.appversion.dto.PutAppVersionRequest
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.appversion.AppVersionFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.core.test.TestType
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select
import kotlin.time.toKotlinInstant

class PutAppVersionServiceTest :
    BaseServiceTest({
        val service = koinGet<PutAppVersionService>()
        val repository = koinGet<AppVersionRepository>()
        val users = koinGet<UserRepository>()

        suspend fun assertRelease(
            platform: AppPlatform,
            request: PutAppVersionRequest,
        ) {
            repository.findQuery(platform) shouldBe
                AppVersionQuery(
                    latestVersion = request.latestVersion,
                    minimumVersion = request.minimumVersion,
                    storeUrl = request.storeUrl,
                )
            repository
                .findListQueries()
                .single { it.platform == platform } shouldBe
                AdminAppVersionQuery(
                    platform = platform,
                    latestVersion = request.latestVersion,
                    minimumVersion = request.minimumVersion,
                    storeUrl = request.storeUrl,
                )
        }

        Given("관리자 권한이 있는 사용자") {
            var loginId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                loginId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
            }

            When("미등록 플랫폼에 최소 지원 버전 없이 저장하면") {
                val request =
                    AppVersionFixture
                        .appVersion(platform = AppPlatform.ANDROID)
                        .toPutRequest()
                val save = suspend { service.putAppVersion(loginId = loginId, id = "Android", request = request) }

                Then("해당 플랫폼이 한 행 생기고 단건과 목록의 최소 지원 버전이 null이다") {
                    repository.findQuery(AppPlatform.ANDROID) shouldBe null
                    shouldNotThrowAny { save() }
                    assertRelease(platform = AppPlatform.ANDROID, request = request)
                }
            }

            When("등록된 플랫폼의 최신 버전, 최소 지원 버전과 주소를 교체하면") {
                val saved =
                    AppVersionFixture.appVersion(
                        platform = AppPlatform.IOS,
                        latestVersion = "1.${AppVersionFixture.randomVersion()}",
                        minimumVersion = "0.${AppVersionFixture.randomVersion()}",
                    )
                val other = AppVersionFixture.appVersion(platform = AppPlatform.EXTENSION)
                val request =
                    PutAppVersionRequest(
                        latestVersion = "3.${AppVersionFixture.randomVersion()}",
                        minimumVersion = "2.${AppVersionFixture.randomVersion()}",
                        storeUrl = AppVersionFixture.randomStoreUrl(),
                    )
                val save = suspend { service.putAppVersion(loginId = loginId, id = "ios", request = request) }

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    repository.upsert(appVersion = saved, now = RandomFixture.randomPastInstant())
                    repository.upsert(appVersion = other, now = RandomFixture.randomPastInstant())
                }

                Then("단건과 목록에 새 값이 반영되고 해당 행의 수정 시각만 갱신된다") {
                    val createdAt = timesFor(AppPlatform.IOS).first
                    val updatedAt = timesFor(AppPlatform.IOS).second
                    val otherTimes = timesFor(AppPlatform.EXTENSION)

                    shouldNotThrowAny { save() }

                    assertRelease(platform = AppPlatform.IOS, request = request)
                    assertRelease(platform = AppPlatform.EXTENSION, request = other.toPutRequest())
                    val (createdAfter, updatedAfter) = timesFor(AppPlatform.IOS)
                    createdAfter shouldBe createdAt
                    updatedAfter shouldBeGreaterThan updatedAt
                    timesFor(AppPlatform.EXTENSION) shouldBe otherTimes
                }
            }

            When("기존 최소 지원 버전을 null로 바꿔 저장하면") {
                val version = AppVersionFixture.randomVersion()
                val saved =
                    AppVersionFixture.appVersion(
                        platform = AppPlatform.ANDROID,
                        latestVersion = version,
                        minimumVersion = version,
                    )
                val request =
                    saved
                        .toPutRequest()
                        .copy(minimumVersion = null)
                val save = suspend { service.putAppVersion(loginId = loginId, id = "android", request = request) }

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    repository.upsert(appVersion = saved, now = RandomFixture.randomPastInstant())
                }

                Then("저장소 단건과 목록의 최소 지원 버전이 null이다") {
                    shouldNotThrowAny { save() }
                    assertRelease(platform = AppPlatform.ANDROID, request = request)
                }
            }

            When("같은 플랫폼에 같은 요청을 두 번 저장하면") {
                val request =
                    AppVersionFixture
                        .appVersion(platform = AppPlatform.ANDROID)
                        .toPutRequest()
                val save = suspend { service.putAppVersion(loginId = loginId, id = "android", request = request) }

                Then("한 행만 남고 첫 저장의 값과 두 시각이 유지된다") {
                    shouldNotThrowAny { save() }
                    val firstTimes = timesFor(AppPlatform.ANDROID)
                    val firstList = repository.findListQueries()
                    val firstRelease = repository.findQuery(AppPlatform.ANDROID)

                    shouldNotThrowAny { save() }

                    assertRelease(platform = AppPlatform.ANDROID, request = request)
                    repository.findQuery(AppPlatform.ANDROID) shouldBe firstRelease
                    repository.findListQueries() shouldBe firstList
                    timesFor(AppPlatform.ANDROID) shouldBe firstTimes
                }
            }
        }
    })

private fun AppVersion.toPutRequest(): PutAppVersionRequest =
    PutAppVersionRequest(
        latestVersion = versions.latestVersion,
        minimumVersion = versions.minimumVersion,
        storeUrl = storeUrl,
    )

private fun timesFor(platform: AppPlatform) =
    AppVersions
        .select(AppVersions.createdAt, AppVersions.updatedAt)
        .where { AppVersions.platform eq platform }
        .single()
        .let { it[AppVersions.createdAt].toKotlinInstant() to it[AppVersions.updatedAt].toKotlinInstant() }
