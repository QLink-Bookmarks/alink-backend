@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiPromptVariable
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.AiServerPromptVariable
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class AiPromptSpecsResponse(
    val promptSpecs: List<AiPromptSpecResponse>,
)

@Serializable
data class AiPromptSpecResponse(
    val id: Long,
    val type: AiProviderType,
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<AiPromptVariableResponse>,
    val outputSchema: String,
    val serverVariables: List<AiServerPromptVariableResponse>,
    val requiredSchemaFields: List<String>,
    val updatedAt: Instant,
)

@Serializable
data class AiCommonPromptVariablesResponse(
    val variables: List<AiPromptVariableResponse>,
    val updatedAt: Instant,
)

@Serializable
data class AiPromptVariableResponse(
    val name: String,
    val value: String,
)

@Serializable
data class AiServerPromptVariableResponse(
    val name: String,
    val description: String,
    val isRequired: Boolean,
)

internal fun toAiPromptSpecResponse(
    id: Long,
    type: AiProviderType,
    systemPrompt: String,
    userPromptTemplate: String,
    variables: List<AiPromptVariable>,
    outputSchema: String,
    updatedAt: Instant,
): AiPromptSpecResponse =
    AiPromptSpecResponse(
        id = id,
        type = type,
        systemPrompt = systemPrompt,
        userPromptTemplate = userPromptTemplate,
        variables = variables.map { it.toResponse() },
        outputSchema = outputSchema,
        serverVariables =
            AiServerPromptVariable.entries.map {
                AiServerPromptVariableResponse(name = it.placeholderName, description = it.description, isRequired = true)
            },
        requiredSchemaFields = AiPromptSpec.requiredSchemaFields,
        updatedAt = updatedAt,
    )

internal fun AiPromptVariable.toResponse(): AiPromptVariableResponse = AiPromptVariableResponse(name = name, value = value)
