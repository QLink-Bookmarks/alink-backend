package com.arcalinki.user.service

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.link.domain.LinkTimeWindowPolicy
import com.arcalinki.link.domain.MIN_FREQUENT_VIEW_COUNT
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.user.dto.GetMyHomeResponse
import com.arcalinki.user.repository.UserRepository
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetMyHomeService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val linkRepository: LinkRepository,
    private val actionRepository: ActionRepository,
) {
    suspend fun getMyHome(loginId: Long): GetMyHomeResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.USER_NOT_FOUND)

            val now =
                Clock.System
                    .now()
                    .toJavaInstant()
                    .truncatedTo(ChronoUnit.MICROS)
                    .toKotlinInstant()
            val policy = LinkTimeWindowPolicy(now)
            val links =
                linkRepository.countReadable(
                    userId = loginId,
                    recentSince = policy.recentSince(),
                    frequentViewSince = policy.frequentViewSince(),
                    minFrequentViewCount = MIN_FREQUENT_VIEW_COUNT,
                    forgottenSavedAtOrBefore = policy.forgottenSavedAtOrBefore(),
                    forgottenViewedAtOrBefore = policy.forgottenViewedAtOrBefore(),
                )

            GetMyHomeResponse(
                linkCount = links.linkCount,
                favoriteCount = links.favoriteCount,
                recentLinkCount = links.recentLinkCount,
                dueActionCount = actionRepository.countDue(ownerId = loginId, now = now),
                frequentLinkCount = links.frequentLinkCount,
                forgottenLinkCount = links.forgottenLinkCount,
                failedLinkCount = links.failedLinkCount,
            )
        }
}
