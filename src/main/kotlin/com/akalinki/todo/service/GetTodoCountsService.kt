package com.akalinki.todo.service

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.todo.domain.TodoStatus
import com.akalinki.todo.dto.GetTodoCountsResponse
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.repository.UserRepository
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetTodoCountsService(
    private val tx: TransactionRunner,
    private val todoRepository: TodoRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getTodoCounts(loginId: Long): GetTodoCountsResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.TODO_OWNER_NOT_FOUND)

            val now =
                Clock.System
                    .now()
                    .toJavaInstant()
                    .truncatedTo(ChronoUnit.MICROS)
                    .toKotlinInstant()
            val counts =
                todoRepository
                    .findAllByOwnerId(loginId)
                    .groupingBy { it.status(now) }
                    .eachCount()

            GetTodoCountsResponse(
                all =
                    counts.values
                        .sum(),
                active = counts[TodoStatus.ACTIVE] ?: 0,
                overdue = counts[TodoStatus.OVERDUE] ?: 0,
                completed = counts[TodoStatus.COMPLETED] ?: 0,
            )
        }
}
