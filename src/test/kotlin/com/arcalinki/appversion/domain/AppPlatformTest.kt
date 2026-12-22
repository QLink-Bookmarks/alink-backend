package com.arcalinki.appversion.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class AppPlatformTest :
    BehaviorSpec({
        Given("경로에서 받은 플랫폼 이름") {
            When("지원하는 플랫폼의 대소문자를 섞으면") {
                val platforms =
                    mapOf(
                        "iOs" to AppPlatform.IOS,
                        "anDroid" to AppPlatform.ANDROID,
                        "exTension" to AppPlatform.EXTENSION,
                    )

                Then("각 플랫폼으로 변환한다") {
                    platforms.forEach { (key, platform) -> AppPlatform.from(key) shouldBe platform }
                }
            }

            When("지원하지 않는 플랫폼을 해석하면") {
                val parse = { AppPlatform.from(RandomFixture.randomUuid()) }

                Then("지원하지 않는 플랫폼 예외를 던진다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.APP_VERSION_INVALID_PLATFORM.message) {
                        parse()
                    }
                }
            }
        }
    })
