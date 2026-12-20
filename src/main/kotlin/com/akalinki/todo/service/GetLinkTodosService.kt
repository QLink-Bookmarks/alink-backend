package com.akalinki.todo.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.link.repository.LinkRepository
import com.akalinki.todo.domain.service.LinkTodoAccessDomainService
import com.akalinki.todo.dto.LinkTodosResponse
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.repository.UserRepository

class GetLinkTodosService(
    private val tx: TransactionRunner,
    private val todoRepository: TodoRepository,
    private val linkRepository: LinkRepository,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getLinkTodos(
        loginId: Long,
        linkId: Long,
    ): LinkTodosResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.TODO_OWNER_NOT_FOUND)

            val link = linkRepository.findById(linkId) ?: throw BusinessException(ErrorCode.TODO_LINK_NOT_FOUND)
            val folderId =
                link.folderId
                    ?.takeUnless { link.isOwnedBy(loginId) }
            val folder = folderId?.let { folderRepository.findById(it) }
            val isFolderMember = folderId?.let { folderMemberRepository.existsByFolderIdAndUserId(it, loginId) } == true

            LinkTodoAccessDomainService
                .isReadable(
                    link = link,
                    folder = folder,
                    isFolderMember = isFolderMember,
                    userId = loginId,
                ).requireTrue(ErrorCode.TODO_LINK_NOT_FOUND)

            LinkTodosResponse(todos = todoRepository.findAllByLinkIdForLinkDetail(linkId))
        }
}
