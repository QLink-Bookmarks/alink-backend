package com.arcalinki.ai.dto

import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiJob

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
        val reasonDetail: AiFailureDetail,
    ) : AiSummaryExecutionResult
}

data class AiSummaryRecoveryResult(
    val expiredJobs: List<AiJob>,
    val runnableJobs: List<AiJob>,
)
