@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiPromptOutputFieldInput
import com.qlink.ai.domain.AiPromptVariableInput
import com.qlink.ai.domain.AiSummaryOutputField
import kotlinx.serialization.Serializable

@Serializable
data class UpdateAiPromptSpecRequest(
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<AiPromptVariableRequest>,
    val outputFields: List<AiPromptOutputFieldRequest>,
)

@Serializable
data class UpdateAiCommonPromptVariablesRequest(
    val variables: List<AiPromptVariableRequest>,
)

@Serializable
data class AiPromptVariableRequest(
    val name: String,
    val value: String,
)

@Serializable
data class AiPromptOutputFieldRequest(
    val field: AiSummaryOutputField,
    val description: String,
)

internal fun AiPromptVariableRequest.toDomainInput(): AiPromptVariableInput = AiPromptVariableInput(name = name, value = value)

internal fun AiPromptOutputFieldRequest.toDomainInput(): AiPromptOutputFieldInput =
    AiPromptOutputFieldInput(field = field, description = description)
