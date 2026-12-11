package com.qlink.ai.repository

import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiPromptSpecQuery

interface AiPromptSpecRepository {
    suspend fun findRegisteredQueries(): List<AiPromptSpecQuery>

    suspend fun findAll(): List<AiPromptSpec>

    suspend fun findById(id: Long): AiPromptSpec?

    suspend fun findByType(type: AiProviderType): AiPromptSpec?

    suspend fun lockAllForUpdate()

    suspend fun update(spec: AiPromptSpec): AiPromptSpec
}
