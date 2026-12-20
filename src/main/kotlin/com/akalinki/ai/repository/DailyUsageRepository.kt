package com.akalinki.ai.repository

import com.akalinki.ai.domain.DailyUsage
import com.akalinki.ai.domain.UsagePeriod
import com.akalinki.ai.dto.AiDailyUsageQuery
import java.time.LocalDate

interface DailyUsageRepository {
    suspend fun insert(dailyUsage: DailyUsage): DailyUsage

    suspend fun findByUserIdAndProviderIdAndUsageDate(
        userProviderId: Long,
        modelId: Long,
        usageDate: LocalDate,
    ): DailyUsage?

    suspend fun findAllByUserProviderAndUsageDate(
        userProviderId: Long,
        modelIds: List<Long>,
        usageDate: LocalDate,
    ): List<DailyUsage>

    suspend fun findSharedUsages(period: UsagePeriod): List<AiDailyUsageQuery>

    suspend fun update(dailyUsage: DailyUsage): DailyUsage
}
