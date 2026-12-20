package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.DailyUsage
import com.arcalinki.ai.domain.UsagePeriod
import com.arcalinki.ai.dto.AiDailyUsageQuery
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
