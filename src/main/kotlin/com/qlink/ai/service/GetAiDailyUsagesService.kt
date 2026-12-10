package com.qlink.ai.service

import com.qlink.ai.domain.UsagePeriod
import com.qlink.ai.dto.AiDailyUsageDayItemResponse
import com.qlink.ai.dto.AiDailyUsageDayResponse
import com.qlink.ai.dto.AiDailyUsageModelResponse
import com.qlink.ai.dto.AiDailyUsageQuery
import com.qlink.ai.dto.AiDailyUsagesResponse
import com.qlink.ai.repository.DailyUsageRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.text.parseUtcDayStart
import com.qlink.common.transaction.TransactionRunner
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.toJavaInstant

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
            val startInstant = requestedStartDate.parseUtcDayStart().toJavaInstant()
            val endInstant = requestedEndDate.parseUtcDayStart().toJavaInstant()
            val period =
                UsagePeriod.create(
                    startDate = LocalDate.ofInstant(startInstant, ZoneOffset.UTC),
                    endDate = LocalDate.ofInstant(endInstant, ZoneOffset.UTC),
                )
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
                        date = date.toString(),
                        items =
                            rows.map {
                                AiDailyUsageDayItemResponse(modelId = it.modelId, requests = it.requests, tokens = it.tokens)
                            },
                    )
                }
            AiDailyUsagesResponse(startDate = requestedStartDate, endDate = requestedEndDate, models = models, days = days)
        }
}
