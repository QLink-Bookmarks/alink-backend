package com.qlink.todo.domain.service

import com.qlink.folder.domain.Folder
import com.qlink.link.domain.Link

object LinkTodoAccessDomainService {
    fun isReadable(
        link: Link,
        folder: Folder?,
        isFolderMember: Boolean,
        userId: Long,
    ): Boolean = link.isOwnedBy(userId) || (folder?.isShared == true && isFolderMember)
}
