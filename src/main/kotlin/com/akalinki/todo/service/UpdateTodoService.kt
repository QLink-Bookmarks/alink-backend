package com.akalinki.todo.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.service.ScheduleTodoNotificationService
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.dto.UpdateTodoRequest
import com.akalinki.todo.dto.UpdateTodoResponse
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class UpdateTodoService(
    private val tx: TransactionRunner,
    private val todoRepository: TodoRepository,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val scheduleTodoNotificationService: ScheduleTodoNotificationService,
) {
    suspend fun updateTodo(
        loginId: Long,
        todoId: Long,
        request: UpdateTodoRequest,
    ): UpdateTodoResponse {
        val updatedTodo =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.TODO_OWNER_NOT_FOUND)

                val todo = todoRepository.findById(todoId) ?: throw BusinessException(ErrorCode.TODO_NOT_FOUND)
                todo.validateOwner(loginId)

                if (todo.isDifferentLink(request.linkId)) {
                    linkRepository
                        .findById(request.linkId)
                        ?.also { it.validateOwner(loginId) }
                        ?: throw BusinessException(ErrorCode.TODO_LINK_NOT_FOUND)
                }

                val updatedTodo =
                    todo.update(
                        linkId = request.linkId,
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

                todoRepository.update(updatedTodo)
            }

        scheduleTodoNotificationService.replaceForTodo(updatedTodo)

        return updatedTodo.toResponse()
    }

    private fun Todo.toResponse(): UpdateTodoResponse =
        UpdateTodoResponse(
            linkId = linkId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime?.toString(),
        )
}
