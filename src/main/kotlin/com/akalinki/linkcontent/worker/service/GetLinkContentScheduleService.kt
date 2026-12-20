package com.akalinki.linkcontent.worker.service

import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.linkcontent.domain.LinkContent
import com.akalinki.linkcontent.dto.LinkContentScheduleQuery
import com.akalinki.linkcontent.repository.LinkContentRepository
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
