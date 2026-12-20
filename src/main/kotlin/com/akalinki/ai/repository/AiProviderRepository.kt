package com.akalinki.ai.repository

import com.akalinki.ai.domain.AiProvider
import com.akalinki.ai.domain.AiProviderType
import com.akalinki.ai.dto.AiProviderListQuery

interface AiProviderRepository {
    suspend fun findListQueries(includesInactive: Boolean): List<AiProviderListQuery>

    suspend fun findQuery(id: Long): com.akalinki.ai.dto.AiProviderQuery?

    suspend fun insert(aiProvider: AiProvider): AiProvider

    suspend fun findById(
        providerId: Long,
        forUpdate: Boolean = false,
    ): AiProvider?

    suspend fun findByType(type: AiProviderType): AiProvider?

    suspend fun findAll(): List<AiProvider>

    suspend fun update(aiProvider: AiProvider): AiProvider
}
