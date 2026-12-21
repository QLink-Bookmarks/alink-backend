@file:Suppress("ktlint:standard:filename")

package com.arcalinki.ai.dto

import com.arcalinki.ai.domain.SummaryOutputField
import kotlinx.serialization.Serializable

@Serializable
data class UpdatePromptSpecRequest(
    val systemPrompt: String,
    val userPromptTemplate: String,
    val variables: List<PromptVariableRequest>,
    val outputFields: List<PromptSpecOutputFieldRequest>,
)

@Serializable
data class UpdateCommonPromptVariablesRequest(
    val variables: List<PromptVariableRequest>,
)

@Serializable
data class PromptVariableRequest(
    val name: String,
    val value: String,
)

@Serializable
data class PromptSpecOutputFieldRequest(
    val field: SummaryOutputField,
    val description: String,
)
