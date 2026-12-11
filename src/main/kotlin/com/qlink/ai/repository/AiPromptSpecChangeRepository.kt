package com.qlink.ai.repository

import com.qlink.ai.domain.AiPromptSpecChange

interface AiPromptSpecChangeRepository {
    suspend fun insert(change: AiPromptSpecChange)

    suspend fun findAll(): List<AiPromptSpecChange>
}
