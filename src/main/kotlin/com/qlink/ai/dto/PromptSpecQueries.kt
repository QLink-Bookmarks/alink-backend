@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.SummaryOutputField
import com.qlink.ai.repository.table.PromptVariables
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant

data class PromptSpecQuery(
    val providerId: Long,
    val type: AiProviderType,
    val systemPrompt: String?,
    val userPromptTemplate: String?,
    val variables: List<PromptVariableQuery>,
    val outputDescriptions: Map<SummaryOutputField, String>,
    val updatedAt: Instant?,
)

data class CommonPromptVariablesQuery(
    val variables: List<PromptVariableQuery>,
    val updatedAt: Instant?,
)

data class PromptVariableQuery(
    val name: String,
    val value: String,
)

internal fun ResultRow.toPromptVariableQueryOrNull(): PromptVariableQuery? =
    getOrNull(PromptVariables.name)?.let { PromptVariableQuery(name = it, value = this[PromptVariables.value]) }
