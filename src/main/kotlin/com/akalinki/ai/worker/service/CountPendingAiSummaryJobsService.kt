package com.akalinki.ai.worker.service

import com.akalinki.ai.repository.AiJobRepository
import com.akalinki.common.transaction.TransactionRunner

class CountPendingAiSummaryJobsService(
    private val tx: TransactionRunner,
    private val aiJobRepository: AiJobRepository,
) {
    suspend fun count(): Long = tx.readOnly { aiJobRepository.countNotStarted() }
}
