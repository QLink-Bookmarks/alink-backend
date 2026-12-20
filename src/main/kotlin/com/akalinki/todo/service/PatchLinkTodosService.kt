package com.akalinki.todo.service

import com.akalinki.common.collection.isDistinct
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.service.ScheduleTodoNotificationService
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.dto.LinkTodosResponse
import com.akalinki.todo.dto.PatchLinkTodosRequest
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class PatchLinkTodosService(
    private val tx: TransactionRunner,
    private val todoRepository: TodoRepository,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val scheduleTodoNotificationService: ScheduleTodoNotificationService,
) {
    suspend fun patchLinkTodos(
        loginId: Long,
        linkId: Long,
        request: PatchLinkTodosRequest,
    ): LinkTodosResponse {
        val result =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.TODO_OWNER_NOT_FOUND)

                val link =
                    linkRepository.findByIdForUpdate(linkId) ?: throw BusinessException(ErrorCode.TODO_LINK_NOT_FOUND)
                val existingTodos =
                    todoRepository
                        .findAllByLinkId(linkId)
                        .associateBy { it.id!! }

                link.validateOwner(loginId)
                val updateIds =
                    request.todosToUpdate
                        .orEmpty()
                        .map { it.id }
                val deleteIds =
                    request.todoIdsToDelete
                        .orEmpty()
                (updateIds + deleteIds)
                    .isDistinct()
                    .requireTrue(ErrorCode.TODO_DUPLICATE_ID)

                deleteIds.forEachIndexed { index, todoId ->
                    rejectedAs("todoIdsToDelete[$index]") {
                        val todo = existingTodos[todoId] ?: throw BusinessException(ErrorCode.TODO_NOT_FOUND)
                        todo.validateOwner(loginId)
                    }
                }

                val now =
                    Clock.System
                        .now()
                val todosToUpdate =
                    request.todosToUpdate.orEmpty().mapIndexed { index, item ->
                        rejectedAs("todosToUpdate[$index]") {
                            val todo = existingTodos[item.id] ?: throw BusinessException(ErrorCode.TODO_NOT_FOUND)
                            todo.validateOwner(loginId)
                            todo.update(
                                linkId = linkId,
                                title = item.title,
                                reminderAt = item.reminderAt,
                                repeatUntil = item.repeatUntil,
                                repeatDays = item.repeatDays,
                                repeatTime = item.repeatTime,
                                repeatTimezone = item.repeatTimezone,
                                now = now,
                            )
                        }
                    }
                val todosToCreate =
                    request.todosToCreate.orEmpty().mapIndexed { index, item ->
                        rejectedAs("todosToCreate[$index]") {
                            Todo.create(
                                linkId = linkId,
                                ownerId = loginId,
                                title = item.title,
                                reminderAt = item.reminderAt,
                                repeatUntil = item.repeatUntil,
                                repeatDays = item.repeatDays,
                                repeatTime = item.repeatTime,
                                repeatTimezone = item.repeatTimezone,
                                now = now,
                            )
                        }
                    }

                deleteIds.forEach { todoRepository.deleteById(it) }
                val updatedTodos = todosToUpdate.map { todoRepository.update(it) }
                val createdTodos = todosToCreate.map { todoRepository.insert(it) }

                PatchLinkTodosResult(
                    response = LinkTodosResponse(todos = todoRepository.findAllByLinkIdForLinkDetail(linkId)),
                    deletedTodoIds = deleteIds,
                    updatedTodos = updatedTodos,
                    createdTodos = createdTodos,
                )
            }

        result.deletedTodoIds
            .forEach { scheduleTodoNotificationService.cancelForTodo(it) }
        result.updatedTodos
            .forEach { scheduleTodoNotificationService.replaceForTodo(it) }
        result.createdTodos
            .forEach { scheduleTodoNotificationService.createForTodo(it) }

        return result.response
    }

    private fun <T> rejectedAs(
        target: String,
        block: () -> T,
    ): T =
        try {
            block()
        } catch (exception: BusinessException) {
            throw BusinessException(errorCode = exception.errorCode, cause = exception.cause, target = target)
        }

    private data class PatchLinkTodosResult(
        val response: LinkTodosResponse,
        val deletedTodoIds: List<Long>,
        val updatedTodos: List<Todo>,
        val createdTodos: List<Todo>,
    )
}
