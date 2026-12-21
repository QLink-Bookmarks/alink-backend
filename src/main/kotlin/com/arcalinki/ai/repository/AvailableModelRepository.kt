package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.AvailableModel

interface AvailableModelRepository {
    suspend fun findQueries(providerId: Long): List<com.arcalinki.ai.dto.AiModelQuery>

    suspend fun insert(availableModel: AvailableModel): AvailableModel

    suspend fun findById(modelId: Long): AvailableModel?

    suspend fun findAllByProviderId(providerId: Long): List<AvailableModel>

    suspend fun update(availableModel: AvailableModel): AvailableModel
}
