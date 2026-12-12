package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptSpecOutputFieldHistory
import kotlin.time.Instant

interface PromptSpecOutputFieldRepository {
    suspend fun replace(
        providerId: Long,
        fields: List<PromptSpecOutputField>,
        updatedAt: Instant,
        adminId: Long,
    )

    suspend fun findHistory(providerId: Long): List<PromptSpecOutputFieldHistory>
}
