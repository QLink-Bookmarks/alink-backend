package com.arcalinki.ai.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class AiJob(
    val id: Long? = null,
    val linkId: Long,
    val userProviderId: Long,
    val requestModelId: Long,
    val responseModelId: Long? = null,
    val requestedUrl: String,
    val prompt: String,
    val fixedFolderId: Long? = null,
    val systemPrompt: String? = null,
    val outputSchema: String? = null,
    val response: String? = null,
    val status: AiJobStatus = AiJobStatus.P,
    val requestedAt: Instant? = null,
    val startedAt: Instant? = null,
    val completedAt: Instant? = null,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val reasonDetail: AiFailureDetail? = null,
    val hasRequestedTitle: Boolean = false,
) {
    val isPending: Boolean
        get() = status == AiJobStatus.P

    val reason: AiFailureReason?
        get() = reasonDetail?.reason

    fun complete(
        responseModelId: Long,
        response: String,
        completedAt: Instant,
    ): AiJob =
        copy(
            responseModelId = responseModelId,
            response = response,
            status = AiJobStatus.C,
            completedAt = completedAt,
            reasonDetail = null,
        )

    fun fail(
        completedAt: Instant,
        reasonDetail: AiFailureDetail,
    ): AiJob =
        copy(
            status = AiJobStatus.F,
            completedAt = completedAt,
            reasonDetail = reasonDetail,
        )

    fun recoveryAction(now: Instant): AiJobRecoveryAction =
        when {
            !isPending -> {
                AiJobRecoveryAction.SKIP
            }

            startedAt != null -> {
                if (now - startedAt >
                    STALE_AFTER
                ) {
                    AiJobRecoveryAction.FAIL
                } else {
                    AiJobRecoveryAction.SKIP
                }
            }

            requestedAt != null && now - requestedAt > STALE_AFTER -> {
                AiJobRecoveryAction.FAIL
            }

            else -> {
                AiJobRecoveryAction.RUN
            }
        }

    private fun copy(
        responseModelId: Long? = this.responseModelId,
        response: String? = this.response,
        status: AiJobStatus = this.status,
        completedAt: Instant? = this.completedAt,
        reasonDetail: AiFailureDetail?,
    ): AiJob =
        AiJob(
            id = id,
            linkId = linkId,
            userProviderId = userProviderId,
            requestModelId = requestModelId,
            responseModelId = responseModelId,
            requestedUrl = requestedUrl,
            prompt = prompt,
            fixedFolderId = fixedFolderId,
            systemPrompt = systemPrompt,
            outputSchema = outputSchema,
            response = response,
            status = status,
            requestedAt = requestedAt,
            startedAt = startedAt,
            completedAt = completedAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            reasonDetail = reasonDetail,
            hasRequestedTitle = hasRequestedTitle,
        )

    companion object {
        val STALE_AFTER: Duration = 1.hours
    }
}
