package com.qlink.ai.domain

import kotlin.time.Instant

data class AiCommonPromptVariableChange(
    val id: Long? = null,
    val adminId: Long?,
    val changedAt: Instant,
    val variables: List<AiPromptVariable>,
)
