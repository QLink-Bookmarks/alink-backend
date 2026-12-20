package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.PromptSpec
import com.arcalinki.ai.domain.PromptSpecType
import com.arcalinki.ai.dto.PromptSpecQuery

interface PromptSpecRepository {
    suspend fun findRegisteredQueries(): List<PromptSpecQuery>

    suspend fun findRegisteredQueryByProviderId(providerId: Long): PromptSpecQuery?

    suspend fun findByProviderIdAndType(
        providerId: Long,
        type: PromptSpecType,
    ): PromptSpec?

    suspend fun findCurrent(): List<PromptSpec>

    suspend fun insert(
        spec: PromptSpec,
        adminId: Long,
    ): PromptSpec

    suspend fun update(
        spec: PromptSpec,
        adminId: Long,
    ): PromptSpec
}
