package com.qlink.ai.repository

import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.dto.CommonPromptVariablesQuery
import kotlin.time.Instant

interface PromptVariableRepository {
    suspend fun findByProviderId(providerId: Long): List<PromptVariable>

    suspend fun findCommonVariables(): List<PromptVariable>

    suspend fun findCommonQuery(): CommonPromptVariablesQuery

    suspend fun save(
        variables: List<PromptVariable>,
        adminId: Long,
    )

    suspend fun deleteByNames(
        providerId: Long?,
        names: Set<String>,
        updatedAt: Instant,
        adminId: Long,
    )
}
