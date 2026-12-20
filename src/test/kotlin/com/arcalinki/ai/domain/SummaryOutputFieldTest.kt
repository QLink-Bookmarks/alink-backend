package com.arcalinki.ai.domain

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class SummaryOutputFieldTest :
    BehaviorSpec({
        Given("모든 제공자의 요약 출력 필드") {
            When("폴더의 null 허용 여부를 확인하면") {
                Then("null을 허용한다") {
                    SummaryOutputField.FOLDER_ID
                        .isNullable() shouldBe true
                }
            }

            When("액션 알림 시각의 null 허용 여부를 확인하면") {
                Then("null을 허용한다") {
                    SummaryOutputField.ACTION_REMINDER_AT
                        .isNullable() shouldBe true
                }
            }

            When("그 밖의 필드의 null 허용 여부를 확인하면") {
                Then("null을 허용하지 않는다") {
                    val nullableFields = setOf(SummaryOutputField.FOLDER_ID, SummaryOutputField.ACTION_REMINDER_AT)
                    (SummaryOutputField.entries - nullableFields).forEach { it.isNullable() shouldBe false }
                }
            }
        }
    })
