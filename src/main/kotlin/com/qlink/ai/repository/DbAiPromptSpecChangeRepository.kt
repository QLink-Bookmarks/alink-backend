package com.qlink.ai.repository

import com.qlink.ai.domain.AiPromptSpecChange
import com.qlink.ai.repository.table.AiPromptSpecChangeOutputFields
import com.qlink.ai.repository.table.AiPromptSpecChangeVariables
import com.qlink.ai.repository.table.AiPromptSpecChanges
import com.qlink.ai.repository.table.fromAiPromptSpecChangeVariable
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiPromptSpecChangeDomain
import com.qlink.ai.repository.table.toAiPromptSpecChangeOutputFieldDomainOrNull
import com.qlink.ai.repository.table.toAiPromptSpecChangeVariableDomainOrNull
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select

class DbAiPromptSpecChangeRepository : AiPromptSpecChangeRepository {
    override suspend fun insert(change: AiPromptSpecChange) {
        val changeId = AiPromptSpecChanges.insert { it.fromDomain(change) }[AiPromptSpecChanges.id]
        AiPromptSpecChangeVariables.batchInsert(
            change.variables.withIndex(),
            shouldReturnGeneratedValues = false,
        ) { (position, variable) ->
            fromAiPromptSpecChangeVariable(changeId = changeId, position = position, variable = variable)
        }
        AiPromptSpecChangeOutputFields.batchInsert(change.outputFields, shouldReturnGeneratedValues = false) { outputField ->
            fromDomain(changeId = changeId, outputField = outputField)
        }
    }

    override suspend fun findAll(): List<AiPromptSpecChange> =
        AiPromptSpecChanges
            .join(AiPromptSpecChangeVariables, JoinType.LEFT, AiPromptSpecChanges.id, AiPromptSpecChangeVariables.changeId)
            .join(AiPromptSpecChangeOutputFields, JoinType.LEFT, AiPromptSpecChanges.id, AiPromptSpecChangeOutputFields.changeId)
            .select(
                AiPromptSpecChanges.columns +
                    listOf(
                        AiPromptSpecChangeVariables.name,
                        AiPromptSpecChangeVariables.value,
                        AiPromptSpecChangeOutputFields.field,
                        AiPromptSpecChangeOutputFields.description,
                    ),
            ).orderBy(AiPromptSpecChanges.id to SortOrder.ASC, AiPromptSpecChangeVariables.position to SortOrder.ASC)
            .groupBy { it[AiPromptSpecChanges.id] }
            .values
            .map { rows ->
                val variables =
                    rows
                        .distinctBy { it.getOrNull(AiPromptSpecChangeVariables.name) }
                        .mapNotNull { it.toAiPromptSpecChangeVariableDomainOrNull() }
                val outputFields =
                    rows
                        .distinctBy { it.getOrNull(AiPromptSpecChangeOutputFields.field) }
                        .mapNotNull { it.toAiPromptSpecChangeOutputFieldDomainOrNull() }
                        .sortedBy { it.field }
                rows.first().toAiPromptSpecChangeDomain(variables = variables, outputFields = outputFields)
            }
}
