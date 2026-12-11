package com.qlink.ai.repository

import com.qlink.ai.domain.AiCommonPromptVariableChange
import com.qlink.ai.repository.table.AiCommonPromptVariableChangeVariables
import com.qlink.ai.repository.table.AiCommonPromptVariableChanges
import com.qlink.ai.repository.table.fromAiCommonPromptVariableChangeVariable
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiCommonPromptVariableChangeDomain
import com.qlink.ai.repository.table.toAiCommonPromptVariableChangeVariableDomainOrNull
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select

class DbAiCommonPromptVariableChangeRepository : AiCommonPromptVariableChangeRepository {
    override suspend fun insert(change: AiCommonPromptVariableChange): AiCommonPromptVariableChange {
        val stored = AiCommonPromptVariableChanges.insertReturning { it.fromDomain(change) }.single()
        val changeId = stored[AiCommonPromptVariableChanges.id]
        AiCommonPromptVariableChangeVariables.batchInsert(
            change.variables.withIndex(),
            shouldReturnGeneratedValues = false,
        ) { (position, variable) ->
            fromAiCommonPromptVariableChangeVariable(changeId = changeId, position = position, variable = variable)
        }
        return stored.toAiCommonPromptVariableChangeDomain(change.variables)
    }

    override suspend fun findAll(): List<AiCommonPromptVariableChange> =
        AiCommonPromptVariableChanges
            .join(
                AiCommonPromptVariableChangeVariables,
                JoinType.LEFT,
                AiCommonPromptVariableChanges.id,
                AiCommonPromptVariableChangeVariables.changeId,
            ).select(
                AiCommonPromptVariableChanges.columns +
                    listOf(AiCommonPromptVariableChangeVariables.name, AiCommonPromptVariableChangeVariables.value),
            ).orderBy(AiCommonPromptVariableChanges.id to SortOrder.ASC, AiCommonPromptVariableChangeVariables.position to SortOrder.ASC)
            .groupBy { it[AiCommonPromptVariableChanges.id] }
            .values
            .map { rows ->
                rows.first().toAiCommonPromptVariableChangeDomain(
                    rows.mapNotNull { it.toAiCommonPromptVariableChangeVariableDomainOrNull() },
                )
            }
}
