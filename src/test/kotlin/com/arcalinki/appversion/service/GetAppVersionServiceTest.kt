package com.arcalinki.appversion.service

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.dto.AppVersionQuery
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.appversion.repository.table.AppVersions
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.appversion.AppVersionFixture
import com.arcalinki.support.koinGet
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.update

class GetAppVersionServiceTest :
    BaseServiceTest({
        val service = koinGet<GetAppVersionService>()
        val repository = koinGet<AppVersionRepository>()

        Given("여러 플랫폼에 서로 다른 출시 정보가 등록된 상태") {
            val latest = AppVersionFixture.randomVersion()
            val ios =
                AppVersionFixture.appVersion(
                    platform = AppPlatform.IOS,
                    latestVersion = latest,
                    minimumVersion = latest,
                )
            lateinit var releases: Map<AppPlatform, AppVersionQuery?>

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                AppVersions.update(where = { AppVersions.platform eq ios.platform }) {
                    it[latestVersion] = ios.versions.latestVersion
                    it[minimumVersion] = ios.versions.minimumVersion
                    it[storeUrl] = ios.storeUrl
                }
                releases =
                    AppPlatform.entries
                        .associateWith { repository.findQuery(it) }
            }

            When("로그인 정보 없이 등록된 플랫폼을 조회하면") {
                Then("해당 플랫폼의 출시 정보가 저장소와 일치하고 등록된 행이 유지된다") {
                    val response = service.getAppVersion("ios")
                    val stored = repository.findQuery(AppPlatform.IOS)!!
                    response.latestVersion shouldBe stored.latestVersion
                    response.minimumVersion shouldBe stored.minimumVersion
                    response.storeUrl shouldBe stored.storeUrl

                    service
                        .getAppVersion("extension")
                        .minimumVersion shouldBe null
                    AppPlatform.entries
                        .associateWith { repository.findQuery(it) } shouldBe releases
                }
            }

            When("유효하지만 미등록인 플랫폼을 조회하면") {
                val getAppVersion = suspend { service.getAppVersion("android") }

                Then("등록된 앱 버전을 찾을 수 없다는 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_NOT_FOUND.message) {
                        getAppVersion()
                    }
                }
            }
        }
    })
