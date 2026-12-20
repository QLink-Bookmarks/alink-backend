package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.PromptVariable
import com.arcalinki.ai.dto.CommonPromptVariablesQuery
import kotlin.time.Instant

interface PromptVariableRepository {
    suspend fun findByProviderId(providerId: Long): List<PromptVariable>

    suspend fun findCommonVariables(): List<PromptVariable>

    suspend fun findCommonQuery(): CommonPromptVariablesQuery

    suspend fun insert(
        variable: PromptVariable,
        adminId: Long,
    )

    suspend fun update(
        variable: PromptVariable,
        adminId: Long,
    )

    suspend fun delete(
        providerId: Long?,
        names: Set<String>,
        updatedAt: Instant,
        adminId: Long,
    )
}
