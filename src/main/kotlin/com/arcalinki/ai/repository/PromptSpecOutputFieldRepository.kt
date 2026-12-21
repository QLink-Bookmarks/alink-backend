package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.PromptSpecOutputField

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
