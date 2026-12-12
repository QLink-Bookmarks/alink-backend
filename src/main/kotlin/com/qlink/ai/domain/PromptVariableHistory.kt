package com.qlink.ai.domain

import kotlin.time.Instant

data class PromptVariableHistory(
    val historyId: Long,
    val adminId: Long?,
    val id: Long,
    val providerId: Long?,
    val name: String,
    val value: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)
