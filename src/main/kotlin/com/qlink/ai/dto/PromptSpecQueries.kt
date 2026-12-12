@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.repository.table.AiProviders
import com.qlink.ai.repository.table.PromptSpecOutputFields
import com.qlink.ai.repository.table.PromptSpecs
import com.qlink.ai.repository.table.PromptVariables
import com.qlink.ai.repository.table.toPromptSpecOutputFieldOrNull
import com.qlink.ai.repository.table.toPromptVariableOrNull
import org.jetbrains.exposed.v1.core.QueryAlias
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

data class PromptSpecQuery(
    val providerId: Long,
    val type: AiProviderType,
    val systemPrompt: String?,
    val userPromptTemplate: String?,
    val variables: List<PromptVariable>,
    val outputFields: List<PromptSpecOutputField>,
    val updatedAt: Instant?,
)

data class CommonPromptVariablesQuery(
    val variables: List<PromptVariable>,
    val updatedAt: Instant?,
)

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
        variables = distinctBy { it.getOrNull(PromptVariables.id) }.mapNotNull { it.toPromptVariableOrNull() }.sortedBy { it.name },
        outputFields =
            distinctBy { it.getOrNull(PromptSpecOutputFields.id) }.mapNotNull { it.toPromptSpecOutputFieldOrNull() }.sortedBy { it.field },
        updatedAt =
            listOfNotNull(first.getOrNull(system[PromptSpecs.updatedAt]), first.getOrNull(user[PromptSpecs.updatedAt]))
                .maxOrNull()
                ?.toKotlinInstant(),
    )
}

internal fun PromptSpecQuery.toDomainOrNull(): PromptSpec? {
    return PromptSpec(
        providerId = providerId,
        type = type,
        systemPrompt = systemPrompt ?: return null,
        userPromptTemplate = userPromptTemplate ?: return null,
        variables = variables,
        outputFields = outputFields,
        updatedAt = updatedAt ?: return null,
    )
}
