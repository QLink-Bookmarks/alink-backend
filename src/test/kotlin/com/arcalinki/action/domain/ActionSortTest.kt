package com.arcalinki.action.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.search.SearchOrder
import com.arcalinki.common.search.SortDirection
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class ActionSortTest :
    BehaviorSpec({
        Given("액션 정렬 요청을 정할 때") {
            When("기준과 방향이 모두 없으면") {
                val actual = ActionSort.of(orderKey = null, order = null)

                Then("만든 날 내림차순이다") {
                    actual.orderKey shouldBe ActionOrderKey.CREATED_AT
                    actual.direction shouldBe SortDirection.DESC
                }
            }

            When("기준만 알림일이면") {
                val actual = ActionSort.of(orderKey = "reminder_at", order = null)

                Then("알림일 오름차순이다") {
                    actual.orderKey shouldBe ActionOrderKey.REMINDER_AT
                    actual.direction shouldBe SortDirection.ASC
                }
            }

            When("기준만 만든 날이면") {
                val actual = ActionSort.of(orderKey = "created_at", order = null)

                Then("만든 날 내림차순이다") {
                    actual.orderKey shouldBe ActionOrderKey.CREATED_AT
                    actual.direction shouldBe SortDirection.DESC
                }
            }

            When("기준만 완료일이면") {
                val actual = ActionSort.of(orderKey = "completed_at", order = null)

                Then("완료일 내림차순이다") {
                    actual.orderKey shouldBe ActionOrderKey.COMPLETED_AT
                    actual.direction shouldBe SortDirection.DESC
                }
            }

            When("방향만 오름차순이면") {
                val actual = ActionSort.of(orderKey = null, order = "asc")

                Then("만든 날 오름차순이다") {
                    actual.orderKey shouldBe ActionOrderKey.CREATED_AT
                    actual.direction shouldBe SortDirection.ASC
                }
            }

            When("각 기준에 반대 방향을 보내면") {
                val actual =
                    listOf("reminder_at" to "desc", "created_at" to "asc", "completed_at" to "asc")
                        .map { (orderKey, order) -> ActionSort.of(orderKey = orderKey, order = order) }

                Then("그 기준·방향이다") {
                    actual.map { it.orderKey to it.direction } shouldBe
                        listOf(
                            ActionOrderKey.REMINDER_AT to SortDirection.DESC,
                            ActionOrderKey.CREATED_AT to SortDirection.ASC,
                            ActionOrderKey.COMPLETED_AT to SortDirection.ASC,
                        )
                }
            }

            When("기존 값 latest이면") {
                val actual = ActionSort.of(orderKey = null, order = "latest")

                Then("만든 날 내림차순이다") {
                    actual.orderKey shouldBe ActionOrderKey.CREATED_AT
                    actual.direction shouldBe SortDirection.DESC
                }
            }

            When("기존 값 earliest·laxico·similar이면") {
                val ofs = listOf("earliest", "laxico", "similar").map { { ActionSort.of(orderKey = null, order = it) } }

                Then("예외를 반환한다") {
                    ofs.forEach { of ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_SORT_ORDER.message) {
                            of()
                        }
                    }
                }
            }

            When("기준과 기존 값을 함께 보내면") {
                val of = { ActionSort.of(orderKey = "created_at", order = "latest") }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_SORT_ORDER.message) {
                        of()
                    }
                }
            }

            When("링크 기준처럼 지원하지 않는 기준이면") {
                val ofs = listOf("title", "similarity").map { { ActionSort.of(orderKey = it, order = null) } }

                Then("예외를 반환한다") {
                    ofs.forEach { of ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_SORT_ORDER.message) {
                            of()
                        }
                    }
                }
            }

            When("지원하지 않는 방향 값이면") {
                val of = { ActionSort.of(orderKey = "reminder_at", order = "unknown") }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_SORT_ORDER.message) {
                        of()
                    }
                }
            }
        }

        Given("만든 날 내림차순 정렬") {
            val sort = ActionSort.of(orderKey = null, order = null)

            When("같은 기준·방향의 커서이면") {
                val validate = {
                    sort.validateCursor(
                        orderKey = ActionOrderKey.CREATED_AT,
                        direction = SortDirection.DESC,
                        order = null,
                    )
                }

                Then("예외 없이 통과한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("기존 값 LATEST만 든 커서이면") {
                val validate = { sort.validateCursor(orderKey = null, direction = null, order = SearchOrder.LATEST) }

                Then("예외 없이 통과한다") {
                    shouldNotThrow<BusinessException> { validate() }
                }
            }

            When("기존 값 EARLIEST만 든 커서이면") {
                val validate = { sort.validateCursor(orderKey = null, direction = null, order = SearchOrder.EARLIEST) }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_CURSOR_ORDER_MISMATCH.message) {
                        validate()
                    }
                }
            }

            When("기준이 다른 커서이면") {
                val validate = {
                    sort.validateCursor(
                        orderKey = ActionOrderKey.REMINDER_AT,
                        direction = SortDirection.DESC,
                        order = null,
                    )
                }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_CURSOR_ORDER_MISMATCH.message) {
                        validate()
                    }
                }
            }

            When("방향이 다른 커서이면") {
                val validate = {
                    sort.validateCursor(
                        orderKey = ActionOrderKey.CREATED_AT,
                        direction = SortDirection.ASC,
                        order = null,
                    )
                }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_CURSOR_ORDER_MISMATCH.message) {
                        validate()
                    }
                }
            }
        }
    })
