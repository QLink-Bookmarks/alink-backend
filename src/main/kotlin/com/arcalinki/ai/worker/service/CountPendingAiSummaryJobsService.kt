package com.arcalinki.ai.worker.service

import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.common.transaction.TransactionRunner

class CountPendingAiSummaryJobsService(
    private val tx: TransactionRunner,
    private val aiJobRepository: AiJobRepository,
) {
    suspend fun count(): Long = tx.readOnly { aiJobRepository.countNotStarted() }
}
