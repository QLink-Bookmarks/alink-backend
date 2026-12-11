package com.qlink.ai.domain

import kotlin.time.Instant

data class AiPromptSpecChange(
    val id: Long? = null,
    val promptSpecId: Long,
    val adminId: Long?,
    val changedAt: Instant,
    val systemPrompt: String,
    val userPromptTemplate: String,
    val outputFields: List<AiPromptOutputField>,
    val variables: List<AiPromptVariable>,
)
