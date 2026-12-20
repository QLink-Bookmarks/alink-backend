package com.akalinki.link.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.folder.service.FolderAccessValidator
import com.akalinki.image.service.PreviewImageUrlResolver
import com.akalinki.link.dto.PatchLinkRequest
import com.akalinki.link.dto.PatchLinkResponse
import com.akalinki.link.dto.PatchLinkTodoRequest
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.service.ScheduleTodoNotificationService
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class PatchLinkService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val todoRepository: TodoRepository,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val folderAccessValidator: FolderAccessValidator,
    private val scheduleTodoNotificationService: ScheduleTodoNotificationService,
    private val urlResolver: PreviewImageUrlResolver,
) {
    suspend fun patchLink(
        loginId: Long,
        linkId: Long,
        request: PatchLinkRequest,
    ): PatchLinkResponse {
        val result =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)
                val requestedFolderId =
                    request.folderId
                        ?.takeUnless { it == 0L }
                val lockedTarget =
                    requestedFolderId?.let {
                        folderRepository
                            .findAllByIdsForKeyShare(
                                listOf(it),
                            ).singleOrNull()
                    }

                val link =
                    linkRepository
                        .findByIdForUpdate(linkId)
                        ?.also { it.validateOwner(loginId) }
                        ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)

                val target =
                    when {
                        request.folderId == null -> {
                            link.folderId
                                ?.let { folderRepository.findById(it) }
                        }

                        requestedFolderId == null -> {
                            null
                        }

                        else -> {
                            folderAccessValidator.validateWritable(lockedTarget, loginId)
                        }
                    }
                val targetIsPublic = target?.isPublished == true
                val todoChangeSet = request.resolveTodoChangeSet(linkId, loginId)

                val updatedLink =
                    link.patch(
                        folderId = target?.id,
                        title = request.title,
                        memo = request.memo,
                        tags = request.tags,
                        targetIsPublic = targetIsPublic,
                        previewPublicBaseUrl = urlResolver.publicBaseUrl,
                        previewEnvironment = urlResolver.environment,
                    )

                val savedLink =
                    if (updatedLink.hasSamePatchFieldsAs(link)) {
                        link
                    } else {
                        linkRepository.updatePatchFields(
                            linkId = linkId,
                            folderId = updatedLink.folderId,
                            title = updatedLink.title,
                            memo = updatedLink.memo,
                            tags = updatedLink.tags,
                            turnsPublicAt = updatedLink.turnsPublicAt,
                        )
                    }

                val deletedTodoIds =
                    todoChangeSet
                        ?.todoIdsToDelete
                        ?.onEach { todoRepository.deleteById(it) }
                        .orEmpty()
                val updatedTodos =
                    todoChangeSet
                        ?.todosToUpdate
                        ?.map { todoRepository.update(it) }
                        .orEmpty()
                val createdTodos =
                    todoChangeSet
                        ?.todosToCreate
                        ?.map { todoRepository.insert(it) }
                        .orEmpty()

                PatchLinkResult(
                    response =
                        PatchLinkResponse(
                            folderId = savedLink.folderId,
                            title = savedLink.title,
                            memo = savedLink.memo,
                            tags = savedLink.tags,
                            todos = todoRepository.findAllByLinkIdForLinkDetail(linkId),
                            isPublic = savedLink.isPublishedIn(targetIsPublic),
                        ),
                    deletedTodoIds = deletedTodoIds,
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

    private suspend fun PatchLinkRequest.resolveTodoChangeSet(
        linkId: Long,
        loginId: Long,
    ): TodoChangeSet? = todos?.let { buildTodoChangeSet(linkId, loginId, it) }

    private suspend fun buildTodoChangeSet(
        linkId: Long,
        loginId: Long,
        todos: List<PatchLinkTodoRequest>,
    ): TodoChangeSet {
        val existingTodos = todoRepository.findAllByLinkId(linkId)
        val existingTodosById = existingTodos.associateBy { it.id!! }
        val requestedIds = todos.mapNotNull { it.id }

        if (requestedIds.size !=
            requestedIds
                .distinct()
                .size
        ) {
            throw BusinessException(ErrorCode.TODO_DUPLICATE_ID)
        }

        val requestedTodos = todoRepository.findAllByIds(requestedIds)
        val requestedTodosById = requestedTodos.associateBy { it.id!! }
        val missingTodoIds = requestedIds - requestedTodosById.keys

        if (missingTodoIds.isNotEmpty()) {
            throw BusinessException(ErrorCode.TODO_NOT_FOUND)
        }

        requestedTodos.forEach { todo ->
            todo.validateOwner(loginId)
            if (todo.isDifferentLink(linkId)) {
                throw BusinessException(ErrorCode.TODO_DIFFERENT_LINK)
            }
        }

        val validatedTodosById =
            requestedIds.associateWith { todoId -> requestedTodosById.getValue(todoId) }

        val todosToUpdate =
            todos
                .mapNotNull { todoRequest ->
                    todoRequest.id?.let { todoId ->
                        validatedTodosById.getValue(todoId).update(
                            linkId = linkId,
                            title = todoRequest.title,
                            reminderAt = todoRequest.reminderAt,
                            repeatUntil = todoRequest.repeatUntil,
                            repeatDays = todoRequest.repeatDays,
                            repeatTime = todoRequest.repeatTime,
                            repeatTimezone = todoRequest.repeatTimezone,
                            now =
                                Clock.System
                                    .now(),
                        )
                    }
                }

        val todosToCreate =
            todos
                .filter { it.id == null }
                .map { todoRequest ->
                    todoRequest.toTodo(
                        linkId = linkId,
                        ownerId = loginId,
                    )
                }

        val todoIdsToDelete =
            existingTodos
                .mapNotNull { it.id }
                .filter { it !in requestedIds.toSet() }

        return TodoChangeSet(
            todosToUpdate = todosToUpdate,
            todosToCreate = todosToCreate,
            todoIdsToDelete = todoIdsToDelete,
        )
    }

    private data class TodoChangeSet(
        val todosToUpdate: List<Todo>,
        val todosToCreate: List<Todo>,
        val todoIdsToDelete: List<Long>,
    )

    private data class PatchLinkResult(
        val response: PatchLinkResponse,
        val deletedTodoIds: List<Long>,
        val updatedTodos: List<Todo>,
        val createdTodos: List<Todo>,
    )

    private fun PatchLinkTodoRequest.toTodo(
        linkId: Long,
        ownerId: Long,
    ): Todo =
        Todo.create(
            linkId = linkId,
            ownerId = ownerId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
            now =
                Clock.System
                    .now(),
        )
}
