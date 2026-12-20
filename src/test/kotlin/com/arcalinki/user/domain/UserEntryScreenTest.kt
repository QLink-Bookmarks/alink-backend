package com.arcalinki.user.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class UserEntryScreenTest :
    BehaviorSpec({
        Given("기본 진입 화면 요청 값") {
            When("HOME 또는 LINKS를 보내면") {
                Then("같은 이름의 진입 화면을 반환한다") {
                    UserEntryScreen.fromRequestName("HOME") shouldBe UserEntryScreen.HOME
                    UserEntryScreen.fromRequestName("LINKS") shouldBe UserEntryScreen.LINKS
                }
            }

            When("지원하지 않는 값을 보내면") {
                val parse = { UserEntryScreen.fromRequestName(RandomFixture.randomFixedSentence(8)) }

                Then("기본 진입 화면 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_ENTRY_SCREEN_NOT_SUPPORTED.message) {
                        parse()
                    }
                }
            }
        }
    })
