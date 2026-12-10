package com.qlink.ai.repository

import com.qlink.ai.domain.AiPromptChange

interface AiPromptChangeRepository {
    suspend fun insert(change: AiPromptChange)

    suspend fun findAll(): List<AiPromptChange>
}
