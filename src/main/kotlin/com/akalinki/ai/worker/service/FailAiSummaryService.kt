package com.akalinki.ai.worker.service

import com.akalinki.ai.domain.AiFailureDetail
import com.akalinki.ai.repository.AiJobRepository
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.image.service.PreviewImageUrlResolver
import com.akalinki.link.domain.LinkStatus
import com.akalinki.link.repository.LinkRepository
import java.net.URI
import kotlin.time.Instant

class FailAiSummaryService(
    private val tx: TransactionRunner,
    private val aiJobRepository: AiJobRepository,
    private val linkRepository: LinkRepository,
    private val urlResolver: PreviewImageUrlResolver,
) {
    suspend fun fail(
        jobId: Long,
        reasonDetail: AiFailureDetail,
        now: Instant,
    ) {
        tx.required {
            val job = aiJobRepository.findById(jobId) ?: return@required
            val link = linkRepository.findByIdForUpdate(job.linkId) ?: return@required

            val failedLink =
                link
                    .update(
                        folderId = link.folderId,
                        url = link.url,
                        title = failedTitle(link.url),
                        summary = link.summary,
                        memo = link.memo,
                        tags = link.tags,
                        thumbnailUrl = link.thumbnailUrl,
                        sourceType = link.sourceType,
                        previewPublicBaseUrl = urlResolver.publicBaseUrl,
                        previewEnvironment = urlResolver.environment,
                    ).copyAiStatus(status = LinkStatus.F, lastAiJobId = jobId)

            aiJobRepository.update(job.fail(completedAt = now, reasonDetail = reasonDetail))
            linkRepository.updateAiFailure(
                linkId = link.id!!,
                title = failedLink.title,
                status = failedLink.status,
                lastAiJobId = jobId,
            )
        }
    }

    private fun failedTitle(url: String): String {
        val host =
            runCatching { URI(url).host }
                .getOrNull()
                ?.takeIf { it.isNotBlank() } ?: url

        return "AI 생성 실패 - $host"
    }
}
