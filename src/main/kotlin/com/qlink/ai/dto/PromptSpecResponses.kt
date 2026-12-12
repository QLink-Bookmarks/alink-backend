@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.OutputFieldType
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptVariable
import com.qlink.ai.domain.ServerPromptVariable
import com.qlink.ai.domain.SummaryOutputField
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class PromptSpecsResponse(
    val promptSpecs: List<PromptSpecResponse>,
)

@Serializable
data class PromptSpecResponse(
    val providerId: Long,
    val type: AiProviderType,
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<PromptVariableResponse>,
    val outputFields: List<PromptSpecOutputFieldResponse>,
    val serverVariables: List<ServerPromptVariableResponse>,
    val updatedAt: Instant?,
)

@Serializable
data class CommonPromptVariablesResponse(
    val variables: List<PromptVariableResponse>,
    val updatedAt: Instant?,
)

@Serializable
data class PromptVariableResponse(
    val name: String,
    val value: String,
)

@Serializable
data class PromptSpecOutputFieldResponse(
    val field: SummaryOutputField,
    val path: String,
    val type: OutputFieldType,
    val isNullable: Boolean,
    val description: String,
)

@Serializable
data class ServerPromptVariableResponse(
    val name: String,
    val description: String,
    val isRequired: Boolean,
)

internal fun toPromptSpecResponse(
    providerId: Long,
    type: AiProviderType,
    systemPrompt: String,
    userPromptTemplate: String,
    variables: List<PromptVariable>,
    outputFields: List<PromptSpecOutputField>,
    updatedAt: Instant?,
): PromptSpecResponse =
    PromptSpecResponse(
        providerId = providerId,
        type = type,
        systemPrompt = systemPrompt,
        userPromptTemplate = userPromptTemplate,
        variables = variables.map { it.toResponse() },
        outputFields =
            SummaryOutputField.entries.map { field ->
                PromptSpecOutputFieldResponse(
                    field = field,
                    path = field.path,
                    type = field.type(type),
                    isNullable = field.isNullable(type),
                    description = outputFields.firstOrNull { it.field == field }?.description.orEmpty(),
                )
            },
        serverVariables =
            ServerPromptVariable.entries.map {
                ServerPromptVariableResponse(name = it.placeholderName, description = it.description, isRequired = true)
            },
        updatedAt = updatedAt,
    )

internal fun PromptVariable.toResponse(): PromptVariableResponse = PromptVariableResponse(name = name, value = value)
