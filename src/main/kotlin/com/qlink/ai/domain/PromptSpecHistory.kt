package com.qlink.ai.domain

import kotlin.time.Instant

data class PromptSpecHistory(
    val historyId: Long,
    val adminId: Long?,
    val id: Long,
    val providerId: Long?,
    val type: PromptSpecType,
    val content: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)
