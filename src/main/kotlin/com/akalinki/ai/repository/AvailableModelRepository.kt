package com.akalinki.ai.repository

import com.akalinki.ai.domain.AvailableModel

interface AvailableModelRepository {
    suspend fun findQueries(providerId: Long): List<com.akalinki.ai.dto.AiModelQuery>

    suspend fun insert(availableModel: AvailableModel): AvailableModel

    suspend fun findById(modelId: Long): AvailableModel?

    suspend fun findAllByProviderId(providerId: Long): List<AvailableModel>

    suspend fun update(availableModel: AvailableModel): AvailableModel
}
