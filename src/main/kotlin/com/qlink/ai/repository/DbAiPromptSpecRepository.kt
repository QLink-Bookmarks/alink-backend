package com.qlink.ai.repository

import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiPromptSpecQuery
import com.qlink.ai.dto.toAiPromptSpecQuery
import com.qlink.ai.repository.table.AiPromptSpecs
import com.qlink.ai.repository.table.AiPromptVariables
import com.qlink.ai.repository.table.AiProviders
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiPromptSpecDomain
import com.qlink.ai.repository.table.toAiPromptVariableDomainOrNull
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbAiPromptSpecRepository : AiPromptSpecRepository {
    override suspend fun findRegisteredQueries(): List<AiPromptSpecQuery> =
        findRows { AiPromptSpecs.type inSubQuery AiProviders.select(AiProviders.type) }
            .map { rows -> rows.first().toAiPromptSpecQuery(rows.mapNotNull { it.toAiPromptVariableDomainOrNull() }) }

    override suspend fun findAll(): List<AiPromptSpec> = findSpecs { Op.TRUE }

    override suspend fun findById(id: Long): AiPromptSpec? = findSpecs { AiPromptSpecs.id eq id }.singleOrNull()

    override suspend fun findByType(type: AiProviderType): AiPromptSpec? = findSpecs { AiPromptSpecs.type eq type }.singleOrNull()

    override suspend fun lockAllForUpdate() {
        AiPromptSpecs
            .select(AiPromptSpecs.id)
            .orderBy(AiPromptSpecs.id to SortOrder.ASC)
            .forUpdate()
            .toList()
    }

    override suspend fun update(spec: AiPromptSpec): AiPromptSpec {
        val updated = AiPromptSpecs.updateReturning(where = { AiPromptSpecs.id eq spec.id }) { it.fromDomain(spec) }.single()
        AiPromptVariables.deleteWhere { promptSpecId eq spec.id }
        AiPromptVariables.batchInsert(spec.variables.withIndex(), shouldReturnGeneratedValues = false) { (position, variable) ->
            fromDomain(promptSpecId = spec.id, position = position, variable = variable, updatedAt = spec.updatedAt)
        }
        return updated.toAiPromptSpecDomain(spec.variables)
    }

    private fun findSpecs(predicate: () -> Op<Boolean>): List<AiPromptSpec> =
        findRows(predicate).map { rows -> rows.first().toAiPromptSpecDomain(rows.mapNotNull { it.toAiPromptVariableDomainOrNull() }) }

    private fun findRows(predicate: () -> Op<Boolean>) =
        AiPromptSpecs
            .join(AiPromptVariables, JoinType.LEFT, AiPromptSpecs.id, AiPromptVariables.promptSpecId)
            .select(AiPromptSpecs.columns + listOf(AiPromptVariables.name, AiPromptVariables.value))
            .where { predicate() }
            .orderBy(AiPromptSpecs.id to SortOrder.ASC, AiPromptVariables.position to SortOrder.ASC)
            .groupBy { it[AiPromptSpecs.id] }
            .values
}
