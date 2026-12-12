package com.qlink.ai.repository

import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecHistory
import com.qlink.ai.domain.PromptSpecType
import com.qlink.ai.dto.PromptSpecQuery
import com.qlink.ai.dto.toDomainOrNull
import com.qlink.ai.dto.toPromptSpecQuery
import com.qlink.ai.repository.table.AiProviders
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecs
import com.qlink.ai.repository.table.PromptSpecsHistory
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.fromPromptSpec
import com.qlink.ai.repository.table.fromSavedPromptSpec
import com.qlink.ai.repository.table.toPromptSpecHistory
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.updateReturning
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

class DbPromptSpecRepository : PromptSpecRepository {
    override suspend fun findRegisteredQueries(): List<PromptSpecQuery> = findQueries { Op.TRUE }

    override suspend fun findByProviderId(providerId: Long): PromptSpec? =
        findQueries { AiProviders.id eq providerId }.singleOrNull()?.toDomainOrNull()

    override suspend fun findCurrentContents(): List<String> =
        PromptSpecs
            .select(PromptSpecs.providerId, PromptSpecs.type, PromptSpecs.content)
            .withDistinctOn(PromptSpecs.providerId to SortOrder.ASC, PromptSpecs.type to SortOrder.ASC)
            .orderBy(PromptSpecs.id to SortOrder.DESC)
            .map { it[PromptSpecs.content] }

    override suspend fun lockForSave() {
        TransactionManager.current().exec("LOCK TABLE prompt_specs IN SHARE ROW EXCLUSIVE MODE")
    }

    override suspend fun save(
        spec: PromptSpec,
        adminId: Long,
    ): Instant {
        savePrompt(spec = spec, type = PromptSpecType.SYSTEM, content = spec.systemPrompt, adminId = adminId)
        return savePrompt(spec = spec, type = PromptSpecType.USER, content = spec.userPromptTemplate, adminId = adminId)
    }

    override suspend fun findHistory(providerId: Long): List<PromptSpecHistory> =
        PromptSpecsHistory
            .selectAll()
            .where { PromptSpecsHistory.providerId eq providerId }
            .orderBy(PromptSpecsHistory.historyId to SortOrder.ASC)
            .map { it.toPromptSpecHistory() }

    private fun savePrompt(
        spec: PromptSpec,
        type: PromptSpecType,
        content: String,
        adminId: Long,
    ): Instant {
        val id =
            PromptSpecs
                .select(PromptSpecs.id)
                .where { (PromptSpecs.providerId eq spec.providerId) and (PromptSpecs.type eq type) }
                .orderBy(PromptSpecs.id to SortOrder.DESC)
                .limit(1)
                .singleOrNull()
                ?.get(PromptSpecs.id)
        val saved =
            if (id == null) {
                PromptSpecs
                    .insertReturning {
                        it.fromPromptSpec(providerId = spec.providerId, type = type, content = content, updatedAt = spec.updatedAt)
                    }.single()
            } else {
                PromptSpecs
                    .updateReturning(where = { PromptSpecs.id eq id }) {
                        it.fromPromptSpec(providerId = spec.providerId, type = type, content = content, updatedAt = spec.updatedAt)
                    }.single()
            }
        PromptSpecsHistory.insert { it.fromSavedPromptSpec(row = saved, adminId = adminId) }
        return saved[PromptSpecs.updatedAt].toKotlinInstant()
    }

    private fun findQueries(predicate: () -> Op<Boolean>): List<PromptSpecQuery> {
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
            ).where { predicate() }
            .orderBy(AiProviders.id to SortOrder.ASC)
            .groupBy { it[AiProviders.id] }
            .values
            .map { it.toPromptSpecQuery(system = system, user = user) }
    }

    private fun latestByProvider(type: PromptSpecType) =
        PromptSpecs
            .select(PromptSpecs.providerId, PromptSpecs.content, PromptSpecs.updatedAt)
            .where { PromptSpecs.type eq type }
            .withDistinctOn(PromptSpecs.providerId to SortOrder.ASC)
            .orderBy(PromptSpecs.id to SortOrder.DESC)
}
