package com.akalinki.user.service

import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.domain.LinkTimeWindowPolicy
import com.akalinki.link.domain.MIN_FREQUENT_VIEW_COUNT
import com.akalinki.link.repository.LinkRepository
import com.akalinki.user.dto.GetMyHomeResponse
import com.akalinki.user.repository.UserRepository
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
