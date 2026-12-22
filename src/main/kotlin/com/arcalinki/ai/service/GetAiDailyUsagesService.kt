package com.arcalinki.ai.service

import com.arcalinki.ai.domain.UsagePeriod
import com.arcalinki.ai.dto.AiDailyUsageDayItemResponse
import com.arcalinki.ai.dto.AiDailyUsageDayResponse
import com.arcalinki.ai.dto.AiDailyUsageModelResponse
import com.arcalinki.ai.dto.AiDailyUsageQuery
import com.arcalinki.ai.dto.AiDailyUsagesResponse
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class GetAiDailyUsagesService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val dailyUsageRepository: DailyUsageRepository,
) {
    suspend fun getAiDailyUsages(
        loginId: Long,
        startDate: String?,
        endDate: String?,
    ): AiDailyUsagesResponse =
        tx.readOnly {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val requestedStartDate = startDate ?: throw BusinessException(ErrorCode.COMMON_BAD_REQUEST)
            val requestedEndDate = endDate ?: throw BusinessException(ErrorCode.COMMON_BAD_REQUEST)
            val period = UsagePeriod.create(startDate = requestedStartDate, endDate = requestedEndDate)
            val usage = dailyUsageRepository.findSharedUsages(period)
            val models =
                usage
                    .distinctBy(AiDailyUsageQuery::modelId)
                    .sortedWith(compareBy(AiDailyUsageQuery::providerId, AiDailyUsageQuery::modelId))
                    .map {
                        AiDailyUsageModelResponse(
                            providerId = it.providerId,
                            providerType = it.providerType,
                            modelId = it.modelId,
                            model = it.model,
                        )
                    }
            val days =
                usage.groupBy(AiDailyUsageQuery::date).map { (date, rows) ->
                    AiDailyUsageDayResponse(
                        date = date,
                        items =
                            rows.map {
                                AiDailyUsageDayItemResponse(
                                    modelId = it.modelId,
                                    requests = it.requests,
                                    tokens = it.tokens,
                                )
                            },
                    )
                }
            AiDailyUsagesResponse(
                startDate = requestedStartDate,
                endDate = requestedEndDate,
                models = models,
                days = days,
            )
        }
}
