package com.akalinki.ai.repository

import com.akalinki.ai.domain.AiProvider
import com.akalinki.ai.domain.AiProviderType
import com.akalinki.ai.dto.AiProviderListQuery
import com.akalinki.ai.dto.AiProviderQuery
import com.akalinki.ai.dto.toAiProviderListQuery
import com.akalinki.ai.dto.toAiProviderQuery
import com.akalinki.ai.repository.table.AiProviders
import com.akalinki.ai.repository.table.AvailableModels
import com.akalinki.ai.repository.table.fromDomain
import com.akalinki.ai.repository.table.refreshAiProviderUpdatedAt
import com.akalinki.ai.repository.table.toAiProviderDomain
import org.jetbrains.exposed.v1.core.Case
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbAiProviderRepository : AiProviderRepository {
    override suspend fun findListQueries(includesInactive: Boolean): List<AiProviderListQuery> {
        val modelCount =
            AvailableModels.id
                .count()
        val activeModelCount =
            Case()
                .When(
                    AvailableModels.activeAt
                        .isNotNull(),
                    AvailableModels.id,
                ).Else(Op.nullOp())
                .count()
        return AiProviders
            .join(
                otherTable = AvailableModels,
                joinType = JoinType.LEFT,
                additionalConstraint = { AvailableModels.providerId eq AiProviders.id },
            ).select(
                AiProviders.id,
                AiProviders.type,
                AiProviders.activeAt,
                AiProviders.updatedAt,
                modelCount,
                activeModelCount,
            ).apply {
                if (!includesInactive) {
                    where {
                        AiProviders.activeAt
                            .isNotNull()
                    }
                }
            }.groupBy(AiProviders.id, AiProviders.type, AiProviders.activeAt, AiProviders.updatedAt)
            .orderBy(AiProviders.type to SortOrder.ASC, AiProviders.id to SortOrder.ASC)
            .map { it.toAiProviderListQuery(modelCount = modelCount, activeModelCount = activeModelCount) }
    }

    override suspend fun findQuery(id: Long): AiProviderQuery? =
        AiProviders
            .selectAll()
            .where { AiProviders.id eq id }
            .singleOrNull()
            ?.toAiProviderQuery()

    override suspend fun insert(aiProvider: AiProvider): AiProvider =
        AiProviders
            .insertReturning { it.fromDomain(aiProvider) }
            .single()
            .toAiProviderDomain()

    override suspend fun findById(
        providerId: Long,
        forUpdate: Boolean,
    ): AiProvider? =
        AiProviders
            .selectAll()
            .where { AiProviders.id eq providerId }
            .apply {
                if (forUpdate) {
                    forUpdate()
                }
            }.singleOrNull()
            ?.toAiProviderDomain()

    override suspend fun findByType(type: AiProviderType): AiProvider? =
        AiProviders
            .selectAll()
            .where { AiProviders.type eq type }
            .singleOrNull()
            ?.toAiProviderDomain()

    override suspend fun findAll(): List<AiProvider> =
        AiProviders
            .selectAll()
            .orderBy(AiProviders.id to SortOrder.ASC)
            .map { it.toAiProviderDomain() }

    override suspend fun update(aiProvider: AiProvider): AiProvider =
        AiProviders
            .updateReturning(where = { AiProviders.id eq aiProvider.id!! }) {
                it.fromDomain(aiProvider)
                it.refreshAiProviderUpdatedAt()
            }.single()
            .toAiProviderDomain()
}
