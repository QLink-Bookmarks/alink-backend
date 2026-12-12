package com.qlink.ai.domain

import kotlin.time.Instant

data class PromptSpecOutputFieldHistory(
    val historyId: Long,
    val adminId: Long?,
    val id: Long,
    val providerId: Long,
    val field: SummaryOutputField,
    val description: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)
