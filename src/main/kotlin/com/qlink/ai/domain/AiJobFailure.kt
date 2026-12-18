package com.qlink.ai.domain

import kotlin.time.Instant

class AiJobFailure(
    val id: Long? = null,
    val aiJobId: Long,
    val modelId: Long,
    val round: Int,
    val reasonDetail: AiFailureDetail,
    val createdAt: Instant? = null,
) {
    val reason: AiFailureReason get() = reasonDetail.reason

    fun stopsRetry(): Boolean = reasonDetail.stopsRetry

    class Cause internal constructor(
        val reasonDetail: AiFailureDetail,
    ) {
        fun forAttempt(
            aiJobId: Long,
            modelId: Long,
            round: Int,
        ): AiJobFailure = AiJobFailure(aiJobId = aiJobId, modelId = modelId, round = round, reasonDetail = reasonDetail)
    }

    companion object {
        fun cause(reasonDetail: AiFailureDetail): Cause = Cause(reasonDetail)
    }
}
