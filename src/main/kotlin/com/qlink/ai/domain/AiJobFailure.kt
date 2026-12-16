package com.qlink.ai.domain

import kotlin.time.Instant

class AiJobFailure(
    val id: Long? = null,
    val aiJobId: Long,
    val modelId: Long,
    val round: Int,
    val reasonDetail: AiFailureDetail,
    val createdAt: Instant? = null,
)
