package com.akalinki.ai.domain

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.text.parseUtcDayStart
import kotlin.time.Instant

class UsagePeriod private constructor(
    val firstDayStart: Instant,
    val lastDayStart: Instant,
) {
    companion object {
        private const val MAX_DAYS = 366

        fun create(
            startDate: String,
            endDate: String,
        ): UsagePeriod {
            val firstDayStart = startDate.parseUtcDayStart()
            val lastDayStart = endDate.parseUtcDayStart()
            (lastDayStart < firstDayStart).requireFalse(ErrorCode.AI_USAGE_PERIOD_INVERTED)
            val days = (lastDayStart - firstDayStart).inWholeDays + 1
            (days <= MAX_DAYS).requireTrue(ErrorCode.AI_USAGE_PERIOD_OVER_MAX)
            return UsagePeriod(firstDayStart = firstDayStart, lastDayStart = lastDayStart)
        }
    }
}
