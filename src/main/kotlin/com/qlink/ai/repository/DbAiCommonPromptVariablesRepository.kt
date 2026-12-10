package com.qlink.ai.repository

import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.dto.AiCommonPromptVariablesQuery
import com.qlink.ai.dto.toAiCommonPromptVariablesQuery
import com.qlink.ai.repository.table.AiCommonPromptVariablesRows
import com.qlink.ai.repository.table.AiCommonPromptVariablesRows.SINGLETON_ID
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiCommonPromptVariablesDomain
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbAiCommonPromptVariablesRepository : AiCommonPromptVariablesRepository {
    override suspend fun findQuery(): AiCommonPromptVariablesQuery? =
        AiCommonPromptVariablesRows
            .select(AiCommonPromptVariablesRows.variables, AiCommonPromptVariablesRows.updatedAt)
            .where { AiCommonPromptVariablesRows.id eq SINGLETON_ID }
            .singleOrNull()
            ?.toAiCommonPromptVariablesQuery()

    override suspend fun find(): AiCommonPromptVariables? =
        AiCommonPromptVariablesRows
            .selectAll()
            .where { AiCommonPromptVariablesRows.id eq SINGLETON_ID }
            .singleOrNull()
            ?.toAiCommonPromptVariablesDomain()

    override suspend fun update(commonVariables: AiCommonPromptVariables): AiCommonPromptVariables =
        AiCommonPromptVariablesRows
            .updateReturning(where = { AiCommonPromptVariablesRows.id eq SINGLETON_ID }) { it.fromDomain(commonVariables) }
            .single()
            .toAiCommonPromptVariablesDomain()
}
