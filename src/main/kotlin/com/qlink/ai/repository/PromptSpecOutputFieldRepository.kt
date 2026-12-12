package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpecOutputField

interface PromptSpecOutputFieldRepository {
    suspend fun findByProviderId(providerId: Long): List<PromptSpecOutputField>

    suspend fun replace(
        providerId: Long,
        fields: List<PromptSpecOutputField>,
        adminId: Long,
    )
}
