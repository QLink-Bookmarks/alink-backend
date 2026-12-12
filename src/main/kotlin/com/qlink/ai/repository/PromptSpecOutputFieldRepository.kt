package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpecOutputField

interface PromptSpecOutputFieldRepository {
    suspend fun findByProviderId(providerId: Long): List<PromptSpecOutputField>

    suspend fun insert(
        field: PromptSpecOutputField,
        adminId: Long,
    )

    suspend fun update(
        field: PromptSpecOutputField,
        adminId: Long,
    )
}
