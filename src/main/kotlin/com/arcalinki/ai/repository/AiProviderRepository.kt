package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.dto.AiProviderListQuery

interface AiProviderRepository {
    suspend fun findListQueries(includesInactive: Boolean): List<AiProviderListQuery>

    suspend fun findQuery(id: Long): com.arcalinki.ai.dto.AiProviderQuery?

    suspend fun insert(aiProvider: AiProvider): AiProvider

    suspend fun findById(
        providerId: Long,
        forUpdate: Boolean = false,
    ): AiProvider?

    suspend fun findByType(type: AiProviderType): AiProvider?

    suspend fun findAll(): List<AiProvider>

    suspend fun update(aiProvider: AiProvider): AiProvider
}
