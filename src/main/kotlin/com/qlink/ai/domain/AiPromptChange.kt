package com.qlink.ai.domain

import kotlin.time.Instant

data class AiPromptChange(
    val id: Long? = null,
    val adminId: Long,
    val changedAt: Instant,
    val promptSpecId: Long? = null,
    val type: AiProviderType? = null,
    val systemPrompt: String? = null,
    val userPromptTemplate: String? = null,
    val variables: List<AiPromptVariable>,
    val outputSchema: String? = null,
)
