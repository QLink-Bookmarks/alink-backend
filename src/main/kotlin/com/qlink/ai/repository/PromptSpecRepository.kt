package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecHistory
import com.qlink.ai.dto.PromptSpecQuery
import kotlin.time.Instant

interface PromptSpecRepository {
    suspend fun findRegisteredQueries(): List<PromptSpecQuery>

    suspend fun findByProviderId(providerId: Long): PromptSpec?

    suspend fun findCurrentContents(): List<String>

    suspend fun lockForSave()

    suspend fun save(
        spec: PromptSpec,
        adminId: Long,
    ): Instant

    suspend fun findHistory(providerId: Long): List<PromptSpecHistory>
}
