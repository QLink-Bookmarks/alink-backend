@file:Suppress("ktlint:standard:filename")

package com.qlink.ai.dto

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.domain.PromptSpecOutputField
import com.qlink.ai.domain.PromptVariable
import kotlin.time.Instant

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
