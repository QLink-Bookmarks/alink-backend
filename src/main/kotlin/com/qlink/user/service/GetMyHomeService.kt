package com.qlink.user.service

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.transaction.TransactionRunner
import com.qlink.link.domain.service.LinkTimeWindowDomainService
import com.qlink.link.repository.LinkRepository
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.dto.GetMyHomeResponse
import com.qlink.user.repository.UserRepository
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetMyHomeService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val linkRepository: LinkRepository,
    private val todoRepository: TodoRepository,
) {
    suspend fun getMyHome(loginId: Long): GetMyHomeResponse =
        tx.readOnly {
            userRepository.emptyById(loginId).requireFalse(ErrorCode.USER_NOT_FOUND)

            val now =
                Clock.System
                    .now()
                    .toJavaInstant()
                    .truncatedTo(ChronoUnit.MICROS)
                    .toKotlinInstant()
            val timeWindows = LinkTimeWindowDomainService.query(now)
            val links = linkRepository.countReadable(userId = loginId, timeWindows = timeWindows)

            GetMyHomeResponse(
                linkCount = links.linkCount,
                favoriteCount = links.favoriteCount,
                recentLinkCount = links.recentLinkCount,
                dueTodoCount = todoRepository.countDue(ownerId = loginId, now = now),
            )
        }
}
