package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.dto.AiModelQuery
import com.arcalinki.ai.dto.toAiModelQuery
import com.arcalinki.ai.repository.table.AvailableModels
import com.arcalinki.ai.repository.table.fromDomain
import com.arcalinki.ai.repository.table.refreshAvailableModelUpdatedAt
import com.arcalinki.ai.repository.table.toAvailableModelDomain
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning

class DbAvailableModelRepository : AvailableModelRepository {
    override suspend fun findQueries(providerId: Long): List<AiModelQuery> =
        AvailableModels
            .select(
                AvailableModels.id,
                AvailableModels.model,
                AvailableModels.priority,
                AvailableModels.rpdLimit,
                AvailableModels.tpdLimit,
                AvailableModels.activeAt,
                AvailableModels.updatedAt,
            ).where { AvailableModels.providerId eq providerId }
            .orderBy(AvailableModels.priority to SortOrder.ASC, AvailableModels.id to SortOrder.ASC)
            .map { it.toAiModelQuery() }

    override suspend fun insert(availableModel: AvailableModel): AvailableModel =
        AvailableModels
            .insertReturning { it.fromDomain(availableModel) }
            .single()
            .toAvailableModelDomain()

    override suspend fun findById(modelId: Long): AvailableModel? =
        AvailableModels
            .selectAll()
            .where { AvailableModels.id eq modelId }
            .singleOrNull()
            ?.toAvailableModelDomain()

    override suspend fun findAllByProviderId(providerId: Long): List<AvailableModel> =
        AvailableModels
            .selectAll()
            .where { AvailableModels.providerId eq providerId }
            .orderBy(AvailableModels.priority to SortOrder.ASC, AvailableModels.id to SortOrder.ASC)
            .map { it.toAvailableModelDomain() }

    override suspend fun update(availableModel: AvailableModel): AvailableModel =
        AvailableModels
            .updateReturning(where = { AvailableModels.id eq availableModel.id!! }) {
                it.fromDomain(availableModel)
                it.refreshAvailableModelUpdatedAt()
            }.single()
            .toAvailableModelDomain()
}
