package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.dto.PromptSpecQuery
import com.qlink.ai.dto.toPromptSpecQuery
import com.qlink.ai.repository.table.AiProviders
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecs
import com.qlink.ai.repository.table.PromptSpecsHistory
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.PromptVariablesHistory
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.fromSavedPromptSpec
import com.qlink.ai.repository.table.selectLatestOutputFields
import com.qlink.ai.repository.table.selectLatestVariables
import com.qlink.ai.repository.table.toPromptSpecDomain
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.notExists
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbPromptSpecRepository : PromptSpecRepository {
    override suspend fun findByProviderIdAndType(
        providerId: Long,
        type: PromptSpecType,
    ): PromptSpec? = findLatest(providerId = providerId, type = type)?.toPromptSpecDomain()

    override suspend fun findCurrent(): List<PromptSpec> =
        PromptSpecs
            .selectAll()
            .withDistinctOn(PromptSpecs.providerId to SortOrder.ASC, PromptSpecs.type to SortOrder.ASC)
            .orderBy(PromptSpecs.id to SortOrder.DESC)
            .map { it.toPromptSpecDomain() }

    override suspend fun save(
        spec: PromptSpec,
        adminId: Long,
    ): PromptSpec {
        val id = spec.id
        val saved =
            if (id == null) {
                PromptSpecs.insertReturning { it.fromDomain(spec) }.single()
            } else {
                PromptSpecs.updateReturning(where = { PromptSpecs.id eq id }) { it.fromDomain(spec) }.single()
            }
        PromptSpecsHistory.insert { it.fromSavedPromptSpec(row = saved, adminId = adminId) }
        return saved.toPromptSpecDomain()
    }

    override suspend fun findRegisteredQueries(): List<PromptSpecQuery> = findRegistered()

    override suspend fun findRegisteredQueryByProviderId(providerId: Long): PromptSpecQuery? = findRegistered(providerId).singleOrNull()

    private fun findRegistered(providerId: Long? = null): List<PromptSpecQuery> {
        val system = latestByProvider(PromptSpecType.SYSTEM).alias("system_prompt")
        val user = latestByProvider(PromptSpecType.USER).alias("user_prompt")
        val variables = PromptVariables.selectLatestVariables().alias("provider_variables")
        val fields = PromptSpecOutputFields.selectLatestOutputFields().alias("provider_output_fields")
        val lastDeletedAt = PromptVariablesHistory.updatedAt.max().alias("last_deleted_at")
        val history =
            PromptVariablesHistory
                .select(PromptVariablesHistory.providerId, lastDeletedAt)
                .where {
                    PromptVariablesHistory.providerId.isNotNull() and
                        notExists(PromptVariables.select(PromptVariables.id).where { PromptVariables.id eq PromptVariablesHistory.id })
                }.groupBy(PromptVariablesHistory.providerId)
                .alias("deleted_provider_variables")
        return AiProviders
            .join(system, JoinType.LEFT, AiProviders.id, system[PromptSpecs.providerId])
            .join(user, JoinType.LEFT, AiProviders.id, user[PromptSpecs.providerId])
            .join(variables, JoinType.LEFT, AiProviders.id, variables[PromptVariables.providerId])
            .join(fields, JoinType.LEFT, AiProviders.id, fields[PromptSpecOutputFields.providerId])
            .join(history, JoinType.LEFT, AiProviders.id, history[PromptVariablesHistory.providerId])
            .select(
                AiProviders.id,
                AiProviders.type,
                system[PromptSpecs.content],
                system[PromptSpecs.updatedAt],
                user[PromptSpecs.content],
                user[PromptSpecs.updatedAt],
                variables[PromptVariables.name],
                variables[PromptVariables.value],
                variables[PromptVariables.updatedAt],
                fields[PromptSpecOutputFields.field],
                fields[PromptSpecOutputFields.description],
                fields[PromptSpecOutputFields.updatedAt],
                history[lastDeletedAt],
            ).apply { providerId?.let { id -> where { AiProviders.id eq id } } }
            .orderBy(AiProviders.id to SortOrder.ASC)
            .groupBy { it[AiProviders.id] }
            .values
            .map {
                it.toPromptSpecQuery(
                    system = system,
                    user = user,
                    variables = variables,
                    fields = fields,
                    lastDeletedAt = history[lastDeletedAt],
                )
            }
    }

    private fun findLatest(
        providerId: Long?,
        type: PromptSpecType,
    ): ResultRow? =
        PromptSpecs
            .selectAll()
            .where { (PromptSpecs.providerId eq providerId) and (PromptSpecs.type eq type) }
            .orderBy(PromptSpecs.id to SortOrder.DESC)
            .limit(1)
            .singleOrNull()

    private fun latestByProvider(type: PromptSpecType) =
        PromptSpecs
            .select(PromptSpecs.providerId, PromptSpecs.content, PromptSpecs.updatedAt)
            .where { PromptSpecs.type eq type }
            .withDistinctOn(PromptSpecs.providerId to SortOrder.ASC)
            .orderBy(PromptSpecs.id to SortOrder.DESC)
}
