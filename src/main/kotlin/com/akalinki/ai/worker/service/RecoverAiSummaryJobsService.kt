package com.akalinki.ai.worker.service

import com.akalinki.ai.domain.AiJobRecoveryAction
import com.akalinki.ai.domain.AiJobStatus
import com.akalinki.ai.dto.AiSummaryRecoveryResult
import com.akalinki.ai.repository.AiJobRepository
import com.akalinki.common.transaction.TransactionRunner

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
