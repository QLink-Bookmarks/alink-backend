package com.qlink.user.service

import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.transaction.TransactionRunner
import com.qlink.link.domain.Link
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
    private val clock: Clock = Clock.System,
) {
    suspend fun getMyHome(loginId: Long): GetMyHomeResponse =
        tx.readOnly {
            userRepository.emptyById(loginId).requireFalse(ErrorCode.USER_NOT_FOUND)

            val now =
                clock
                    .now()
                    .toJavaInstant()
                    .truncatedTo(ChronoUnit.MICROS)
                    .toKotlinInstant()
            val links = linkRepository.countReadable(userId = loginId, recentSince = now - Link.RECENT_WINDOW)

            GetMyHomeResponse(
                linkCount = links.linkCount,
                favoriteCount = links.favoriteCount,
                recentLinkCount = links.recentLinkCount,
                dueTodoCount = todoRepository.countDue(ownerId = loginId, now = now),
            )
        }
}
