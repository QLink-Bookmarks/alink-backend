package com.qlink.ai.repository

import com.qlink.ai.domain.AiCommonPromptVariableChange

interface AiCommonPromptVariableChangeRepository {
    suspend fun insert(change: AiCommonPromptVariableChange): AiCommonPromptVariableChange

    suspend fun findAll(): List<AiCommonPromptVariableChange>
}
