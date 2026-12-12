package com.qlink.ai.repository

import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.PromptVariableHistory
import com.qlink.ai.dto.CommonPromptVariablesQuery
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.ai.repository.table.fromPromptVariable
import com.qlink.ai.repository.table.fromSavedPromptVariable
import com.qlink.ai.repository.table.toPromptVariableHistory
import com.qlink.ai.repository.table.toPromptVariableOrNull
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

class DbPromptVariableRepository : PromptVariableRepository {
    override suspend fun findCommonVariables(): List<PromptVariable> = findCommonQuery().variables

    override suspend fun findCommonQuery(): CommonPromptVariablesQuery {
        val rows =
            PromptVariables
                .select(PromptVariables.name, PromptVariables.value, PromptVariables.updatedAt)
                .where { PromptVariables.providerId.isNull() }
                .toList()
        return CommonPromptVariablesQuery(
            variables = rows.mapNotNull { it.toPromptVariableOrNull() }.sortedBy { it.name },
            updatedAt = rows.firstOrNull()?.get(PromptVariables.updatedAt)?.toKotlinInstant(),
        )
    }

    override suspend fun replace(
        providerId: Long?,
        variables: List<PromptVariable>,
        updatedAt: Instant,
        adminId: Long,
    ) {
        PromptVariables.deleteWhere { PromptVariables.providerId eq providerId }
        val saved =
            PromptVariables.batchInsert(variables) {
                fromPromptVariable(providerId = providerId, value = it, updatedAt = updatedAt)
            }
        PromptVariablesHistory.batchInsert(saved, shouldReturnGeneratedValues = false) {
            fromSavedPromptVariable(row = it, adminId = adminId)
        }
    }

    override suspend fun findHistory(providerId: Long?): List<PromptVariableHistory> =
        PromptVariablesHistory
            .selectAll()
            .where { PromptVariablesHistory.providerId eq providerId }
            .orderBy(PromptVariablesHistory.historyId to SortOrder.ASC)
            .map { it.toPromptVariableHistory() }
}
