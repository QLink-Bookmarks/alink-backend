package com.qlink.ai.dto

import com.qlink.ai.domain.AiJob
import com.qlink.ai.domain.AiJobFailure

// Captured from the repository-returned link before the external AI request.
data class AiSummarySnapshot(
    val jobId: Long,
    val linkId: Long,
    val folderId: Long?,
)

data class AiSummaryCompletion(
    val snapshot: AiSummarySnapshot,
    val responseModelId: Long,
    val candidateFolderId: Long?,
    val response: AiSummaryClientResponse.Success,
)

data class AiSummaryCompletionResult(
    val schedulingFailed: Boolean = false,
    val folderKeptAfterMove: Boolean = false,
)

sealed interface AiSummaryExecutionResult {
    data object Skipped : AiSummaryExecutionResult

    data object Aborted : AiSummaryExecutionResult

    data class Summarized(
        val linkId: Long,
        val completion: AiSummaryCompletion,
    ) : AiSummaryExecutionResult

    data class Failed(
        val jobId: Long,
        val cause: AiJobFailure.Cause,
    ) : AiSummaryExecutionResult
}

data class AiSummaryRecoveryResult(
    val expiredJobs: List<AiJob>,
    val runnableJobs: List<AiJob>,
)
