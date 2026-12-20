package com.akalinki.todo.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.notification.service.ScheduleTodoNotificationService
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.dto.PatchTodoRequest
import com.akalinki.todo.dto.PatchTodoResponse
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class PatchTodoService(
    private val tx: TransactionRunner,
    private val todoRepository: TodoRepository,
    private val userRepository: UserRepository,
    private val scheduleTodoNotificationService: ScheduleTodoNotificationService,
) {
    suspend fun patchTodo(
        loginId: Long,
        todoId: Long,
        request: PatchTodoRequest,
    ): PatchTodoResponse {
        val updatedTodo =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.TODO_OWNER_NOT_FOUND)

                val todo = todoRepository.findById(todoId) ?: throw BusinessException(ErrorCode.TODO_NOT_FOUND)
                todo.validateOwner(loginId)

                val patchedTodo =
                    todo.patch(
                        title = request.title,
                        reminderAt = request.reminderAt,
                        repeatUntil = request.repeatUntil,
                        repeatDays = request.repeatDays,
                        repeatTime = request.repeatTime,
                        repeatTimezone = request.repeatTimezone,
                        now =
                            Clock.System
                                .now(),
                    )

                todoRepository.update(patchedTodo)
            }

        scheduleTodoNotificationService.replaceForTodo(updatedTodo)

        return updatedTodo.toResponse()
    }

    private fun Todo.toResponse(): PatchTodoResponse =
        PatchTodoResponse(
            id = id!!,
            title = title,
            completedAt = completedAt,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime?.toString(),
            repeatTimezone = repeatTimezone?.id,
        )
}
