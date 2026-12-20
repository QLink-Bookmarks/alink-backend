package com.arcalinki.linkcontent.worker.service

import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.linkcontent.domain.LinkContent
import com.arcalinki.linkcontent.dto.LinkContentScheduleQuery
import com.arcalinki.linkcontent.repository.LinkContentRepository
import kotlin.time.Instant

class GetLinkContentScheduleService(
    private val tx: TransactionRunner,
    private val linkContentRepository: LinkContentRepository,
) {
    suspend fun getSchedule(now: Instant): LinkContentScheduleQuery =
        tx.readOnly {
            LinkContentScheduleQuery(
                due = linkContentRepository.countDue(staleAfter = LinkContent.STALE_AFTER, now = now),
                pending = linkContentRepository.countPending(),
                nextRunnableAt = linkContentRepository.nextRunnableAt(staleAfter = LinkContent.STALE_AFTER, now = now),
                oldestDueAge = linkContentRepository.oldestDueAge(staleAfter = LinkContent.STALE_AFTER, now = now),
            )
        }
}
