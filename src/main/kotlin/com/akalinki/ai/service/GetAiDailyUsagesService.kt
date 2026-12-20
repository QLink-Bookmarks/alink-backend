package com.akalinki.ai.service

import com.akalinki.ai.domain.UsagePeriod
import com.akalinki.ai.dto.AiDailyUsageDayItemResponse
import com.akalinki.ai.dto.AiDailyUsageDayResponse
import com.akalinki.ai.dto.AiDailyUsageModelResponse
import com.akalinki.ai.dto.AiDailyUsageQuery
import com.akalinki.ai.dto.AiDailyUsagesResponse
import com.akalinki.ai.repository.DailyUsageRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner

class GetAiDailyUsagesService(
    private val tx: TransactionRunner,
    private val adminValidator: AiAdminValidator,
    private val dailyUsageRepository: DailyUsageRepository,
) {
    suspend fun getAiDailyUsages(
        loginId: Long,
        startDate: String?,
        endDate: String?,
    ): AiDailyUsagesResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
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
