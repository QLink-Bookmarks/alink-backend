package com.arcalinki.ai.worker.service

import com.arcalinki.ai.domain.AiJobRecoveryAction
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.dto.AiSummaryRecoveryResult
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.common.transaction.TransactionRunner

class RecoverAiSummaryJobsService(
    private val tx: TransactionRunner,
    private val aiJobRepository: AiJobRepository,
) {
    suspend fun recover(): AiSummaryRecoveryResult {
        val jobsByAction =
            tx.readOnly {
                val now = aiJobRepository.now()
                aiJobRepository
                    .findAllByStatus(AiJobStatus.P)
                    .groupBy { it.recoveryAction(now) }
            }

        return AiSummaryRecoveryResult(
            expiredJobs = jobsByAction[AiJobRecoveryAction.FAIL].orEmpty(),
            runnableJobs = jobsByAction[AiJobRecoveryAction.RUN].orEmpty(),
        )
    }
}
