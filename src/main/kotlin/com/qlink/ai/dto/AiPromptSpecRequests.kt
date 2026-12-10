@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiPromptVariableInput
import kotlinx.serialization.Serializable

@Serializable
data class UpdateAiPromptSpecRequest(
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<AiPromptVariableRequest>,
    val outputSchema: String,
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

internal fun AiPromptVariableRequest.toDomainInput(): AiPromptVariableInput = AiPromptVariableInput(name = name, value = value)
