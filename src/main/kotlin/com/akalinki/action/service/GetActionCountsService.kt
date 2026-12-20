package com.akalinki.action.service

import com.akalinki.action.domain.ActionStatus
import com.akalinki.action.dto.GetActionCountsResponse
import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.user.repository.UserRepository
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetActionCountsService(
    private val tx: TransactionRunner,
    private val actionRepository: ActionRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getActionCounts(loginId: Long): GetActionCountsResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.ACTION_OWNER_NOT_FOUND)

            val now =
                Clock.System
                    .now()
                    .toJavaInstant()
                    .truncatedTo(ChronoUnit.MICROS)
                    .toKotlinInstant()
            val counts =
                actionRepository
                    .findAllByOwnerId(loginId)
                    .groupingBy { it.status(now) }
                    .eachCount()

            GetActionCountsResponse(
                all =
                    counts.values
                        .sum(),
                active = counts[ActionStatus.ACTIVE] ?: 0,
                overdue = counts[ActionStatus.OVERDUE] ?: 0,
                completed = counts[ActionStatus.COMPLETED] ?: 0,
            )
        }
}
