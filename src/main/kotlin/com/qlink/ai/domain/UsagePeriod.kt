package com.qlink.ai.domain

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.error.requireTrue
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class UsagePeriod private constructor(
    val startDate: LocalDate,
    val endDate: LocalDate,
) {
    companion object {
        private const val MAX_DAYS = 366

        fun create(
            startDate: LocalDate,
            endDate: LocalDate,
        ): UsagePeriod {
            endDate.isBefore(startDate).requireFalse(ErrorCode.AI_USAGE_PERIOD_INVERTED)
            val days = ChronoUnit.DAYS.between(startDate, endDate) + 1
            (days <= MAX_DAYS).requireTrue(ErrorCode.AI_USAGE_PERIOD_OVER_MAX)
            return UsagePeriod(startDate = startDate, endDate = endDate)
        }
    }
}
