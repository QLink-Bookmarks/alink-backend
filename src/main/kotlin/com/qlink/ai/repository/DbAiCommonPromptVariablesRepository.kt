package com.qlink.ai.repository

import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.dto.AiCommonPromptVariablesQuery
import com.qlink.ai.repository.table.AiCommonPromptVariableChanges
import com.qlink.ai.repository.table.AiCommonPromptVariablesRows
import com.qlink.ai.repository.table.AiPromptSpecs
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiCommonPromptVariableDomainOrNull
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteAll
import org.jetbrains.exposed.v1.jdbc.select
import kotlin.time.toKotlinInstant

class DbAiCommonPromptVariablesRepository : AiCommonPromptVariablesRepository {
    override suspend fun findQuery(): AiCommonPromptVariablesQuery? {
        val seed =
            AiPromptSpecs
                .select(AiPromptSpecs.createdAt)
                .orderBy(AiPromptSpecs.createdAt to SortOrder.ASC)
                .limit(1)
                .alias("prompt_spec_seed")
        val latestChange =
            AiCommonPromptVariableChanges
                .select(AiCommonPromptVariableChanges.changedAt)
                .orderBy(AiCommonPromptVariableChanges.id to SortOrder.DESC)
                .limit(1)
                .alias("latest_common_change")
        val createdAt = seed[AiPromptSpecs.createdAt]
        val changedAt = latestChange[AiCommonPromptVariableChanges.changedAt]
        val rows =
            seed
                .join(latestChange, JoinType.LEFT, additionalConstraint = { Op.TRUE })
                .join(AiCommonPromptVariablesRows, JoinType.LEFT, additionalConstraint = { Op.TRUE })
                .select(createdAt, changedAt, AiCommonPromptVariablesRows.name, AiCommonPromptVariablesRows.value)
                .orderBy(AiCommonPromptVariablesRows.position to SortOrder.ASC)
                .toList()
        val first = rows.firstOrNull() ?: return null
        return AiCommonPromptVariablesQuery(
            variables = rows.mapNotNull { it.toAiCommonPromptVariableDomainOrNull() },
            updatedAt = (first.getOrNull(changedAt) ?: first[createdAt]).toKotlinInstant(),
        )
    }

    override suspend fun find(): AiCommonPromptVariables? =
        findQuery()?.let { AiCommonPromptVariables(variables = it.variables, updatedAt = it.updatedAt) }

    override suspend fun update(commonVariables: AiCommonPromptVariables) {
        AiCommonPromptVariablesRows.deleteAll()
        AiCommonPromptVariablesRows.batchInsert(
            commonVariables.variables.withIndex(),
            shouldReturnGeneratedValues = false,
        ) { (position, variable) ->
            fromDomain(position = position, variable = variable, updatedAt = commonVariables.updatedAt)
        }
    }
}
