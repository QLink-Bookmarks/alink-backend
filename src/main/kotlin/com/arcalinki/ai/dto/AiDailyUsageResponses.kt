@file:Suppress("ktlint:standard:filename")

package com.arcalinki.ai.dto

import com.arcalinki.ai.domain.AiProviderType
import kotlinx.serialization.Serializable

@Serializable
data class AiDailyUsagesResponse(
    val startDate: String,
    val endDate: String,
    val models: List<AiDailyUsageModelResponse>,
    val days: List<AiDailyUsageDayResponse>,
)

@Serializable
data class AiDailyUsageModelResponse(
    val providerId: Long,
    val providerType: AiProviderType,
    val modelId: Long,
    val model: String,
)

@Serializable
data class AiDailyUsageDayResponse(
    val date: String,
    val items: List<AiDailyUsageDayItemResponse>,
)

@Serializable
data class AiDailyUsageDayItemResponse(
    val modelId: Long,
    val requests: Long,
    val tokens: Long,
)
