package com.qlink.ai.repository

import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.dto.AiCommonPromptVariablesQuery

interface AiCommonPromptVariablesRepository {
    suspend fun findQuery(): AiCommonPromptVariablesQuery?

    suspend fun find(): AiCommonPromptVariables?

    suspend fun update(commonVariables: AiCommonPromptVariables): AiCommonPromptVariables
}
