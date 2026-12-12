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
import com.qlink.ai.repository.table.fromDomain
import com.qlink.ai.repository.table.fromSavedPromptSpec
import com.qlink.ai.repository.table.toPromptSpecDomain
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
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
        val id = findLatest(providerId = spec.providerId, type = spec.type)?.get(PromptSpecs.id)
        val saved =
            if (id == null) {
                PromptSpecs.insertReturning { it.fromDomain(spec) }.single()
            } else {
                PromptSpecs.updateReturning(where = { PromptSpecs.id eq id }) { it.fromDomain(spec) }.single()
            }
        PromptSpecsHistory.insert { it.fromSavedPromptSpec(row = saved, adminId = adminId) }
        return saved.toPromptSpecDomain()
    }

    override suspend fun findRegisteredQueries(): List<PromptSpecQuery> {
        val system = latestByProvider(PromptSpecType.SYSTEM).alias("system_prompt")
        val user = latestByProvider(PromptSpecType.USER).alias("user_prompt")
        return AiProviders
            .join(system, JoinType.LEFT, AiProviders.id, system[PromptSpecs.providerId])
            .join(user, JoinType.LEFT, AiProviders.id, user[PromptSpecs.providerId])
            .join(PromptVariables, JoinType.LEFT, AiProviders.id, PromptVariables.providerId)
            .join(PromptSpecOutputFields, JoinType.LEFT, AiProviders.id, PromptSpecOutputFields.providerId)
            .select(
                AiProviders.id,
                AiProviders.type,
                system[PromptSpecs.content],
                system[PromptSpecs.updatedAt],
                user[PromptSpecs.content],
                user[PromptSpecs.updatedAt],
                PromptVariables.id,
                PromptVariables.name,
                PromptVariables.value,
                PromptSpecOutputFields.id,
                PromptSpecOutputFields.field,
                PromptSpecOutputFields.description,
            ).orderBy(AiProviders.id to SortOrder.ASC)
            .groupBy { it[AiProviders.id] }
            .values
            .map { it.toPromptSpecQuery(system = system, user = user) }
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
