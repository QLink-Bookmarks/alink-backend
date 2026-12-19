package com.qlink.todo.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireFalse
import com.qlink.common.error.requireTrue
import com.qlink.common.transaction.TransactionRunner
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.repository.LinkRepository
import com.qlink.todo.domain.service.LinkTodoAccessDomainService
import com.qlink.todo.dto.LinkTodosResponse
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.repository.UserRepository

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
