@file:Suppress("ktlint:standard:filename")

package com.arcalinki.ai.dto

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.repository.table.AiProviders
import com.arcalinki.ai.repository.table.AvailableModels
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

data class AiProviderListQuery(
    val id: Long,
    val type: AiProviderType,
    val isActive: Boolean,
    val modelCount: Int,
    val activeModelCount: Int,
    val updatedAt: Instant,
)

data class AiProviderQuery(
    val id: Long,
    val type: AiProviderType,
    val baseUrl: String,
    val isActive: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class AiModelQuery(
    val id: Long,
    val model: String,
    val priority: Int,
    val rpdLimit: Int?,
    val tpdLimit: Int?,
    val isActive: Boolean,
    val updatedAt: Instant,
)

fun ResultRow.toAiProviderListQuery(
    modelCount: Expression<Long>,
    activeModelCount: Expression<Long>,
): AiProviderListQuery =
    AiProviderListQuery(
        id = this[AiProviders.id],
        type = this[AiProviders.type],
        isActive = this[AiProviders.activeAt] != null,
        modelCount = this[modelCount].toInt(),
        activeModelCount = this[activeModelCount].toInt(),
        updatedAt = this[AiProviders.updatedAt].toKotlinInstant(),
    )

fun ResultRow.toAiProviderQuery(): AiProviderQuery =
    AiProviderQuery(
        id = this[AiProviders.id],
        type = this[AiProviders.type],
        baseUrl = this[AiProviders.baseUrl],
        isActive = this[AiProviders.activeAt] != null,
        createdAt = this[AiProviders.createdAt].toKotlinInstant(),
        updatedAt = this[AiProviders.updatedAt].toKotlinInstant(),
    )

fun ResultRow.toAiModelQuery(): AiModelQuery =
    AiModelQuery(
        id = this[AvailableModels.id],
        model = this[AvailableModels.model],
        priority = this[AvailableModels.priority],
        rpdLimit = this[AvailableModels.rpdLimit],
        tpdLimit = this[AvailableModels.tpdLimit],
        isActive = this[AvailableModels.activeAt] != null,
        updatedAt = this[AvailableModels.updatedAt].toKotlinInstant(),
    )
