@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiOutputFieldType
import com.qlink.ai.domain.AiPromptOutputField
import com.qlink.ai.domain.AiPromptVariable
import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.AiServerPromptVariable
import com.qlink.ai.domain.AiSummaryOutputField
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
    val outputFields: List<AiPromptOutputFieldResponse>,
    val serverVariables: List<AiServerPromptVariableResponse>,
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
data class AiPromptOutputFieldResponse(
    val field: AiSummaryOutputField,
    val path: String,
    val type: AiOutputFieldType,
    val isNullable: Boolean,
    val description: String,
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
    outputFields: List<AiPromptOutputField>,
    updatedAt: Instant,
): AiPromptSpecResponse =
    AiPromptSpecResponse(
        id = id,
        type = type,
        systemPrompt = systemPrompt,
        userPromptTemplate = userPromptTemplate,
        variables = variables.map { it.toResponse() },
        outputFields =
            outputFields.map {
                AiPromptOutputFieldResponse(
                    field = it.field,
                    path = it.field.path,
                    type = it.field.type(type),
                    isNullable = it.field.isNullable(type),
                    description = it.description,
                )
            },
        serverVariables =
            AiServerPromptVariable.entries.map {
                AiServerPromptVariableResponse(name = it.placeholderName, description = it.description, isRequired = true)
            },
        updatedAt = updatedAt,
    )

internal fun AiPromptVariable.toResponse(): AiPromptVariableResponse = AiPromptVariableResponse(name = name, value = value)
