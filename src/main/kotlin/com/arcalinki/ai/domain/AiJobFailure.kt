package com.arcalinki.ai.domain

import kotlin.time.Instant

class AiJobFailure(
    val id: Long? = null,
    val aiJobId: Long,
    val modelId: Long,
    val round: Int,
    val reasonDetail: AiFailureDetail,
    val createdAt: Instant? = null,
) {
    fun stopsRetry(): Boolean = reasonDetail.stopsRetry

    companion object {
        fun forAttempt(
            aiJobId: Long,
            modelId: Long,
            round: Int,
            reasonDetail: AiFailureDetail,
        ): AiJobFailure = AiJobFailure(aiJobId = aiJobId, modelId = modelId, round = round, reasonDetail = reasonDetail)
    }
}
