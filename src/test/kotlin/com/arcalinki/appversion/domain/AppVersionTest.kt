package com.arcalinki.appversion.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.appversion.AppVersionFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AppVersionTest :
    BehaviorSpec({
        Given("유효한 플랫폼과 버전 범위") {
            val platform =
                AppPlatform.entries
                    .random()
            val versions = VersionRange(latestVersion = AppVersionFixture.randomVersion(), minimumVersion = null)

            When("호스트와 퍼센트 인코딩 경로가 있는 HTTPS 주소를 지정하면") {
                val url = "${AppVersionFixture.randomStoreUrl()}/%ED%82%A4"

                Then("플랫폼, 버전 범위와 주소를 원문 그대로 담는다") {
                    val version = AppVersion(platform = platform, versions = versions, storeUrl = url)
                    version.platform shouldBe platform
                    version.versions shouldBe versions
                    version.storeUrl shouldBe url
                }
            }

            When("스토어 주소가 비었거나 공백뿐이면") {
                val create = { url: String -> AppVersion(platform = platform, versions = versions, storeUrl = url) }

                Then("유효하지 않은 스토어 주소 예외를 던진다") {
                    listOf("", "   ").forEach { url ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_STORE_URL.message) {
                            create(url)
                        }
                    }
                }
            }

            When("상대 주소 또는 HTTP 주소를 지정하면") {
                val create = { url: String -> AppVersion(platform = platform, versions = versions, storeUrl = url) }

                Then("유효하지 않은 스토어 주소 예외를 던진다") {
                    val relativeUrl = "/${RandomFixture.randomUuid()}"
                    val httpUrl =
                        AppVersionFixture
                            .randomStoreUrl()
                            .replaceFirst("https:", "http:")
                    listOf(relativeUrl, httpUrl).forEach { url ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_STORE_URL.message) {
                            create(url)
                        }
                    }
                }
            }

            When("HTTPS 주소에 호스트가 없으면") {
                val url = "https:///${RandomFixture.randomUuid()}"
                val create = { AppVersion(platform = platform, versions = versions, storeUrl = url) }

                Then("유효하지 않은 스토어 주소 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_STORE_URL.message) {
                        create()
                    }
                }
            }

            When("주소를 URI로 해석할 수 없으면") {
                val url = "${AppVersionFixture.randomStoreUrl()}/%zz"
                val create = { AppVersion(platform = platform, versions = versions, storeUrl = url) }

                Then("유효하지 않은 스토어 주소 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_STORE_URL.message) {
                        create()
                    }
                }
            }
        }

        Given("등록된 앱 버전") {
            val platform =
                AppPlatform.entries
                    .random()
            val appVersion = AppVersionFixture.appVersion(platform = platform)

            When("HTTPS가 아닌 스토어 주소로 수정하면") {
                val url =
                    AppVersionFixture
                        .randomStoreUrl()
                        .replaceFirst("https:", "http:")
                val update = { appVersion.update(versions = appVersion.versions, storeUrl = url) }

                Then("유효하지 않은 스토어 주소 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.APP_VERSION_INVALID_STORE_URL.message,
                    ) { update() }
                }
            }
        }
    })
