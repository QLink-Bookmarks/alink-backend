@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.SummaryOutputField
import com.qlink.ai.repository.table.AiProviders
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecs
import com.qlink.ai.repository.table.PromptVariables
import org.jetbrains.exposed.v1.core.QueryAlias
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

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

internal fun List<ResultRow>.toPromptSpecQuery(
    system: QueryAlias,
    user: QueryAlias,
): PromptSpecQuery {
    val first = first()
    return PromptSpecQuery(
        providerId = first[AiProviders.id],
        type = first[AiProviders.type],
        systemPrompt = first.getOrNull(system[PromptSpecs.content]),
        userPromptTemplate = first.getOrNull(user[PromptSpecs.content]),
        variables = distinctBy { it.getOrNull(PromptVariables.id) }.mapNotNull { it.toPromptVariableQueryOrNull() }.sortedBy { it.name },
        outputDescriptions =
            distinctBy { it.getOrNull(PromptSpecOutputFields.id) }
                .mapNotNull { row -> row.getOrNull(PromptSpecOutputFields.field)?.let { it to row[PromptSpecOutputFields.description] } }
                .toMap(),
        updatedAt =
            listOfNotNull(first.getOrNull(system[PromptSpecs.updatedAt]), first.getOrNull(user[PromptSpecs.updatedAt]))
                .maxOrNull()
                ?.toKotlinInstant(),
    )
}
