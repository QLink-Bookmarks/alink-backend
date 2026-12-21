@file:Suppress("ktlint:standard:filename")

package com.arcalinki.ai.dto

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.SummaryOutputField
import com.arcalinki.ai.repository.table.AiProviders
import com.arcalinki.ai.repository.table.PromptSpecOutputFields
import com.arcalinki.ai.repository.table.PromptSpecs
import com.arcalinki.ai.repository.table.PromptVariables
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

internal fun ResultRow.toPromptVariableQueryOrNull(variables: QueryAlias): PromptVariableQuery? =
    getOrNull(variables[PromptVariables.name])?.let {
        PromptVariableQuery(name = it, value = this[variables[PromptVariables.value]])
    }

internal fun List<ResultRow>.toPromptSpecQuery(
    system: QueryAlias,
    user: QueryAlias,
    variables: QueryAlias,
    fields: QueryAlias,
): PromptSpecQuery {
    val first = first()
    val systemUpdatedAt = first.getOrNull(system[PromptSpecs.updatedAt])
    val userUpdatedAt = first.getOrNull(user[PromptSpecs.updatedAt])
    val latestVariableTime = mapNotNull { it.getOrNull(variables[PromptVariables.updatedAt]) }.maxOrNull()
    val latestFieldTime = mapNotNull { it.getOrNull(fields[PromptSpecOutputFields.updatedAt]) }.maxOrNull()
    return PromptSpecQuery(
        providerId = first[AiProviders.id],
        type = first[AiProviders.type],
        systemPrompt = first.getOrNull(system[PromptSpecs.content]),
        userPromptTemplate = first.getOrNull(user[PromptSpecs.content]),
        variables =
            distinctBy { it.getOrNull(variables[PromptVariables.name]) }
                .mapNotNull { it.toPromptVariableQueryOrNull(variables) }
                .sortedBy { it.name },
        outputDescriptions =
            distinctBy { it.getOrNull(fields[PromptSpecOutputFields.field]) }
                .mapNotNull { row ->
                    row.getOrNull(fields[PromptSpecOutputFields.field])?.let {
                        it to
                            row[fields[PromptSpecOutputFields.description]]
                    }
                }.toMap(),
        updatedAt =
            if (systemUpdatedAt == null && userUpdatedAt == null) {
                null
            } else {
                listOfNotNull(
                    systemUpdatedAt,
                    userUpdatedAt,
                    latestVariableTime,
                    latestFieldTime,
                ).maxOrNull()?.toKotlinInstant()
            },
    )
}
