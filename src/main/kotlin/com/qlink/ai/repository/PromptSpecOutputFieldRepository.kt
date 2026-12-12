package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpecOutputField

interface PromptSpecOutputFieldRepository {
    suspend fun findByProviderId(providerId: Long): List<PromptSpecOutputField>

    suspend fun save(
        fields: List<PromptSpecOutputField>,
        adminId: Long,
    )
}
