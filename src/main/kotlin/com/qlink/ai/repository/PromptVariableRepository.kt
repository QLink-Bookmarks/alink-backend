package com.qlink.ai.repository

import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableHistory
import com.qlink.ai.dto.CommonPromptVariablesQuery
import kotlin.time.Instant

interface PromptVariableRepository {
    suspend fun findCommonVariables(): List<PromptVariable>

    suspend fun findCommonQuery(): CommonPromptVariablesQuery

    suspend fun replace(
        providerId: Long?,
        variables: List<PromptVariable>,
        updatedAt: Instant,
        adminId: Long,
    )

    suspend fun findHistory(providerId: Long?): List<PromptVariableHistory>
}
