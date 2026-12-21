package com.arcalinki.action.service

import com.arcalinki.action.domain.ActionStatus
import com.arcalinki.action.dto.GetActionCountsResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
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
