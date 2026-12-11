package com.qlink.ai.repository

import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiPromptSpecQuery
import com.qlink.ai.dto.toAiPromptSpecQuery
import com.qlink.ai.repository.table.AiPromptSpecOutputFields
import com.qlink.ai.repository.table.AiPromptSpecs
import com.qlink.ai.repository.table.AiPromptVariables
import com.qlink.ai.repository.table.AiProviders
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.toAiPromptSpecDomain
import com.qlink.ai.repository.table.toAiPromptSpecOutputFieldDomainOrNull
import com.qlink.ai.repository.table.toAiPromptVariableDomainOrNull
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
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
            .map { rows -> rows.first().toAiPromptSpecQuery(variables = rows.toVariables(), outputFields = rows.toOutputFields()) }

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
        AiPromptSpecOutputFields.deleteWhere { promptSpecId eq spec.id }
        AiPromptSpecOutputFields.batchInsert(spec.outputFields, shouldReturnGeneratedValues = false) { outputField ->
            fromDomain(promptSpecId = spec.id, outputField = outputField, updatedAt = spec.updatedAt)
        }
        return updated.toAiPromptSpecDomain(variables = spec.variables, outputFields = spec.outputFields)
    }

    private fun findSpecs(predicate: () -> Op<Boolean>): List<AiPromptSpec> =
        findRows(predicate)
            .map { rows -> rows.first().toAiPromptSpecDomain(variables = rows.toVariables(), outputFields = rows.toOutputFields()) }

    private fun findRows(predicate: () -> Op<Boolean>) =
        AiPromptSpecs
            .join(AiPromptVariables, JoinType.LEFT, AiPromptSpecs.id, AiPromptVariables.promptSpecId)
            .join(AiPromptSpecOutputFields, JoinType.LEFT, AiPromptSpecs.id, AiPromptSpecOutputFields.promptSpecId)
            .select(
                AiPromptSpecs.columns +
                    listOf(
                        AiPromptVariables.name,
                        AiPromptVariables.value,
                        AiPromptSpecOutputFields.field,
                        AiPromptSpecOutputFields.description,
                    ),
            ).where { predicate() }
            .orderBy(AiPromptSpecs.id to SortOrder.ASC, AiPromptVariables.position to SortOrder.ASC)
            .groupBy { it[AiPromptSpecs.id] }
            .values

    private fun List<ResultRow>.toVariables() =
        distinctBy { it.getOrNull(AiPromptVariables.name) }.mapNotNull { it.toAiPromptVariableDomainOrNull() }

    private fun List<ResultRow>.toOutputFields() =
        distinctBy { it.getOrNull(AiPromptSpecOutputFields.field) }
            .mapNotNull { it.toAiPromptSpecOutputFieldDomainOrNull() }
            .sortedBy { it.field }
}
