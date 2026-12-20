package com.akalinki.ai.repository

import com.akalinki.ai.domain.PromptVariable
import com.akalinki.ai.dto.CommonPromptVariablesQuery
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
