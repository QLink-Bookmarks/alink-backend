@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiPromptVariable
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.repository.table.AiCommonPromptVariablesRows
import com.qlink.ai.repository.table.AiPromptSpecs
import com.qlink.ai.repository.table.decodeAiPromptVariables
import org.jetbrains.exposed.v1.core.ResultRow
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

data class AiPromptSpecQuery(
    val id: Long,
    val type: AiProviderType,
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<AiPromptVariable>,
    val outputSchema: String,
    val updatedAt: Instant,
)

data class AiCommonPromptVariablesQuery(
    val variables: List<AiPromptVariable>,
    val updatedAt: Instant,
)

fun ResultRow.toAiPromptSpecQuery(variables: List<AiPromptVariable>): AiPromptSpecQuery =
    AiPromptSpecQuery(
        id = this[AiPromptSpecs.id],
        type = this[AiPromptSpecs.type],
        systemPrompt = this[AiPromptSpecs.systemPrompt],
        userPromptTemplate = this[AiPromptSpecs.userPromptTemplate],
        variables = variables,
        outputSchema = this[AiPromptSpecs.outputSchema],
        updatedAt = this[AiPromptSpecs.updatedAt].toKotlinInstant(),
    )

fun ResultRow.toAiCommonPromptVariablesQuery(): AiCommonPromptVariablesQuery =
    AiCommonPromptVariablesQuery(
        variables = decodeAiPromptVariables(this[AiCommonPromptVariablesRows.variables]),
        updatedAt = this[AiCommonPromptVariablesRows.updatedAt].toKotlinInstant(),
    )
