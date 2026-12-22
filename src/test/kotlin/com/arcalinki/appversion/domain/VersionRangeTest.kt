package com.arcalinki.appversion.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.appversion.AppVersionFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class VersionRangeTest :
    BehaviorSpec({
        Given("최신 버전과 선택적인 최소 지원 버전") {
            When("최소 지원 버전이 null이면") {
                val latest = AppVersionFixture.randomVersion()

                Then("최신 버전 원문과 null을 유지한다") {
                    val versions = VersionRange(latestVersion = latest, minimumVersion = null)
                    versions.latestVersion shouldBe latest
                    versions.minimumVersion shouldBe null
                }
            }

            When("최소가 2.9.0이고 최신이 2.10.0이면") {
                Then("두 버전을 그대로 담는다") {
                    val versions = VersionRange(latestVersion = "2.10.0", minimumVersion = "2.9.0")
                    versions.latestVersion shouldBe "2.10.0"
                    versions.minimumVersion shouldBe "2.9.0"
                }
            }

            When("두 버전이 같으면") {
                val version = AppVersionFixture.randomVersion()

                Then("같은 값을 양쪽에 담는다") {
                    val versions = VersionRange(latestVersion = version, minimumVersion = version)
                    versions.latestVersion shouldBe version
                    versions.minimumVersion shouldBe version
                }
            }

            When("최소가 2.02.0이고 최신이 2.2이면") {
                Then("같은 버전으로 판단하고 원문을 유지한다") {
                    val versions = VersionRange(latestVersion = "2.2", minimumVersion = "2.02.0")
                    versions.latestVersion shouldBe "2.2"
                    versions.minimumVersion shouldBe "2.02.0"
                }
            }

            When("최소의 마지막 구간이 최신보다 1만큼 크면") {
                val prefix = AppVersionFixture.randomVersion()
                val segment = RandomFixture.randomInt(min = 1, max = 98)
                val create = {
                    VersionRange(
                        latestVersion = "$prefix.$segment",
                        minimumVersion = "$prefix.${segment + 1}",
                    )
                }

                Then("최소가 최신보다 높다는 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_MINIMUM_ABOVE_LATEST.message) {
                        create()
                    }
                }
            }

            When("최소가 2.10이고 최신이 2.9이면") {
                val create = { VersionRange(latestVersion = "2.9", minimumVersion = "2.10") }

                Then("최소가 최신보다 높다는 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_MINIMUM_ABOVE_LATEST.message) {
                        create()
                    }
                }
            }

            When("정수 범위를 넘는 두 구간에서 최소 쪽이 1만큼 크면") {
                val prefix = AppVersionFixture.randomVersion()
                val create = {
                    VersionRange(
                        latestVersion = "$prefix.100000000000000000000",
                        minimumVersion = "$prefix.100000000000000000001",
                    )
                }

                Then("정밀도를 유지해 최소가 최신보다 높다는 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_MINIMUM_ABOVE_LATEST.message) {
                        create()
                    }
                }
            }

            When("최신이 빈 문자열이거나 공백뿐이면") {
                val create = { latest: String -> VersionRange(latestVersion = latest, minimumVersion = null) }

                Then("버전 형식 예외를 던진다") {
                    listOf("", "   ").forEach { latest ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_VERSION.message) {
                            create(latest)
                        }
                    }
                }
            }

            When("최소가 빈 문자열이면") {
                val latest = AppVersionFixture.randomVersion()
                val create = { VersionRange(latestVersion = latest, minimumVersion = "") }

                Then("버전 형식 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_VERSION.message) {
                        create()
                    }
                }
            }

            When("처음이나 끝 또는 연속된 점 사이에 빈 구간이 있으면") {
                val version = AppVersionFixture.randomVersion()
                val segment = RandomFixture.randomPositive()
                val create = { latest: String -> VersionRange(latestVersion = latest, minimumVersion = null) }

                Then("버전 형식 예외를 던진다") {
                    listOf(".$version", "$version.", "$version..$segment").forEach { latest ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_VERSION.message) {
                            create(latest)
                        }
                    }
                }
            }

            When("구간에 공백, 부호, 접미사 또는 ASCII 이외의 숫자가 있으면") {
                val version = AppVersionFixture.randomVersion()
                val segment = RandomFixture.randomPositive()
                val invalidVersions = listOf("$version. $segment", "$version.+$segment", "$version-alpha", "$version.１")
                val create = { latest: String -> VersionRange(latestVersion = latest, minimumVersion = null) }

                Then("버전 형식 예외를 던진다") {
                    invalidVersions.forEach { latest ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_VERSION.message) {
                            create(latest)
                        }
                    }
                }
            }
        }
    })
